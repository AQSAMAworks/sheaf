// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class HeadlineTest {
    private fun note(title: String, preview: String) = NoteSummary(NoteId("n"), title, preview, createdAt = 0, updatedAt = 0, trashed = false)

    @Test
    fun aTitleStandsAndItsTextStaysWhole() {
        val note = note("Groceries", "Milk\nBread")
        assertEquals("Groceries", note.headline)
        assertEquals("Milk\nBread", note.underHeadline)
    }

    @Test
    fun withoutATitleTheFirstLineStandsInAndIsNotSaidTwice() {
        val note = note(" ", "\n  Call the bank \nbefore noon")
        assertEquals("Call the bank", note.headline)
        assertEquals("before noon", note.underHeadline)
    }

    @Test
    fun anEmptyNoteHasNoHeadline() {
        assertEquals("", note("", "").headline)
        assertEquals("", note("", "One line").underHeadline)
    }
}
