// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.slideInVertically
import app.sheaf.core.designsystem.motion.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.drop
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.designsystem.tick
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Where a note of the list is on screen, in the list's own box. */
internal class NoteSlot(val note: NoteId, val at: Rect)

/**
 * A note being carried to another place in its list or gallery: the others make room as it goes. Only notes of one
 * section trade places, so a pinned note stays among the pinned. What the drag is measured against, and what the new
 * order does, are the caller's.
 */
@Stable
internal class NotesArranging {
    /** The section something was moved in, as it stands now, until the library says the same. */
    var order by mutableStateOf<List<NoteId>?>(null)
        private set
    var carried by mutableStateOf<NoteId?>(null)
        private set

    /** Whether a finger still holds [carried], rather than it gliding into its place. */
    var held by mutableStateOf(false)
        private set

    /** Where the carried note is drawn. */
    var at by mutableStateOf(Rect.Zero)
        private set
    private var before: List<NoteId> = emptyList()

    /** The card it last traded places with, while its middle is still over that one. */
    private var passed: NoteId? = null

    fun lift(note: NoteId, section: List<NoteId>, slot: Rect) {
        before = section
        order = section
        carried = note
        held = true
        at = slot
        passed = null
    }

    fun carry(by: Offset) {
        at = at.translate(by)
    }

    /** Makes room for the carried note where it is now over [slots]; returns whether it changed places. In [columns] it trades with the card under its middle. */
    fun settle(slots: List<NoteSlot>, columns: Boolean): Boolean {
        val note = carried ?: return false
        val now = order ?: return false
        val from = now.indexOf(note)
        val mine = slots.firstOrNull { it.note == note }
        val to = if (columns) {
            val over = slots.firstOrNull { it.note != note && at.center in it.at && it.note in now }?.note
            if (over == passed) return false
            passed = over
            now.indexOf(over ?: return false)
        } else {
            val top = mine?.at?.top ?: at.top
            val down = slots.lastOrNull { it.note != note && it.note in now && it.at.top > top && at.bottom > it.at.center.y }
            val up = slots.firstOrNull { it.note != note && it.note in now && it.at.top < top && at.top < it.at.center.y }
            // The slots are as last laid out: a place already taken since then isn't given back.
            down?.let { now.indexOf(it.note) }?.takeIf { it > from } ?: up?.let { now.indexOf(it.note) }?.takeIf { it < from } ?: return false
        }
        if (to < 0 || to == from) return false
        order = now.moved(from, to)
        return true
    }

    /** Lets go. Returns the note's new place, between the notes before and after it, or null when it is back where it was. */
    fun release(): Pair<NoteId?, NoteId?>? {
        held = false
        return if (order == before) null else carried?.let(::beside)
    }

    fun cancel() {
        order = before
        held = false
        carried = null
    }

    /** The carried note on its way into its [slot], [left] of the way still to go from where it was let go, [from]. */
    fun glide(from: Rect, slot: Rect, left: Float) {
        at = slot.translate((from.topLeft - slot.topLeft) * left)
    }

    fun landed() {
        if (!held) carried = null
    }

    /** Moves [note] of [section] to [index] without a drag; returns its new neighbours, or null when it is there already. */
    fun move(note: NoteId, section: List<NoteId>, index: Int): Pair<NoteId?, NoteId?>? {
        val from = section.indexOf(note)
        if (from < 0 || index !in section.indices || index == from) return null
        order = section.moved(from, index)
        return beside(note)
    }

    /** The library lists [sections] now: once it has the order made here, or other notes, it is the one to go by. */
    fun heard(sections: List<List<NoteId>>) {
        val now = order ?: return
        if (carried != null) return
        val mine = sections.firstOrNull { notes -> notes.any { it in now } }
        if (mine == null || mine == now || mine.toSet() != now.toSet()) order = null
    }

    fun end() {
        order = null
        carried = null
        held = false
    }

    /** The notes of a section as they stand. */
    fun arranged(notes: List<NoteSummary>): List<NoteSummary> {
        val now = order ?: return notes
        if (notes.none { it.id in now }) return notes
        val place = now.withIndex().associate { (i, id) -> id to i }
        return notes.sortedBy { place[it.id] ?: -1 }
    }

    private fun beside(note: NoteId): Pair<NoteId?, NoteId?> {
        val now = order.orEmpty()
        val i = now.indexOf(note)
        return now.getOrNull(i - 1) to now.getOrNull(i + 1)
    }
}

