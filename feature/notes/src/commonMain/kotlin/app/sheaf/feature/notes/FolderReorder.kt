// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.drop
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.sign

/**
 * A folder carried about in the tree (the drawer's or Manage folders'), in the app itself. The folders inside it go with
 * it. The other rows slide aside as it goes, so the place it would take is always open under it; held over the middle
 * of a row it would go inside that one instead, and the open place stays where it was.
 *
 * All places are heights in the column the rows are in, so scrolling the page changes none of them. While folders are
 * about, a row is drawn where it was sent, whatever the layout: when the new order comes, it is already where it belongs.
 */
@Stable
internal class FolderReorderState(private val scope: CoroutineScope) {
    /** The folder off the page: held, or on its way down after it was let go. */
    var carried by mutableStateOf<FolderId?>(null)
        private set

    /** Whether a finger still holds it. */
    var held by mutableStateOf(false)
        private set

    /** The folder it would go inside of. */
    var into by mutableStateOf<FolderId?>(null)
        private set

    /** The open place among the other rows, and how deep it is. */
    private var gap by mutableStateOf<Gap?>(null)

    /** The rows' order with the carried one in the open place; null while nothing moves. */
    private var order by mutableStateOf<List<FolderId>?>(null)

    /** Let go, and the library doesn't say the new order yet. */
    private var waiting by mutableStateOf(false)
    private var rows: List<FolderRow> = emptyList()
    private var stale = false
    private val places = HashMap<FolderId, Place>()
    private var tops: Map<FolderId, Float> = emptyMap()
    private var settling: Job? = null

    private var base = 0f
    private var gone by mutableFloatStateOf(0f)

    /** The open place as it is drawn. */
    internal var slotTop by mutableStateOf(Animatable(0f))
        private set
    internal var slotDepth by mutableStateOf(Animatable(0f))
        private set
    internal var slotHeight by mutableFloatStateOf(0f)
        private set

    /** Where the column of rows begins on screen, and the part of the screen it scrolls in. */
    internal var columnTop by mutableFloatStateOf(0f)
    internal var viewport by mutableStateOf(Rect.Zero)

    private class Gap(val at: Int, val depth: Int, val lands: FolderDrop?)

    private class Place {
        var rest = 0f
        var height = 0f

        /** Where it is drawn while folders are about; null when it is simply where it was laid out. */
        var shown by mutableStateOf<Animatable<Float, AnimationVector1D>?>(null)
        var goal = Float.NaN
        var job: Job? = null
    }

    fun carries(id: FolderId): Boolean = carried != null && id in block().map { it.folder.id }

    /** Where [id] stands among the rows as they are drawn, or null while nothing moves. */
    fun indexOf(id: FolderId): Int? = order?.indexOf(id)?.takeIf { it >= 0 }

    private fun top(id: FolderId) = places[id]?.rest ?: 0f
    private fun height(id: FolderId) = places[id]?.height ?: 0f

    /** The space between two rows. */
    private fun spacing(): Float = if (rows.size < 2) 0f else (top(rows[1].folder.id) - top(rows[0].folder.id) - height(rows[0].folder.id)).coerceAtLeast(0f)

    /** The carried row and those of the folders inside it. */
    private fun block(): List<FolderRow> {
        val from = rows.indexOfFirst { it.folder.id == carried }
        if (from < 0) return emptyList()
        val rest = rows.subList(from + 1, rows.size)
        return listOf(rows[from]) + rest.takeWhile { it.depth > rows[from].depth }
    }

    private fun home(): Gap? = rows.indexOfFirst { it.folder.id == carried }.takeIf { it >= 0 }?.let { Gap(it, rows[it].depth, null) }

    /** The rows on show, once they are settled. A new order is taken where the rows stand, without a jump. */
    fun show(now: List<FolderRow>) {
        val before = rows
        rows = now
        val ids = now.map { it.folder.id }
        val had = before.map { it.folder.id }
        if (ids == had && now.map { it.depth } == before.map { it.depth }) return
        when {
            held -> if (carried in ids) stale = true else cancel()
            waiting -> {
                gap = null
                into = null
                order = null
                waiting = false
            }
            // Moved by its menu, by Undo or by another device: the rows slide to their new places.
            carried == null && ids != had && ids.toSet() == had.toSet() -> {
                float()
                settle()
            }
        }
    }

    /** Notes where [id] was laid out, and how tall it is. */
    fun placed(id: FolderId, rest: Float, height: Float) {
        val place = places.getOrPut(id, ::Place)
        place.height = height
        if (place.rest == rest) return
        place.rest = rest
        if (place.shown != null && gap == null) place.go(rest)
    }

