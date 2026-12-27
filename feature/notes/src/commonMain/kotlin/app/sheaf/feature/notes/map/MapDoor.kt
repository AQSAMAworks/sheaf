// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.model.NoteView
import app.sheaf.feature.notes.NoteCards
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

// The way between a phone's list and the map. Each row in sight becomes its own sheet, and the sheets rows again: the map is
// the same notes seen from further away, not another place. As with a note's page, the rows are pictures while they move.

/** The map as a phone's list has it: [state], whether it is [open], and what opens it and closes it. */
class PhoneMap(
    val state: NoteMapState,
    val open: Boolean,
    /** How far a Back gesture has wound the way to the list, 0 to 1. */
    val back: () -> Float,
    val onOpen: () -> Unit,
    val onClose: () -> Unit,
)

/** Opens or shuts the map from wherever it stands. A page over all of it, or a map that starts open, is there [atOnce]. */
internal suspend fun NoteMapState.turn(open: Boolean, cards: NoteCards?, atOnce: Boolean) {
    val to = if (open) 1f else 0f
    if (atOnce || cards?.covered == true) {
        door.snapTo(to)
        dropRows()
        ajar = false
        return
    }
    if (door.value == to && !ajar) return
    ajar = true
    if (rows.isEmpty()) takeRows(cards)
    door.animateTo(to, tween((DOOR_MS * abs(to - door.value)).toInt().coerceAtLeast(180), easing = FastOutSlowInEasing))
    dropRows()
    ajar = false
}

/** The door under two fingers, or under a Back gesture: [at] of the way to the map. [turn] takes it from there. */
internal suspend fun NoteMapState.lead(at: Float, cards: NoteCards?) {
    ajar = true
    if (rows.isEmpty()) takeRows(cards)
    door.snapTo(at)
}

/** Has every row in sight keep a picture of itself, and then stand in the map's hands instead of the list's. */
private suspend fun NoteMapState.takeRows(cards: NoteCards?) {
    if (cards == null) return
    val ground = origin?.takeIf { it.isAttached } ?: return
    val whole = Rect(0f, 0f, ground.size.width.toFloat(), ground.size.height.toFloat())
    // A list that isn't drawn has no pictures to give: under a map that covers it, it is drawn again out of sight.
    if (door.value == 1f) door.snapTo(ALMOST)
    val seen = cards.listed { at -> ground.localBoundingBoxOf(at, clipBounds = true).let { it.overlaps(whole) && it.height > 8f } }
    val found = seen.mapNotNull { card -> map.find(card.id)?.let { it to card } }.toMap()
    if (found.isEmpty()) return
    found.values.forEach { it.pictured = true }
    withFrameNanos { }
    withFrameNanos { }
    // From here on the map draws them, so it has to be drawing by now.
    if (door.value == 0f) door.snapTo(1f - ALMOST)
    rows = found
    found.values.forEach { it.lifted = true }
}

private fun NoteMapState.dropRows() {
    rows.values.forEach { it.settle() }
    rows = emptyMap()
}

private const val DOOR_MS = 520

/** All of the way as far as anyone can see. */
private const val ALMOST = 0.9999f

/** Follows [map]: its opening and closing, and the Back gesture that winds it back. */
@Composable
internal fun MapDoorway(map: PhoneMap, cards: NoteCards?) {
    val open by rememberUpdatedState(map.open)
    val back by rememberUpdatedState(map.back)
    val state = map.state
    SideEffect { cards?.onMap = map.open }
    LaunchedEffect(state) {
        // As the app was left: on the map, if that is where it was.
        state.door.snapTo(if (open) 1f else 0f)
        snapshotFlow { Triple(open, back(), state.pinched) }.drop(1).collectLatest { (open, back, pinched) ->
            when {
                pinched != null -> state.lead(pinched, cards)
                open && back > 0f -> state.lead(1f - back * BACK_REACH, cards)
                else -> state.turn(open, cards, atOnce = false)
            }
        }
    }
}

/** The list under [map]: undrawn while that covers it, out of a screen reader's way, and opening it to a pinch. */
@Composable
internal fun Modifier.underMap(map: PhoneMap, opens: Boolean, view: NoteView, cards: NoteCards?): Modifier {
    val haptics = LocalHapticFeedback.current
    val state = map.state
    val latest by rememberUpdatedState(map)
    val from by rememberUpdatedState(view)
    val ready = remember(state) { BooleanArray(1) }
    return this
        .then(if (map.open) Modifier.clearAndSetSemantics { } else Modifier)
        .pinchOut(
            enabled = opens && !map.open,
            first = true,
            onBegin = {
                state.arrive(from)
                state.pinched = 0f
                ready[0] = false
            },
            onMove = { at ->
                state.pinched = at * PINCH_DOOR
                if ((at > PINCH_ENOUGH) != ready[0]) {
                    ready[0] = at > PINCH_ENOUGH
                    haptics.threshold()
                }
            },
            onEnd = { enough ->
                if (enough) latest.onOpen()
                state.pinched = null
            },
        )
        .drawWithContent { if (state.door.value < 1f) drawContent() }
}

/** What lies over the list only gives way with it. */
internal fun Modifier.mapFades(map: PhoneMap?): Modifier = if (map == null) this else graphicsLayer { alpha = 1f - step(0f, 0.3f, map.state.door.value) }

/** How far a whole Back gesture winds the map back; the rest runs once the finger lets go. */
private const val BACK_REACH = 0.4f

/** The part of the way a pinch goes under the fingers. */
private const val PINCH_DOOR = 0.8f
