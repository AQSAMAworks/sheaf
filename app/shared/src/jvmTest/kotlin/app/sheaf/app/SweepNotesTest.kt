// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.LibraryLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Several notes picked by holding one and moving on over the others. */
@OptIn(ExperimentalTestApi::class)
class SweepNotesTest {
    private val s = EnglishStrings

    private fun library(titles: List<String>, change: AppSettings.() -> AppSettings = { this }) = AppHarness(change = change).also { app ->
        titles.reversed().forEach {
            app.note("# $it\n\nWords about it")
            Thread.sleep(2)
        }
    }

    /** Pins them one after another, each in a millisecond of its own: those of the same one would come in another order. */
    private fun AppHarness.pinAll() = all().forEach {
        runBlocking { notes.setPinned(it.id, true) }
        Thread.sleep(2)
    }

    private fun ComposeUiTest.placeOf(title: String) = onAllNodes(hasText(title, substring = true)).fetchSemanticsNodes().first { it.boundsInRoot.left >= 0f }.boundsInRoot

    private fun ComposeUiTest.picked(count: Int) = onNodeWithText(s.selectedCount(count)).assertExists()

    private fun ComposeUiTest.holdOn(at: Offset) {
        onRoot().performTouchInput {
            down(at)
            moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 100)
        }
        settleUi()
    }

    private fun ComposeUiTest.moveOn(to: Offset) {
        onRoot().performTouchInput { for (i in 1..6) moveTo(currentPosition()!! + (to - currentPosition()!!) * (i / 6f), delayMillis = 20) }
        settleUi()
    }

    private fun ComposeUiTest.letGo() {
        onRoot().performTouchInput { up() }
        settleUi()
    }

    @Test
    fun aHeldFingerPicksWhatItGoesOverAndLetsGoOfItOnTheWayBack() {
        for (layout in LibraryLayout.entries) {
            val app = library(listOf("Aaa", "Bbb", "Ccc", "Ddd", "Eee", "Fff")) { copy(defaultView = layout) }
            app.run {
                onRoot().performTouchInput { longClick(placeOf("Aaa").center) }
                settleUi()
                picked(1)
                holdOn(placeOf("Ccc").center)
                picked(2)
                moveOn(placeOf("Eee").center)
                picked(4)
                keepShot("sweep-${layout.name.lowercase()}")
                moveOn(placeOf("Ddd").center)
                picked(3)
                // Back past where it began, on the other side of it.
                moveOn(placeOf("Bbb").center)
                picked(3)
                letGo()
                picked(3)
                // Nothing was carried anywhere.
                assertEquals(app.all().map { it.title }.sorted(), listOf("Aaa", "Bbb", "Ccc", "Ddd", "Eee", "Fff"))
            }
        }
    }

    @Test
    fun heldAtTheFootOfTheListItScrollsAndGoesOnPicking() {
        library((1..40).map { "Note number $it." }) { copy(defaultView = LibraryLayout.List) }.run {
            onRoot().performTouchInput { longClick(placeOf("number 1.").center) }
            settleUi()
            holdOn(placeOf("number 3.").center)
            onRoot().performTouchInput { moveTo(Offset(200f, 830f), delayMillis = 50) }
            mainClock.advanceTimeBy(8000)
            settleUi()
            letGo()
            picked(39)
        }
    }

    @Test
    fun thePinnedRowIsSweptSideways() {
        val titles = listOf("Aaa", "Bbb", "Ccc", "Ddd", "Eee", "Fff")
        val app = library(titles)
        app.pinAll()
        app.run {
            // The one pinned last comes first.
            val y = placeOf("Fff").center.y
            onRoot().performTouchInput { longClick(placeOf("Fff").center) }
            settleUi()

            holdOn(placeOf("Eee").center)

            picked(2)
            // At its end it goes on by itself, to the last of them.
            onRoot().performTouchInput { moveTo(Offset(386f, y), delayMillis = 50) }
            mainClock.advanceTimeBy(5000)
            settleUi()
            keepShot("sweep-pinned")
            letGo()
            picked(6)
        }
    }

    @Test
    fun holdingACardAtTheEdgePicksOnlyIt() {
        val app = library(listOf("Aaa", "Bbb", "Ccc", "Ddd", "Eee", "Fff"))
        app.pinAll()
        app.run {
            onRoot().performTouchInput { longClick(placeOf("Fff").center) }
            settleUi()
            // The third peeks in at the edge, where a finger that moves would scroll on.
            holdOn(Offset(375f, placeOf("Ddd").center.y))
            mainClock.advanceTimeBy(2000)
            settleUi()
            picked(2)
            letGo()
            picked(2)
        }
    }

    @Test
    fun beforeAnythingIsPickedAHoldStillCarriesOneNote() {
        val app = library(listOf("Aaa", "Bbb", "Ccc", "Ddd")) { copy(defaultView = LibraryLayout.List) }
        app.run {
            val from = placeOf("Aaa").center
            holdOn(from)
            moveOn(placeOf("Ccc").center)
            letGo()
            assertTrue(placeOf("Aaa").top > placeOf("Bbb").top)
            onNodeWithText(s.selectedCount(1)).assertDoesNotExist()
        }
    }
}
