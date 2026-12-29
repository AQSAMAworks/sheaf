// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.FolderId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals

/** Rows that follow a finger: a note's swipe, and folders put in order. */
@OptIn(ExperimentalTestApi::class)
class DragRowsTest {
    private val s = EnglishStrings

    /** Where [text] is. A drawer that is shut isn't laid anywhere, and what is in it only remembers where it was. */
    private fun ComposeUiTest.bounds(text: String): Rect =
        onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.single { it.width > 0f }

    private fun ComposeUiTest.root() = onAllNodes(isRoot()).onFirst()

    @Test
    fun aSwipeLetGoTooSoonGoesBack() {
        for (language in listOf(AppLanguage.English, AppLanguage.Arabic)) for (way in listOf(1f, -1f)) {
            val app = AppHarness { copy(language = language) }
            app.note("# Letter\n\nWords")
            app.run {
                val before = bounds("Letter")
                // The finger is still moving as it lets go, so its last step and the end come together.
                root().performTouchInput {
                    down(before.center)
                    repeat(8) { moveBy(Offset(way * 10f, 0f)) }
                    updatePointerBy(0, Offset(way * 10f, 0f))
                    up()
                }
                settleUi()
                assertEquals(before, bounds("Letter"), "$language $way")
                assertEquals(1, app.all().count { !it.pinned && !it.trashed })
            }
        }
    }

    private fun folders(vararg names: String) = AppHarness().also { app -> runBlocking { names.forEach { app.notes.createFolder(it, null) } } }

    private fun AppHarness.names(parent: FolderId? = null) = runBlocking { notes.folders.first() }.filter { it.parent == parent }.map { it.name }

