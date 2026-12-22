// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.InkOnBlock
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Draws every block's ink over the note: [tops] gives where each block's top is. [faded] strokes are being erased. */
internal fun DrawScope.drawNoteInk(
    page: InkPage,
    blocks: List<Block>,
    tops: Map<Any, Float>,
    paper: Color,
    cache: MutableMap<Stroke, List<InkPiece>>,
    faded: Set<String> = emptySet(),
) {
    for (block in blocks) {
        if (block.ink.isEmpty()) continue
        val top = tops[block.id.value] ?: continue
        for ((place, strokes) in page.placed(block)) {
            translate(place.x, top) { drawInk(strokes, place.scale, paper, cache, faded) }
        }
    }
}

/**
 * The ink over a note, lying on its [blocks] as [listState] shows them, the first being row [firstRow] of the list.
 *
 * While [drawing], one finger, a mouse or a pen writes over whatever is there; two fingers, or the wheel, scroll the
 * note, and once a pen has touched the page one finger scrolls it too, so a resting palm leaves no marks. Each stroke
 * goes to the block behind it as it is lifted, one change and one undo step.
 */
@Composable
internal fun NoteInk(
    controller: EditorController,
    blocks: List<Block>,
    listState: LazyListState,
    firstRow: Int,
    page: InkPage,
    drawing: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!drawing && blocks.none { it.ink.isNotEmpty() }) return
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val paper = SheafTheme.extras.paper
    val scope = rememberCoroutineScope()
    val fling = ScrollableDefaults.flingBehavior()
    val rtlPage = LocalLayoutDirection.current == LayoutDirection.Rtl
    val cache = remember(controller) { HashMap<Stroke, List<InkPiece>>() }
    val places = remember(controller) { BlockTops() }
    val live = remember { LiveStroke() }
    val erasing = remember { SnapshotStateMap<String, BlockId>() }
    var stylusSeen by remember { mutableStateOf(false) }
    val keys = remember(blocks) { blocks.map { it.id.value } }
    // A gesture reads the page as it is now, so a note changed from another device never restarts a stroke.
    val now by rememberUpdatedState(Triple(blocks, keys, page))
    val perUnit = with(density) { 1.dp.toPx() } / INK_UNITS_PER_DP

    fun tops(): Map<Any, Float> {
        val info = listState.layoutInfo
        val shift = -info.viewportStartOffset
        val rows = info.visibleItemsInfo.map { BlockTops.Row(it.index, it.key, it.offset + shift, it.size) }
        return places.of(rows, now.second, firstRow, info.viewportSize.width)
    }

    fun addPoint(at: Offset, type: PointerType, pressure: Float) {
        val p = if (type == PointerType.Stylus && InkChoice.tool == DrawTool.Pen) (pressure * 100).roundToInt() else null
        live.add((at.x / perUnit).roundToInt(), (at.y / perUnit).roundToInt(), p)
    }

    fun eraseAt(at: Offset) {
        val radius = with(density) { 14.dp.toPx() }
        val tops = tops()
        for (block in now.first) {
            if (block.ink.isEmpty()) continue
            for (id in now.third.touched(block, tops[block.id.value] ?: continue, at, radius)) {
                if (erasing.put(id, block.id) == null) haptics.tick()
            }
        }
    }

    fun lift() {
        val stroke = live.chosen()
        live.clear()
        if (stroke == null) return
        val (_, _, at) = now
        val tops = tops()
        val rows = listState.layoutInfo.visibleItemsInfo.associate { it.key to it.size.toFloat() }
        val byId = now.first.associateBy { it.id }
        val ys = (0 until stroke.pointCount).map { stroke.y(it) * perUnit }
        // A block out of sight can't have been drawn on, unless none is in sight.
        val inSight = now.first.mapNotNull { b -> tops[b.id.value]?.let { y -> rows[b.id.value]?.let { h -> Triple(b.id, y, h) } } }
        val candidates = inSight.ifEmpty { now.first.mapNotNull { b -> tops[b.id.value]?.let { Triple(b.id, it, 0f) } } }
        val block = byId[blockUnder(ys.min(), ys.max(), candidates) ?: return] ?: return
        controller.addInk(block.id, at.over(stroke, perUnit, block, tops.getValue(block.id.value), block.readsFromRight(rtlPage)))
    }

    val input = if (!drawing) {
        Modifier
    } else {
        Modifier
            .semantics { contentDescription = strings.drawOnNoteCanvas }
            .pointerInput(controller) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                        listState.dispatchRawDelta(delta.y * 48f)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .pointerInput(controller) {
                var glide: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    glide?.cancel()
                    if (down.type == PointerType.Stylus || down.type == PointerType.Eraser) stylusSeen = true
                    var scrolls = down.type == PointerType.Touch && stylusSeen
                    val erases = down.type == PointerType.Eraser || InkChoice.tool == DrawTool.Eraser
                    val velocity = VelocityTracker()
                    live.clear()
                    erasing.clear()
                    if (!scrolls) if (erases) eraseAt(down.position) else addPoint(down.position, down.type, down.pressure)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break
                        if (pressed >= 2 && !scrolls) {
                            // A second finger: this was a scroll all along, not a mark.
                            scrolls = true
                            live.clear()
                            erasing.clear()
                        }
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (scrolls) {
                            listState.dispatchRawDelta(-event.calculatePan().y)
                            (change ?: event.changes.first()).let { velocity.addPosition(it.uptimeMillis, it.position) }
                        } else if (change != null) {
                            for (h in change.historical) if (erases) eraseAt(h.position) else addPoint(h.position, change.type, change.pressure)
                            if (erases) eraseAt(change.position) else addPoint(change.position, change.type, change.pressure)
                        }
                        event.changes.forEach { it.consume() }
                    }
                    when {
                        scrolls -> {
                            val speed = -velocity.calculateVelocity().y
                            glide = scope.launch { listState.scroll { with(fling) { performFling(speed) } } }
                        }
                        erases -> {
                            controller.eraseInk(erasing.entries.groupBy({ it.value }, { it.key }).map { (block, ids) -> InkOnBlock(block, ids) })
                            erasing.clear()
                        }
                        else -> lift()
                    }
                }
            }
    }
    Canvas(modifier.clipToBounds().then(input)) {
        drawNoteInk(page, blocks, tops(), paper, cache, faded = erasing.keys)
        live.tick // redraw as the stroke grows
        live.chosen()?.let { drawInk(listOf(it), perUnit, paper) }
    }
}

/** Whether a block reads from the right, by its own words, or as the page does when it has none. */
internal fun Block.readsFromRight(rtlPage: Boolean): Boolean {
    val direction = (kind as? BlockKind.Table)?.let(::tableDirection) ?: directionOf(text)
    return if (direction == null) rtlPage else direction == TextDirection.Rtl
}

/** The stroke under way with the tool, colour and width chosen. */
internal fun LiveStroke.chosen(): Stroke? {
    val tool = if (InkChoice.tool == DrawTool.Marker) InkTool.Marker else InkTool.Pen
    val widths = if (tool == InkTool.Marker) Ink.markerWidths else Ink.penWidths
    return stroke(tool, InkChoice.color, widths[InkChoice.width.coerceIn(0, 2)])
}
