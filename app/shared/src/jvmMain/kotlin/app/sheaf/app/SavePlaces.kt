// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.SaveTo
import app.sheaf.feature.editor.ExportedFile
import app.sheaf.feature.editor.Kept
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardOpenOption

/**
 * Puts [file], called [name], where [settings] say, with no dialog; null when they ask for one. A second file of the
 * same name gets a number. Throws when the file can't be written.
 */
fun keepFile(file: ExportedFile, name: String, settings: AppSettings, downloads: File): Kept? = when (settings.saveTo) {
    SaveTo.Ask -> null
    SaveTo.Downloads -> {
        writeNew(downloads.resolve("Sheaf").apply { mkdirs() }, name, file.bytes)
        Kept.Saved("${downloads.name}/Sheaf")
    }
    SaveTo.Folder -> settings.saveFolder?.let(::File)?.let { folder ->
        // A folder that was removed, or a drive that is out, isn't made again somewhere the person won't look.
        if (!folder.isDirectory || !Files.isWritable(folder.toPath())) return Kept.FolderGone
        writeNew(folder, name, file.bytes)
        Kept.Saved(folder.name.ifEmpty { folder.path })
    }
}

/** Writes [bytes] as [name] in [folder], or as "name (2)" and so on, never over a file that is there. */
private fun writeNew(folder: File, name: String, bytes: ByteArray) {
    var n = 1
    while (true) {
        val target = folder.resolve(if (n == 1) name else "${name.substringBeforeLast('.')} ($n).${name.substringAfterLast('.')}")
        try {
            Files.newOutputStream(target.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { out ->
                try {
                    out.write(bytes)
                } catch (e: Exception) {
                    runCatching { target.delete() }
                    throw e
                }
            }
            return
        } catch (_: FileAlreadyExistsException) {
            n++
        }
    }
}

/** The person's own Downloads folder; Linux keeps its name, which follows the language, in `user-dirs.dirs`. */
fun downloadsFolder(home: File = File(System.getProperty("user.home")), config: File = File(System.getenv("XDG_CONFIG_HOME") ?: "$home/.config")): File {
    val named = runCatching {
        config.resolve("user-dirs.dirs").readLines().firstNotNullOfOrNull { Regex("""^\s*XDG_DOWNLOAD_DIR="(.*)"\s*$""").find(it)?.groupValues?.get(1) }
    }.getOrNull()?.replace("\$HOME", home.path)?.let(::File)
    return named?.takeIf { it.isAbsolute && it != home } ?: home.resolve("Downloads")
}
