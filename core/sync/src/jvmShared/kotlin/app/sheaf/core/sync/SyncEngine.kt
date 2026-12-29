// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.mimeTypeOf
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** What a finished sync did. [heardAll] says that every device's folders, trash and deletions could be read. */
internal data class SyncReport(val received: Int, val sent: Int, val skipped: SkippedFiles, val heardAll: Boolean)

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
 * the note's files go. A note's pictures go up before the note, but a server that won't take them still gets the note.
 *
 * Two devices can come to share a name: a data folder copied to another computer, or put back from a backup. The one
 * that finds a file of its own it didn't write takes a new name and reads what is under the old one like anyone else's.
 */
internal class SyncEngine(
    private val notes: NoteRepository,
    private val storage: RemoteStorage,
    /** Names this device's files on the remote. */
    @Volatile private var device: String,
    /** What the store calls this remote. */
    private val remote: String,
    /** Gives this device another name, and keeps it. */
    private val rename: () -> String,
    private val onProgress: (SyncProgress) -> Unit = {},
    /** Only takes in what is there, and writes nothing. */
    private val receiveOnly: Boolean = false,
) {
    private val ownLibrary get() = RemoteName.Library(device).path

    /** Whether this device has anything the remote doesn't. Asks only the store. */
    suspend fun pending(): Boolean = local {
        notes.syncing { store ->
            val seen = store.seenFiles(remote)
            store.notesToSend(remote).any { id ->
                val refused = seen[REFUSED + RemoteName.Note(id, device).path]
                refused == null || store.outgoingNote(id)?.let { refused == fingerprint(it.version) } == false
            } || store.libraryState().let {
                val print = fingerprint(LibraryFile.encode(it))
                it != LibraryState() && OwnMark.of(seen[ownLibrary])?.holds(print) != true && seen[REFUSED + ownLibrary] != print
            }
        }
    }

    /** [retry] reads again the files that made no sense last time, for a sync the person asked for. */
    suspend fun run(retry: Boolean = false): SyncReport = coroutineScope {
        // What is typed and not saved yet belongs to this sync too.
        notes.flushAll().join()
        repeat(MAX_PASSES) {
            when (val end = Pass(retry).run()) {
                is End.Done -> return@coroutineScope end.report
                // Someone cleared the folder: what this device believed about it is wrong, so everything goes up again.
                End.Cleared -> local { notes.syncing { it.forgetRemote(remote) } }
                End.Shared -> {
                    // In this order: stopped in between, everything there is read and goes up again.
                    local { notes.syncing { it.forgetRemote(remote) } }
                    device = withContext(Dispatchers.IO) { rename() }
                }
            }
        }
        throw SyncException(SyncProblem.ServerTrouble)
    }

    private sealed interface End {
        class Done(val report: SyncReport) : End

        /** Note files this device knew of are gone from the remote without having been deleted. */
        data object Cleared : End

        /** Another device writes files under this one's name. */
        data object Shared : End
    }

    private inner class Pass(private val retry: Boolean) {
        private val received = AtomicInteger()
        private val sent = AtomicInteger()
        private val unreadable = AtomicInteger()
        private val newer = AtomicInteger()
        private val refused = AtomicInteger()
        private val troubles = AtomicInteger()

        /** The last trouble no later request has shown to be one file's own. */
        @Volatile private var trouble: SyncException? = null

        /** Trouble with pictures, told at the end so that it doesn't keep the notes back. */
        private var held: SyncException? = null

        /** This device's own files that are damaged there, to write again. */
        private val broken = ConcurrentHashMap.newKeySet<String>()

        /** Turns for files that take a while and much memory, however many small ones the storage takes at once. */
        private val big = Semaphore(BIG_AT_ONCE)

        /** What is known of the files there, kept up with what this pass writes. */
        private lateinit var seen: MutableMap<String, String>

        suspend fun run(): End {
            onProgress(SyncProgress(SyncStage.Looking))
            val listed = storage.list().mapNotNull { file -> RemoteName.parse(file.path)?.let { it to file } }
            val files = listed.associate { (name, file) -> name.path to file }
            seen = ConcurrentHashMap(local { notes.syncing { it.seenFiles(remote) } })
            if (someoneElseWrites(listed)) return End.Shared

            // One of its own it knows nothing of is from before it forgot this place.
            fun known(name: RemoteName) = name.isOwn && (OwnMark.of(seen[name.path]) != null || name.path in broken)
            receive(listed.filter { (name, _) -> name is RemoteName.Library && !known(name) }, seen, MAX_LIBRARY_BYTES) { _, bytes ->
                notes.mergeLibrary(LibraryFile.decode(bytes))
            }
            val heardAll = unreadable.get() == 0 && newer.get() == 0
            val dead = deadNotes()
            val lost = seen.any { (path, tag) ->
                val name = RemoteName.parse(path)
                name is RemoteName.Note && path !in files && name.id !in dead && !tag.startsWith(SKIPPED) && OwnMark.of(tag)?.tag != ""
            }
            if (lost && troubles.get() == 0) return End.Cleared

            receive(listed.filter { (name, _) -> name is RemoteName.Note && name.id !in dead && !known(name) }, seen, MAX_NOTE_BYTES) { name, bytes ->
                val note = NoteFile.decode(bytes)
                notes.receiveNote(remote, (name as RemoteName.Note).id, note.snapshot, note.createdAt, note.updatedAt)
            }
            val missing = local { notes.syncing { it.missingAttachments() } }.map { RemoteName.Attachment(it) }
            holding {
                receive(missing.mapNotNull { name -> files[name.path]?.let { name to it } }, seen - missing.filter { !seen.isSkipped(it.path) }.map { it.path }.toSet(), MAX_ATTACHMENT_BYTES) { name, bytes ->
                    if (!notes.receiveAttachment((name as RemoteName.Attachment).hash, bytes, mimeTypeOf(bytes))) throw Damaged()
                }
            }

            if (receiveOnly) {
                (held ?: trouble)?.let { throw it }
                return End.Done(SyncReport(received.get(), 0, SkippedFiles(unreadable.get(), newer.get()), heardAll))
            }
            holding { sendAttachments(files) }
            val announced = sendLibrary(files)
            sendNotes(files)
            each(listed.filter { (name, _) -> (name is RemoteName.Note && name.id in announced) || (name is RemoteName.Part && name.device == device) }) { (_, file) ->
                storage.delete(file)
            }
            (held ?: trouble)?.let { throw it }
            return End.Done(SyncReport(received.get(), sent.get(), SkippedFiles(unreadable.get(), newer.get(), refused.get()), heardAll))
        }

        /** Does [work] with pictures, keeping its trouble for the end: a server full of pictures may still take notes. */
        private suspend fun holding(work: suspend () -> Unit) {
            try {
                work()
            } catch (e: SyncException) {
                if (e.problem !in OneFile && e.problem != SyncProblem.StorageFull) throw e
                held = held ?: e
            }
            // The notes that follow have a patience of their own.
            troubles.set(0)
        }

        /**
         * Looks at this device's own files that aren't as it left them. True when one holds something this device never
         * wrote. One it wrote without hearing the end of it is its own; one it knows nothing of is read like the others'.
         */
        private suspend fun someoneElseWrites(listed: List<Pair<RemoteName, RemoteFile>>): Boolean {
            val changed = listed.filter { (name, file) ->
                name.isOwn && OwnMark.of(seen[name.path])?.let { file.tag.isEmpty() || it.tag != file.tag } == true
            }
            val strange = AtomicBoolean()
            each(changed) { (name, file) ->
                val mark = OwnMark.of(seen[name.path]) ?: return@each
                val limit = if (name is RemoteName.Library) MAX_LIBRARY_BYTES else MAX_NOTE_BYTES
                val bytes = try {
                    if (file.size != null && file.size > limit) throw TooLarge()
                    storage.get(file, limit) ?: return@each
                } catch (e: TooLarge) {
                    strange.set(true)
                    return@each
                } catch (e: Damaged) {
                    // Sealed, and it doesn't open: cut short, since another device's would.
                    broken += name.path
                    return@each
                }
                val print = fingerprint(bytes)
                if (print in mark.prints) {
                    note(name.path, OwnMark(listOf(print), file.tag).text)
                    return@each
                }
                try {
                    if (name is RemoteName.Library) LibraryFile.decode(bytes) else NoteFile.decode(bytes)
                    strange.set(true)
                } catch (e: Damaged) {
                    // Cut short, by this device or by the storage. Nobody else's words are in it.
                    broken += name.path
                } catch (e: NewerFormat) {
                    strange.set(true)
                }
            }
            return strange.get()
        }

        private val RemoteName.isOwn: Boolean
            get() = when (this) {
                is RemoteName.Note -> device == this@SyncEngine.device
                is RemoteName.Library -> device == this@SyncEngine.device
                else -> false
            }

        /** Remembers [mark] for the file at [path]. */
        private suspend fun note(path: String, mark: String) {
            local { notes.syncing { it.markSeen(remote, path, mark) } }
            seen[path] = mark
        }

        /**
         * Writes a file of this device's own. What is about to go is noted first, so a sync cut off here isn't taken
         * for another device's writing the next time.
         */
        private suspend fun putOwn(name: RemoteName, bytes: ByteArray, files: Map<String, RemoteFile>) {
            val print = fingerprint(bytes)
            val before = OwnMark.of(seen[name.path])?.prints.orEmpty()
            note(name.path, OwnMark((listOf(print) + before).distinct().take(MAX_PRINTS), "").text)
            val tag = storage.put(name.path, bytes, files[name.path], RemoteName.part(name, device))
            note(name.path, OwnMark(listOf(print), tag.ifEmpty { UNTOLD }).text)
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
                    inTurn(file.size) {
                        val bytes = storage.get(file, limit) ?: return@each
                        withContext(Dispatchers.Default) { local { merge(name, bytes) } }
                        if (name.isOwn) mark = OwnMark(listOf(fingerprint(bytes)), file.tag.ifEmpty { UNTOLD }).text
                        received.incrementAndGet()
                    }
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
                if (mark.isNotEmpty()) note(file.path, mark)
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
                if (!retry && REFUSED + name.path in seen) {
                    refused.incrementAndGet()
                    return@each
                }
                val file = notes.attachmentPath(attachment.hash)?.let(::File) ?: return@each
                try {
                    inTurn(attachment.size) {
                        val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() } ?: return@each
                        storage.put(name.path, bytes, files[name.path], RemoteName.part(name, device))
                        sent.incrementAndGet()
                    }
                } catch (e: TooLargeThere) {
                    refused.incrementAndGet()
                    note(REFUSED + name.path, name.hash)
                }
            }
        }

        /** Writes this device's folders, trash and deletions if they changed. Returns the deleted notes it tells of. */
        private suspend fun sendLibrary(files: Map<String, RemoteFile>): Set<NoteId> {
            val state = local { notes.syncing(NoteStore::libraryState) }
            if (state == LibraryState()) return emptySet()
            val bytes = LibraryFile.encode(state)
            val print = fingerprint(bytes)
            if (OwnMark.of(seen[ownLibrary])?.holds(print) != true || ownLibrary !in files || ownLibrary in broken) {
                val told = (retry || seen[REFUSED + ownLibrary] != print) && try {
                    putOwn(RemoteName.Library(device), bytes, files)
                    true
                } catch (e: TooLargeThere) {
                    note(REFUSED + ownLibrary, print)
                    false
                }
                if (!told) {
                    refused.incrementAndGet()
                    // Nobody was told, so the files of notes deleted here stay.
                    return emptySet()
                }
                sent.incrementAndGet()
            }
            return state.deletedNotes()
        }

        private suspend fun sendNotes(files: Map<String, RemoteFile>) {
            val again = broken.mapNotNull { (RemoteName.parse(it) as? RemoteName.Note)?.id }
            each((local { notes.syncing { it.notesToSend(remote) } } + again).distinct(), SyncStage.Sending) { id ->
                val name = RemoteName.Note(id, device)
                val note = local { notes.syncing { it.outgoingNote(id) } } ?: return@each
                val version = fingerprint(note.version)
                if (!retry && seen[REFUSED + name.path] == version) {
                    refused.incrementAndGet()
                    return@each
                }
                try {
                    putOwn(name, NoteFile(note.createdAt, note.updatedAt, note.bytes).encode(), files)
                } catch (e: TooLargeThere) {
                    refused.incrementAndGet()
                    note(REFUSED + name.path, version)
                    return@each
                }
                local { notes.syncing { it.markSent(remote, id, note.version) } }
                sent.incrementAndGet()
            }
        }

        /** Does [work] with a file of [size] bytes, which waits for a turn of its own when it is big or doesn't say. */
        private suspend inline fun inTurn(size: Long?, work: () -> Unit) {
            if (size != null && size <= SMALL_BYTES) work() else big.withPermit { work() }
        }

        /**
         * Does [work] for each of [items], as many at a time as the storage takes. A server that fails for one
         * file and answers for the next has trouble with that file alone: it is counted and the rest go on. Trouble with
         * several, or with the last thing asked, is the server's or the connection's, and ends the sync.
         */
        private suspend fun <T> each(items: List<T>, stage: SyncStage? = null, work: suspend (T) -> Unit) {
            if (items.isEmpty()) return
            val done = AtomicInteger()
            if (stage != null) onProgress(SyncProgress(stage, 0, items.size))
            val turns = Semaphore(storage.atOnce)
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
        /** Big files moved at the same time: few enough to fit in memory. Small ones go by [RemoteStorage.atOnce]. */
        const val BIG_AT_ONCE = 3
        const val SMALL_BYTES = 1024 * 1024L

        /** Failures taken for single files' own before the server is held to be in trouble. */
        const val TROUBLES_BORNE = 3
        val OneFile = setOf(SyncProblem.ServerTrouble, SyncProblem.Offline)

        /** Begins the path under which it is kept that the server found a file too big. No file is called so. */
        const val REFUSED = "refused/"

        /** The tag of an own file whose storage doesn't tell tags. */
        const val UNTOLD = "-"
        const val MAX_PRINTS = 4

        /** Being shared or cleared happens once; more in a row means the storage doesn't keep what it is given. */
        const val MAX_PASSES = 4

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

        /**
         * What the store remembers of a file of this device's own: the fingerprint of what it holds, and the tag it had
         * then. Without a tag the upload's end was never heard, and it may hold any of [prints], or part of the first.
         */
        class OwnMark(val prints: List<String>, val tag: String) {
            val text get() = "$OWN${prints.joinToString(",")}:$tag"

            /** Whether the file is known to hold what [print] is of. */
            fun holds(print: String) = tag.isNotEmpty() && prints == listOf(print)

            companion object {
                private const val OWN = "own:"

                fun of(text: String?): OwnMark? = text?.takeIf { it.startsWith(OWN) }?.removePrefix(OWN)?.let {
                    OwnMark(it.substringBefore(':').split(','), it.substringAfter(':'))
                }
            }
        }

        fun fingerprint(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
