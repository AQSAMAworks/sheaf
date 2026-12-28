// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import java.awt.Point
import java.awt.dnd.DropTargetDragEvent
import kotlin.test.assertTrue

/** The platform's part of a drag, which has no window here: it tells the app where the finger is, as Android does. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
internal class PlatformDrag(private val ui: ComposeUiTest) {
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
