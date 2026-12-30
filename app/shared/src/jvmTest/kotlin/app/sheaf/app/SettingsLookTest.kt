// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.feature.notes.SettingsPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the pages of settings do under a finger: the sample of the look folds and opens, and the bottom bar is put together. */
@OptIn(ExperimentalTestApi::class)
class SettingsLookTest {
    private val s = EnglishStrings

    private fun at(page: SettingsPage) = ShellStart(route = ShellRoute(detail = DetailKey.Settings, settingsPage = page.name))

    private fun ComposeUiTest.sample() = onNodeWithTag("look-sample").fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.drag(by: Float) {
        onAllNodes(isRoot()).onFirst().performTouchInput {
            down(Offset(width / 2f, height * 0.75f))
            moveBy(Offset(0f, if (by > 0) viewConfiguration.touchSlop else -viewConfiguration.touchSlop))
            repeat(10) { moveBy(Offset(0f, by / 10), delayMillis = 40) }
            repeat(5) { moveBy(Offset.Zero, delayMillis = 60) }
            up()
        }
        settleUi()
    }

    @Test
    fun theSampleFoldsAwayAndOpensWhenAsked() = AppHarness().run(height = 600, start = at(SettingsPage.Text)) {
        val whole = sample().height
        drag(-200f)
        val small = sample()
        assertTrue(small.height < whole / 3, "$whole then ${small.height}")
        assertTrue(small.bottom < 600f / 4, "it leaves the screen to the settings: $small")

        onNodeWithTag("look-sample").performClick()
        settleUi()
        assertEquals(whole, sample().height, 1f)
        // Going on with the settings folds it again.
        drag(-200f)
        assertEquals(small.height, sample().height, 1f)
        // And at the top of the page it is whole by itself.
        drag(560f)
        assertEquals(whole, sample().height, 1f)
    }

    @Test
    fun aWholeSampleAtTheTopCanBeFoldedByHand() = AppHarness().run(height = 600, start = at(SettingsPage.Text)) {
        val whole = sample().height
        onNodeWithTag("look-sample").performClick()
        settleUi()
        assertTrue(sample().height < whole / 3)
        onNodeWithTag("look-sample").performClick()
        settleUi()
        assertEquals(whole, sample().height, 1f)
    }

    @Test
    fun theBottomBarIsPutTogetherByHand() {
        val app = AppHarness()
        fun shown() = runBlocking { app.settings.settings.first() }.dock.shown
        app.run(start = at(SettingsPage.Sidebar)) {
            // The first of it, held by its handle, goes under the one below.
            onNode(hasContentDescription(s.dragToMove) and hasAnyAncestor(hasTestTag("dock-item:Notes")), useUnmergedTree = true).performTouchInput {
                down(center)
                repeat(8) { moveBy(Offset(0f, 10f)) }
                up()
            }
            settleUi()
            assertEquals(listOf(DockItem.Todos, DockItem.Notes, DockItem.Search, DockItem.Map), shown())
            onNodeWithTag("dock-add:Calendar").performScrollTo().performClick()
            settleUi()
            assertEquals(setOf(DockItem.Notes, DockItem.Todos, DockItem.Calendar, DockItem.Search, DockItem.Map), shown().toSet())
            onNodeWithContentDescription(s.removeFromDock(s.todos)).performScrollTo().performClick()
            settleUi()
            assertTrue(DockItem.Todos !in shown())
            onAllNodes(hasText(s.putBack)).onFirst().performScrollTo().performClick()
            settleUi()
            assertEquals(DockLayout.Default, runBlocking { app.settings.settings.first() }.dock)
        }
    }

    /** Nothing here measures itself on a computer that can't: the rows that would be empty aren't there. */
    @Test
    fun theDeveloperPageOffersWhatTheDeviceCanTell() = AppHarness(change = { copy(developer = true) }).run(start = at(SettingsPage.Developer)) {
        onAllNodes(hasText(s.rebuildSearch)).onFirst().performScrollTo().assertIsDisplayed()
        assertEquals(0, onAllNodes(hasText(s.clearCache)).fetchSemanticsNodes(false).size)
    }
}
