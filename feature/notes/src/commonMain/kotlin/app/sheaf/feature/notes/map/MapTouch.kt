// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.hold
import app.sheaf.core.designsystem.pinchKept
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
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
    /** Zooming in on a note enters it. Beside a note's own pane it only brings it nearer. */
    val enters: Boolean,
    val onChoose: (NoteId) -> Unit,
    val onOpen: (NoteId) -> Unit,
    /** A sheet was carried to an island: its note goes into that folder, or out of the one it was in. */
    val onMove: (NoteId, FolderId?) -> Unit,
    val haptics: HapticFeedback,
) {
    private var tappedAt = 0L

    private var tapped = Offset.Zero

    /** A tap at [at], in pixels: on a sheet, an island, or on nothing. A sheet is chosen first, and a tap on the chosen one opens it. */
    fun tap(at: Offset, time: Long, density: Float) {
        val x = at.x / density
        val y = at.y / density
        // The second of two quick taps is on what the first one chose, though the map is moving it from under the finger.
        val again = time - tappedAt < DOUBLE_TAP_MS && (at - tapped).getDistance() < 48 * density
        tappedAt = time
        tapped = at
        if (state.joining != null) {
            // From afar only a sheet with its name on can be meant; anywhere else on an island goes there.
            val far = state.camera.scale < ISLAND_FROM
            val other = state.sheetAt(x, y, density)?.takeIf { sheet -> !far || state.papers.any { it.note == id(sheet) } }
            if (other != null) onChoose(id(other)) else if (far) state.groundAt(x, y)?.let(::go)
            return
        }
        val sheet = if (again) state.chosenSheet ?: state.sheetAt(x, y, density) else state.sheetAt(x, y, density)
        if (sheet != null) return if (sheet == state.chosenSheet && (again || state.chosenInSight)) onOpen(id(sheet)) else onChoose(id(sheet))
        if (state.chosen != null || state.choosing) {
            state.choosing = false
            state.forget()
            return
        }
        // From afar an island is a place to go to; from near it is only the ground the sheets lie on.
        val ground = state.groundAt(x, y) ?: return
        if (state.camera.scale < ISLAND_FROM) go(ground)
    }

    private fun id(sheet: Int): NoteId = state.map.sheets[sheet].note.id

    /** Goes to an island or a neighbourhood. */
    fun go(ground: MapIsland) {
        val bounds = state.map.bounds(ground.sheets) ?: return
        scope.launch { state.fly(state.window.fit(bounds, most = 0.8f, least = state.home.scale)) }
    }

    /** What a zoom comes to once nobody holds it: into the note, back to the whole map, or simply there. */
    fun settle() {
        val entered = state.entering?.let(state.map::find)
        state.entering = null
        when {
            entered != null -> onOpen(id(entered))
            state.camera.scale < state.home.scale -> scope.launch { state.flyHome(300) }
        }
    }

    private var cameFrom: MapCamera? = null

    /**
     * Takes the sheet of [note] in the hand at [at], in dp, if it is there still: the map may have changed since the finger
     * came down. It goes far enough away for every island to be within reach.
     */
    fun lift(note: NoteId, at: Offset) {
        val sheet = state.map.find(note)?.takeIf(state::carries) ?: return
        haptics.hold()
        state.choosing = false
        state.forget()
        cameFrom = state.camera.takeUnless { state.atHome }
        state.carried = Carried(note, state.map.islands[state.map.sheets[sheet].island].kind.key, at)
        scope.launch { state.flyHome(360) }
    }

    fun carry(at: Offset) {
        val hand = state.carried ?: return
        val sheet = state.map.find(hand.note) ?: return
        val over = state.islandAt(at.x, at.y)?.takeIf { state.takes(it, sheet) }?.let { state.map.islands[it].kind.key }
        if (over != null && over != hand.over) haptics.tick()
        state.carried = hand.copy(at = at, over = over)
    }

    /** Puts the sheet down where it is; [away] when the touch was taken away, which moves nothing. */
    fun release(away: Boolean) {
        val hand = state.carried ?: return
        val over = state.landing?.takeUnless { away }
        if (over == null) {
            state.putDown(hand)
            cameFrom?.let { scope.launch { state.fly(it, 360) } }
            return
        }
        haptics.confirm()
        state.landed = hand.note
        state.carried = hand.copy(landing = true)
        onMove(hand.note, (state.map.islands[over].kind as? IslandKind.InFolder)?.folder?.id)
    }

    /** Ends a zoom that was taken away before it was let go. */
    fun drop() {
        state.entering = null
        settle()
    }

    /** Marks the note about to be entered, while the zoom is near enough. */
    fun near() {
        if (!enters) return
        // The chosen one where it is in sight, or else the one in the middle.
        val next = if (state.camera.scale >= state.window.enterScale) (state.chosenSheet?.takeIf { state.chosenInSight } ?: state.middleSheet())?.let { state.map.sheets[it].note.id } else null
        if ((next == null) != (state.entering == null)) haptics.threshold()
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
            Key.L -> if (chosen != null && state.joins(state.map.sheets[chosen])) state.join(state.map.sheets[chosen].note.id) else return false
            Key.Enter, Key.NumPadEnter -> if (chosen != null) onOpen(id(chosen)) else return false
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
        if (state.joining != null) return
        val sheets = state.map.sheets
        val from = state.chosenSheet ?: return state.middleSheet()?.let { onChoose(id(it)) } ?: Unit
        val next = sheets.indices.filter { it != from && state.there(it) }.mapNotNull { i ->
            val along = (sheets[i].x - sheets[from].x) * dx + (sheets[i].y - sheets[from].y) * dy
            val aside = abs((sheets[i].x - sheets[from].x) * dy) + abs((sheets[i].y - sheets[from].y) * dx)
            if (along <= 8f) null else i to along + aside * 2.2f
        }.minByOrNull { it.second }?.first ?: return
        onChoose(id(next))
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
        val under = touch.state.sheetAt(first.position.x / density, first.position.y / density, density)?.takeIf(touch.state::carries)?.let { state.map.sheets[it].note.id }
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
            var settled = false
            // Someone who zooms in with a note chosen wants to be nearer to that one.
            val keeps = state.chosenInSight
            var last = first
            while (true) {
                val waits = under != null && !moved && fingers == 1
                val event = if (!waits) awaitPointerEvent() else withTimeoutOrNull((viewConfiguration.longPressTimeoutMillis - (last.uptimeMillis - first.uptimeMillis)).coerceAtLeast(1)) { awaitPointerEvent() }
                if (event == null) {
                    // Held still on a sheet: it is in the hand now, and the map is not.
                    letGo.complete(Unit)
                    settled = true
                    touch.lift(under!!, last.position / density)
                    carry(touch, first.id)
                    break
                }
                val down = event.changes.filter { it.pressed }
                if (event.changes.any { it.isConsumed }) break
                if (down.isEmpty()) {
                    letGo.complete(Unit)
                    settled = true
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
                        if (keeps && by > 1f) camera = state.keeping(camera)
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
            // Taken away in the middle of it: nobody meant to enter a note, or to be left further out than the map goes.
            if (zoomed && !settled) touch.drop()
        } finally {
            letGo.complete(Unit)
        }
    }
}

/** The sheet in the hand goes where finger [id] does, until it is let go. */
private suspend fun AwaitPointerEventScope.carry(touch: MapTouch, id: PointerId) {
    var away = true
    try {
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: break
            if (!change.pressed) {
                // What the system takes away, for a call or the home screen, ends as a finger that somebody else has had.
                away = change.isConsumed
                break
            }
            // A second finger, or anyone else who takes the touch, changes nothing about whose it is.
            touch.carry(change.position / density)
            change.consume()
        }
    } finally {
        touch.release(away)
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
                    state.hovered = state.sheetAt(change.position.x / density, change.position.y / density, density)?.let { state.map.sheets[it].note.id }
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
 *
 * It stays on the page while it is not [enabled]. Taken away under a finger, say by the hold that picks a note, it would take
 * everything inside the page out of that touch with it.
 */
@Composable
fun Modifier.pinchOut(enabled: Boolean, first: Boolean, onBegin: () -> Unit, onMove: (Float) -> Unit, onEnd: (enough: Boolean) -> Unit): Modifier {
    val may by rememberUpdatedState(enabled)
    val begin by rememberUpdatedState(onBegin)
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    return pointerInput(first) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var from = 0f
            var progress = 0f
            var two = false
            var allowed = false
            var begun = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val down = event.changes.count { it.pressed }
                    if (down < 2) {
                        // Taken away by the system, which tells it as a touch someone else has had: nobody let go.
                        if (event.changes.any { !it.pressed && it.isConsumed }) progress = 0f
                        if (down == 0) break
                        // One finger gone: that is letting go.
                        if (begun) break
                        two = false
                        from = 0f
                        continue
                    }
                    // Whether they may is settled as the second finger comes, and can only be lost after that.
                    allowed = may && (allowed || !two)
                    two = true
                    if (begun && !allowed) {
                        progress = 0f
                        break
                    }
                    if (!begun && (!allowed || pinchKept)) {
                        from = 0f
                        continue
                    }
                    val spread = event.calculateCentroidSize()
                    if (from == 0f) from = spread
                    val closer = if (from > 40 * density) 1f - spread / from else 0f
                    if (!begun && closer > PINCH_FROM) {
                        begun = true
                        begin()
                    }
                    if (begun) {
                        progress = ((closer - PINCH_FROM) / PINCH_WHOLE).coerceIn(0f, 1f)
                        move(progress)
                    }
                    if (first || begun) event.changes.forEach { it.consume() }
                }
            } catch (gone: CancellationException) {
                progress = 0f
                throw gone
            } finally {
                if (begun) end(progress > PINCH_ENOUGH)
            }
            // What is left of the touch belongs to nobody. With no finger left, the next event is another touch's.
            while (begun && currentEvent.changes.any { it.pressed }) awaitPointerEvent(PointerEventPass.Initial).takeAll()
        }
    }
}

private fun PointerEvent.takeAll() = changes.forEach { it.consume() }
