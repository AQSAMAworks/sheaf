// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteDocument
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.model.Block
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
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

    /** The notes one library view shows, kept fresh as notes change. */
    fun view(view: NoteView): Flow<List<NoteSummary>> = revision.map { store.listView(view) }.flowOn(io)

    /** Every folder, sorted by name, with note counts. */
    val folders: Flow<List<Folder>> = revision.map { store.listFolders() }.flowOn(io)

    /** Hashtags in use, most used first. */
    val tags: Flow<List<Tag>> = revision.map { store.listTags() }.flowOn(io)

    /** Results for [query], kept fresh as notes change. Empty for a blank query. */
    fun search(query: String, limit: Int = 50): Flow<List<SearchHit>> =
        revision.map { if (query.isBlank()) emptyList() else store.search(query, limit) }.flowOn(io)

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
    data class NoteContent(
        val title: String,
        val blocks: List<Block>,
        val pinned: Boolean = false,
        val folder: FolderId? = null,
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

        private fun read() = NoteContent(document.title, document.blocks(), document.pinned, document.folder)
    }
}
