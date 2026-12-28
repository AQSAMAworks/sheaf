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
    /** When the note went to the trash; null outside it. */
    val trashedAt: Long? = null,
    /** The attachment hash of the note's cover, its first picture, or else its first map, for a thumbnail in the list. */
    val thumbnail: String? = null,
    /** Words in the title and text. */
    val wordCount: Int = 0,
    /** How long its recordings are together, in milliseconds; 0 when it has none. */
    val voiceMs: Long = 0,
    /** When another device's edit last reached this one, by this device's clock; 0 when none has. */
    val arrivedAt: Long = 0,
    /** Its look, date, lock and reminder. A locked note has no preview, picture, recording, tags or to-dos here. */
    val details: NoteDetails = NoteDetails(),
) {
    /** What a list may show of its cover: a locked note's stays inside. */
    val covers: List<String> get() = if (details.locked) emptyList() else details.covers

    /** The moment the calendar shows the note at: the date it was given, or when it was made. */
    val date: Long get() = details.date ?: createdAt

    /** Whether the note is something else on this device than it was at [at], by an edit here or one that came in since. */
    fun changedSince(at: Long): Boolean = maxOf(updatedAt, arrivedAt) > at

    /**
     * What to call the note in a list: its title, or for a note without one the first line of its text, so a page of
     * untitled notes can still be told apart. Blank only for a note with nothing in it.
     */
    val headline: String get() = title.ifBlank { preview.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty() }

    /** The text to show under [headline]: all of it, less the line that already stands in for a missing title. */
    val underHeadline: String
        get() = if (title.isNotBlank()) preview else preview.trimStart().lineSequence().drop(1).joinToString("\n")
}

/** The order of a library list. Pinned notes are not lifted to the top by it; screens do that. */
enum class NoteSort {
    /** Most recently changed first; in the trash, most recently trashed first. */
    Edited,

    /** Newest first. */
    Created,

    /** By title, ignoring case, accents and Arabic spelling variants; notes without a title last. */
    Title,

    /** As someone put them by hand (see [NoteOrder]); the engine lists them as [Edited] and the repository orders them. */
    Manual,
}

/** How many notes each smart view of the library holds. */
data class LibraryCounts(
    /** Every note outside the trash. */
    val all: Int = 0,
    val pinned: Int = 0,
    /** Notes with to-dos left to tick. */
    val todos: Int = 0,
    /** Notes in no folder. */
    val unfiled: Int = 0,
    val trash: Int = 0,
    /** Notes with a picture or a drawing. */
    val pictures: Int = 0,
)

/**
 * A folder. Folders nest; [parent] is null at the top. [position] orders it among the folders beside it; [color]
 * and [icon] name an entry of the app's folder palette and icon set (null for the plain folder).
 */
data class Folder(
    val id: FolderId,
    val name: String,
    val parent: FolderId?,
    val noteCount: Int,
    val position: Int = 0,
    val color: String? = null,
    val icon: String? = null,
)

/** One to-do written in a note, for ticking it without opening the note. [depth] is how far it is nested, [doneAt] when it was done. */
data class TodoItem(val block: BlockId, val text: String, val checked: Boolean, val depth: Int = 0, val doneAt: Long? = null)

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

    /** Notes with a picture or a drawing (their list shows a thumbnail). */
    data object Pictures : NoteView

    /** Every note, laid out by [NoteSummary.date] on a calendar. */
    data object Calendar : NoteView

    data object Trash : NoteView
}

/**
 * A note that links to another: its [title] and the sentence around the link, with the link's own text at [link]
 * (UTF-16, end exclusive) in it.
 */
data class Backlink(val id: NoteId, val title: String, val snippet: String, val link: IntRange)

/** One search result. Highlights are UTF-16 ranges (end exclusive) in [title] and [snippet]. */
data class SearchHit(
    val id: NoteId,
    val title: String,
    val titleHighlights: List<IntRange>,
    val snippet: String,
    val snippetHighlights: List<IntRange>,
    val updatedAt: Long,
)
