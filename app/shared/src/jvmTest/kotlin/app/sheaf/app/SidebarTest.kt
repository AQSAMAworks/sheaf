// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.SidebarItem
import app.sheaf.core.model.SidebarLayout
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SidebarTest {
    private val s = EnglishStrings
    private val drawer = ShellStart(drawerOpen = true)

    private fun library(change: app.sheaf.core.model.AppSettings.() -> app.sheaf.core.model.AppSettings = { this }) = AppHarness(change = change).also {
        it.note("# Market\n\n- [ ] Lentils\n- [x] Bread #home")
        it.note("# Letter\n\nWords")
    }

    /** Today's bar in the week, by what it says. */
    private fun ComposeUiTest.todaysBar(s: SheafStrings): SemanticsNodeInteraction {
        val today = LocalDate.now()
        val name = s.calendarDay(today.dayOfWeek.value, today.dayOfMonth, today.monthValue, null)
        return onNode(hasContentDescription(s.calendarHolds(name, s.noteCount(2), true)))
    }

    private fun ComposeUiTest.dayIsOpen(s: SheafStrings) = onAllNodes(hasContentDescription(s.foldDay)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun anOpenDayFoldsInEveryNaturalWay() = library().run(start = drawer) {
        fun open() {
            todaysBar(s).performClick()
            settleUi()
            assertTrue(dayIsOpen(s))
        }
        // Its foot, tapped.
        open()
        onNodeWithContentDescription(s.foldDay).performClick()
        settleUi()
        assertTrue(!dayIsOpen(s))
        // Its foot, pulled up.
        open()
        onNodeWithContentDescription(s.foldDay).performTouchInput { swipeUp(startY = centerY, endY = centerY - 70f) }
        settleUi()
        assertTrue(!dayIsOpen(s))
        // Pulled a little and let go slowly, it stays.
        open()
        onNodeWithContentDescription(s.foldDay).performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(0f, -5f), delayMillis = 60) }
            advanceEventTime(300)
            up()
        }
        settleUi()
        assertTrue(dayIsOpen(s))
        // The same day again.
        todaysBar(s).performClick()
        settleUi()
        assertTrue(!dayIsOpen(s))
        // Anywhere else in the drawer.
        open()
        onNode(hasText(s.appName)).performClick()
        settleUi()
        assertTrue(!dayIsOpen(s))
    }

    @Test
    fun whatIsTappedOutsideStillGetsItsTap() = library().run(start = drawer) {
        todaysBar(s).performClick()
        settleUi()
        onNodeWithContentDescription(s.editSidebar).performClick()
        settleUi()
        onNodeWithTag("sidebar:Week").assertIsDisplayed()
        onNodeWithText(s.done).performClick()
        settleUi()
        assertTrue(!dayIsOpen(s))
    }

    @Test
    fun partsAreHiddenAndMovedInTheDrawerItself() {
        val app = library()
        app.run(start = drawer) {
            onNodeWithContentDescription(s.editSidebar).performClick()
            settleUi()
            onNodeWithTag("sidebar:Calendar").performClick()
            settleUi()
            assertTrue(SidebarItem.Calendar !in app.settings.settings.value.sidebar.shown)
            // All notes is carried up over the week.
            onNode(hasContentDescription(s.dragToMove) and hasAnyAncestor(hasTestTag("sidebar:All")), useUnmergedTree = true).performTouchInput {
                down(center)
                repeat(8) { moveBy(Offset(0f, -10f)) }
                up()
            }
            settleUi()
            assertEquals(listOf(SidebarItem.All, SidebarItem.Week), app.settings.settings.value.sidebar.entries.take(2).map { it.item })
            onNodeWithText(s.done).performClick()
            settleUi()
            onNode(hasText(s.calendar) and hasClickAction()).assertDoesNotExist()
            val all = onNode(hasText(s.allNotes) and hasClickAction()).fetchSemanticsNode().boundsInRoot
            assertTrue(all.top < onNodeWithTag("week:calendar").fetchSemanticsNode().boundsInRoot.top)
            onNodeWithContentDescription(s.editSidebar).performClick()
            settleUi()
            onNodeWithText(s.putBack).performClick()
            settleUi()
            assertEquals(SidebarLayout.Default, app.settings.settings.value.sidebar)
        }
    }

    @Test
    fun looks() {
        val a = ArabicStrings
        library { arabic() }.run(density = 2f, start = drawer) {
            keepShot("walk-drawer-ar")
            todaysBar(a).performClick()
            keepShot("walk-drawer-day-ar")
            onNodeWithContentDescription(a.editSidebar).performClick()
            keepShot("walk-drawer-edit-ar")
        }
        library { arabic(dark = true).copy(sidebar = SidebarLayout.Default.show(SidebarItem.Week, false).show(SidebarItem.Pinned, false)) }.run(density = 2f, start = drawer) {
            keepShot("walk-drawer-mine-ar-dark")
            onNodeWithContentDescription(a.editSidebar).performClick()
            keepShot("walk-drawer-edit-ar-dark")
        }
    }
}
