// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.SaveTo
import app.sheaf.feature.editor.ExportedFile
import app.sheaf.feature.editor.Kept
import java.io.IOException

/**
 * Puts [file], called [name], where [settings] say, with no dialog. Null when only the dialog can: the settings ask
 * for it, or this Android (9 and earlier) lets no app write to Downloads without a storage permission. Both places
 * give a second file of the same name a number of its own. Throws when the file can't be written.
 */
internal fun ContentResolver.keep(file: ExportedFile, name: String, settings: AppSettings): Kept? = when (settings.saveTo) {
    SaveTo.Ask -> null
    SaveTo.Downloads -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) keepInDownloads(file, name) else null
    SaveTo.Folder -> settings.saveFolder?.let { keepInFolder(file, name, it) }
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun ContentResolver.keepInDownloads(file: ExportedFile, name: String): Kept {
    val folder = "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER"
    val details = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, file.format.mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
        // Hidden from other apps until it is whole.
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, details) ?: throw IOException("Downloads took no file")
    try {
        fill(uri, file.bytes)
        update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
        runCatching { delete(uri, null, null) }
        throw e
    }
    return Kept.Saved("Downloads/$FOLDER")
}

private fun ContentResolver.keepInFolder(file: ExportedFile, name: String, folder: String): Kept {
    val tree = folder.toUri().buildUpon().fragment(null).build()
    // A folder that was deleted, sits on a card that is out, or whose permission was taken back.
    val uri = runCatching {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        DocumentsContract.createDocument(this, parent, file.format.mimeType, name)
    }.getOrNull() ?: return Kept.FolderGone
    try {
        fill(uri, file.bytes)
    } catch (e: Exception) {
        runCatching { DocumentsContract.deleteDocument(this, uri) }
        throw e
    }
    return Kept.Saved(saveFolderName(folder))
}

private fun ContentResolver.fill(uri: Uri, bytes: ByteArray) {
    (openOutputStream(uri) ?: throw IOException("The new file can't be opened")).use { it.write(bytes) }
}

/**
 * Keeps the right to write into [tree] after a restart, and returns the address the settings remember: the tree's,
 * with the folder's name as its fragment, so showing the name asks no other app.
 */
internal fun ContentResolver.takeSaveFolder(tree: Uri): String? = runCatching {
    val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    takePersistableUriPermission(tree, access)
    val id = DocumentsContract.getTreeDocumentId(tree)
    val name = runCatching {
        query(DocumentsContract.buildDocumentUriUsingTree(tree, id), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()
    tree.buildUpon().fragment(name ?: id.substringAfterLast(':').substringAfterLast('/')).build().toString()
}.getOrNull()

/** The name of a folder [takeSaveFolder] returned. */
internal fun saveFolderName(folder: String): String = folder.toUri().fragment?.takeIf { it.isNotBlank() } ?: folder

private const val FOLDER = "Sheaf"
