// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** What one finger and two do on a list with the map of the notes behind it. */
@OptIn(ExperimentalTestApi::class)
class PinchOverListTest {
    private val s = EnglishStrings

    private fun library(layout: LibraryLayout, notes: Int = 4) = AppHarness { copy(defaultView = layout).trying(Experiment.NoteMap, true) }.also { app ->
        runBlocking { app.notes.knowNoteMap() }
        (notes downTo 1).forEach { app.note("# Note ${'a' + it - 1}\n\nWords about it"); Thread.sleep(2) }
    }

    private fun ComposeUiTest.root() = onAllNodes(isRoot()).onFirst()

    private fun ComposeUiTest.placeOf(title: String) = onNode(hasText(title, substring = true)).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.rest() {
        settleUi()
        mainClock.advanceTimeBy(600)
        settleUi()
    }

    private fun ComposeUiTest.mapOpen() = onAllNodesWithTag("map-close").fetchSemanticsNodes(false).isNotEmpty()

    private fun ComposeUiTest.pinchIn() {
        root().performTouchInput { pinch(center + Offset(-120f, -120f), center + Offset(-20f, -20f), center + Offset(120f, 120f), center + Offset(20f, 20f), 300) }
        rest()
    }

    private fun onBoth(notes: Int = 4, block: suspend ComposeUiTest.(AppHarness) -> Unit) {
        for (layout in LibraryLayout.entries) library(layout, notes).let { app -> app.run { block(app) } }
    }

    @Test
    fun aHoldLetGoOnlyPicksAndThenTwoFingersDoNothing() = onBoth { app ->
        root().performTouchInput { longClick(placeOf("Note a").center) }
        rest()
        onNodeWithText(s.selectedCount(1)).assertExists()
        assertEquals(listOf("Note a", "Note b", "Note c", "Note d"), runBlocking { app.notes.view(NoteView.All, NoteSort.Manual).first() }.map { it.title })
        pinchIn()
        assertFalse(mapOpen(), "notes are picked")
        onNodeWithText(s.selectedCount(1)).assertExists()
        // None picked any more, the same list leads to the map again.
        root().performTouchInput { click(placeOf("Note a").center) }
        rest()
        onNodeWithText(s.selectedCount(1)).assertDoesNotExist()
        pinchIn()
        assertTrue(mapOpen())
    }

    /** The hold picks the note and carrying it lets go of that, all within one touch, which another finger may join. */
    @Test
    fun aSecondFingerWhileANoteIsCarriedDoesNothing() = onBoth { app ->
        val from = placeOf("Note a").center
        val to = placeOf("Note b").center
        root().performTouchInput { down(0, from) }
        mainClock.advanceTimeBy(600)
        root().performTouchInput { moveBy(0, Offset(1f, 0f), delayMillis = 600) }
        rest()
        for (i in 1..6) {
            root().performTouchInput { updatePointerTo(0, from + (to - from) * (i / 6f)); move(16) }
            settleUi()
        }
        root().performTouchInput { down(1, Offset(195f, 700f)) }
        for (i in 1..12) {
            root().performTouchInput { updatePointerTo(1, Offset(195f, 700f) + (to - Offset(195f, 700f)) * (i / 13f)); move(16) }
            settleUi()
        }
        assertFalse(mapOpen())
        root().performTouchInput { up(1); up(0) }
        rest()
        assertFalse(mapOpen())
        assertEquals(listOf("Note b", "Note a"), runBlocking { app.notes.view(NoteView.All, NoteSort.Manual).first() }.map { it.title }.take(2))
    }

    @Test
    fun twoFingersDoNothingWhereTheMapHasNoPlace() {
        onBoth { app ->
            onNodeWithContentDescription(s.viewOptions).performClick()
            rest()
            onNodeWithText(s.sortManual).performClick()
            rest()
            onNodeWithText(s.arrangeNotesHint).assertExists()
            pinchIn()
            assertFalse(mapOpen(), "arranging")
        }
        val trashed = library(LibraryLayout.List)
        trashed.all().forEach { runBlocking { trashed.notes.trash(it.id) } }
        trashed.run(start = ShellStart(ShellRoute(ViewKey.Trash))) {
            pinchIn()
            assertFalse(mapOpen(), "the trash")
        }
        library(LibraryLayout.List).run {
            onNodeWithTag("dock:search").performClick()
            rest()
            pinchIn()
            assertFalse(mapOpen(), "searching")
        }
    }

    /** The fingers may lift, or the system take them away: what is touched next is a new touch. */
    @Test
    fun theTouchAfterAPinchIsHeard() = onBoth {
        for (taken in listOf(false, true)) {
            root().performTouchInput {
                down(0, center + Offset(-120f, 0f))
                down(1, center + Offset(120f, 0f))
                repeat(4) { i -> updatePointerTo(0, center + Offset(-120f + 4 * i, 0f)); updatePointerTo(1, center + Offset(120f - 4 * i, 0f)); move(16) }
                updatePointerTo(0, center + Offset(-100f, 0f)); updatePointerTo(1, center + Offset(100f, 0f)); move(16)
                if (taken) cancel() else { up(0); up(1) }
            }
            rest()
            assertFalse(mapOpen())
            // The test's own window loses the first touch after one that was taken away, on any page.
            if (taken) root().performTouchInput { click(Offset(195f, 700f)) }
            rest()
            root().performTouchInput { longClick(placeOf("Note a").center) }
            rest()
            onNodeWithText(s.selectedCount(1)).assertExists("taken $taken")
            root().performTouchInput { click(placeOf("Note a").center) }
            rest()
            onNodeWithText(s.selectedCount(1)).assertDoesNotExist()
        }
    }

    @Test
    fun theListStillScrollsAndItsRowsStillSwipe() = onBoth(notes = 30) { app ->
        val row = placeOf("Note a")
        root().performTouchInput {
            down(row.center)
            repeat(12) { moveBy(Offset(row.width * .06f, 0f), delayMillis = 16) }
            up()
        }
        rest()
        assertEquals(listOf("Note a"), app.all().filter { it.pinned }.map { it.title })
        val before = placeOf("Note d").top
        root().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -12f), delayMillis = 16) }
            advanceEventTime(200)
            up()
        }
        rest()
        assertTrue(placeOf("Note d").top < before - 60f, "scrolled")
        onNodeWithText(s.selectedCount(1)).assertDoesNotExist()
        assertFalse(mapOpen())
    }

    @Test
    fun aHeldFingerStillPicksWhatItGoesOver() = onBoth {
        root().performTouchInput { longClick(placeOf("Note a").center) }
        rest()
        val from = placeOf("Note b").center
        val to = placeOf("Note d").center
        root().performTouchInput { down(from) }
        mainClock.advanceTimeBy(600)
        root().performTouchInput { moveBy(Offset(1f, 0f), delayMillis = 600) }
        rest()
        for (i in 1..8) {
            root().performTouchInput { moveTo(from + (to - from) * (i / 8f), delayMillis = 20) }
            settleUi()
        }
        root().performTouchInput { up() }
        rest()
        onNodeWithText(s.selectedCount(4)).assertExists()
    }
}
