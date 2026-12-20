// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The tags under a row (whole, or counted) and the trash's own search. */
class RowMetaTest {
    // Every "+N" label is 20px wide here; gaps are 10px.
    private val counter: (Int) -> Int? = { leftOut -> if (leftOut > 0) 20 else null }

    @Test
    fun everyTagThatFitsShowsWhole() {
        assertEquals(2, fittingTags(used = 100, widths = listOf(40, 40), gap = 10, max = 300, counterWidth = counter))
    }

    @Test
    fun tagsThatDoNotFitAreCountedNotCut() {
        // 100 + 10 + 40 = 150; a second tag would need 200, plus the counter for the third 230 > 220.
        assertEquals(1, fittingTags(used = 100, widths = listOf(40, 40, 40), gap = 10, max = 220, counterWidth = counter))
        // With no room for even one tag, the counter alone stands for all of them.
        assertEquals(0, fittingTags(used = 190, widths = listOf(40, 40), gap = 10, max = 220, counterWidth = counter))
    }

    @Test
    fun hiddenTagsBeyondTheCandidatesStillNeedTheCounter() {
        // Two candidates fit, but the note has more tags than the row tried, so the counter must fit too.
        val always: (Int) -> Int? = { 20 }
        assertEquals(1, fittingTags(used = 0, widths = listOf(40, 40), gap = 10, max = 95, counterWidth = always))
    }

    @Test
    fun aCounterNeverStandsAloneForTagsThatAreAllHidden() {
        // "1/4 · Home" uses 190 of 220: no tag fits after it, so the tags start their own line rather than "+2".
        assertEquals(TagFit(shown = 2, ownLine = true), fitTags(used = 190, widths = listOf(40, 40), gap = 10, max = 220, counterWidth = counter))
        // One tag fits on the line after the folder: it stays there, with the counter for the other.
        assertEquals(TagFit(shown = 1, ownLine = false), fitTags(used = 100, widths = listOf(40, 40, 40), gap = 10, max = 220, counterWidth = counter))
        // A tag too long for any line still shows (as the line's only tag) rather than a bare "+1".
        assertEquals(TagFit(shown = 1, ownLine = true), fitTags(used = 50, widths = listOf(500, 40), gap = 10, max = 220, counterWidth = counter))
        assertEquals(TagFit(shown = 1, ownLine = false), fitTags(used = 0, widths = listOf(500), gap = 10, max = 220, counterWidth = counter))
        // No tags, nothing to fit.
        assertEquals(TagFit(shown = 0, ownLine = false), fitTags(used = 190, widths = emptyList(), gap = 10, max = 220, counterWidth = counter))
    }

    private fun note(id: String, title: String, preview: String) =
        NoteSummary(NoteId(id), title, preview, createdAt = 0, updatedAt = 0, trashed = true)

    @Test
    fun theTrashIsSearchedByTitleAndText() {
        val list = listOf(note("a", "Old draft", "Notes from a call"), note("b", "Receipt", "Café, 4.50"), note("c", "Plan", "a DRAFT of the plan"))
        val hits = searchList(list, " draft ")
        assertEquals(listOf("a", "c"), hits.map { it.id.value })
        assertEquals(listOf(4 until 9), hits[0].titleHighlights)
        assertEquals(listOf(2 until 7), hits[1].snippetHighlights)
        assertTrue(searchList(list, "  ").isEmpty())
    }

    @Test
    fun aMatchDeepInTheTextStartsTheSnippetNearIt() {
        val text = "one two three four five six seven eight nine ten eleven twelve thirteen fourteen needle"
        val hit = searchList(listOf(note("a", "x", text)), "needle").single()
        assertTrue(hit.snippet.startsWith("…"), hit.snippet)
        assertTrue(hit.snippet.endsWith("needle"))
        val range = hit.snippetHighlights.single()
        assertEquals("needle", hit.snippet.substring(range.first, range.last + 1))
    }
}