    fun forget(id: FolderId) {
        places.remove(id)?.job?.cancel()
        if (carried == id && held) cancel()
    }

    /** How far from where it was laid out [id] is drawn. */
    fun offset(id: FolderId, rest: Float): Float {
        val place = places[id] ?: return 0f
        val shown = place.shown ?: return 0f
        return (if (held && carries(id)) carriedTop() + place.rest - top(carried!!) else shown.value) - rest
    }

    /** The carried row stays by the list, however far the finger goes. */
    private fun carriedTop(): Float {
        val first = rows.firstOrNull()?.folder?.id ?: return base
        val last = rows.last().folder.id
        val reach = height(carried!!) * 0.4f
        val least = top(first) - reach
        return (base + gone).coerceIn(least, maxOf(least, top(last) + height(last) - slotHeight + reach))
    }

    private fun Place.go(to: Float) {
        val drawn = shown ?: return
        if (goal == to) return
        goal = to
        job?.cancel()
        job = scope.launch { drawn.animateTo(to, spring(dampingRatio = 0.8f, stiffness = 520f)) }
    }

    /** From here on rows are drawn where they are told to be, starting from where they are. */
    private fun float() {
        places.values.forEach { place ->
            if (place.shown != null) return@forEach
            place.shown = Animatable(place.rest)
            place.goal = place.rest
        }
    }

    /** Works out where every row goes with the place open at [gap], and sends them there. */
    private fun aim(withCarried: Boolean = false) {
        val open = gap ?: return
        val block = block()
        val others = rows - block.toSet()
        val at = open.at.coerceIn(0, others.size)
        val now = others.take(at) + block + others.drop(at)
        val space = spacing()
        var y = rows.minOfOrNull { top(it.folder.id) } ?: return
        tops = now.associate { row -> (row.folder.id to y).also { y += height(row.folder.id) + space } }
        order = now.map { it.folder.id }
        slotHeight = block.sumOf { height(it.folder.id).toDouble() }.toFloat() + space * (block.size - 1).coerceAtLeast(0)
        (if (withCarried) now else others).forEach { row -> places[row.folder.id]?.go(tops.getValue(row.folder.id)) }
        val top = tops[carried] ?: return
        val drawn = slotTop
        val depth = slotDepth
        scope.launch { drawn.animateTo(top, spring(dampingRatio = 0.8f, stiffness = 520f)) }
        scope.launch { depth.animateTo(open.depth.toFloat(), spring(dampingRatio = 0.8f, stiffness = 520f)) }
    }

    fun start(id: FolderId) {
        if (rows.none { it.folder.id == id }) return
        settling?.cancel()
        waiting = false
        into = null
        float()
        base = places[id]?.shown?.value ?: top(id)
        gone = 0f
        carried = id
        held = true
        stale = false
        gap = home()
        slotTop = Animatable(top(id))
        slotDepth = Animatable(gap?.depth?.toFloat() ?: 0f)
        aim()
    }

