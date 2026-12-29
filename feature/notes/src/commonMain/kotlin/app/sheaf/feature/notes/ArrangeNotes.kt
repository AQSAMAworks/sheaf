// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.draw.drawWithContent
import app.sheaf.core.designsystem.moved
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlin.math.abs
import kotlin.math.sign

/** Where a note of the list is on screen, in the list's own box. */
internal class NoteSlot(val note: NoteId, val at: Rect)

/**
 * A note being carried to another place in its list or gallery: the others make room as it goes. Only notes of one
 * group trade places (see [noteGroups]), so a pinned note stays among the pinned. What the drag is measured against, and
 * what the new order does, are the caller's.
 */
@Stable
internal class NotesArranging {
    /** The group something was moved in, as it stands now, until the library says the same. */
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

    /** The other picked notes going with [carried]: out of the list while it is in the air, and put down right after it. */
    var together by mutableStateOf<List<NoteId>>(emptyList())
        private set

    /** Whether the finger has gone anywhere with it yet. */
    var travelled = false
        private set

    /** Whether the page has moved under it, so that the same place on screen is another in the list. */
    var paged = false

    /** The card it last traded places with, while its middle is still over that one. */
    private var passed: NoteId? = null

    fun lift(note: NoteId, section: List<NoteId>, slot: Rect, with: List<NoteId> = emptyList()) {
        before = section
        together = with
        order = section - with.toSet()
        carried = note
        held = true
        at = slot
        passed = null
        travelled = false
        paged = false
    }

    fun carry(by: Offset) {
        travelled = true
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
        if (together.isNotEmpty()) {
            order = order?.flatMap { if (it == carried) listOf(it) + together else listOf(it) }
            together = emptyList()
        }
        return if (order == before) null else carried?.let(::beside)
    }

    fun cancel() {
        order = before
        together = emptyList()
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
        together = emptyList()
        carried = null
        held = false
    }

    /**
     * The [sections] as they stand. A carried note goes past the headings of its group, which keep their places and their
     * number of notes meanwhile.
     */
    fun arranged(sections: List<NoteSection>): List<NoteSection> {
        val now = order ?: return sections
        val place = now.withIndex().associate { (i, id) -> id to i }
        val gone = together.toSet()
        if (gone.isNotEmpty()) return arrangedAs(place, sections.map { section -> section.copy(notes = section.notes.filterNot { it.id in gone }) }.filter { it.notes.isNotEmpty() })
        return arrangedAs(place, sections)
    }

    private fun arrangedAs(place: Map<NoteId, Int>, sections: List<NoteSection>): List<NoteSection> {
        val (mine, others) = sections.partition { section -> section.notes.any { it.id in place } }
        if (mine.isEmpty()) return sections
        val notes = mine.flatMap { it.notes }.sortedBy { place[it.id] ?: -1 }
        var next = 0
        return sections.map { section ->
            if (section in others) section else section.copy(notes = notes.subList(next, next + section.notes.size)).also { next += section.notes.size }
        }
    }

    private fun beside(note: NoteId): Pair<NoteId?, NoteId?> {
        val now = order.orEmpty()
        val i = now.indexOf(note)
        return now.getOrNull(i - 1) to now.getOrNull(i + 1)
    }
}

/** The notes that may trade places: the pinned with each other, and the rest with each other whatever headings part them. */
internal fun noteGroups(sections: List<NoteSection>): List<List<NoteId>> =
    sections.partition { it.title == SectionTitle.Pinned }.toList().map { group -> group.flatMap { section -> section.notes.map { it.id } } }.filter { it.isNotEmpty() }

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

