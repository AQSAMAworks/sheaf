// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * This device's preferences. They stay on the device and don't sync. Every field has a default, so a setting
 * that was never stored (or can't be read) is simply the default.
 */
data class AppSettings(
    val theme: ThemeMode = ThemeMode.System,
    val language: AppLanguage = AppLanguage.System,
    /** The order of note lists. */
    val sort: NoteSort = NoteSort.Edited,
    /** Group note lists under Today, Yesterday, Previous 7 days and so on. */
    val groupByDate: Boolean = true,
    /** Show each note's first line under its title in lists. */
    val showPreviews: Boolean = true,
    /** Move ticked to-dos to the bottom of their list. */
    val checkedToBottom: Boolean = true,
    /** What the first line of a new note is. */
    val newNoteStartsWith: NewNoteStyle = NewNoteStyle.Title,
    val textSize: TextSize = TextSize.Default,
    /** The background drawn behind a note's text. */
    val paper: PaperStyle = PaperStyle.Plain,
    /** Days a note stays in the trash before it is deleted for good; 0 keeps it until the trash is emptied. */
    val trashDays: Int = 30,
    /** Ask before deleting a note for good. */
    val confirmDelete: Boolean = true,
    /** How the library shows notes. */
    val defaultView: LibraryLayout = LibraryLayout.List,
)

enum class ThemeMode { System, Light, Dark }

enum class AppLanguage { System, English, Arabic }

/** The first line of a new note. */
enum class NewNoteStyle { Title, Heading, Body }

enum class TextSize(
    /** How much bigger or smaller than the default note text. */
    val scale: Float,
) {
    Small(0.875f),
    Default(1f),
    Large(1.15f),
    ExtraLarge(1.3f),
}

/** The background behind a note's text. */
enum class PaperStyle { Plain, Lines, Grid }

enum class LibraryLayout { List, Gallery }
