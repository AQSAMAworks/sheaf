// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.pointer.PointerEvent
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
import app.sheaf.core.designsystem.keepsPinch
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.InkOnBlock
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
    letters: TextMeasurer,
    cache: MutableMap<Stroke, List<InkPiece>>,
    faded: Set<String> = emptySet(),
) {
    for (block in blocks) {
        if (block.ink.isEmpty()) continue
        val top = tops[block.id.value] ?: continue
        for ((place, strokes) in page.placed(block)) {
            translate(place.x, top + place.y) { drawInk(strokes, place.scale, paper, letters, cache, faded) }
        }
    }
}

/**
 * The ink over a note, lying on its [rows] as [listState] shows them, the first being row [firstRow] of the list.
 *
 * While [drawing], one finger, a mouse or a pen writes over whatever is there; two fingers, or the wheel, scroll the
 * note, and once a pen has touched the page one finger scrolls it too, so a resting palm leaves no marks. Each stroke
 * goes to the block behind it as it is lifted, one change and one undo step.
 */
@Composable
internal fun NoteInk(
    controller: EditorController,
    rows: List<PageRow>,
    listState: LazyListState,
    firstRow: Int,
    page: InkPage,
    /** Where the pictures of a row are that carries its ink itself, from the row's top. */
    placed: (PageRow, Float) -> Map<BlockId, PicturePlace>,
    /** Where a line stands that is beside a picture: its top, and from where to where its words go. */
    lineAt: (BlockId) -> Rect?,
    drawing: Boolean,
    modifier: Modifier = Modifier,
) {
    val inked = remember(rows) { rows.any { row -> row.blocks.any { it.ink.isNotEmpty() } || row.beside.any { it.ink.isNotEmpty() } } }
    if (!drawing && !inked) return
    val blocks = remember(rows) { rows.flatMap { it.blocks + it.beside } }
    // What its row draws with it isn't drawn here again.
    val drawn = remember(rows) { rows.flatMap { if (it.carriesInk) it.beside else it.blocks + it.beside } }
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
    val letters = rememberTextMeasurer(0)
    if (drawing) PerfectsWhenHeld(live)
    val erasing = remember { SnapshotStateMap<String, BlockId>() }
    val pen = remember { PenSeen() }
    val keys = remember(rows) { rows.map { it.head.id.value } }
    // A gesture reads the page as it is now, so a note changed from another device never restarts a stroke.
    val now by rememberUpdatedState(OnPage(rows, blocks, keys, page))
    val perUnit = with(density) { 1.dp.toPx() } / INK_UNITS_PER_DP

    fun tops(): Map<Any, Float> {
        val info = listState.layoutInfo
        val shift = -info.viewportStartOffset
        val shown = info.visibleItemsInfo.map { BlockTops.Row(it.index, it.key, it.offset + shift, it.size) }
        val tops = places.of(shown, now.keys, firstRow, info.viewportSize.width)
        if (now.rows.size == now.blocks.size) return tops
        // Pictures side by side have the top of their row, and a line beside one its own.
        return buildMap {
            for (row in now.rows) tops[row.head.id.value]?.let { top ->
                row.blocks.forEach { put(it.id.value, top) }
                row.beside.forEach { put(it.id.value, lineAt(it.id)?.top ?: top) }
            }
        }
    }

    fun addPoint(at: Offset, type: PointerType, pressure: Float) {
        val p = if (type == PointerType.Stylus && InkChoice.tool == DrawTool.Pen) (pressure * 100).roundToInt() else null
        live.add((at.x / perUnit).roundToInt(), (at.y / perUnit).roundToInt(), p)
    }

    fun eraseAt(at: Offset) {
        val radius = with(density) { 14.dp.toPx() }
        val tops = tops()
        val page = now.page.withMoved(now.rows, tops, placed, lineAt)
        for (block in now.blocks) {
            if (block.ink.isEmpty()) continue
            for (id in page.touched(block, tops[block.id.value] ?: continue, at, radius)) {
                if (erasing.put(id, block.id) == null) haptics.tick()
            }
        }
    }

    fun lift() {
        val stroke = live.chosen()
        live.clear()
        if (stroke == null) return
        val tops = tops()
        val at = now.page.withMoved(now.rows, tops, placed, lineAt)
        val heights = listState.layoutInfo.visibleItemsInfo.associate { it.key to it.size.toFloat() }
        val heads = now.rows.map { it.head }
        val ys = (0 until stroke.pointCount).map { stroke.y(it) * perUnit }
        val xs = (0 until stroke.pointCount).map { stroke.x(it) * perUnit }
        // A block out of sight can't have been drawn on, unless none is in sight.
        val inSight = heads.mapNotNull { b -> tops[b.id.value]?.let { y -> heights[b.id.value]?.let { h -> Triple(b.id, y, h) } } }
        val candidates = inSight.ifEmpty { heads.mapNotNull { b -> tops[b.id.value]?.let { Triple(b.id, it, 0f) } } }
        val under = blockUnder(ys.min(), ys.max(), candidates) ?: return
        val block = at.pictureUnder((xs.min() + xs.max()) / 2, now.rows.firstOrNull { it.head.id == under } ?: return)
        controller.addInk(block.id, at.over(stroke, perUnit, block, tops.getValue(block.id.value), block.readsFromRight(rtlPage)))
    }

    val input = if (!drawing) {
        Modifier
    } else {
        Modifier
            .claimsPage()
            .keepsPinch()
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
                inkGestures(pen, object : InkSurface {
                    private var glide: Job? = null
                    private var velocity = VelocityTracker()

                    override fun touched() {
                        glide?.cancel()
                        velocity = VelocityTracker()
                    }

                    override fun clear() {
                        live.clear()
                        erasing.clear()
                    }

                    override fun draw(at: Offset, type: PointerType, pressure: Float) = addPoint(at, type, pressure)

                    override fun erase(at: Offset) = eraseAt(at)

                    override fun move(event: PointerEvent) {
                        listState.dispatchRawDelta(-event.calculatePan().y)
                        event.changes.first().let { velocity.addPosition(it.uptimeMillis, it.position) }
                    }

                    override fun finish(gesture: InkGesture) = when (gesture) {
                        InkGesture.Move -> {
                            val speed = -velocity.calculateVelocity().y
                            glide = scope.launch { listState.scroll { with(fling) { performFling(speed) } } }
                        }
                        InkGesture.Erase -> {
                            controller.eraseInk(erasing.entries.groupBy({ it.value }, { it.key }).map { (block, ids) -> InkOnBlock(block, ids) })
                            erasing.clear()
                        }
                        else -> lift()
                    }
                })
            }
    }
    Canvas(modifier.clipToBounds().then(input)) {
        val tops = tops()
        drawNoteInk(page.withBeside(rows, tops, placed, lineAt), drawn, tops, paper, letters, cache, faded = erasing.keys)
        live.tick // redraw as the stroke grows
        live.chosen()?.let { drawInk(listOf(it), perUnit, paper, letters) }
    }
}