/** What a hold on a note does in a list that isn't being arranged: it lifts the note, to be carried where the finger goes. */
internal class HoldToCarry(
    /** Whether a hold lifts this note, rather than only picking it. */
    val lifts: (NoteId) -> Boolean,
    /** The hold is on this note, whatever of it is under the finger. */
    val onHeld: (NoteId) -> Unit = {},
    /** How many times a row has picked its note for a hold. */
    val holds: () -> Int = { 0 },
    /** The other picked notes that go with this one. */
    val with: (NoteId) -> List<NoteId> = { emptyList() },
    /** Where they come together. */
    val gathering: Gathering? = null,
    /** A note is off the page, or back on it. */
    val onLifted: (Boolean) -> Unit,
    /** The finger has begun to carry the note: the hold wasn't for picking it. */
    val onCarried: () -> Unit,
    /** The note was put down somewhere else in its list. */
    val onPlaced: () -> Unit,
    /** The finger takes the note out of the list, at this place in the list's box: to a folder, or out of the app. */
    val onTakenOut: (NoteId, Offset) -> Unit,
    /** The finger is here in the list's box, this near to taking the note out at the edge the folders are behind, 0 to 1. */
    val onNearing: (Offset, Float) -> Unit = { _, _ -> },
)

/**
 * Carries notes about. While the list is being arranged ([arranging]), at once by the handle at the end of a row or a
 * card, or after a hold anywhere on it, so the list still scrolls under a finger. At any other time, where there is
 * [hold], after a hold on a note: let go where it is, that hold has picked the note; carried on, it moves it. It sits on
 * the box around the list, since the row a drag began on may leave the page during it.
 */
