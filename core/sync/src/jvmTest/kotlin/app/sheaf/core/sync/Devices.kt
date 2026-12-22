// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.LibraryState
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.nio.file.Files
import kotlin.test.assertEquals

/** One device: a real store in a folder of its own, syncing with [storage]. */
internal class Device(val name: String, private val storage: RemoteStorage) {
    val store: NoteStore = noteEngine().openStore(Files.createTempDirectory("sheaf-sync").toString())
    val notes = NoteRepository(store, CoroutineScope(SupervisorJob() + Dispatchers.IO), Dispatchers.IO)
    val id = name.first().code.toString(16).padStart(16, '0')
    val engine = SyncEngine(notes, storage, id, "main")

    suspend fun sync(retry: Boolean = false) = engine.run(retry)

    suspend fun write(id: NoteId, line: String) {
        val open = notes.open(id)
        open.edit { insertBlock(null, blocks().size, BlockKind.Paragraph, line) }
        open.close()
    }

    /** Everything two devices must agree on. */
    fun library() = Library(
        store.listNotes().associate { it.id to Text(store.exportMarkdown(it.id), it.folder?.value, it.pinned) },
        store.listNotes(trashed = true).mapTo(HashSet()) { it.id },
        store.libraryState(),
        store.missingAttachments(),
    )

    data class Text(val markdown: String, val folder: String?, val pinned: Boolean)

    data class Library(val notes: Map<NoteId, Text>, val trash: Set<NoteId>, val state: LibraryState, val missing: List<String>)
}

internal suspend fun assertSame(vararg devices: Device) {
    // Twice around: what the last device wrote has to reach the first.
    repeat(2) { devices.forEach { it.sync() } }
    devices.drop(1).forEach { assertEquals(devices[0].library(), it.library(), "${devices[0].name} and ${it.name}") }
    assertEquals(emptyList(), devices[0].library().missing)
}

/** Storage in memory that counts what it is asked and can break off. */
internal class MemoryStorage : RemoteStorage {
    val files = LinkedHashMap<String, Pair<ByteArray, String>>()
    val log = ArrayList<String>()
    private var version = 0

    /** Requests left before the connection drops; null for never. */
    var left: Int? = null

    /** Paths this storage fails for, however often it is asked. */
    val cursed = HashSet<String>()

    @Synchronized
    private fun step(what: String, path: String = "") {
        left?.let { if (it <= 0) throw SyncException(SyncProblem.Offline) else left = it - 1 }
        if (path in cursed) throw SyncException(SyncProblem.ServerTrouble)
        log += "$what $path"
    }

    /** Puts [bytes] there as if another device had. */
    @Synchronized
    fun plant(path: String, bytes: ByteArray) {
        files[path] = bytes to "v${++version}"
    }

    override suspend fun list(): List<RemoteFile> = synchronized(this) {
        step("list")
        files.map { (path, file) -> RemoteFile(path, file.second, file.first.size.toLong()) }
    }

    override suspend fun get(file: RemoteFile, limit: Int): ByteArray? = synchronized(this) {
        step("get", file.path)
        files[file.path]?.first
    }

    override suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String) = synchronized(this) {
        step("put", path)
        // Cut off after the write as well: it arrived, and the answer didn't.
        plant(path, bytes)
        if (left == 0) throw SyncException(SyncProblem.Offline)
    }

    override suspend fun delete(file: RemoteFile): Unit = synchronized(this) {
        step("delete", file.path)
        files.remove(file.path)
    }

    fun transfers() = log.filterNot { it.startsWith("list") }
}

internal val picture = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 1, 2, 3)