/** What the pane gives [NotesArranging] to work in: the list on screen, and what is done with a new place. */
@Stable
internal class ArrangeRoom(
    val state: NotesPaneState,
    val gallery: Boolean,
    val rtl: Boolean,
    val sections: () -> List<List<NoteId>>,
    val onPlace: (note: NoteId, after: NoteId?, before: NoteId?) -> Unit,
) {
    val arranging get() = state.arrangement

    val height: Float get() = if (gallery) state.gridState.layoutInfo.viewportSize.height.toFloat() else state.listState.layoutInfo.viewportSize.height.toFloat()

    /** Whether cards stand beside each other. */
    val columns: Boolean
        get() = gallery && state.gridState.layoutInfo.visibleItemsInfo.any { it.lane > 0 }

    /** The notes on screen, in this list's order. */
    fun slots(): List<NoteSlot> {
        val notes = sections().flatten().associateBy { it.value }
        return if (gallery) {
            val info = state.gridState.layoutInfo
            info.visibleItemsInfo.mapNotNull { item ->
                val x = if (rtl) info.viewportSize.width - item.offset.x - item.size.width else item.offset.x
                NoteSlot(notes[item.key] ?: return@mapNotNull null, Rect(Offset(x.toFloat(), (item.offset.y - info.viewportStartOffset).toFloat()), Size(item.size.width.toFloat(), item.size.height.toFloat())))
            }.sortedWith(compareBy({ it.at.top }, { it.at.left }))
        } else {
            val info = state.listState.layoutInfo
            info.visibleItemsInfo.mapNotNull { item ->
                NoteSlot(notes[item.key] ?: return@mapNotNull null, Rect(Offset(0f, (item.offset - info.viewportStartOffset).toFloat()), Size(info.viewportSize.width.toFloat(), item.size.toFloat())))
            }
        }
    }

    fun section(note: NoteId): List<NoteId> = sections().firstOrNull { note in it }.orEmpty()

    /** Trades places where it should. The list keeps its first row in place by name, which would carry the page along with it. */
    fun settle(): Boolean {
        val moved = arranging.settle(slots(), columns)
        if (moved) keepPage()
        return moved
    }

    fun keepPage() {
        if (gallery) {
            state.gridState.requestScrollToItem(state.gridState.firstVisibleItemIndex, state.gridState.firstVisibleItemScrollOffset)
        } else {
            state.listState.requestScrollToItem(state.listState.firstVisibleItemIndex, state.listState.firstVisibleItemScrollOffset)
        }
    }

    suspend fun scrollBy(by: Float): Float = if (gallery) state.gridState.scrollBy(by) else state.listState.scrollBy(by)
}

/**
 * Carries notes about while the list is being arranged: at once by the handle at the end of a row or a card, or after a
 * hold anywhere on it, so the list still scrolls under a finger. It sits on the box around the list, since the row a
 * drag began on may leave the page during it.
 */
@Composable
internal fun Modifier.arrangesNotes(room: ArrangeRoom, enabled: Boolean): Modifier {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val here by rememberUpdatedState(room)
    if (!enabled) return this
    val arranging = room.arranging
    LaunchedEffect(arranging, arranging.held) {
        if (!arranging.held) return@LaunchedEffect
        snapshotFlow { arranging.at }.collectLatest { at ->
            while (true) {
                val speed = arrangeSpeed(at, here.height)
                if (speed == 0f) break
                withFrameNanos { }
                if (here.scrollBy(speed) == 0f) break
                if (here.settle()) haptics.tick()
            }
        }
    }
    return pointerInput(arranging) {
        var landing: Job? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val slot = here.slots().firstOrNull { down.position in it.at } ?: return@awaitEachGesture
            val grip = HandleReach.toPx()
            val fromEnd = if (here.rtl) down.position.x - slot.at.left else slot.at.right - down.position.x
            val byHandle = fromEnd < grip && (!here.gallery || down.position.y - slot.at.top < grip)
            if (!lifts(down, byHandle || down.type == PointerType.Mouse)) return@awaitEachGesture
            landing?.cancel()
            haptics.threshold()
            val note = slot.note
            arranging.lift(note, here.section(note), slot.at)
            var kept = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val by = change.positionChange()
                    event.changes.forEach { it.consume() }
                    if (!change.pressed) {
                        kept = true
                        break
                    }
                    arranging.carry(by)
                    if (here.settle()) haptics.tick()
                }
            } finally {
                if (!kept) arranging.cancel()
            }
            if (!kept) return@awaitEachGesture
            haptics.drop()
            arranging.release()?.let { (after, before) -> here.onPlace(note, after, before) }
            val from = arranging.at
            landing = scope.launch {
                Animatable(1f).animateTo(0f, spring()) {
                    val to = here.slots().firstOrNull { it.note == note }?.at ?: return@animateTo
                    if (arranging.carried == note && !arranging.held) arranging.glide(from, to, value)
                }
                if (arranging.carried == note) arranging.landed()
            }
        }
    }
}

/** Waits for the finger that went [down] to take hold: by moving, [atOnce], or by staying where it is. */
private suspend fun AwaitPointerEventScope.lifts(down: PointerInputChange, atOnce: Boolean): Boolean {
    if (!atOnce) {
        val stayed = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            leaves(down)
            false
        }
        return stayed == null
    }
    val change = leaves(down) ?: return false
    change.consume()
    return true
}