    /** Carries it on by [delta]; returns whether it would now land somewhere else. */
    fun move(delta: Float, folders: List<Folder>): Boolean {
        val id = carried?.takeIf { held } ?: return false
        if (stale) {
            stale = false
            float()
            into = null
            gap = home()
            aim()
        }
        gone += delta
        val y = base + gone + height(id) / 2
        val wasInto = into
        val was = gap
        val space = spacing() / 2
        val open = tops[id] ?: return false
        if (y >= open - space && y < open + slotHeight + space) {
            into = null
            return wasInto != null
        }
        val others = rows - block().toSet()
        if (others.isEmpty()) return false
        // Past either end there is nothing under the finger, but no doubt where the folder should go.
        if (others.all { y < tops.getValue(it.folder.id) }) {
            into = null
            gap = Gap(0, 0, FolderDrop.Before(others.first().folder.id))
        } else if (others.all { y >= tops.getValue(it.folder.id) + height(it.folder.id) }) {
            into = null
            gap = Gap(others.size, 0, FolderDrop.After(others.last { it.depth == 0 }.folder.id))
        } else {
            // The nearest row, for the finger may be over the gap between two.
            val at = others.indices.minBy { i ->
                val top = tops.getValue(others[i].folder.id)
                maxOf(top - y, y - top - height(others[i].folder.id), 0f)
            }
            val (over, depth) = others[at]
            val fraction = ((y - tops.getValue(over.id)) / height(over.id).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val drop = folderDrop(folders, id, over.id, fraction) ?: return false
            into = (drop as? FolderDrop.Inside)?.target
            gap = when (drop) {
                is FolderDrop.Inside -> gap
                is FolderDrop.Before -> Gap(at, depth, drop)
                // Just under a folder that is open is the first place inside it.
                is FolderDrop.After -> if ((others.getOrNull(at + 1)?.depth ?: 0) > depth) Gap(at + 1, depth + 1, FolderDrop.Inside(over.id)) else Gap(at + 1, depth, drop)
            }
        }
        val moved = was?.at != gap?.at || was?.depth != gap?.depth
        if (moved) aim()
        return moved || wasInto != into
    }

    /** Lets go; returns the folder and its new place, or null when it goes back where it was. */
    fun finish(folders: List<Folder>): Pair<FolderId, FolderPlace>? {
        val id = carried?.takeIf { held } ?: return null
        val drop = into?.let { FolderDrop.Inside(it) } ?: gap?.lands
        val place = drop?.let { folderPlace(folders, id, it) }?.takeIf { folderMoves(folders, id, it) }
        putDown(landing = place != null)
        return place?.let { id to it }
    }

    fun cancel() {
        if (held) putDown(landing = false)
    }

    private fun putDown(landing: Boolean) {
        block().forEach { row ->
            val place = places[row.folder.id] ?: return@forEach
            place.job?.cancel()
            place.shown = Animatable(place.rest + offset(row.folder.id, place.rest))
            place.goal = Float.NaN
        }
        held = false
        waiting = landing
        if (!landing) {
            into = null
            gap = home()
        }
        // On its way inside another folder it waits over that one, since only the library knows its row there.
        aim(withCarried = into == null)
        settle()
    }

    /** Lets the rows come to rest, and then leaves them to the layout. */
    private fun settle() {
        settling?.cancel()
        settling = scope.launch {
            // A place the library refused never comes back; the rows go home then.
            if (waiting) withTimeoutOrNull(LibraryAnswers) { snapshotFlow { waiting }.first { !it } }
            waiting = false
            into = null
            gap = null
            order = null
            repeat(2) { withFrameNanos { } }
            places.values.forEach { it.go(it.rest) }
            places.values.mapNotNull { it.job }.joinAll()
            carried = null
            places.values.forEach { it.shown = null }
        }
    }

    /** How far the page scrolls in a frame, with the folder held near its top or foot and more rows that way. */
    internal fun scrollSpeed(): Float {
        val id = carried?.takeIf { held } ?: return 0f
        val last = rows.lastOrNull()?.folder?.id ?: return 0f
        val speed = edgeSpeed(columnTop + base + gone + height(id) / 2 - viewport.top, viewport.height)
        val more = if (speed < 0f) columnTop < viewport.top else columnTop + top(last) + height(last) > viewport.bottom
        // One lifted near an edge isn't on its way there yet.
        return if (more && sign(gone) == sign(speed)) speed else 0f
    }
}

private const val LibraryAnswers = 1500L

/** The reordering of a tree of folders. */
@Composable
internal fun rememberFolderReorder(): FolderReorderState {
    val scope = rememberCoroutineScope()
    return remember { FolderReorderState(scope) }
}

/** The part of the screen the rows of [reorder] scroll in; goes before the scrolling. */
internal fun Modifier.folderReorderViewport(reorder: FolderReorderState): Modifier = onGloballyPositioned { reorder.viewport = it.boundsInRoot() }

/**
 * The column whose children are the rows of [reorder]: it draws the place that is open for the carried folder, set in as
 * deep as the folder would be, and scrolls the page when the folder is held near its top or foot.
 */
@Composable
internal fun Modifier.folderReorderList(reorder: FolderReorderState, folders: List<Folder>, scroll: ScrollableState, side: Dp = 0.dp): Modifier {
    val haptics = LocalHapticFeedback.current
    val all by rememberUpdatedState(folders)
    LaunchedEffect(reorder, reorder.held) {
        if (!reorder.held) return@LaunchedEffect
        // Whether, not how fast: a new speed must not stop a step half-way, or the row would lose the finger.
        snapshotFlow { reorder.scrollSpeed() != 0f }.collectLatest { near ->
            while (near) {
                val speed = reorder.scrollSpeed()
                if (speed == 0f) break
                withFrameNanos { }
                val by = scroll.scrollBy(speed)
                if (abs(by) < 0.5f) break
                if (reorder.move(by, all)) haptics.tick()
            }
        }
    }
    val ink = MaterialTheme.colorScheme.primary
    val open by animateFloatAsState(if (!reorder.held) 0f else if (reorder.into != null) 0.3f else 1f, label = "open place")
    return onGloballyPositioned { reorder.columnTop = it.positionInRoot().y }.drawBehind {
        if (open == 0f) return@drawBehind
        val line = 2.dp.toPx()
        val inset = side.toPx() + line / 2
        val deep = reorder.slotDepth.value * 20.dp.toPx()
        val at = Offset(inset + if (layoutDirection == LayoutDirection.Rtl) 0f else deep, reorder.slotTop.value + line / 2)
        val size = Size(size.width - inset * 2 - deep, reorder.slotHeight - line)
        val round = CornerRadius(16.dp.toPx())
        drawRoundRect(ink, at, size, round, alpha = 0.14f * open)
        drawRoundRect(ink, at, size, round, style = Stroke(line), alpha = 0.7f * open)
    }
}

/**
 * A folder row's part in a [reorder]: it makes room for a carried folder, and follows the finger while it is the one
 * carried, lifted off the page. Over a folder it would go inside of it draws back to its end, so that one shows. A long
 * press anywhere on it lifts it, unless [gesture] is off; its handle, in the first [grip] of it, does at once.
 */
@Composable
internal fun Modifier.folderReorderRow(
    reorder: FolderReorderState,
    folder: Folder,
    folders: List<Folder>,
    onPlace: (FolderId, FolderPlace) -> Unit,
    gesture: Boolean = true,
    grip: Dp = 0.dp,
): Modifier {
    DisposableEffect(folder.id) { onDispose { reorder.forget(folder.id) } }
    val carried = reorder.carries(folder.id)
    val lifted = carried && reorder.held
    val lift by animateFloatAsState(if (lifted) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "lift")
    val tuck by animateFloatAsState(if (lifted && reorder.into != null) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "tuck")
    val shape = MaterialTheme.shapes.large
    return zIndex(if (reorder.carried == folder.id) 2f else if (carried) 1f else 0f)
        .then(if (gesture) Modifier.folderReorderDrag(reorder, folder, folders, onPlace, grip) else Modifier)
        .layout { measurable, constraints ->
            val row = measurable.measure(constraints)
            layout(row.width, row.height) {
                val rest = coordinates?.positionInParent()?.y ?: 0f
                if (coordinates != null) reorder.placed(folder.id, rest, row.height.toFloat())
                row.placeWithLayer(0, 0) {
                    translationY = reorder.offset(folder.id, rest)
                    // Drawn back towards the end, but still large enough to read where it goes.
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val size = 1f + 0.03f * lift - 0.21f * tuck
                    translationX = row.width * 0.2f * tuck * if (rtl) -1 else 1
                    scaleX = size
                    scaleY = size
                    transformOrigin = TransformOrigin(if (rtl) 0.04f else 0.96f, 0.5f)
                    shadowElevation = 12.dp.toPx() * lift.coerceAtLeast(0f)
                    this.shape = shape
                }
            }
        }
}

/**
 * Carries the folder of this row: at once by its handle, the first [grip] of the row, and after a hold anywhere else on it.
 * It sits outside what moves with the finger: a finger that stays at one place of what it touches isn't heard from.
 */
@Composable
private fun Modifier.folderReorderDrag(
    reorder: FolderReorderState,
    folder: Folder,
    folders: List<Folder>,
    onPlace: (FolderId, FolderPlace) -> Unit,
    grip: Dp,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val all by rememberUpdatedState(folders)
    val place by rememberUpdatedState(onPlace)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return pointerInput(folder.id, grip, rtl) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val byHandle = (if (rtl) size.width - down.position.x else down.position.x) < grip.toPx()
            val taken = (if (byHandle) awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } else awaitLongPressOrCancellation(down.id)) ?: return@awaitEachGesture
            haptics.threshold()
            reorder.start(folder.id)
            try {
                val done = drag(taken.id) { change ->
                    if (reorder.move(change.positionChange().y, all)) haptics.tick()
                    change.consume()
                }
                if (!done) return@awaitEachGesture
                currentEvent.changes.forEach { if (it.changedToUp()) it.consume() }
                val landed = reorder.finish(all)
                if (landed == null) {
                    haptics.drop()
                } else {
                    haptics.confirm()
                    place(landed.first, landed.second)
                }
            } finally {
                reorder.cancel()
            }
        }
    }
}

/** The name a carried folder shows: behind the name of the folder it would go inside of, so its new place can be read. */
internal fun FolderReorderState.nameOf(folder: Folder, folders: List<Folder>): String {
    val inside = into?.takeIf { carried == folder.id } ?: return folder.name
    return folders.firstOrNull { it.id == inside }?.let { "${it.name} › ${folder.name}" } ?: folder.name
}
