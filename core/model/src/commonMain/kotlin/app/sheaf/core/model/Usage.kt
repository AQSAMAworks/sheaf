// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * Something people do in the app, as the usage numbers count it: that it was done and how often, never with what.
 * What is sent of one is its name here, so there is no way for a note's words to get in.
 */
enum class Feature {
    NewNote, NewChecklist, NewFromTemplate, OpenNote, Typed, KeyboardShortcut,
    TickTodo, Pin, MoveToFolder, NewFolder, Trash, Restore, Duplicate, SelectMany, Arrange,
    SearchFound, SearchEmpty, Calendar, TodosView, NoteMap,
    Picture, Recording, Place, Drawing, Ink, Table, NoteLink, Cover, NoteLook, Reminder, LockNote,
    ExportPdf, ExportPicture, ExportMarkdown, Backup, RestoreBackup, ImportKeep, ImportMarkdown, ShareIn,
    Widget, Shake, Feedback, Thanks, WhatsNew,
}

/** Hears what is done in the app. What it makes of that, if anything, is up to the person ([Sharing]). */
fun interface Usage {
    fun did(feature: Feature)

    /** A note was asked for, and could be read after [ms]. */
    fun opened(ms: Long) = Unit

    companion object {
        val None = Usage { }
    }
}

/** What someone lets the app send. Null is not answered yet, and then nothing is sent. */
data class Sharing(
    /** How the app is used, in numbers. */
    val usage: Boolean? = null,
    /** Where it broke. */
    val crashes: Boolean? = null,
)

/** How an app that can update itself does it. */
data class UpdatePlan(
    val check: Boolean = true,
    /** Whether betas are wanted; null for as this copy came: a beta goes on with betas. */
    val betas: Boolean? = null,
    /** Install what was downloaded by itself while the app is out of sight, where Android allows it. */
    val byItself: Boolean = true,
)

/** Something worth knowing about the app, told once, at a moment it is of use. In the order they are told. */
enum class Hint { Swipe, Templates, SelectMany, Backup, Sums, NoteLook, Shake }

/** A line of the note that shows Sheaf by being used, and what ticks it. */
enum class LearnStep(val by: Feature?) {
    Write(Feature.NewNote),
    Tick(null),
    Pin(Feature.Pin),
    Picture(Feature.Picture),
    Search(Feature.SearchFound),
    Folder(Feature.MoveToFolder),
}