    private fun ComposeUiTest.handle(name: String): Rect {
        val row = bounds(name)
        return onAllNodes(hasContentDescription(s.reorderFolder), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.minBy { abs(it.center.y - row.center.y) }
    }

    /** Holds what is at [from], if [hold], and carries it down by [dy] without letting go. */
    private fun ComposeUiTest.carry(from: Offset, dy: Float, hold: Boolean) {
        root().performTouchInput { down(from) }
        if (hold) mainClock.advanceTimeBy(700)
        root().performTouchInput { repeat(20) { moveBy(Offset(0f, dy / 20)) } }
        settleUi()
    }

    private fun ComposeUiTest.carryOn(dy: Float) {
        root().performTouchInput { repeat(10) { moveBy(Offset(0f, dy / 10)) } }
        settleUi()
    }

    private fun ComposeUiTest.letGo() {
        root().performTouchInput { up() }
        settleUi()
    }

    private fun ComposeUiTest.manage() {
        onNodeWithContentDescription(s.manageFolders).performClick()
        settleUi()
    }

    @Test
    fun aFolderIsPutInOrderByItsHandleWhichStaysOnItsRow() {
        val app = folders("Work", "Home", "Trips")
        app.run(start = ShellStart(drawerOpen = true)) {
            manage()
            val grip = handle("Work").center.y - bounds("Work").center.y
            val step = bounds("Home").center.y - bounds("Work").center.y
            // Past the last row, where there is nothing under the finger.
            carry(handle("Work").center, step * 4, hold = false)
            assertEquals(grip, handle("Work").center.y - bounds("Work").center.y, 2f, "the handle goes with its row")
            keepShot("folders-carried")
            letGo()
            assertEquals(listOf("Home", "Trips", "Work"), app.names())
            // And back over the first.
            carry(handle("Work").center, -step * 4, hold = false)
            letGo()
            assertEquals(listOf("Work", "Home", "Trips"), app.names())
            // By the row itself, onto another: inside it.
            carry(bounds("Trips").center, -step, hold = true)
            letGo()
            assertEquals(listOf("Work", "Home"), app.names())
        }
    }

    @Test
    fun aFolderIsPutInOrderInTheDrawer() {
        val app = folders("Work", "Home", "Trips")
        app.run(start = ShellStart(drawerOpen = true)) {
            val step = bounds("Home").center.y - bounds("Work").center.y
            carry(bounds("Work").center, step * 2.4f, hold = true)
            keepShot("folders-drawer-carried")
            letGo()
            assertEquals(listOf("Home", "Trips", "Work"), app.names())
        }
    }

    /** The others move out of the way while the finger is still down, and stay where they are once it lifts. */
    @Test
    fun theOtherFoldersMakeRoomForTheOneCarried() {
        for (language in listOf(AppLanguage.English, AppLanguage.Arabic)) for (managed in listOf(true, false)) {
            val s = if (language == AppLanguage.Arabic) ArabicStrings else EnglishStrings
            val app = AppHarness { copy(language = language) }
            runBlocking { listOf("Work", "Home", "Trips", "Books").forEach { app.notes.createFolder(it, null) } }
            app.run(start = ShellStart(drawerOpen = true)) {
                if (managed) {
                    onNodeWithContentDescription(s.manageFolders).performClick()
                    settleUi()
                }
                val at = listOf("Work", "Home", "Trips", "Books").map { bounds(it).center.y }
                val step = at[1] - at[0]
                carry(bounds("Work").center, step * 1.95f, hold = true)
                // The place it would take is under it, and only the rows it passed have moved.
                assertEquals(at[0], bounds("Home").center.y, 2f)
                carryOn(step * 0.4f)
                assertEquals(listOf(at[0], at[1], at[3]), listOf("Home", "Trips", "Books").map { bounds(it).center.y }.map { y -> at.minBy { abs(it - y) } })
                keepShot("folders-room-${if (managed) "manage" else "drawer"}-${language.name.lowercase()}")
                letGo()
                assertEquals(listOf("Home", "Trips", "Work", "Books"), app.names())
                listOf("Home", "Trips", "Work", "Books").forEachIndexed { i, name -> assertEquals(at[i], bounds(name).center.y, 1f, name) }
                // Over the middle of a row it goes inside that one, and says so.
                carry(bounds("Books").center, -step * 1.05f, hold = true)
                onNode(hasText("Work › Books"), useUnmergedTree = true).assertExists()
                keepShot("folders-inside-${if (managed) "manage" else "drawer"}-${language.name.lowercase()}")
                letGo()
                assertEquals(listOf("Home", "Trips", "Work"), app.names())
                // Let go where it was, nothing moves.
                val before = bounds("Trips")
                carry(before.center, step * 0.2f, hold = true)
                letGo()
                assertEquals(before, bounds("Trips"))
            }
        }
    }

    /** A folder takes the ones inside it along, and one dropped under an open folder's name goes first inside. */
    @Test
    fun aFolderTakesItsOwnAlong() {
        val app = folders("Work", "Home", "Trips")
        val work = runBlocking { app.notes.folders.first() }.first { it.name == "Work" }.id
        runBlocking { listOf("Plans", "Bills").forEach { app.notes.createFolder(it, work) } }
        app.run(start = ShellStart(drawerOpen = true)) {
            manage()
            val inside = bounds("Plans").center.y - bounds("Work").center.y
            carry(handle("Work").center, inside * 3.8f, hold = false)
            assertEquals(inside, bounds("Plans").center.y - bounds("Work").center.y, 4f)
            keepShot("folders-branch")
            letGo()
            assertEquals(listOf("Home", "Work", "Trips"), app.names())
            assertEquals(listOf("Plans", "Bills"), app.names(work))
            carry(handle("Trips").center, -inside * 2.6f, hold = false)
            keepShot("folders-first-inside")
            letGo()
            assertEquals(listOf("Trips", "Plans", "Bills"), app.names(work))
        }
    }

    /** With more folders than fit, one held near the foot of the page scrolls it. */
    @Test
    fun aLongTreeScrollsUnderTheFinger() {
        val names = List(24) { "Folder ${'a' + it}" }
        val app = folders(*names.toTypedArray())
        app.run(start = ShellStart(drawerOpen = true)) {
            manage()
            val from = handle(names[1]).center
            val foot = root().fetchSemanticsNode().boundsInRoot.bottom - 20f
            carry(from, foot - from.y, hold = false)
            mainClock.advanceTimeBy(6000)
            settleUi()
            carryOn(40f)
            letGo()
            assertEquals(names[1], app.names().last())
        }
    }
}
