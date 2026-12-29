// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.model.NoteId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A message to the makers is written over whatever was there, and Back returns to it. */
class FeedbackBackTest {
    @Test
    fun backGoesToTheNoteItWasBegunOver() {
        val note = ShellRoute().open(NoteId("n"))
        assertEquals(note, note.writeFeedback().back())
        // From what is written to a message sent before: still the same note.
        assertEquals(note, note.writeFeedback().writeFeedback("t").back())
    }

    @Test
    fun backGoesToTheSettingsPageThatLedToIt() {
        val page = ShellRoute().openSettings().copy(settingsPage = "Feedback")
        assertEquals(page, page.writeFeedback("t").back())
        assertEquals(page, page.writeFeedback("t").writeFeedback().back())
    }

    @Test
    fun overTheNotesBackOnlyClosesIt() {
        assertEquals(ShellRoute(), ShellRoute().writeFeedback().back())
        assertNull(ShellRoute().back())
    }
}
