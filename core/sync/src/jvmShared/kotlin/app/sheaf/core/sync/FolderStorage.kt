// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption

/** A folder on this computer that another program (Syncthing, a drive's own client) keeps the same elsewhere. */
internal class FolderStorage(private val root: File) : RemoteStorage {
    /** Someone may choose the "Sheaf" folder another device made rather than the one around it. */
    private val home: File
        get() = (if (root.name == REMOTE_FOLDER && root.resolve(REMOTE_VERSION).isDirectory) root else root.resolve(REMOTE_FOLDER)).resolve(REMOTE_VERSION)

    override suspend fun list(): List<RemoteFile> = onDisk {
        // A folder that isn't there may be a drive that isn't plugged in: making it anew would sync with nothing.
        if (!root.isDirectory) throw SyncException(SyncProblem.FolderMissing)
        listOf("notes", "files", "").flatMap { folder ->
            val dir = if (folder.isEmpty()) home else home.resolve(folder)
            if (!dir.exists()) return@flatMap emptyList()
            val children = dir.listFiles() ?: throw SyncException(SyncProblem.NoPermission)
            children.filter { it.isFile }.map { file ->
                RemoteFile(if (folder.isEmpty()) file.name else "$folder/${file.name}", file.tag(), file.length())
            }
        }
    }

    override suspend fun get(file: RemoteFile, limit: Int): ByteArray? = onDisk {
        try {
            Files.newInputStream(home.resolve(file.path).toPath()).use { it.readUpTo(limit) }
        } catch (e: NoSuchFileException) {
            null
        }
    }

    override suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String) = onDisk {
        if (!root.isDirectory) throw SyncException(SyncProblem.FolderMissing)
        val target = home.resolve(path)
        val temp = home.resolve(part)
        Files.createDirectories(target.parentFile.toPath())
        temp.writeBytes(bytes)
        // Moving keeps the time.
        val tag = temp.tag()
        try {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        tag
    }

    private fun File.tag() = "${length()}-${Files.getLastModifiedTime(toPath())}"

    override suspend fun delete(file: RemoteFile) = onDisk {
        Files.deleteIfExists(home.resolve(file.path).toPath())
        Unit
    }

    private suspend fun <T> onDisk(work: () -> T): T = try {
        runInterruptible(Dispatchers.IO) { work() }
    } catch (e: AccessDeniedException) {
        throw SyncException(SyncProblem.NoPermission, cause = e)
    } catch (e: IOException) {
        throw SyncException(diskProblem(root, e), cause = e)
    }
}

/** Why writing in [root] failed: the disk is full, it may not be written to, or something else is wrong there. */
private fun diskProblem(root: File, e: IOException): SyncProblem = when {
    !root.isDirectory -> SyncProblem.FolderMissing
    "No space left" in e.message.orEmpty() || "not enough space" in e.message.orEmpty() || root.usableSpace == 0L -> SyncProblem.StorageFull
    !root.canWrite() || "Permission denied" in e.message.orEmpty() || "Read-only" in e.message.orEmpty() -> SyncProblem.NoPermission
    else -> SyncProblem.ServerTrouble
}
