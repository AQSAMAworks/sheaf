// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.EngineException
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.model.LibraryState
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/** What a finished sync did. */
internal data class SyncReport(val received: Int, val sent: Int, val skipped: SkippedFiles)

/**
 * Brings this device and a remote to the same notes, folders, pictures, trash and deletions.
 *
 * The remote only keeps files. Each device writes files of its own (its copy of each note it changed, and one file for
 * folders, trash and deletions) and reads everyone's; the store merges what it reads. So nothing on the remote is ever
 * overwritten by another device, nothing needs a lock, and a sync that stops anywhere is finished by the next one:
 * a file counts as read only once it is merged, and a change as sent only once it is written.
 *
 * The order matters. Notes are listed before the libraries, so a note file that is missing because another device
 * deleted the note always comes with the library that says so. A deletion is written to this device's library before
 * the note's files go. A note's pictures go up before the note.
 */
internal class SyncEngine(
    private val notes: NoteRepository,
    private val storage: RemoteStorage,
    /** Names this device's files on the remote. */
    private val device: String,
    /** What the store calls this remote. */
    private val remote: String,
    private val onProgress: (SyncProgress) -> Unit = {},
) {
    private val ownLibrary = RemoteName.Library(device).path

    /** Whether this device has anything the remote doesn't. Asks only the store. */
    suspend fun pending(): Boolean = local {
        notes.syncing { store ->
            store.notesToSend(remote).isNotEmpty() ||
                store.libraryState().let { it != LibraryState() && fingerprint(LibraryFile.encode(it)) != store.seenFiles(remote)[ownLibrary] }
        }
    }

    /** [retry] reads again the files that made no sense last time, for a sync the person asked for. */
    suspend fun run(retry: Boolean = false): SyncReport = coroutineScope {
        // What is typed and not saved yet belongs to this sync too.
        notes.flushAll().join()
        Pass(retry).run() ?: run {
            // Someone cleared the folder: what this device believed about it is wrong, so everything goes up again.
            local { notes.syncing { it.forgetRemote(remote) } }
            checkNotNull(Pass(retry).run()) { "a remote nothing is known about can't have lost anything" }
        }
    }

    private inner class Pass(private val retry: Boolean) {
        private val received = AtomicInteger()
        private val sent = AtomicInteger()
        private val unreadable = AtomicInteger()
        private val newer = AtomicInteger()
        private val troubles = AtomicInteger()

        /** The last trouble no later request has shown to be one file's own. */
        @Volatile private var trouble: SyncException? = null

        /** Null when note files this device knew of are gone from the remote without having been deleted. */
        suspend fun run(): SyncReport? {
            onProgress(SyncProgress(SyncStage.Looking))
            val listed = storage.list().mapNotNull { file -> RemoteName.parse(file.path)?.let { it to file } }
            val files = listed.associate { (name, file) -> name.path to file }
            val seen = local { notes.syncing { it.seenFiles(remote) } }

            receive(listed.filter { (name, _) -> name is RemoteName.Library && name.device != device }, seen, MAX_LIBRARY_BYTES) { _, bytes ->
                notes.mergeLibrary(LibraryFile.decode(bytes))
            }
            val dead = deadNotes()
            val lost = seen.any { (path, tag) ->
                val name = RemoteName.parse(path)
                name is RemoteName.Note && path !in files && name.id !in dead && !tag.startsWith(SKIPPED)
            }
            if (lost && troubles.get() == 0) return null

            receive(listed.filter { (name, _) -> name is RemoteName.Note && name.device != device && name.id !in dead }, seen, MAX_NOTE_BYTES) { name, bytes ->
                val note = NoteFile.decode(bytes)
                notes.receiveNote(remote, (name as RemoteName.Note).id, note.snapshot, note.createdAt, note.updatedAt)
            }
            val missing = local { notes.syncing { it.missingAttachments() } }.map { RemoteName.Attachment(it) }
            receive(missing.mapNotNull { name -> files[name.path]?.let { name to it } }, seen - missing.filter { !seen.isSkipped(it.path) }.map { it.path }.toSet(), MAX_ATTACHMENT_BYTES) { name, bytes ->
                if (!notes.receiveAttachment((name as RemoteName.Attachment).hash, bytes, mimeTypeOf(bytes))) throw Damaged()
            }

            sendAttachments(files)
            val announced = sendLibrary(files, seen)
            sendNotes(files)
            each(listed.filter { (name, _) -> (name is RemoteName.Note && name.id in announced) || (name is RemoteName.Part && name.device == device) }) { (_, file) ->
                storage.delete(file)
            }
            trouble?.let { throw it }
            return SyncReport(received.get(), sent.get(), SkippedFiles(unreadable.get(), newer.get()))
        }

        /**
         * Reads the [wanted] files that changed since they were last [seen] and hands each to [merge]. One that is
         * damaged or from a newer Sheaf is left alone and counted, and not read again until it changes.
         */
        private suspend fun receive(
            wanted: List<Pair<RemoteName, RemoteFile>>,
            seen: Map<String, String>,
            limit: Int,
            merge: suspend (RemoteName, ByteArray) -> Unit,
        ) {
            val fresh = wanted.filter { (_, file) ->
                val last = seen[file.path]
                when {
                    file.tag.isEmpty() || last == null -> true
                    last == skipMark(NEWER, file.tag) -> false.also { newer.incrementAndGet() }
                    last == skipMark(UNREADABLE, file.tag) && !retry -> false.also { unreadable.incrementAndGet() }
                    else -> last != file.tag
                }
            }
            each(fresh, SyncStage.Receiving) { (name, file) ->
                var mark = file.tag
                try {
                    if (file.size != null && file.size > limit) throw TooLarge()
                    // Deleted since it was listed: the next sync hears why.
                    val bytes = storage.get(file, limit) ?: return@each
                    withContext(Dispatchers.Default) { local { merge(name, bytes) } }
                    received.incrementAndGet()
                } catch (e: NewerFormat) {
                    newer.incrementAndGet()
                    mark = skipMark(NEWER, file.tag)
                } catch (e: Damaged) {
                    unreadable.incrementAndGet()
                    mark = skipMark(UNREADABLE, file.tag)
                } catch (e: TooLarge) {
                    unreadable.incrementAndGet()
                    mark = skipMark(UNREADABLE, file.tag)
                }
                if (file.tag.isNotEmpty()) local { notes.syncing { it.markSeen(remote, file.path, mark) } }
            }
        }

        /** The pictures that aren't there yet, or are there cut short by an upload that was interrupted. */
        private suspend fun sendAttachments(files: Map<String, RemoteFile>) {
            val wanted = local { notes.syncing { it.attachmentsToSend() } }.filter { attachment ->
                val there = files[RemoteName.Attachment(attachment.hash).path]
                there == null || (there.size != null && there.size != attachment.size)
            }
            each(wanted, SyncStage.Sending) { attachment ->
                val name = RemoteName.Attachment(attachment.hash)
                val file = notes.attachmentPath(attachment.hash)?.let(::File) ?: return@each
                val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() } ?: return@each
                storage.put(name.path, bytes, files[name.path], RemoteName.part(name, device))
                sent.incrementAndGet()
            }
        }

        /** Writes this device's folders, trash and deletions if they changed. Returns the deleted notes it tells of. */
        private suspend fun sendLibrary(files: Map<String, RemoteFile>, seen: Map<String, String>): Set<NoteId> {
            val state = local { notes.syncing(NoteStore::libraryState) }
            if (state != LibraryState()) {
                val bytes = LibraryFile.encode(state)
                val print = fingerprint(bytes)
                if (seen[ownLibrary] != print || ownLibrary !in files) {
                    storage.put(ownLibrary, bytes, files[ownLibrary], RemoteName.part(RemoteName.Library(device), device))
                    local { notes.syncing { it.markSeen(remote, ownLibrary, print) } }
                    sent.incrementAndGet()
                }
            }
            return state.deletedNotes()
        }

        private suspend fun sendNotes(files: Map<String, RemoteFile>) {
            each(local { notes.syncing { it.notesToSend(remote) } }, SyncStage.Sending) { id ->
                val name = RemoteName.Note(id, device)
                val note = local { notes.syncing { it.outgoingNote(id) } } ?: return@each
                storage.put(name.path, NoteFile(note.createdAt, note.updatedAt, note.bytes).encode(), files[name.path], RemoteName.part(name, device))
                local {
                    notes.syncing {
                        it.markSent(remote, id, note.version)
                        it.markSeen(remote, name.path, OWN)
                    }
                }
                sent.incrementAndGet()
            }
        }

        /**
         * Does [work] for each of [items], a few at a time. A server that fails for one file and answers for the
         * next has trouble with that file alone: it is counted and the rest go on. Trouble with several, or with the
         * last thing asked, is the server's or the connection's, and ends the sync.
         */
        private suspend fun <T> each(items: List<T>, stage: SyncStage? = null, work: suspend (T) -> Unit) {
            if (items.isEmpty()) return
            val done = AtomicInteger()
            if (stage != null) onProgress(SyncProgress(stage, 0, items.size))
            val turns = Semaphore(AT_ONCE)
            coroutineScope {
                for (item in items) {
                    // Waiting for a turn before starting, so thousands of notes don't start thousands of coroutines.
                    turns.acquire()
                    launch {
                        try {
                            work(item)
                            trouble = null
                        } catch (e: SyncException) {
                            if (e.problem !in OneFile || troubles.incrementAndGet() > TROUBLES_BORNE) throw e
                            trouble = e
                            unreadable.incrementAndGet()
                        } catch (e: Damaged) {
                            // A note this device itself can't read: the others still go.
                            unreadable.incrementAndGet()
                        } finally {
                            turns.release()
                        }
                        if (stage != null) onProgress(SyncProgress(stage, done.incrementAndGet(), items.size))
                    }
                    ensureActive()
                }
            }
        }

        private suspend fun deadNotes(): Set<NoteId> = local { notes.syncing(NoteStore::libraryState) }.deletedNotes()
    }

    private companion object {
        /** Files moved at the same time: enough to hide a slow connection's delay, few enough to fit in memory. */
        const val AT_ONCE = 3

        /** Failures taken for single files' own before the server is held to be in trouble. */
        const val TROUBLES_BORNE = 3
        val OneFile = setOf(SyncProblem.ServerTrouble, SyncProblem.Offline)

        /** The tag kept for this device's own note files: that they are there is all it needs to know. */
        const val OWN = "own"

        /** Starts the tag of a file that was left alone; no storage's own tag starts so. */
        const val SKIPPED = "skipped:"
        const val NEWER = "newer"
        const val UNREADABLE = "unreadable"

        /** Names the app's own format too, so a later version of the app looks at the file again. */
        fun skipMark(why: String, tag: String) = "$SKIPPED$why:$FILE_FORMAT:$tag"

        fun Map<String, String>.isSkipped(path: String) = get(path)?.startsWith(SKIPPED) == true

        fun LibraryState.deletedNotes(): Set<NoteId> = notes.filter { it.deleted }.mapTo(HashSet()) { it.id }

        /** Runs [work] on this device's own data: bytes the store can't read are [Damaged], the rest is the device's trouble. */
        suspend fun <T> local(work: suspend () -> T): T = try {
            work()
        } catch (e: EngineException) {
            if (e.message.orEmpty().startsWith("storage error")) throw SyncException(SyncProblem.ThisDevice, cause = e)
            throw Damaged(e)
        }

        fun fingerprint(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
