// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteDocument
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.model.Block
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.SearchHit
import app.sheaf.core.model.Tag
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

/**
 * The app's way into its notes. Lists and searches are flows that refresh after every write, and an open note
 * is a [NoteSession] that saves itself shortly after each edit.
 *
 * Every flow queries on [io], skips results equal to the last one, and drops results a slow collector has
 * not taken yet in favour of the newest. The library-wide flows ([notes], [trash], [folders], [tags],
 * [counts]) are shared: however many screens collect one, it runs one query per change, and it stops five
 * seconds after the last collector leaves.
 *
 * @param scope outlives the screens; pending saves and shared queries run in it.
 * @param io where disk work runs (Dispatchers.IO in the app).
 * @param now the time in milliseconds since the Unix epoch, for the trash's retention.
 */
class NoteRepository(
    private val store: NoteStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val saveDelay: Duration = 400.milliseconds,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    /** Goes up after every write, so the flows know to query again. */
    private val revision = MutableStateFlow(0L)

    /** Every note outside the trash, most recently changed first. */
    val notes: Flow<List<NoteSummary>> = shared { store.listNotes(trashed = false) }

    /** The trash, most recently trashed first. */
    val trash: Flow<List<NoteSummary>> = shared { store.listNotes(trashed = true) }

    /** Every folder, sorted by name, with note counts. */
    val folders: Flow<List<Folder>> = shared { store.listFolders() }

    /** Hashtags in use, most used first. */
    val tags: Flow<List<Tag>> = shared { store.listTags() }

    /** How many notes each smart view holds. */
    val counts: Flow<LibraryCounts> = shared { store.libraryCounts() }

    /**
     * One note's summary (times, words, folder, tags, whether it is in the trash), fresh after every save; null
     * once the note is deleted. For a screen that shows one note, so it doesn't list them all to read one.
     */
    fun summary(id: NoteId): Flow<NoteSummary?> = live { store.note(id) }

    /** The notes one library view shows, in [sort] order, kept fresh as notes change. */
    fun view(view: NoteView, sort: NoteSort = NoteSort.Edited): Flow<List<NoteSummary>> =
        live { store.listView(view, sort) }

    /** Results for [query], kept fresh as notes change. Empty for a blank query. */
    fun search(query: String, limit: Int = 50): Flow<List<SearchHit>> =
        if (query.isBlank()) live { emptyList() } else live { store.search(query, limit) }

    suspend fun createNote(): NoteId = withContext(io) { store.createNote() }.also { changed() }

    /** A new note made from Markdown, such as text shared into the app. */
    suspend fun importMarkdown(markdown: String): NoteId = withContext(io) { store.importMarkdown(markdown) }.also { changed() }

    /** A saved note as Markdown. An open editor has its own, which includes edits not saved yet. */
    suspend fun exportMarkdown(id: NoteId): String = withContext(io) { store.exportMarkdown(id) }

    /** Opens a note for editing. Close the session when its screen goes away. */
    suspend fun open(id: NoteId): NoteSession = withContext(io) { NoteSession(id, store.openNote(id)) }

    suspend fun trash(id: NoteId) = write { store.trashNote(id) }

    suspend fun restore(id: NoteId) = write { store.restoreNote(id) }

    suspend fun deleteForever(id: NoteId) = write { store.deleteNote(id) }

    suspend fun setPinned(id: NoteId, pinned: Boolean) = write { store.setPinned(id, pinned) }

    suspend fun moveNote(id: NoteId, folder: FolderId?) = write { store.moveNote(id, folder) }

    suspend fun createFolder(name: String, parent: FolderId? = null): FolderId =
        withContext(io) { store.createFolder(name, parent) }.also { changed() }

    suspend fun renameFolder(id: FolderId, name: String) = write { store.renameFolder(id, name) }

    suspend fun moveFolder(id: FolderId, parent: FolderId?) = write { store.moveFolder(id, parent) }

    /** Deletes the folder; what it held moves up a level. */
    suspend fun deleteFolder(id: FolderId) = write { store.deleteFolder(id) }

    /** A copy of the note with the same title, blocks and folder, not pinned. Returns the copy's id. */
    suspend fun duplicate(id: NoteId): NoteId = withContext(io) { store.duplicateNote(id) }.also { changed() }

    /** Deletes everything in the trash for good. */
    suspend fun emptyTrash() {
        withContext(io) { store.purgeTrash(Long.MAX_VALUE) }
        changed()
    }

    /**
     * Deletes for good the notes that have been in the trash for more than [days] days. Nothing happens for 0
     * (keep forever). Returns how many notes went.
     */
    suspend fun purgeTrash(days: Int): Int {
        if (days <= 0) return 0
        val cutoff = now() - days.days.inWholeMilliseconds
        val purged = withContext(io) { store.purgeTrash(cutoff) }
        if (purged > 0) changed()
        return purged
    }

    /** Every note outside the trash as (title, Markdown), most recently changed first, to export them all. */
    suspend fun exportAllMarkdown(): List<Pair<String, String>> = withContext(io) {
        store.listNotes(trashed = false).map { it.title to store.exportMarkdown(it.id) }
    }

    /** Stores picture bytes once and returns the hash an image block keeps. */
    suspend fun putAttachment(bytes: ByteArray, mimeType: String): String =
        withContext(io) { store.putAttachment(bytes, mimeType) }

    suspend fun attachmentPath(hash: String): String? = withContext(io) { store.attachmentPath(hash) }

    private suspend fun write(block: () -> Unit) {
        withContext(io) { block() }
        changed()
    }

    private fun changed() {
        revision.update { it + 1 }
    }

    /** [query] after every change, off the main thread, without repeats; a slow collector gets the newest. */
    private fun <T> live(query: () -> T): Flow<T> =
        revision.map { query() }.flowOn(io).conflate().distinctUntilChanged()

    /**
     * [live], shared by every collector. A collector never sees a result older than its own start, so a read
     * right after a write reflects it. Failures reach the collectors, as with [live], and the sharing goes on.
     */
    private fun <T> shared(query: () -> T): Flow<T> {
        val results = revision
            .map { it to runCatching(query) }
            .flowOn(io)
            .conflate()
            .shareIn(scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)
        return flow {
            val since = revision.value
            emitAll(results.dropWhile { (at, _) -> at < since })
        }.map { (_, result) -> result.getOrThrow() }.distinctUntilChanged()
    }

    /** What an open note shows. */
    data class NoteContent(
        val title: String,
        val blocks: List<Block>,
        val pinned: Boolean = false,
        val folder: FolderId? = null,
        /** Whether [NoteSession.undo] has something to revert. */
        val canUndo: Boolean = false,
        /** Whether [NoteSession.redo] has something to apply again. */
        val canRedo: Boolean = false,
    ) {
        /** No title and no text; a lone divider or picture still counts as content. */
        fun isEmpty(): Boolean = title.isBlank() && blocks.all { it.kind.hasText && it.text.isBlank() }
    }

    /**
     * One open note. Edits apply at once (the engine works in memory); saving happens on [io] a moment after
     * the last edit, and [close] saves whatever is left.
     */
    inner class NoteSession internal constructor(val id: NoteId, private val document: NoteDocument) {
        private val saving = Mutex()
        private var pendingSave: Job? = null
        private var closed = false
        private val _content = MutableStateFlow(read())

        val content: StateFlow<NoteContent> = _content.asStateFlow()

        /** Applies [change] to the note and schedules a save. Returns what [change] returns. */
        fun <R> edit(change: NoteDocument.() -> R): R {
            check(!closed) { "the note is closed" }
            val result = document.change()
            _content.value = read()
            pendingSave?.cancel()
            pendingSave = scope.launch(io) {
                delay(saveDelay)
                flush()
            }
            return result
        }

        /**
         * Reverts this session's latest undo step (typing undoes in word-sized chunks) and saves like any
         * edit. Changes that came from other devices stay. Returns false when there was nothing to undo.
         */
        fun undo(): Boolean = edit(NoteDocument::undo)

        /** Applies again what the last [undo] reverted. Returns false when there was nothing to redo. */
        fun redo(): Boolean = edit(NoteDocument::redo)

        /** Makes the next edit an undo step of its own, such as after Enter or a paste. */
        fun newUndoStep() {
            check(!closed) { "the note is closed" }
            document.newUndoStep()
        }

        /** The note as Markdown, for copying or sharing. */
        fun markdown(): String {
            check(!closed) { "the note is closed" }
            return document.toMarkdown()
        }

        /** Saves now instead of waiting. */
        suspend fun flush() {
            val saved = withContext(io) {
                saving.withLock { !closed && store.saveNote(id, document) }
            }
            if (saved) changed()
        }

        suspend fun close() {
            if (closed) return
            pendingSave?.cancel()
            flush()
            withContext(io) {
                saving.withLock {
                    closed = true
                    document.close()
                }
            }
        }

        /**
         * [close] without waiting, for a screen that is going away. Runs in the repository's scope. With
         * [discardIfEmpty], a note left with no title and no text is deleted, so opening + and backing out
         * leaves nothing behind. With [thenTrash], the note goes to the trash once it is saved.
         */
        fun release(discardIfEmpty: Boolean = false, thenTrash: Boolean = false) {
            val empty = discardIfEmpty && _content.value.isEmpty()
            scope.launch {
                close()
                when {
                    empty -> withContext(io) { store.deleteNote(id) }
                    thenTrash -> withContext(io) { store.trashNote(id) }
                    else -> return@launch
                }
                changed()
            }
        }

        private fun read() = NoteContent(
            title = document.title,
            blocks = document.blocks(),
            pinned = document.pinned,
            folder = document.folder,
            canUndo = document.canUndo,
            canRedo = document.canRedo,
        )
    }
}