@Composable
internal fun Modifier.arrangesNotes(room: ArrangeRoom, arranging: Boolean, hold: HoldToCarry?): Modifier {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val here by rememberUpdatedState(room)
    val held by rememberUpdatedState(hold)
    if (!arranging && hold == null) return this
    val carrying = room.arranging
    LaunchedEffect(carrying, carrying.held) {
        if (!carrying.held) return@LaunchedEffect
        snapshotFlow { carrying.at }.collectLatest { at ->
            // A note held near the top of the page isn't on its way anywhere yet.
            while (carrying.travelled) {
                val speed = edgeSpeed(at.center.y, here.height)
                if (speed == 0f) break
                withFrameNanos { }
                if (here.scrollBy(speed) == 0f) break
                carrying.paged = true
                if (here.settle()) haptics.tick()
            }
        }
    }
    return pointerInput(carrying, arranging) {
        var landing: Job? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val slot = here.slots().firstOrNull { down.position in it.at } ?: return@awaitEachGesture
            val note = slot.note
            val byHold = if (arranging) null else held?.takeIf { down.type != PointerType.Mouse && it.lifts(note) } ?: return@awaitEachGesture
            val grip = HandleReach.toPx()
            val fromEnd = if (here.rtl) down.position.x - slot.at.left else slot.at.right - down.position.x
            val byHandle = byHold == null && fromEnd < grip && (!here.gallery || down.position.y - slot.at.top < grip)
            val press = NotePress(down, byHold?.holds ?: { 0 })
            if (byHandle || down.type == PointerType.Mouse) {
                (leaves(down) ?: return@awaitEachGesture).consume()
            } else if (!with(press) { isHeld { it in slot.at } }) {
                return@awaitEachGesture
            }
            landing?.cancel()
            // A hold is felt already, by what it picks.
            if (byHold == null) haptics.threshold()
            val slots = here.slots()
            val with = byHold?.with?.invoke(note).orEmpty()
            carrying.lift(note, here.section(note), slot.at)
            byHold?.onHeld?.invoke(note)
            byHold?.onLifted?.invoke(true)
            val gathering = byHold?.gathering?.takeIf { with.isNotEmpty() }
            var kept = false
            var moved = byHold == null
            // Where the hold was felt; what the finger crept before that isn't the way it goes.
            val origin = press.at
            var end: HoldEnd? = HoldEnd.Stopped
            var set = down.position
            var last = down.position
            val wayOut = WayOut(down.position, slot.at, size.width, here.rtl, density)
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    // Nobody has had this event before, unless the system took the touch away: that is told as one that is used up.
                    if (!change.pressed && change.isConsumed) break
                    var by = change.positionChange()
                    press.moved(change.position)
                    if (!moved) {
                        val gone = change.position - origin
                        // What it has crept is this hold's: the page mustn't count it towards a scroll.
                        event.changes.forEach { it.consume() }
                        if (change.pressed && gone.getDistance() <= viewConfiguration.touchSlop) continue
                        if (!change.pressed) {
                            kept = true
                            end = HoldEnd.LetGo
                            break
                        }
                        moved = true
                        by = gone
                        if (gathering != null) {
                            set = change.position
                            // The list closes up behind them, so what counts is where the finger is, not where the note lay.
                            carrying.lift(note, here.section(note), slot.at.translate(change.position - slot.at.center), with)
                            by = Offset.Zero
                            here.keepPage()
                            gathering.begin(listOf(note) + with, (listOf(note) + with).map { id -> slots.firstOrNull { it.note == id }?.at }, change.position, handed = false)
                        } else {
                            byHold?.onCarried?.invoke()
                        }
                    }
                    event.changes.forEach { it.consume() }
                    last = change.position
                    if (!change.pressed) {
                        kept = true
                        end = HoldEnd.Carried
                        break
                    }
                    carrying.carry(by)
                    gathering?.carry(change.position)
                    val out = if (byHold == null) 0f else wayOut.to(change.position)
                    byHold?.onNearing?.invoke(change.position, out)
                    if (byHold != null && out >= 1f) {
                        carrying.cancel()
                        gathering?.end()
                        // Said first: the platform may turn it down.
                        press.end(HoldEnd.TakenOut, density)
                        end = null
                        byHold.onTakenOut(note, change.position)
                        return@awaitEachGesture
                    }
                    if (here.settle()) haptics.tick()
                }
            } finally {
                if (byHold != null) end?.let { press.end(it, density) }
                if (!kept) {
                    carrying.cancel()
                    gathering?.end()
                }
                byHold?.onLifted?.invoke(false)
            }
            if (!kept) return@awaitEachGesture
            if (moved) haptics.drop()
            // The others close up behind a stack, so where it was taken from is a place of its own: put back there, it is still picked.
            if (gathering != null && !carrying.paged && (last - set).getDistance() < slot.at.height / 2) {
                carrying.cancel()
                gathering.settle(slot.at)
                return@awaitEachGesture
            }
            gathering?.settle(here.slots().firstOrNull { it.note == note }?.at)
            carrying.release()?.let { (after, before) ->
                // Still picked where they were; put somewhere, they are done with.
                if (gathering != null) byHold.onCarried()
                if (byHold != null) byHold.onPlaced() else here.onPlace(note, after, before)
            }
            if (gathering != null) {
                carrying.landed()
                return@awaitEachGesture
            }
            val from = carrying.at
            landing = scope.launch {
                Animatable(1f).animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f)) {
                    val to = here.slots().firstOrNull { it.note == note }?.at ?: return@animateTo
                    if (carrying.carried == note && !carrying.held) carrying.glide(from, to, value)
                }
                if (carrying.carried == note) carrying.landed()
            }
        }
    }
}

/** How far in from the edge a finger is close enough to the folders. */
internal val FolderReach = 96.dp

/**
 * How near a finger is to taking a note out of its list, over the start edge that the folders are behind. The whole height
 * of the edge will do, [FolderReach] deep: the note is on its way out once it has gone far enough sideways and its card
 * hangs over the edge. Only going sideways counts, not what a thumb drifts while it carries a note up or down the list.
 */
internal class WayOut(from: Offset, card: Rect, private val width: Int, private val rtl: Boolean, private val density: Float) {
    private val reach = FolderReach.value * density
    private val inCard = if (rtl) card.right - from.x else from.x - card.left

    /** Where the finger last began to go sideways. */
    private var mark = Offset(fromEdge(from), from.y)

    private fun fromEdge(at: Offset) = if (rtl) width - at.x else at.x

