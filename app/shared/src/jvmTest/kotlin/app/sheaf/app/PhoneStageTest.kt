// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A note coming over the phone's list and going back into it: the list waits underneath, and only one of the two is there. */
@OptIn(ExperimentalTestApi::class)
class PhoneStageTest {
    private val s = EnglishStrings

    private fun app(trying: Set<Experiment> = emptySet()) =
        AppHarness { copy(defaultView = LibraryLayout.List, experiments = trying) }.apply { repeat(40) { note("# Note $it\n\nWords of note $it") } }

    private fun ComposeUiTest.dockIsThere() = onAllNodesWithTag("dock:notes").fetchSemanticsNodes(false).isNotEmpty()

    private fun ComposeUiTest.open(title: String) = onAllNodes(hasText(title)).onFirst().performClick()

    private fun ComposeUiTest.back() = onAllNodes(hasContentDescription(s.backToNotes)).onFirst().performClick()

    private fun ComposeUiTest.inTheNote() = onAllNodes(hasContentDescription(s.backToNotes)).fetchSemanticsNodes(false).isNotEmpty()

    private fun aNoteAndBack(trying: Set<Experiment>) = app(trying).run {
        val list = onAllNodes(hasScrollToIndexAction()).onFirst()
        list.performScrollToNode(hasText("Note 20"))
        settleUi()
        val at = onAllNodes(hasText("Note 20")).onFirst().fetchSemanticsNode().boundsInRoot
        open("Note 20")
        settleUi()
        assertTrue(inTheNote())
        assertTrue(!dockIsThere(), "a screen reader finds only the note")
        back()
        settleUi()
        assertTrue(dockIsThere() && !inTheNote())
        assertEquals(at, onAllNodes(hasText("Note 20")).onFirst().fetchSemanticsNode().boundsInRoot, "the list is where it was left")
    }

    @Test
    fun theListIsWhereItWasLeft() = aNoteAndBack(emptySet())

    @Test
    fun theListIsWhereItWasLeftUnderGlass() = aNoteAndBack(setOf(Experiment.LiquidGlass))

    /** The way back begins before the way in is over, and another note is opened before the way back is. */
    @Test
    fun aHurriedFingerIsFollowed() = app().run {
        mainClock.autoAdvance = false
        open("Note 39")
        frames { inTheNote() }
        mainClock.advanceTimeBy(80)
        back()
        frames { dockIsThere() }
        open("Note 38")
        frames { inTheNote() }
        mainClock.autoAdvance = true
        settleUi()
        assertTrue(inTheNote() && !dockIsThere())
        onAllNodes(hasText("Words of note 38")).onFirst().assertIsDisplayed()
        back()
        settleUi()
        onNodeWithTag("dock:notes").assertIsDisplayed()
        assertTrue(!inTheNote())
    }

    private fun ComposeUiTest.frames(until: () -> Boolean) {
        repeat(300) {
            mainClock.advanceTimeByFrame()
            if (until()) return
            Thread.sleep(2)
        }
        error("still waiting")
    }
}