/** Waits for the finger that went [down] to go somewhere; null when it lifts, or another joins it, first. */
private suspend fun AwaitPointerEventScope.leaves(down: PointerInputChange): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change == null || !change.pressed || event.changes.size > 1) return null
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return change
    }
}

/** How far the list scrolls in a frame with the carried note at [at] in a page [height] tall. */
private fun arrangeSpeed(at: Rect, height: Float): Float {
    val edge = height * 0.12f
    val middle = at.center.y
    val speed = when {
        middle < edge -> -((edge - middle) / edge).coerceIn(SlowestScroll, 1f)
        middle > height - edge -> ((middle - (height - edge)) / edge).coerceIn(SlowestScroll, 1f)
        else -> 0f
    }
    return speed * FastestScroll
}

private const val SlowestScroll = 0.2f
private const val FastestScroll = 28f

/** How far from the end of a row, or the corner of a card, a finger takes its handle. */
private val HandleReach = 72.dp

/** A note of a list being arranged: [content] with nothing to press in it, and what a screen reader moves it with. */
@Composable
internal fun ArrangeItem(note: NoteId, name: String, room: ArrangeRoom, modifier: Modifier, still: Modifier, content: @Composable BoxScope.() -> Unit) {
    val strings = SheafTheme.strings
    val arranging = room.arranging
    val carried = arranging.carried == note
    val rise by animateFloatAsState(if (carried && arranging.held) 1f else 0f, label = "lift")
    val corners = MaterialTheme.shapes.largeIncreased
    val section = room.section(note)
    val index = section.indexOf(note)
    fun move(to: Int): Boolean {
        val (after, before) = arranging.move(note, section, to) ?: return false
        room.keepPage()
        room.onPlace(note, after, before)
        return true
    }
    Box(
        Modifier
            .zIndex(if (carried) 1f else 0f)
            // The carried note follows the finger, not the place kept for it.
            .then(if (carried) Modifier else still)
            .graphicsLayer {
                if (carried) room.slots().firstOrNull { it.note == note }?.let { slot ->
                    translationX = if (room.gallery) arranging.at.left - slot.at.left else 0f
                    translationY = arranging.at.top - slot.at.top
                }
                scaleX = 1f + 0.03f * rise
                scaleY = scaleX
                // A row brings its own shadow; its margins would be in this one.
                if (room.gallery) {
                    shape = corners
                    shadowElevation = 8.dp.toPx() * rise
                }
            }
            .then(modifier)
            // One thing to a screen reader: the note's name, and where it can go.
            .clearAndSetSemantics {
                text = AnnotatedString(name)
                customActions = buildList {
                    if (index > 0) {
                        add(CustomAccessibilityAction(strings.moveUp) { move(index - 1) })
                        add(CustomAccessibilityAction(strings.moveToTop) { move(0) })
                    }
                    if (index < section.lastIndex) {
                        add(CustomAccessibilityAction(strings.moveDown) { move(index + 1) })
                        add(CustomAccessibilityAction(strings.moveToBottom) { move(section.lastIndex) })
                    }
                }
            },
    ) {
        content()
        // Over the row, so a tap doesn't open the note and a hold doesn't pick it.
        Box(Modifier.matchParentSize().pointerInput(Unit) { })
    }
}

/** A note as one short row with a handle, so that more of the list is in sight while it is put in order. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArrangeRow(note: NoteSummary, index: Int, count: Int, line: String, lifted: Boolean) {
    val colors = MaterialTheme.colorScheme
    SegmentedListItem(
        onClick = {},
        shapes = segmentShapes(index, count),
        colors = rowColors(washColor(note)),
        elevation = ListItemDefaults.elevation(elevation = if (lifted) 6.dp else 0.dp),
        supportingContent = { Text(line, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = colors.onSurfaceVariant) },
    ) {
        Text(noteName(note, SheafTheme.strings), style = rowTitleStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** What to do, and the way out, while notes are being arranged: where the dock was on a phone, over the list elsewhere. */
@Composable
internal fun ArrangeBar(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    GlassSurface(MaterialTheme.shapes.extraLarge, SheafTheme.extras.searchBar, modifier.widthIn(max = 420.dp).fillMaxWidth(), elevation = 8.dp) {
        Row(Modifier.padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(strings.arrangeNotesHint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Button(onClick = onDone) { Text(strings.done) }
        }
    }
}

@Composable
internal fun ArrangeDock(visible: Boolean, onDone: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }, modifier = modifier) {
        ArrangeBar(onDone, Modifier.navigationBarsPadding().padding(start = Gutter, end = Gutter, bottom = DockMargin))
    }
}
