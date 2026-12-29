// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.sheaf.core.data.Backup
import app.sheaf.core.data.BackupFiles
import app.sheaf.core.data.BackupRequest
import app.sheaf.core.data.BackupWritten
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.openBackup
import app.sheaf.core.data.writeBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Backups in files picked through the system's own picker, which reaches the phone's storage and any cloud app on it.
 * [askForPlace] shows the picker for a new file of the name it is given, [askForFile] the one for a file there is.
 */
internal class DeviceBackups(
    context: Context,
    private val askForPlace: suspend (String) -> Uri?,
    private val askForFile: suspend () -> Uri?,
    /** What the folder for Google Keep's archive is called. */
    private val archive: () -> String,
) : BackupFiles {
    private val resolver = context.contentResolver
    private val cache = context.cacheDir

    override suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit): BackupWritten? {
        val place = askForPlace(name) ?: return null
        progress(0f)
        return write(notes, place, request, progress)
    }

    private suspend fun write(notes: NoteRepository, place: Uri, request: BackupRequest, progress: (Float) -> Unit): BackupWritten = withContext(Dispatchers.IO) {
        try {
            notes.writeBackup(resolver.openOutputStream(place) ?: throw IOException("The new file can't be opened"), request, progress = progress)
        } catch (e: Throwable) {
            // The picker made the file before anything was in it. Half a backup would look like a whole one.
            withContext(NonCancellable) { runCatching { DocumentsContract.deleteDocument(resolver, place) } }
            throw e
        }
    }

    override suspend fun open(notes: NoteRepository): Backup? {
        val picked = askForFile() ?: return null
        // A zip is read from its end, which a picked file's stream can't do: a copy only this app sees is read instead.
        val copy = withContext(Dispatchers.IO) {
            val dir = folder(cache).apply { mkdirs() }
            File.createTempFile("backup", ".zip", dir).also { file ->
                try {
                    (resolver.openInputStream(picked) ?: throw IOException("The file can't be opened")).use { from -> file.outputStream().use { from.copyTo(it) } }
                } catch (e: Throwable) {
                    file.delete()
                    throw e
                }
            }
        }
        return notes.openBackup(copy, archive()) { copy.delete() }
    }

    companion object {
        private fun folder(cache: File) = File(cache, "restore")

        /** The copies there are: one while a restore is open, and any left when the app ended in the middle of one. */
        fun copies(cache: File): List<File> = folder(cache).listFiles().orEmpty().toList()
    }
}
