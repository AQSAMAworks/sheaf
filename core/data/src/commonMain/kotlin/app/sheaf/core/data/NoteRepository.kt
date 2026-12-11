// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteDocument
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.model.Block
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.SearchHit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * The app's way into its notes. Lists and searches are flows that refresh after every write, and an open note
 * is a [NoteSession] that saves itself shortly after each edit.
 *
 * @param scope outlives the screens; pending saves run in it.
 * @param io where disk work runs (Dispatchers.IO in the app).
 */
class NoteRepository(
    private val store: NoteStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val saveDelay: Duration = 400.milliseconds,
) {
    private val revision = MutableStateFlow(0L)

    /** Every note outside the trash, most recently changed first. */
    val notes: Flow<List<NoteSummary>> = revision.map { store.listNotes(trashed = false) }.flowOn(io)

    /** The trash, most recently trashed first. */
    val trash: Flow<List<NoteSummary>> = revision.map { store.listNotes(trashed = true) }.flowOn(io)

    /** Results for [query], kept fresh as notes change. Empty for a blank query. */
    fun search(query: String, limit: Int = 50): Flow<List<SearchHit>> =
        revision.map { if (query.isBlank()) emptyList() else store.search(query, limit) }.flowOn(io)

    suspend fun createNote(): NoteId = withContext(io) { store.createNote() }.also { changed() }

    /** Opens a note for editing. Close the session when its screen goes away. */
    suspend fun open(id: NoteId): NoteSession = withContext(io) { NoteSession(id, store.openNote(id)) }

    suspend fun trash(id: NoteId) = write { store.trashNote(id) }

    suspend fun restore(id: NoteId) = write { store.restoreNote(id) }

    suspend fun deleteForever(id: NoteId) = write { store.deleteNote(id) }

    suspend fun emptyTrash() = write { store.listNotes(trashed = true).forEach { store.deleteNote(it.id) } }

    /** Stores picture bytes once and returns the hash an image block keeps. */
    suspend fun putAttachment(bytes: ByteArray, mimeType: String): String =
        withContext(io) { store.putAttachment(bytes, mimeType) }

    suspend fun attachmentPath(hash: String): String? = withContext(io) { store.attachmentPath(hash) }

    private suspend fun write(block: () -> Unit) {
        withContext(io) { block() }
        changed()
    }

    private fun changed() {
        revision.value++
    }

    /** What an open note shows. */
    data class NoteContent(val title: String, val blocks: List<Block>) {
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
         * leaves nothing behind.
         */
        fun release(discardIfEmpty: Boolean = false) {
            val empty = discardIfEmpty && _content.value.isEmpty()
            scope.launch {
                close()
                if (empty) {
                    withContext(io) { store.deleteNote(id) }
                    changed()
                }
            }
        }

        private fun read() = NoteContent(document.title, document.blocks())
    }
}
