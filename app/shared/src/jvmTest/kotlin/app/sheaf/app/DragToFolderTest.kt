// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.awt.Point
import java.awt.dnd.DropTargetDragEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A note taken out of its list and into a folder, with the platform's own drag from the edge on. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class DragToFolderTest {
    /** The platform's part of a drag, which has no window here: it tells the app where the finger is, as Android does. */
    private inner class PlatformDrag(private val ui: ComposeUiTest) {
        private val node = (ui as SkikoComposeUiTest).scene.rootDragAndDropNode
        private val target = node as DragAndDropTarget

        private fun at(place: Offset): DragAndDropEvent = DragAndDropEvent::class.java.declaredConstructors.single { it.parameterCount == 4 }
            .apply { isAccessible = true }
            .newInstance(null, native(place), packed(place), null) as DragAndDropEvent

        /** The system's own event, which can't be made without a window. */
        private fun native(place: Offset): Any {
            val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
            val event = unsafe.allocateInstance(DropTargetDragEvent::class.java)
            unsafe.putObject(event, unsafe.objectFieldOffset(DropTargetDragEvent::class.java.getDeclaredField("location")), Point(place.x.toInt(), place.y.toInt()))
            return event
        }

        private fun packed(place: Offset): Long = (place.x.toRawBits().toLong() shl 32) or (place.y.toRawBits().toLong() and 0xffffffffL)

        fun begin(place: Offset) {
            // Only what is on the page now is ever told of this drag.
            assertTrue(node.javaClass.getMethod("acceptDragAndDropTransfer", DragAndDropEvent::class.java).invoke(node, at(place)) as Boolean)
            target.onStarted(at(place))
            target.onEntered(at(place))
            move(place)
        }

        fun move(place: Offset) {
            target.onMoved(at(place))
            ui.settleUi()
        }

        /** The finger goes on trembling where it is, as fingers do, for [millis]. */
        fun stay(place: Offset, millis: Long) {
            for (i in 1..millis / 50) {
                target.onMoved(at(place + Offset((i % 2).toFloat(), 0f)))
                ui.mainClock.advanceTimeBy(50)
            }
            ui.settleUi()
        }

        fun drop(place: Offset): Boolean = target.onDrop(at(place)).also {
            target.onEnded(at(place))
            ui.settleUi()
        }
    }

    private class Phone(val app: AppHarness, val note: NoteId, val s: SheafStrings) {
        val rtl get() = s.rightToLeft

        /** A place this far in from the edge the folders are behind. */
        fun inFrom(edge: Float, y: Float) = Offset(if (rtl) 390 - edge else edge, y)
        fun folder() = runBlocking { app.notes.notes.first() }.first { it.id == note }.folder
    }

    private fun onPhones(block: ComposeUiTest.(Phone, PlatformDrag) -> Unit) {
        for (s in listOf(EnglishStrings, ArabicStrings)) {
            val app = AppHarness { copy(defaultView = LibraryLayout.Gallery).let { if (s.rightToLeft) it.arabic() else it } }
            runBlocking { app.notes.createFolder("Work", null) }
            repeat(3) { app.note("# Other $it\n\nWords") }
            val note = app.note("# Letter\n\nWords")
            val phone = Phone(app, note, s)
            app.run {
                val card = onNode(hasText("Letter", substring = true)).fetchSemanticsNode().boundsInRoot
                onRoot().performTouchInput {
                    down(card.center)
                    advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                    for (i in 1..12) moveBy(Offset(if (phone.rtl) 6f else -6f, 0f), delayMillis = 20)
                }
                settleUi()
                val drag = PlatformDrag(this)
                drag.begin(phone.inFrom(40f, card.center.y))
                onRoot().performTouchInput { cancel() }
                mainClock.advanceTimeBy(600)
                settleUi()
                block(phone, drag)
            }
        }
    }

    private fun ComposeUiTest.work(): Offset =
        onAllNodes(hasText("Work"), useUnmergedTree = true).fetchSemanticsNodes().minBy { it.positionInRoot.y }.let { it.positionInRoot + Offset(it.size.width / 2f, it.size.height / 2f) }

    /** Whether the drawer lies open, by where the page's note is: on the screen, or pushed off it. */
    private fun ComposeUiTest.open(): Boolean =
        onAllNodes(hasText("Letter"), useUnmergedTree = true).fetchSemanticsNodes().map { it.positionInRoot.x + it.size.width / 2f }.none { it in 0f..390f }

    /** Another finger taps the page that was pushed aside. */
    private fun ComposeUiTest.shut(phone: Phone) = onRoot().performTouchInput {
        down(1, phone.inFrom(380f, 500f))
        advanceEventTime(50)
        up(1)
    }

    @Test
    fun aNoteGoesIntoAFolderInTheDrawer() = onPhones { phone, drag ->
        assertTrue(open(), "the edge opens the drawer")
        drag.move(work())
        assertTrue(drag.drop(work()))
        assertEquals("Work", runBlocking { phone.app.notes.folders.first() }.first { it.id == phone.folder() }.name)
        assertFalse(open())
    }

    @Test
    fun takenBackOverThePageTheDrawerShutsAndOpensAgain() = onPhones { phone, drag ->
        assertTrue(open())
        val y = work().y
        // Held still over the folders, it stays as it is.
        drag.stay(phone.inFrom(120f, y), 1000)
        assertTrue(open())
        repeat(2) {
            if (it == 0) {
                // Before it shuts, the page lights up.
                mainClock.autoAdvance = false
                drag.stay(phone.inFrom(365f, y), 250)
                keepShot("drag-back-${if (phone.rtl) "ar" else "en"}")
                mainClock.autoAdvance = true
            }
            drag.stay(phone.inFrom(365f, y), 1000)
            assertFalse(open(), "over the page")
            drag.stay(phone.inFrom(300f, y), 600)
            assertFalse(open(), "and it stays shut there")
            drag.stay(phone.inFrom(50f, y), 700)
            assertTrue(open(), "back at the edge")
        }
        assertTrue(drag.drop(work()))
        assertFalse(phone.folder() == null)
    }

    /** The tab at the edge, which says where the folders are. */
    private fun ComposeUiTest.tab(s: SheafStrings) =
        onNode(hasText(s.folders) and SemanticsMatcher("not the drawer's heading") { SemanticsProperties.Heading !in it.config }).fetchSemanticsNode().boundsInRoot

    /** Out of the drawer again, as often as someone likes, the tab still comes to meet the note and stays beside the finger. */
    @Test
    fun theTabComesToMeetTheNoteEveryTime() = onPhones { phone, drag ->
        repeat(3) {
            drag.stay(phone.inFrom(365f, 300f), 1000)
            assertFalse(open())
            drag.stay(phone.inFrom(280f, 300f), 600)
            val far = tab(phone.s)
            assertEquals(300f, far.center.y, 40f, "beside the finger")
            drag.stay(phone.inFrom(130f, 520f), 600)
            assertFalse(open())
            val near = tab(phone.s)
            keepShot("drag-again-${if (phone.rtl) "ar" else "en"}")
            assertEquals(520f, near.center.y, 40f, "and going with it")
            assertTrue(near.height > far.height * 1.04f, "it grows: ${far.height} to ${near.height}")
            drag.stay(phone.inFrom(50f, 520f), 700)
            assertTrue(open())
        }
    }

    @Test
    fun allThatArePickedGoIntoAFolderTogether() {
        val s = EnglishStrings
        for (layout in LibraryLayout.entries) {
            val app = AppHarness { copy(defaultView = layout) }
            runBlocking { app.notes.createFolder("Work", null) }
            listOf("Aaa", "Bbb", "Ccc", "Ddd").forEach { app.note("# $it\n\nWords") }
            app.run {
                fun card(title: String) = onNode(hasText(title, substring = true)).fetchSemanticsNode().boundsInRoot
                onRoot().performTouchInput { longClick(card("Bbb").center) }
                settleUi()
                onRoot().performTouchInput { click(card("Ccc").center) }
                settleUi()
                onNodeWithText(s.selectedCount(2)).assertIsDisplayed()
                val from = card("Bbb").center
                onRoot().performTouchInput {
                    down(from)
                    moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 100)
                }
                settleUi()
                // Held, it is still one of those picked.
                onNodeWithText(s.selectedCount(2)).assertIsDisplayed()
                onRoot().performTouchInput { repeat(8) { moveBy(Offset(-6f, 4f), delayMillis = 20) } }
                val drag = PlatformDrag(this)
                drag.begin(Offset(40f, from.y))
                onRoot().performTouchInput { cancel() }
                drag.stay(Offset(41f, from.y), 900)
                drag.move(work())
                assertTrue(drag.drop(work()))
                val work = runBlocking { app.notes.folders.first() }.single().id
                assertEquals(setOf("Bbb", "Ccc"), app.all().filter { it.folder == work }.map { it.title }.toSet(), "$layout")
                onNodeWithText(s.selectedCount(2)).assertDoesNotExist()
            }
        }
    }

    @Test
    fun shutByAnotherFingerItOpensAgain() = onPhones { phone, drag ->
        assertTrue(open())
        val y = work().y
        shut(phone)
        settleUi()
        assertFalse(open())
        drag.stay(phone.inFrom(200f, y), 600)
        assertFalse(open())
        drag.stay(phone.inFrom(50f, y), 700)
        assertTrue(open())
        // The same without ever leaving the edge.
        drag.stay(phone.inFrom(50f, y), 100)
        shut(phone)
        drag.stay(phone.inFrom(50f, y), 1500)
        assertTrue(open())
    }
}
