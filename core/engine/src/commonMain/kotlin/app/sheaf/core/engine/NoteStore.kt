// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.engine

import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.SearchHit

/**
 * Notes on disk: each one a snapshot plus the updates saved after it, in one SQLite database with a full-text
 * index. Calls block on disk work, so run them off the main thread. Safe to share between threads.
 */
interface NoteStore : AutoCloseable {
    /** A new, empty note. */
    fun createNote(): NoteId

    /** Opens a note for editing. Close the document when its screen goes away. */
    fun openNote(id: NoteId): NoteDocument

    /**
     * Saves what changed in [document] (opened by [openNote]) since its last save, and updates the index.
     * Returns false when there was nothing to save.
     */
    fun saveNote(id: NoteId, document: NoteDocument): Boolean

    /** Merges changes from another device, creating the note if this device hasn't seen it. */
    fun mergeRemote(id: NoteId, updates: ByteArray): Boolean

    /** Changes after [since] (empty for all), to send to another device. */
    fun exportNote(id: NoteId, since: ByteArray = ByteArray(0)): ByteArray

    fun note(id: NoteId): NoteSummary?

    /** Most recently changed first: the trash when [trashed] is true, everything else otherwise. */
    fun listNotes(trashed: Boolean = false): List<NoteSummary>

    /**
     * Notes outside the trash containing every word of [query], best first. Case, accents, Arabic diacritics
     * and alef, yaa and taa marbuta spellings don't matter.
     */
    fun search(query: String, limit: Int = 50): List<SearchHit>

    fun trashNote(id: NoteId)

    fun restoreNote(id: NoteId)

    /** Removes the note and its history for good. */
    fun deleteNote(id: NoteId)

    /** Stores an attachment once per content and returns its hash, for an image block. */
    fun putAttachment(bytes: ByteArray, mimeType: String): String

    /** The file holding an attachment, or null when this device doesn't have it. */
    fun attachmentPath(hash: String): String?

    /** Deletes attachments no note uses (after a grace period). Returns how many. */
    fun removeUnusedAttachments(): Int
}