    /** The finger is [now] here: 1 when the note is out, and less the further it has to go. */
    fun to(now: Offset): Float {
        if (now.x < 0f || now.x > width) return 1f
        val left = fromEdge(now)
        // What it goes up or down past the band takes its share of the way sideways with it.
        val band = SidewaysBand * density
        val stray = abs(now.y - mark.y) - band
        if (stray > 0f) mark = Offset(mark.x - (mark.x - left) * (stray / band).coerceAtMost(1f), mark.y + stray * sign(now.y - mark.y))
        if (left > mark.x) mark = Offset(left, mark.y)
        val enough = minOf(FarEnough * density, mark.x * 0.4f)
        val sideways = if (enough <= 0f) 0f else ((mark.x - left) / enough).coerceIn(0f, 1f)
        val over = left < reach && (left - inCard < 0f || left < reach / 2)
        if (over && sideways >= 1f) return 1f
        return (minOf(sideways, ((width / 2f - left) / (width / 2f - reach)).coerceIn(0f, 1f)) * 0.99f)
    }
}

/** How far sideways a finger takes a note before it is meant, and how far up or down it may stray on the way, in dp. */
private const val FarEnough = 40f
private const val SidewaysBand = 56f

/** Waits for the finger that went [down] to go somewhere; null when it lifts, or another joins it, first. */
private suspend fun AwaitPointerEventScope.leaves(down: PointerInputChange): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change == null || !change.pressed || event.changes.size > 1) return null
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return change
    }
}

/** How far a page [height] tall scrolls in a frame while what is carried has its [middle] here on it. */
internal fun edgeSpeed(middle: Float, height: Float): Float {
    val edge = height * 0.12f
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

/**
 * Lifts [note] off the page while it is carried: over the others, a little larger, and under the finger rather than in the
 * place kept for it. [still] is what brings it to its place at all other times. A row brings its own shadow, since its
 * margins would be in this one.
 */
@Composable
internal fun Modifier.carriedAbout(note: NoteId, room: ArrangeRoom, still: Modifier): Modifier {
    val arranging = room.arranging
    val carried by remember(arranging, note) { derivedStateOf { arranging.carried == note } }
    // Hardly any row is ever carried; one that was keeps what sets it down.
    var ever by remember(note) { mutableStateOf(false) }
    if (carried) ever = true
    if (!ever) return still
    val rise by animateFloatAsState(if (carried && arranging.held) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "lift")
    val corners = MaterialTheme.shapes.largeIncreased
    // Several go as a stack over the page, and this one keeps the place they will take.
    val several by remember(arranging, note) { derivedStateOf { arranging.carried == note && arranging.together.isNotEmpty() } }
    if (several) return still.faint()
    return zIndex(if (carried) 1f else 0f)
        // The carried note follows the finger, not the place kept for it.
        .then(if (carried) Modifier else still)
        .graphicsLayer {
            if (carried) room.slots().firstOrNull { it.note == note }?.let { slot ->
                // A row has nowhere to go sideways, but it isn't nailed to the page either.
                translationX = (arranging.at.left - slot.at.left) * if (room.gallery) 1f else ROW_SWAY
                translationY = arranging.at.top - slot.at.top
            }
            scaleX = 1f + (if (room.gallery) 0.05f else 0.03f) * rise
            scaleY = scaleX
            if (room.gallery) {
                shape = corners
                shadowElevation = 10.dp.toPx() * rise.coerceAtLeast(0f)
            }
        }
}

/** How much of a finger's way sideways a carried row goes along with. */
private const val ROW_SWAY = 0.3f

/** A note of a list being arranged: [content] with nothing to press in it, and what a screen reader moves it with. */
@Composable
internal fun ArrangeItem(note: NoteId, name: String, room: ArrangeRoom, modifier: Modifier, still: Modifier, content: @Composable BoxScope.() -> Unit) {
    val strings = SheafTheme.strings
    val arranging = room.arranging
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
            .carriedAbout(note, room, still)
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

/** Drawn faintly and as one, with room for the badge that stands out over a card's corner, which a layer's own alpha cuts off. */
private fun Modifier.faint(): Modifier = drawWithContent {
    val room = 24.dp.toPx()
    drawContext.canvas.saveLayer(Rect(-room, -room, size.width + room, size.height + room), Paint().apply { alpha = .35f })
    drawContent()
    drawContext.canvas.restore()
}
