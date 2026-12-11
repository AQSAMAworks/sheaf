// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.jvm.JvmInline

/** A note's id, the same on every device. */
@JvmInline
value class NoteId(val value: String)

/** A folder's id, the same on every device. */
@JvmInline
value class FolderId(val value: String)

/** A note as the library lists it. Times are milliseconds since the Unix epoch. */
data class NoteSummary(
    val id: NoteId,
    val title: String,
    val preview: String,
    val createdAt: Long,
    val updatedAt: Long,
    val trashed: Boolean,
    val pinned: Boolean = false,
    /** The folder holding the note, when that folder exists on this device. */
    val folder: FolderId? = null,
    /** Hashtags written in the note, without the `#`, sorted. */
    val tags: List<String> = emptyList(),
    val openTodos: Int = 0,
    val doneTodos: Int = 0,
)

/** A folder. Folders nest; [parent] is null at the top. */
data class Folder(val id: FolderId, val name: String, val parent: FolderId?, val noteCount: Int)

/** A hashtag in use, as most often written, and how many notes outside the trash carry it. */
data class Tag(val label: String, val noteCount: Int)

/** Which notes a library list shows. Every view but [Trash] leaves out trashed notes. */
sealed interface NoteView {
    data object All : NoteView

    data object Pinned : NoteView

    /** Notes in no folder. */
    data object Unfiled : NoteView

    /** Notes directly in one folder. */
    data class InFolder(val id: FolderId) : NoteView

    /** Notes carrying a hashtag; case, accents and Arabic spelling variants don't matter. */
    data class Tagged(val tag: String) : NoteView

    /** Notes with to-dos left to tick. */
    data object Todos : NoteView

    data object Trash : NoteView
}

/** One search result. Highlights are UTF-16 ranges (end exclusive) in [title] and [snippet]. */
data class SearchHit(
    val id: NoteId,
    val title: String,
    val titleHighlights: List<IntRange>,
    val snippet: String,
    val snippetHighlights: List<IntRange>,
    val updatedAt: Long,
)
