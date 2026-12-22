// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.FileNotFoundException
import java.io.IOException

/**
 * A folder the person picked on Android, which another app (Syncthing, a drive's own) keeps the same elsewhere.
 *
 * Android has no way to put one document in another's place in a single step, so a file is written where it stands. A
 * device that reads it meanwhile finds it damaged and reads it again once it has changed.
 */
internal class TreeStorage(private val resolver: ContentResolver, private val tree: Uri) : RemoteStorage {
    private class Doc(val id: String, val name: String, val folder: Boolean, val size: Long?, val modified: Long)

    /** Folders found or made so far, by path from the picked one. */
    private val folders = HashMap<String, String>()

    override suspend fun list(): List<RemoteFile> = onDisk {
        synchronized(folders) { folders.clear() }
        val home = home(make = false) ?: return@onDisk emptyList()
        val top = children(home)
        listOf("notes", "files").flatMap { folder ->
            val inside = top.firstOrNull { it.folder && it.name == folder } ?: return@flatMap emptyList()
            synchronized(folders) { folders[folder] = inside.id }
            children(inside.id).filterNot { it.folder }.map { it.toFile("$folder/") }
        } + top.filterNot { it.folder }.map { it.toFile("") }
    }

    /** Without a time, a file has no tag and is read every time: it is only a local read. */
    private fun Doc.toFile(folder: String) = RemoteFile(folder + name, tag(size, modified), size, id)

    private fun tag(size: Long?, modified: Long) = if (modified > 0) "${size ?: ""}-$modified" else ""

    override suspend fun get(file: RemoteFile, limit: Int): ByteArray? = onDisk {
        try {
            resolver.openInputStream(document(file.handle))?.use { it.readUpTo(limit) }
        } catch (e: FileNotFoundException) {
            null
        }
    }

    override suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String) = onDisk {
        val name = path.substringAfterLast('/')
        val target = existing?.let { document(it.handle) } ?: run {
            val folder = home(make = true)!!.let { home -> path.substringBeforeLast('/', "").let { if (it.isEmpty()) home else child(home, it, it, make = true)!! } }
            // A plain type, so that no provider adds an ending of its own.
            val made = DocumentsContract.createDocument(resolver, document(folder), "application/octet-stream", name) ?: throw SyncException(SyncProblem.NoPermission)
            if (nameOf(made) != name) {
                runCatching { DocumentsContract.deleteDocument(resolver, made) }
                throw SyncException(SyncProblem.ServerTrouble)
            }
            made
        }
        // "wt" cuts off what a longer older version would leave behind.
        (resolver.openOutputStream(target, "wt") ?: throw SyncException(SyncProblem.NoPermission)).use { it.write(bytes) }
        resolver.query(target, arrayOf(Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED), null, null, null)?.use {
            if (it.moveToFirst()) tag(if (it.isNull(0)) null else it.getLong(0), if (it.isNull(1)) 0 else it.getLong(1)) else null
        }.orEmpty()
    }

    override suspend fun delete(file: RemoteFile) = onDisk {
        try {
            DocumentsContract.deleteDocument(resolver, document(file.handle))
        } catch (e: FileNotFoundException) {
            // Already gone.
        }
        Unit
    }

    /** `Sheaf/v1` in the picked folder, or `v1` when that folder is itself the "Sheaf" another device made. */
    private fun home(make: Boolean): String? {
        val root = DocumentsContract.getTreeDocumentId(tree)
        val name = nameOf(document(root)) ?: throw SyncException(SyncProblem.FolderMissing)
        if (name == REMOTE_FOLDER) child(root, REMOTE_VERSION, "own", make = false)?.let { return it }
        val sheaf = child(root, REMOTE_FOLDER, "Sheaf", make) ?: return null
        return child(sheaf, REMOTE_VERSION, "home", make)
    }

    /** The folder [name] in [parent]. Made once at most: several files can want it at the same time. */
    private fun child(parent: String, name: String, key: String, make: Boolean): String? = synchronized(folders) {
        folders[key]?.let { return it }
        val found = children(parent).firstOrNull { it.folder && it.name == name }?.id
            ?: if (make) {
                DocumentsContract.createDocument(resolver, document(parent), Document.MIME_TYPE_DIR, name)?.let(DocumentsContract::getDocumentId)
                    ?: throw SyncException(SyncProblem.NoPermission)
            } else {
                null
            }
        if (found != null) folders[key] = found
        found
    }

    private fun children(folder: String): List<Doc> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder)
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
        val rows = resolver.query(uri, columns, null, null, null) ?: throw SyncException(SyncProblem.FolderMissing)
        return rows.use {
            buildList {
                while (it.moveToNext()) {
                    add(Doc(it.getString(0), it.getString(1).orEmpty(), it.getString(2) == Document.MIME_TYPE_DIR, if (it.isNull(3)) null else it.getLong(3), if (it.isNull(4)) 0 else it.getLong(4)))
                }
            }
        }
    }

    private fun nameOf(uri: Uri): String? = try {
        resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: IllegalArgumentException) {
        // How a provider says a document has gone.
        null
    }

    private fun document(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private suspend fun <T> onDisk(work: () -> T): T = try {
        runInterruptible(Dispatchers.IO) { work() }
    } catch (e: SecurityException) {
        // The picked folder was taken back, or its app removed.
        throw SyncException(SyncProblem.FolderMissing, cause = e)
    } catch (e: IllegalArgumentException) {
        throw SyncException(SyncProblem.FolderMissing, cause = e)
    } catch (e: IOException) {
        throw SyncException(if ("ENOSPC" in e.message.orEmpty() || "No space left" in e.message.orEmpty()) SyncProblem.StorageFull else SyncProblem.ServerTrouble, cause = e)
    } catch (e: IllegalStateException) {
        // Providers wrap whatever went wrong in this.
        throw SyncException(SyncProblem.ServerTrouble, cause = e)
    }
}
