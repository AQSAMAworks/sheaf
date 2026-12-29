// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** A sync can't go on. The message is only the kind of [problem]: never an address, a name or a password. */
class SyncException(val problem: SyncProblem, val host: String? = null, cause: Throwable? = null) : Exception(problem.name, cause)

/**
 * A file on the remote. [path] counts from Sheaf's own folder there ("notes/…"). [tag] changes whenever the content
 * does; empty when the storage can't tell. [size] is null when it isn't known. [handle] is the storage's own name
 * for the file.
 */
internal data class RemoteFile(val path: String, val tag: String, val size: Long?, val handle: String = path)

/**
 * Dumb storage: it keeps files, and nothing in it is ever merged. Each fails with a [SyncException], and gives up
 * when its coroutine is cancelled.
 */
internal interface RemoteStorage {
    /** How many small files it is asked for at the same time. A server at home is easily asked too much. */
    val atOnce: Int get() = 3

    /** Every file under Sheaf's folder, whoever wrote it. None when there is no such folder yet. */
    suspend fun list(): List<RemoteFile>

    /** The file's bytes, or null when it has gone meanwhile. More than [limit] bytes fail with [TooLarge]. */
    suspend fun get(file: RemoteFile, limit: Int): ByteArray?

    /**
     * Writes a whole file, making the folders it needs. A reader sees all of it or none of it, where the storage
     * can do that: [part] is a path to write it under first. [existing] is the file as listed, if it was there.
     * Returns the tag it has now, empty when the storage can't tell. Fails with [TooLargeThere] when the server says so.
     */
    suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String): String

    /** Deletes the file. One that has already gone is fine. */
    suspend fun delete(file: RemoteFile)
}

/** A file bigger than anything Sheaf writes. */
internal class TooLarge : Exception()

/** A file bigger than the server takes. Only that file is concerned. */
internal class TooLargeThere : Exception()

/** All of the stream, or [TooLarge] once it passes [limit]: what a server says about a size is not believed. */
internal fun InputStream.readUpTo(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val read = read(buffer)
        if (read < 0) return out.toByteArray()
        if (out.size() + read > limit) throw TooLarge()
        out.write(buffer, 0, read)
    }
}
