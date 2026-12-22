// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.LibraryState
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals

/** One device: a real store in a folder of its own ([directory]), syncing with [storage]. */
internal class Device(val name: String, private val storage: RemoteStorage, val directory: File = Files.createTempDirectory("sheaf-sync").toFile()) {
    val store: NoteStore = noteEngine().openStore(directory.path)
    val notes = NoteRepository(store, CoroutineScope(SupervisorJob() + Dispatchers.IO), Dispatchers.IO)
    var id = name.first().code.toString(16).padStart(16, '0')
        private set

    /** How often this device took another name. */
    var renamed = 0
    val engine = SyncEngine(notes, storage, id, "main", rename = { id = "${++renamed}".padEnd(15, 'e') + name.first().code % 10; id })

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
    val log = CopyOnWriteArrayList<String>()
    private var version = 0

    /** Requests left before the connection drops; null for never. */
    var left: Int? = null

    /** Holds back a listing until it is completed. */
    @Volatile var gate: CompletableDeferred<Unit>? = null

    /** Runs before a file is written. */
    @Volatile var onPut: (() -> Unit)? = null

    /** The biggest file it accepts. */
    var takes = Int.MAX_VALUE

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

    override suspend fun list(): List<RemoteFile> {
        gate?.await()
        return synchronized(this) {
            step("list")
            files.map { (path, file) -> RemoteFile(path, file.second, file.first.size.toLong()) }
        }
    }

    override suspend fun get(file: RemoteFile, limit: Int): ByteArray? = synchronized(this) {
        step("get", file.path)
        files[file.path]?.first
    }

    override suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String): String = synchronized(this) {
        onPut?.invoke()
        step("put", path)
        if (bytes.size > takes) throw TooLargeThere()
        // Cut off after the write as well: it arrived, and the answer didn't.
        plant(path, bytes)
        if (left == 0) throw SyncException(SyncProblem.Offline)
        files.getValue(path).second
    }

    override suspend fun delete(file: RemoteFile): Unit = synchronized(this) {
        step("delete", file.path)
        files.remove(file.path)
    }

    fun transfers() = log.filterNot { it.startsWith("list") }
}

internal val picture = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 1, 2, 3)