/** This page with the pictures where they are now whose rows move them. */
private fun InkPage.withMoved(rows: List<PageRow>, tops: Map<Any, Float>, placed: (PageRow, Float) -> Map<BlockId, PicturePlace>, lineAt: (BlockId) -> Rect?): InkPage {
    val moved = rows.filter { it.carriesInk }
    val page = withBeside(rows, tops, placed, lineAt)
    if (moved.isEmpty()) return page
    return page.copy(pictures = pictures + moved.mapNotNull { row -> tops[row.head.id.value]?.let { placed(row, it) } }.flatMap { it.entries }.associate { it.key to it.value })
}

/** This page with what is written on that stands beside a picture where it is now. */
private fun InkPage.withBeside(rows: List<PageRow>, tops: Map<Any, Float>, placed: (PageRow, Float) -> Map<BlockId, PicturePlace>, lineAt: (BlockId) -> Rect?): InkPage {
    val beside = rows.flatMap { it.beside }.filter { it.ink.isNotEmpty() }
    if (beside.isEmpty()) return this
    val (own, lines) = beside.partition { it.kind is BlockKind.Image }
    return copy(
        pictures = pictures + own.flatMap { block -> tops[block.id.value]?.let { placed(PageRow(listOf(block)), it) }.orEmpty().entries }.associate { it.key to it.value },
        columns = lines.mapNotNull { block -> lineAt(block.id)?.let { block.id to (it.left to it.right) } }.toMap(),
    )
}

/** The note as it is laid out: its [rows], the [blocks] in them, the [keys] the list knows the rows by, and the [page] under them. */
private class OnPage(val rows: List<PageRow>, val blocks: List<Block>, val keys: List<String>, val page: InkPage)

/** The one of a row's pictures that is behind [x], or nearest to it; the row's block when it holds only one. */
internal fun InkPage.pictureUnder(x: Float, row: PageRow): Block = row.blocks.minBy { block ->
    // One without a place isn't there to be drawn on: a card under the others.
    val place = pictures[block.id] ?: return@minBy Float.MAX_VALUE
    maxOf(place.x - x, x - place.x - place.width, 0f)
}

/** Whether a block reads from the right, by its own words, or as the page does when it has none. */
internal fun Block.readsFromRight(rtlPage: Boolean): Boolean {
    val direction = (kind as? BlockKind.Table)?.let(::tableDirection) ?: directionOf(text)
    return if (direction == null) rtlPage else direction == TextDirection.Rtl
}
