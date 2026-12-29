// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.model.NoteId

/**
 * Things the platform asks the app to do: a desktop menu item, a launcher shortcut, a keyboard shortcut, a reminder
 * that was tapped. Send them to [SheafApp] through its `commands` flow.
 */
sealed interface AppCommand {
    data object NewNote : AppCommand

    data object NewChecklist : AppCommand

    data object Search : AppCommand

    data object Settings : AppCommand

    data object BackUp : AppCommand

    data object RestoreBackup : AppCommand

    data object ImportMarkdown : AppCommand

    data object ExportAll : AppCommand

    data object ToggleLayout : AppCommand

    /** A message to the makers, with [picture] of the screen (a JPEG) where one may be taken. */
    class Feedback(val picture: ByteArray? = null) : AppCommand

    data class OpenNote(val id: NoteId) : AppCommand
}
