// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.desktop

import app.sheaf.core.data.Backup
import app.sheaf.core.data.BackupFiles
import app.sheaf.core.data.BackupRequest
import app.sheaf.core.data.BackupShelf
import app.sheaf.core.data.BackupWritten
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.backupMark
import app.sheaf.core.data.openBackup
import app.sheaf.core.data.writeBackup
import app.sheaf.core.designsystem.SheafStrings
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Backups in files picked in the system's own dialogs. */
internal class DesktopBackups(private val owner: Frame, private val strings: SheafStrings) : BackupFiles {
    override suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit): BackupWritten? {
        val dialog = FileDialog(owner, strings.backUp, FileDialog.SAVE).apply { file = name }
        dialog.isVisible = true
        val chosen = dialog.file ?: return null
        val target = File(dialog.directory, if (chosen.lowercase().endsWith(".zip")) chosen else "$chosen.zip")
        progress(0f)
        return withContext(Dispatchers.IO) { writeWhole(target) { part -> notes.writeBackup(part.outputStream(), request, progress = progress) } }
    }

    override suspend fun open(notes: NoteRepository): Backup? =
        chooseFiles(owner, strings.restoreBackupEllipsis, multiple = false) { it.extension.lowercase() == "zip" }.firstOrNull()?.let { notes.openBackup(it) }
}

/** Automatic backups in a folder: the one that was picked, or [own]. [data] keeps this computer's mark on them. */
internal class DesktopShelf(private val data: File, private val own: () -> File) : BackupShelf {
    override suspend fun mark(): String = withContext(Dispatchers.IO) { backupMark(data) }

    override suspend fun put(folder: String?, name: String, write: suspend (OutputStream) -> Unit): Unit = withContext(Dispatchers.IO) {
        // A folder someone picked is on a disk that may be out, and is not made up in its absence.
        val place = if (folder != null) File(folder) else own().also { it.mkdirs() }
        if (!place.isDirectory) throw IOException("The backup folder isn't there")
        val base = name.removeSuffix(".zip")
        val target = generateSequence(1) { it + 1 }.map { File(place, if (it == 1) name else "$base ($it).zip") }.first { !it.exists() }
        writeWhole(target) { part -> part.outputStream().use { write(it) } }
    }

    override suspend fun names(folder: String?): List<String> = withContext(Dispatchers.IO) { place(folder).list().orEmpty().toList() }

    override suspend fun remove(folder: String?, name: String): Unit = withContext(Dispatchers.IO) { Files.deleteIfExists(File(place(folder), name).toPath()) }

    private fun place(folder: String?) = folder?.let(::File) ?: own()
}

/** Writes [target] through a file beside it, so an older backup of that name is replaced only by a whole new one. */
internal suspend fun <T> writeWhole(target: File, write: suspend (File) -> T): T {
    val part = File.createTempFile(".sheaf", ".part", target.absoluteFile.parentFile)
    try {
        return write(part).also { Files.move(part.toPath(), target.toPath(), REPLACE_EXISTING) }
    } finally {
        part.delete()
    }
}
