// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * What a note carries beside its text: its look, a cover, an emoji, the day it is about, a lock and a reminder. Kept in the
 * note, so it syncs. Null leaves each to the default.
 */
data class NoteDetails(
    /**
     * The colour the note's page takes: a colour of the folder palette by name, or `#rrggbb`. Null follows the
     * folder's colour, or the app's own when the folder has none.
     */
    val color: String? = null,
    /** The typeface of the note's text, by [NoteFont] name. */
    val font: String? = null,
    /** The note's own paper, by [PaperStyle] name; null follows the setting. */
    val paper: String? = null,
    val emoji: String? = null,
    /** The day and time the note is about, when it isn't when it was made. */
    val date: Long? = null,
    /**
     * The note opens only after the device's own unlock. Its text stays out of previews, search and to-dos. It is a
     * lock on the screen, not encryption.
     */
    val locked: Boolean = false,
    /** When to remind of the note. */
    val remindAt: Long? = null,
    /** The attachment hashes of the pictures on its cover, the first the largest. */
    val covers: List<String> = emptyList(),
    /** How the cover shows them, by [CoverLook] name. */
    val coverLook: String? = null,
) {
    companion object {
        /** The most pictures a cover can have. */
        const val MAX_COVERS = 12
    }
}

/** How a note's cover shows its pictures. */
enum class CoverLook {
    /** The first large, and the rest as small squares beside it. */
    Collage,

    /** One at a time, each whole, to be turned like pages. */
    Pages,
    ;

    companion object {
        /** The look called [name]; the first for none or one this version doesn't know. */
        fun of(name: String?): CoverLook = entries.firstOrNull { it.name == name } ?: Collage
    }
}

/** The typefaces a note can take: the fonts chosen in the settings, or a kind of letter from the system, which has each in Arabic too. */
enum class NoteFont {
    Default,
    Serif,
    Mono,
    Hand,
    ;

    companion object {
        /** The typeface called [name]; the default for none or one this version doesn't know. */
        fun of(name: String?): NoteFont = entries.firstOrNull { it.name == name } ?: Default
    }
}

/** Some strokes of ink over one block. */
data class InkOnBlock(val block: BlockId, val strokes: List<String>)
