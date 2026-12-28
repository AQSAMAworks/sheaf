// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed

/** What fingers or a pen do on paper: make a mark, rub one out, move the page, or nothing while a hand rests there. */
internal enum class InkGesture { Draw, Erase, Move, Rest }

/** Paper that [inkGestures] writes on. */
internal interface InkSurface {
    /** Something touched the paper after nothing did. */
    fun touched() = Unit

    /** Forgets the mark under way. */
    fun clear()

    fun draw(at: Offset, type: PointerType, pressure: Float)

    fun erase(at: Offset)

    /** The page moves with the fingers of [event]. */
    fun move(event: PointerEvent)

    /** The gesture is over: a mark is kept, what was rubbed out goes. */
    fun finish(gesture: InkGesture)
}

/** Whether a pen was ever used here. From then on fingers only move the page. */
internal class PenSeen {
    var seen = false
}

private val PointerType.isPen get() = this == PointerType.Stylus || this == PointerType.Eraser

/**
 * One finger, a pen or the mouse writes; a second finger makes it a move after all. A hand resting beside a pen changes
 * nothing: a pen that comes down after it writes, and so does the next stroke while the hand stays. A mark the system
 * takes for a gesture of its own is not kept.
 */
internal suspend fun PointerInputScope.inkGestures(pen: PenSeen, surface: InkSurface) = awaitEachGesture {
    var gesture = InkGesture.Rest

    fun mark(at: Offset, type: PointerType, pressure: Float) = when (gesture) {
        InkGesture.Draw -> surface.draw(at, type, pressure)
        InkGesture.Erase -> surface.erase(at)
        else -> Unit
    }

    val down = awaitFirstDown(requireUnconsumed = false)
    fun kindOf(change: PointerInputChange) = when {
        change.type == PointerType.Touch && pen.seen && InkChoice.tool.marks -> InkGesture.Move
        change.type == PointerType.Eraser || InkChoice.tool == DrawTool.Eraser -> InkGesture.Erase
        else -> InkGesture.Draw
    }
    surface.touched()
    surface.clear()
    if (down.type.isPen) pen.seen = true
    var lead = down.id
    var byPen = down.type.isPen
    gesture = kindOf(down)
    mark(down.position, down.type, down.pressure)
    down.consume()
    while (true) {
        val event = awaitPointerEvent()
        // Taken over by the system or by something around the paper, which lifts everything at once: nothing was meant.
        if (event.changes.all { it.changedToUpIgnoreConsumed() && it.isConsumed }) {
            surface.clear()
            return@awaitEachGesture
        }
        val joined = if (byPen) null else event.changes.firstOrNull { it.pressed && it.type.isPen }
        if (joined != null) {
            pen.seen = true
            surface.clear()
            lead = joined.id
            byPen = true
            gesture = kindOf(joined)
            mark(joined.position, joined.type, joined.pressure)
            event.changes.forEach { it.consume() }
            continue
        }
        if (byPen && event.changes.none { it.id == lead && it.pressed }) {
            surface.finish(gesture)
            gesture = InkGesture.Rest
            byPen = false
        }
        val pressed = event.changes.count { it.pressed }
        if (pressed == 0) break
        if (!byPen && pressed >= 2 && (gesture == InkGesture.Draw || gesture == InkGesture.Erase)) {
            // A second finger: this was a move all along, not a mark.
            gesture = InkGesture.Move
            surface.clear()
        }
        if (gesture == InkGesture.Move) {
            surface.move(event)
        } else {
            event.changes.firstOrNull { it.id == lead }?.let { change ->
                for (h in change.historical) mark(h.position, change.type, change.pressure)
                mark(change.position, change.type, change.pressure)
            }
        }
        event.changes.forEach { it.consume() }
    }
    if (gesture != InkGesture.Rest) surface.finish(gesture)
}
