// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.pinchKept
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What touches of the map lead to. All of them say what they want of [state]; none is drawn here. */
internal class MapTouch(
    val state: NoteMapState,
    val scope: CoroutineScope,
    val edges: List<EdgeName>,
    /** Zooming in on a note enters it. Beside a note's own pane it only brings it nearer. */
    val enters: Boolean,
    val onChoose: (sheet: Int) -> Unit,
    val onOpen: (sheet: Int) -> Unit,
    /** The zoom at which letting go enters the note was reached, or left again. */
    val onThreshold: () -> Unit,
) {
    private var tappedAt = 0L

    /** A tap at [at], in pixels: on a name at the edge, a sheet, an island, or on nothing. */
    fun tap(at: Offset, time: Long, density: Float) {
        val x = at.x / density
        val y = at.y / density
        edges.firstOrNull { it.at.inflate(4 * density).contains(at) }?.let { edge ->
            state.near.getOrNull(edge.index)?.let { onChoose(it.sheet) }
            return
        }
        val sheet = state.sheetAt(x, y)
        if (sheet != null) {
            if (sheet == state.chosenSheet && time - tappedAt < DOUBLE_TAP_MS) return onOpen(sheet)
            tappedAt = time
            return onChoose(sheet)
        }
        if (state.chosen != null || state.choosing) {
            state.choosing = false
            state.forget()
            return
        }
        // From afar an island is a place to go to; from near it is only the ground the sheets lie on.
        val island = state.islandAt(x, y) ?: return
        if (state.camera.scale < ISLAND_FROM) go(island)
    }

    fun go(island: Int) {
        val bounds = state.map.bounds(state.map.islands[island].sheets) ?: return
        scope.launch { state.fly(state.window.fit(bounds, most = 0.8f, least = state.home.scale)) }
    }

    /** What a zoom comes to once nobody holds it: into the note, back to the whole map, or simply there. */
    fun settle() {
        val entered = state.entering?.let(state.map::find)
        state.entering = null
        when {
            entered != null -> onOpen(entered)
            state.camera.scale < state.home.scale -> scope.launch { state.flyHome(300) }
        }
    }

    /** Marks the note in the middle as the one about to be entered, while the zoom is near enough. */
    fun near() {
        if (!enters) return
        val next = if (state.camera.scale >= state.window.enterScale) state.middleSheet()?.let { state.map.sheets[it].note.id } else null
        if ((next == null) != (state.entering == null)) onThreshold()
        state.entering = next
    }

    /** By a key: [event] moves over the map, zooms it, or goes from one note to the next in its direction. */
    fun key(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val chosen = state.chosenSheet
        when (event.key) {
            Key.DirectionLeft -> toward(-1f, 0f)
            Key.DirectionRight -> toward(1f, 0f)
            Key.DirectionUp -> toward(0f, -1f)
            Key.DirectionDown -> toward(0f, 1f)
            Key.Plus, Key.Equals, Key.NumPadAdd -> zoomBy(1.3f)
            Key.Minus, Key.NumPadSubtract -> zoomBy(1 / 1.3f)
            Key.Zero, Key.MoveHome -> scope.launch { state.flyHome() }
            Key.Enter, Key.NumPadEnter -> if (chosen != null) onOpen(chosen) else return false
            else -> return false
        }
        return true
    }

    private fun zoomBy(by: Float) {
        val window = state.window
        val to = window.zoom(state.camera, (window.left + window.width - window.right) / 2, (window.top + window.height - window.bottom) / 2, by, state.home.scale, state.most)
        scope.launch { state.fly(to, 200) }
    }

    /** The next note that way from the chosen one, or from the middle of the window: near, and not far off to the side. */
    private fun toward(dx: Float, dy: Float) {
        val sheets = state.map.sheets
        val from = state.chosenSheet ?: return state.middleSheet()?.let(onChoose) ?: Unit
        val next = sheets.indices.filter { it != from && state.there(it) }.mapNotNull { i ->
            val along = (sheets[i].x - sheets[from].x) * dx + (sheets[i].y - sheets[from].y) * dy
            val aside = abs((sheets[i].x - sheets[from].x) * dy) + abs((sheets[i].y - sheets[from].y) * dx)
            if (along <= 8f) null else i to along + aside * 2.2f
        }.minByOrNull { it.second }?.first ?: return
        onChoose(next)
    }

    private companion object {
        const val DOUBLE_TAP_MS = 340L

        /** Closer than this, a tap beside the sheets is on nothing. */
        const val ISLAND_FROM = 0.5f
    }
}

/** One finger moves the map, two move and zoom it, and a tap chooses. With a mouse the wheel zooms where the pointer is. */
internal fun Modifier.mapTouch(touch: MapTouch): Modifier = pointerInput(touch) { fingers(touch) }.pointerInput(touch) { mouse(touch) }

