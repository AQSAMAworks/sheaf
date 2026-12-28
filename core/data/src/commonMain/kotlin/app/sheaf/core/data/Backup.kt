// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.model.AttachmentInfo
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.FolderState
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary

/** What to back up: everything outside the trash or, with [folder], that folder and those in it. */
class BackupRequest(
    val folder: FolderId?,
    /** Whether someone has passed the device's unlock, so that locked notes go along. */
    val locked: Boolean,
    /** What a note without a title is called in the readable copy. */
    val untitled: String,
)

/** What a [BackupRequest] comes to. */
class BackupContents(
    val folders: List<FolderState>,
    val notes: List<NoteSummary>,
    /** Locked notes that are left out. */
    val leftOut: Int,
    val attachments: List<AttachmentInfo>,
    val order: List<NoteId>,
) {
    /** About how large the pictures make it; notes themselves are small. */
    val bytes: Long get() = attachments.sumOf { it.size }
}

/** How a backup that was written came out. */
data class BackupWritten(val notes: Int, val leftOut: Int)

/** A backup being taken back, whatever file it is in. What it says is checked by whoever reads the file. */
interface BackupSource {
    val folders: List<FolderState>
    val notes: List<BackupNote>

    /** Someone's own order of their notes, if there was one. */
    val order: List<NoteId>

    /** A note's whole document, or null when the backup doesn't have it. Throws when it is damaged. */
    fun document(id: NoteId): ByteArray?
    fun attachment(hash: String): ByteArray?
}

class BackupNote(val id: NoteId, val createdAt: Long, val updatedAt: Long)

/** What someone is told about a backup before they take it back. */
data class BackupSummary(
    /** When it was made; null for a zip of Markdown files or from another app, which says nothing of the kind. */
    val createdAt: Long?,
    /** The one folder it was made of. */
    val folder: String?,
    val notes: Int,
    val folders: Int,
    val attachments: Int,
    /** How many of its notes aren't here now, or are in the trash. */
    val coming: Int,
    /** It is what Google Takeout made of someone's Google Keep. */
    val fromKeep: Boolean = false,
) {
    val markdownOnly: Boolean get() = createdAt == null
}

/** What restoring a backup did, in notes. */
data class RestoreOutcome(
    /** Notes that weren't here, or were in the trash, and are here now. */
    val back: Int = 0,
    /** Notes that were here and got something they lacked. */
    val merged: Int = 0,
    val same: Int = 0,
    /** Notes the backup says it has and couldn't give. */
    val failed: Int = 0,
)

/** A backup file that is open: look at its [summary], then [restore] it or not, and [close] it either way. */
interface Backup {
    val summary: BackupSummary

    /** Takes it back. It only adds: stopping half-way leaves what came so far, and doing it again makes no copies. */
    suspend fun restore(progress: (Float) -> Unit = {}): RestoreOutcome

    fun close()
}

enum class BackupProblem {
    /** Not a zip, or one with nothing in it that Sheaf knows. */
    NotABackup,

    /** Made by a version of Sheaf that keeps backups in a way this one doesn't know. */
    Newer,
}

class BackupException(val problem: BackupProblem, cause: Throwable? = null) : Exception(problem.name, cause)

/** Where backups go and come from on this device: files that the person picks. */
interface BackupFiles {
    /**
     * Asks for a place for a file called [name] and writes there what [request] says. Null when the person backs out.
     * Throws when it can't be written, and leaves no half of a file behind.
     */
    suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit): BackupWritten?

    /** Asks for a file and opens it. Null when the person backs out; a [BackupException] when it is no backup. */
    suspend fun open(notes: NoteRepository): Backup?
}
