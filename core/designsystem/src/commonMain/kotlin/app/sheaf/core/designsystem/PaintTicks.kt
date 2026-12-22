// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.toSize

/**
 * Boxes ticked by sliding over them. The first box sets what the slide does (ticks, or unticks), every box between it
 * and the finger follows, and going back lets go of the ones left behind. Nothing is changed until the finger lifts:
 * draw a box with [shown] meanwhile. A slide the system takes away changes nothing.
 *
 * [Modifier.paintBox] marks each box and [Modifier.paintTicks] the checklist around them, lazy or not: the boxes on
 * screen say where they are, so nothing here counts rows.
 */
@Stable
class PaintTicksState<K : Any> {
    private val boxes = HashMap<K, LayoutCoordinates>()
    private var first: K? = null

    /** The boxes under the slide so far, from the first one on. */
    var painted by mutableStateOf<List<K>>(emptyList())
        private set

    /** Whether the slide ticks or unticks. */
    var ticking by mutableStateOf(true)
        private set

    /** How [key]'s box looks now, when it is otherwise [done]. */
    fun shown(key: K, done: Boolean): Boolean = if (key in painted) ticking else done

    internal fun place(key: K, at: LayoutCoordinates) {
        boxes[key] = at
    }

    internal fun remove(key: K) {
        boxes.remove(key)
    }

    /** Every box on screen with its place, from the top down. */
    internal fun rows(): List<Pair<K, Rect>> = boxes.mapNotNull { (key, at) ->
        if (at.isAttached) key to Rect(at.positionInRoot(), at.size.toSize()) else null
    }.sortedBy { it.second.top }

    internal fun start(key: K, done: Boolean) {
        first = key
        ticking = !done
        painted = listOf(key)
    }

    /** Moves the slide's end to [y] in [rows]; true when that took in a box or let one go. */
    internal fun slideTo(y: Float, rows: List<Pair<K, Rect>>): Boolean {
        val from = rows.indexOfFirst { it.first == first }
        if (from < 0) return false
        val now = paintSpan(from, y, rows.map { it.second })
        val keys = now.map { rows[it].first }
        if (keys == painted) return false
        painted = keys
        return true
    }

    internal fun end(): List<K> = painted.also {
        painted = emptyList()
        first = null
    }
}

/**
 * The rows a slide covers that began on row [from] and is now at [y], from the first to the last: a row joins once the
 * finger is over it, and one passed between two reports of a fast finger is in as well. [rows] go from the top down.
 */
internal fun paintSpan(from: Int, y: Float, rows: List<Rect>): IntProgression = when {
    y >= rows[from].bottom -> from..(rows.indexOfLast { it.top <= y }).coerceAtLeast(from)
    y < rows[from].top -> from downTo (rows.indexOfFirst { it.bottom > y }.takeIf { it >= 0 } ?: from).coerceAtMost(from)
    else -> from..from
}

/**
 * Whether a finger that has just moved far enough to be dragging means to paint: it rested on the box a moment first.
 * A flick that happens to start on a box is on its way before that, and scrolls the list as it would anywhere else.
 */
internal fun meansToPaint(heldMillis: Long, mouse: Boolean): Boolean = mouse || heldMillis >= PAINT_REST_MS

private const val PAINT_REST_MS = 90L

@Composable
fun <K : Any> rememberPaintTicks(): PaintTicksState<K> = remember { PaintTicksState() }

/** A box a slide can tick. Put it on the box itself, not on its line: only the box starts a slide. */
@Composable
fun <K : Any> Modifier.paintBox(state: PaintTicksState<K>?, key: K): Modifier {
    if (state == null) return this
    DisposableEffect(state, key) { onDispose { state.remove(key) } }
    return onGloballyPositioned { state.place(key, it) }
}

/**
 * Lets a finger slide over the boxes inside, up or down, to set them all; see [PaintTicksState]. [isDone] says how a
 * box is now. [onPainted] gets the boxes to change, in the order of the slide, all at once as the finger lifts: make
 * that one step to undo. A tick is felt for each box. Taps, keys and screen readers go past it to the boxes, and so
 * does a scroll: it starts only on a box, and only when the finger rested there before it moved. With [holdIsTaken] a
 * long press means something else here (lifting the note), so a finger that rested that long is left to it.
 */
@Composable
fun <K : Any> Modifier.paintTicks(
    state: PaintTicksState<K>?,
    isDone: (K) -> Boolean,
    holdIsTaken: Boolean = false,
    onPainted: (List<K>, Boolean) -> Unit,
): Modifier {
    if (state == null) return this
    val done by rememberUpdatedState(isDone)
    val paint by rememberUpdatedState(onPainted)
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)
    val origin = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return this
        .onGloballyPositioned { origin[0] = it }
        .pointerInput(state, holdIsTaken) {
            fun toRoot(at: Offset) = origin[0]?.takeIf { it.isAttached }?.localToRoot(at) ?: at
            val spare = PAINT_SPARE_DP * density
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val at = toRoot(down.position)
                val key = state.rows().firstOrNull { (_, box) -> box.inflate(spare).contains(at) }?.first ?: return@awaitEachGesture
                var painting: Boolean? = null
                val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                    if (painting == null) {
                        val held = change.uptimeMillis - down.uptimeMillis
                        painting = meansToPaint(held, change.type == PointerType.Mouse) && !(holdIsTaken && held >= viewConfiguration.longPressTimeoutMillis)
                        if (painting == true) change.consume()
                    }
                }
                if (drag == null || painting != true) return@awaitEachGesture
                state.start(key, done(key))
                haptics.tick()
                var lifted = false
                try {
                    var change: PointerInputChange = drag
                    while (true) {
                        if (state.slideTo(toRoot(change.position).y, state.rows())) haptics.tick()
                        change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val up = change.changedToUpIgnoreConsumed()
                        change.consume()
                        if (up) {
                            lifted = true
                            break
                        }
                    }
                } finally {
                    val to = state.ticking
                    val keys = state.end()
                    if (lifted) keys.filter { done(it) != to }.takeIf { it.isNotEmpty() }?.let { paint(it, to) }
                }
            }
        }
}

/** How far outside a box a finger still starts on it: a 24dp box is a 48dp target. */
private const val PAINT_SPARE_DP = 12f
