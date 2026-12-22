// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/** A folder as devices tell each other about it. A deleted one keeps only its id and stamp. */
data class FolderState(
    val id: FolderId,
    val name: String,
    val parent: FolderId?,
    val position: Int,
    val color: String?,
    val icon: String?,
    val createdAt: Long,
    /** When this state was made. The highest wins. */
    val stamp: Long,
    val deleted: Boolean,
)

/** What a note's own document doesn't hold: whether it is in the trash, or deleted for good. */
data class NoteState(val id: NoteId, val trashedAt: Long?, val stamp: Long, val deleted: Boolean)

/** Everything about the library that isn't inside a note. */
data class LibraryState(val folders: List<FolderState> = emptyList(), val notes: List<NoteState> = emptyList())

/** A whole note with its history, to write to a remote. [version] says which changes it holds. */
class OutgoingNote(val bytes: ByteArray, val version: ByteArray, val createdAt: Long, val updatedAt: Long)

/** What a merge changed on this device. */
data class SyncOutcome(val changed: Boolean = false, val deletedNotes: List<NoteId> = emptyList())

/** An attachment some note uses. */
data class AttachmentInfo(val hash: String, val mimeType: String, val size: Long)
