// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.flow.collectLatest

/**
 * While notes are picked, a finger held on one that isn't, and then moved, picks every note from there to where it is; going
 * back lets them go again. This knows which: [from] is where it began and [kept] what was picked before.
 */
@Stable
internal class NoteSweep {
    /** The note a finger is on that would begin a sweep if it is held; it isn't to be dragged away then. */
    var from by mutableStateOf<NoteId?>(null)
        private set

    /** Where the finger is, once it moves on from the hold. Until then nothing scrolls under it, even at the edge. */
    var at by mutableStateOf<Offset?>(null)
        private set
    private var kept: Set<NoteId> = emptySet()

    fun touch(note: NoteId?) {
        from = note
        at = null
    }

    fun begin(picked: Set<NoteId>) {
        // The hold itself picks the note, before or after this hears of it.
        kept = picked - setOfNotNull(from)
    }

    fun move(to: Offset) {
        at = to
    }

    /** What is picked with the finger on [to], among notes in this [order]. */
    fun picked(order: List<NoteId>, to: NoteId): Set<NoteId>? {
        val a = order.indexOf(from ?: return null)
        val b = order.indexOf(to)
        if (a < 0 || b < 0) return null
        return kept + order.subList(minOf(a, b), maxOf(a, b) + 1)
    }

    fun end() = touch(null)
}

/** What a sweep goes over: the notes in their [order], which of them is [noteAt] a place, and how it scrolls on at the ends. */
internal class SweepRoom(
    val order: () -> List<NoteId>,
    val noteAt: (Offset) -> NoteId?,
    /** Along the page, the finger's place on it and the page's length: what [edgeSpeed] goes by. */
    val along: (Offset) -> Pair<Float, Float>,
    val scrollBy: suspend (Float) -> Float,
)

/** Picks notes by holding one and moving on, over [room], while some are picked already. */
@Composable
internal fun Modifier.sweepsNotes(state: NotesPaneState, room: SweepRoom): Modifier {
    val haptics = LocalHapticFeedback.current
    val here by rememberUpdatedState(room)
    val sweep = remember(state) { NoteSweep() }

    fun pick() {
        val at = sweep.at ?: return
        val picked = sweep.picked(here.order(), here.noteAt(at) ?: return) ?: return
        if (picked == state.selection) return
        state.select(picked)
        haptics.tick()
    }

    val going = sweep.at != null
    LaunchedEffect(sweep, going) {
        if (!going) return@LaunchedEffect
        snapshotFlow { sweep.at }.collectLatest { at ->
            while (at != null) {
                val (place, length) = here.along(at)
                val speed = edgeSpeed(place, length)
                if (speed == 0f) break
                withFrameNanos { }
                if (here.scrollBy(speed) == 0f) break
                pick()
            }
        }
    }
    if (!state.selecting && !going) return this
    return pointerInput(state, sweep) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val note = here.noteAt(down.position)?.takeIf { down.type != PointerType.Mouse && it !in state.selection } ?: return@awaitEachGesture
            sweep.touch(note)
            state.sweptFrom = note
            val before = state.selection
            try {
                val press = NotePress(down) { state.holds }
                if (!with(press) { isHeld { here.noteAt(it) == note } }) return@awaitEachGesture
                sweep.begin(before)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    event.changes.forEach { it.consume() }
                    if (!change.pressed) break
                    // A finger that only trembles leaves the hold what it was.
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop || state.selection.size > before.size + 1) {
                        sweep.move(change.position)
                        pick()
                    }
                }
            } finally {
                sweep.end()
                state.sweptFrom = null
            }
        }
    }
}
