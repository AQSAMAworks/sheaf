// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.engine

import app.sheaf.core.model.AttachmentInfo
import app.sheaf.core.model.LibraryState
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.OutgoingNote
import app.sheaf.core.model.SyncOutcome
import app.sheaf.core.model.Backlink
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.RelatedNotes
import app.sheaf.core.model.Restored
import app.sheaf.core.model.RestorePlan
import app.sheaf.core.model.FolderState
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.SearchHit
import app.sheaf.core.model.Tag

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
     * Saves what changed in [document] (opened by [openNote]) since its last save. The search index follows before
     * the next [search], so saving a long note while it is typed in stays quick. Returns false when there was
     * nothing to save.
     */
    fun saveNote(id: NoteId, document: NoteDocument): Boolean

    /** Merges changes from another device, creating the note if this device hasn't seen it. */
    fun mergeRemote(id: NoteId, updates: ByteArray): Boolean

    /** The notes with changes [remote] doesn't hold yet. */
    fun notesToSend(remote: String): List<NoteId>

    /** The whole of a note to write to a remote, or null when it was deleted meanwhile. */
    fun outgoingNote(id: NoteId): OutgoingNote?

    /** Notes that [remote] holds the changes in [version] of a note. */
    fun markSent(remote: String, id: NoteId, version: ByteArray)

    /**
     * Merges a note another device wrote to [remote], keeping the times that device gave it. One deleted here for
     * good stays deleted. Returns whether anything changed. Bytes that aren't a note fail with nothing changed.
     */
    fun receiveNote(remote: String, id: NoteId, bytes: ByteArray, createdAt: Long, updatedAt: Long): Boolean

    /** Folders, the trash and deletions as this device knows them. */
    fun libraryState(): LibraryState

    /** Takes over whatever in [state] is newer than what this device has. */
    fun mergeLibrary(state: LibraryState): SyncOutcome

    /** The files on [remote] this device has read or written, each with the version tag it had. */
    fun seenFiles(remote: String): Map<String, String>

    fun markSeen(remote: String, path: String, tag: String)

    /** Forgets what [remote] holds, so the next sync with it starts from nothing. No note changes. */
    fun forgetRemote(remote: String)

    /** The attachments this device has and some note uses. Drawings' pictures aren't among them: each device makes its own. */
    fun attachmentsToSend(): List<AttachmentInfo>

    /** Hashes of attachments some note uses that this device doesn't have. */
    fun missingAttachments(): List<String>

    /** The attachments [notes] use that this device has, with the pictures of their drawings. */
    fun attachmentsOf(notes: List<NoteId>): List<AttachmentInfo>

    /**
     * Makes the [folders] of a backup that aren't here and says which ids its folders and [notes] have here. Folders
     * that are here keep their name, look and place. With no folders it changes nothing.
     */
    fun prepareRestore(folders: List<FolderState>, notes: List<NoteId>): RestorePlan

    /**
     * Takes back one note of a backup, whole, with the times it had. What was written here since stays, a note in the
     * trash comes out of it, and one deleted for good comes back under the id [plan] gives it.
     */
    fun restoreFromBackup(id: NoteId, bytes: ByteArray, createdAt: Long, updatedAt: Long, plan: RestorePlan): Restored

    /** Changes after [since] (empty for all), to send to another device. */
    fun exportNote(id: NoteId, since: ByteArray = ByteArray(0)): ByteArray

    fun note(id: NoteId): NoteSummary?

    /** Most recently changed first: the trash when [trashed] is true, everything else otherwise. */
    fun listNotes(trashed: Boolean = false): List<NoteSummary>

    /** The notes one library view shows, in [sort] order. Pinned notes are not lifted to the top. */
    fun listView(view: NoteView, sort: NoteSort = NoteSort.Edited): List<NoteSummary>

    /** How many notes each smart view holds, in one query. */
    fun libraryCounts(): LibraryCounts

    /** A copy of a note with the same title, blocks and folder, not pinned, with a history of its own. */
    fun duplicateNote(id: NoteId): NoteId

    /** A new note made from Markdown, such as text shared into the app or a file from another one. */
    fun importMarkdown(markdown: String): NoteId

    /** A note as Markdown. */
    fun exportMarkdown(id: NoteId): String

    /** [exportMarkdown] for reading in another app: it doesn't say when each to-do was done. */
    fun shareMarkdown(id: NoteId): String

    /** Pins or unpins a note. The pin lives in the note, so it syncs. */
    fun setPinned(id: NoteId, pinned: Boolean)

    /** Sets a note's look, date, lock and reminder. They live in the note, so they sync. */
    fun setDetails(id: NoteId, details: NoteDetails)

    /** Moves a note into [folder], or out of every folder with null. */
    fun moveNote(id: NoteId, folder: FolderId?)

    /** A new folder inside [parent], or at the top. Names are trimmed and can't be blank. */
    fun createFolder(name: String, parent: FolderId? = null): FolderId

    fun renameFolder(id: FolderId, name: String)

    /** Moves a folder into another, or to the top with null, after the folders there. A folder can't go inside itself. */
    fun moveFolder(id: FolderId, parent: FolderId?)

    /**
     * Puts a folder inside [parent] (or at the top with null) at [index] among the folders there, counted without
     * it; past the end puts it last. A folder can't go inside itself or a folder within it.
     */
    fun placeFolder(id: FolderId, parent: FolderId?, index: Int)

    /** Sets a folder's colour and icon by name (null or blank for none). */
    fun setFolderLook(id: FolderId, color: String?, icon: String?)

    /** Deletes a folder; its notes and folders move up into its parent. No note is deleted. */
    fun deleteFolder(id: FolderId)

    /** Every folder, in the order placed among the folders beside it, with how many notes each holds directly. */
    fun listFolders(): List<Folder>

    /** Hashtags in use outside the trash, most used first. */
    fun listTags(): List<Tag>

    /** Indexes what was saved since the last [search], so that the next one needn't. Returns how many notes that was. */
    fun catchUpSearch(): Int

    /** Empties the search index and reads every note into it again. Returns how many notes that was. */
    fun rebuildSearch(): Int

    /**
     * Notes outside the trash containing every word of [query], best first. Case, accents, Arabic diacritics
     * and alef, yaa and taa marbuta spellings don't matter.
     */
    fun search(query: String, limit: Int = 50): List<SearchHit>

    /** The notes outside the trash that link to [id], most recently changed first; its links to itself don't count. */
    fun backlinks(id: NoteId): List<Backlink>

    /**
     * Notes to link to while [query] is typed: titles holding every word of it, the closest first, or the most
     * recently changed for an empty query. Trashed and untitled notes and [exclude] are left out.
     */
    fun linkTargets(query: String, exclude: NoteId, limit: Int): List<NoteSummary>

    /** Every link from one note to another where neither is in the trash, each pair and direction once. */
    fun noteLinks(): List<NoteLink>

    /**
     * Notes with no link between them that look related, the surest first and at most [perNote] of them for any one note:
     * one says the other's title, or they share words and hashtags that few others have. It reads the whole library.
     */
    fun relatedNotes(perNote: Int): List<RelatedNotes>

    /** Moves a note to the trash. One already there keeps the time it went, so its retention doesn't restart. */
    fun trashNote(id: NoteId)

    fun restoreNote(id: NoteId)

    /**
     * Lets go of a note left with nothing in it: deleted for good when no other device can have it, else moved to the
     * trash. Returns whether it was deleted.
     */
    fun discardNote(id: NoteId): Boolean

    /**
     * Deletes for good the notes with nothing in them (no title, no text, no divider or picture; a pin alone is not
     * content) that are outside the trash and made before [createdBeforeMillis], except those in [keep] and any
     * that can't be read. Returns their ids.
     */
    fun removeEmptyNotes(createdBeforeMillis: Long, keep: Set<NoteId> = emptySet()): List<NoteId>

    /** Removes the note and its history for good. */
    fun deleteNote(id: NoteId)

    /** Deletes for good the notes trashed before [olderThanMillis] (since the Unix epoch). Returns how many. */
    fun purgeTrash(olderThanMillis: Long): Int

    /** One of this device's settings, or null when it was never set. Settings don't sync. */
    fun setting(key: String): String?

    fun setSetting(key: String, value: String)

    /** Stores several settings at once: all of them, or none. */
    fun setSettings(values: Map<String, String>)

    /** Every setting stored on this device. */
    fun allSettings(): Map<String, String>

    /** Stores an attachment once per content and returns its hash, for an image block. */
    fun putAttachment(bytes: ByteArray, mimeType: String): String

    /** The file holding an attachment, or null when this device doesn't have it. */
    fun attachmentPath(hash: String): String?

    /** Deletes attachments no note uses (after a grace period). Returns how many. */
    fun removeUnusedAttachments(): Int
}