private suspend fun PointerInputScope.fingers(touch: MapTouch) {
    val state = touch.state
    awaitEachGesture {
        val first = awaitFirstDown()
        // The map stops under the finger, and stays in the hand until it is let go.
        val letGo = CompletableDeferred<Unit>()
        touch.scope.launch { state.hold { letGo.await() } }
        try {
            val speed = VelocityTracker()
            var centre = first.position
            var spread = 0f
            var fingers = 1
            var gone = Offset.Zero
            var moved = false
            var zoomed = false
            var last = first
            while (true) {
                val event = awaitPointerEvent()
                val down = event.changes.filter { it.pressed }
                if (event.changes.any { it.isConsumed }) break
                if (down.isEmpty()) {
                    letGo.complete(Unit)
                    if (!moved) {
                        touch.tap(last.position, last.uptimeMillis, density)
                    } else if (zoomed) {
                        touch.settle()
                    } else {
                        val flick = speed.calculateVelocity()
                        if (hypot(flick.x, flick.y) > viewConfiguration.minimumFlingVelocity) touch.scope.launch { state.glide(flick.x / density, flick.y / density) }
                    }
                    break
                }
                last = down.first()
                val now = down.fold(Offset.Zero) { sum, change -> sum + change.position } / down.size.toFloat()
                val wide = if (down.size > 1) down.fold(0f) { sum, change -> sum + (change.position - now).getDistance() } / down.size else 0f
                if (down.size != fingers) {
                    // Another finger came or went: what counts begins again from here.
                    if (down.size > 1) moved = true
                    fingers = down.size
                    centre = now
                    spread = wide
                    speed.resetTracking()
                    continue
                }
                gone += now - centre
                if (!moved && gone.getDistance() > viewConfiguration.touchSlop) moved = true
                if (moved) {
                    val by = if (wide > 0f && spread > 0f) wide / spread else 1f
                    var camera = state.camera
                    camera = camera.copy(x = camera.x - (now.x - centre.x) / density / camera.scale, y = camera.y - (now.y - centre.y) / density / camera.scale)
                    if (by != 1f) {
                        camera = state.window.zoom(camera, now.x / density, now.y / density, by, state.least, state.most)
                        zoomed = true
                    }
                    state.moveTo(state.held(camera))
                    if (by != 1f) touch.near()
                    down.forEach { if (it.positionChanged()) it.consume() }
                }
                centre = now
                spread = wide
                speed.addPosition(last.uptimeMillis, now)
            }
        } finally {
            letGo.complete(Unit)
        }
    }
}

private suspend fun PointerInputScope.mouse(touch: MapTouch) {
    val state = touch.state
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.first()
            when (event.type) {
                PointerEventType.Scroll -> {
                    val by = change.scrollDelta
                    val at = change.position
                    val camera = state.camera
                    val next = if (by.y != 0f) {
                        state.window.zoom(camera, at.x / density, at.y / density, 1.16f.pow(-by.y.coerceIn(-4f, 4f)), state.home.scale, state.most)
                    } else {
                        camera.copy(x = camera.x + by.x * 24f / camera.scale)
                    }
                    touch.scope.launch { state.hold { state.moveTo(if (next.scale <= state.home.scale) MapCamera.between(next, state.home, 0.5f) else state.held(next)) } }
                    change.consume()
                }
                PointerEventType.Move, PointerEventType.Enter -> if (change.type == PointerType.Mouse && !change.pressed) {
                    state.hovered = state.sheetAt(change.position.x / density, change.position.y / density)?.let { state.map.sheets[it].note.id }
                }
                PointerEventType.Exit -> state.hovered = null
                else -> Unit
            }
        }
    }
}

/** How far two fingers have to come together to have gone all the way, and from where that counts, as shares of their first distance. */
private const val PINCH_WHOLE = 0.5f
private const val PINCH_FROM = 0.08f

/** Let go beyond this, the page is on its way to the map; before it, it comes back. */
internal const val PINCH_ENOUGH = 0.38f

/**
 * Two fingers coming together on a page, which leads out of it to the map. With [first] the page's own contents don't hear of
 * the second finger at all; without it they do until it is clear what the two fingers are doing, and what has a pinch of its own
 * (`keepsPinch`) has it.
 */
fun Modifier.pinchOut(enabled: Boolean, first: Boolean, onBegin: () -> Unit, onMove: (Float) -> Unit, onEnd: (enough: Boolean) -> Unit): Modifier {
    if (!enabled) return this
    return pointerInput(first) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var from = 0f
            var progress = 0f
            var begun = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val down = event.changes.count { it.pressed }
                    if (down == 0) break
                    if (down < 2) {
                        // One finger gone: that is letting go.
                        if (begun) break
                        from = 0f
                        continue
                    }
                    if (!begun && pinchKept) {
                        from = 0f
                        continue
                    }
                    val spread = event.calculateCentroidSize()
                    if (from == 0f) from = spread
                    val closer = if (from > 40 * density) 1f - spread / from else 0f
                    if (!begun && closer > PINCH_FROM) {
                        begun = true
                        onBegin()
                    }
                    if (begun) {
                        progress = ((closer - PINCH_FROM) / PINCH_WHOLE).coerceIn(0f, 1f)
                        onMove(progress)
                    }
                    if (first || begun) event.changes.forEach { it.consume() }
                }
            } catch (gone: CancellationException) {
                progress = 0f
                throw gone
            } finally {
                if (begun) onEnd(progress > PINCH_ENOUGH)
            }
            // What is left of the touch belongs to nobody.
            while (begun && awaitPointerEvent(PointerEventPass.Initial).also { it.takeAll() }.changes.any { it.pressed }) Unit
        }
    }
}

private fun PointerEvent.takeAll() = changes.forEach { it.consume() }
