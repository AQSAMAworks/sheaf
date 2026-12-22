// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.scene.ComposeScenePointer
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a hand and a pen do on paper together. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class InkGesturesTest {
    private val log = ArrayList<String>()
    private val paper = object : InkSurface {
        private var points = ArrayList<Int>()

        override fun clear() {
            points = ArrayList()
        }

        override fun draw(at: Offset, type: PointerType, pressure: Float) {
            points += at.x.toInt()
        }

        override fun erase(at: Offset) {
            points += at.x.toInt()
        }

        override fun move(event: PointerEvent) = Unit

        override fun finish(gesture: InkGesture) {
            log += "$gesture ${if (gesture == InkGesture.Move) "" else points}".trim()
        }
    }
    private var taken = false
    private val scene = ImageComposeScene(200, 200) {
        Box(
            Modifier.fillMaxSize()
                // As the system's Back does: every finger goes up at once, already used by someone else.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (taken) event.changes.forEach { it.consume() }
                        }
                    }
                }
                .pointerInput(Unit) { inkGestures(PenSeen(), paper) },
        )
    }

    private class At(val id: Long, val x: Int, val pen: Boolean = false, val down: Boolean = true)

    private fun send(type: PointerEventType, vararg at: At) {
        scene.sendPointerEvent(
            type,
            at.map { ComposeScenePointer(PointerId(it.id), Offset(it.x.toFloat(), 50f), it.down, if (it.pen) PointerType.Stylus else PointerType.Touch) },
        )
        scene.render()
    }

    @Test
    fun aHandBesideThePenChangesNothing() {
        scene.render()
        // The hand comes down during a stroke, stays for the next one, and moves a little.
        send(PointerEventType.Press, At(1, 10, pen = true))
        send(PointerEventType.Press, At(1, 10, pen = true), At(2, 150))
        send(PointerEventType.Move, At(1, 20, pen = true), At(2, 151))
        send(PointerEventType.Release, At(1, 20, pen = true, down = false), At(2, 151))
        send(PointerEventType.Move, At(2, 155))
        send(PointerEventType.Press, At(3, 30, pen = true), At(2, 155))
        send(PointerEventType.Move, At(3, 40, pen = true), At(2, 156))
        send(PointerEventType.Release, At(3, 40, pen = true, down = false), At(2, 156))
        send(PointerEventType.Release, At(2, 156, down = false))
        assertEquals(listOf("Draw [10, 10, 20]", "Draw [30, 40]"), log)
        // Once a pen was used, a finger only moves the page.
        log.clear()
        send(PointerEventType.Press, At(4, 60))
        send(PointerEventType.Move, At(4, 70))
        send(PointerEventType.Release, At(4, 70, down = false))
        assertEquals(listOf("Move"), log)
    }

    @Test
    fun aFingerDrawsUntilASecondOneJoins() {
        scene.render()
        send(PointerEventType.Press, At(1, 10))
        send(PointerEventType.Move, At(1, 20))
        send(PointerEventType.Release, At(1, 20, down = false))
        send(PointerEventType.Press, At(2, 10))
        send(PointerEventType.Press, At(2, 10), At(3, 90))
        send(PointerEventType.Release, At(2, 10, down = false), At(3, 90))
        send(PointerEventType.Release, At(3, 90, down = false))
        assertEquals(listOf("Draw [10, 20]", "Move"), log)
    }

    @Test
    fun aMarkTheSystemTakesOverIsNotKept() {
        scene.render()
        send(PointerEventType.Press, At(1, 2))
        send(PointerEventType.Move, At(1, 8))
        taken = true
        send(PointerEventType.Release, At(1, 8, down = false))
        taken = false
        assertEquals(emptyList(), log)
        send(PointerEventType.Press, At(2, 30))
        send(PointerEventType.Move, At(2, 40))
        send(PointerEventType.Release, At(2, 40, down = false))
        assertEquals(listOf("Draw [30, 40]"), log)
    }
}
