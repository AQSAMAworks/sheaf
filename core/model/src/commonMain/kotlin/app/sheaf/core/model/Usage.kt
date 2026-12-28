// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * Something people do in the app, as the usage numbers count it: that it was done and how often, never with what.
 * What is sent of one is its name here, so there is no way for a note's words to get in.
 */
enum class Feature {
    NewNote, NewChecklist, NewFromTemplate, OpenNote, Typed, KeyboardShortcut,
    TickTodo, Pin, MoveToFolder, NewFolder, Trash, Restore, Duplicate, SelectMany, Arrange, SwipeRow,
    SearchFound, SearchEmpty, Calendar, TodosView, NoteMap, Gallery,
    Picture, Photo, Recording, Place, Drawing, Ink, Table, NoteLink, Sum, Cover, NoteLook, Reminder, LockNote,
    ExportPdf, ExportPicture, ExportMarkdown, Backup, RestoreBackup, ImportKeep, ImportMarkdown, ShareIn, Sync,
    Widget, Shake, Feedback, Thanks, UpdateInstalled, WhatsNew,
}

/** Hears what is done in the app. What it makes of that, if anything, is up to the person ([Sharing]). */
fun interface Usage {
    fun did(feature: Feature)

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
