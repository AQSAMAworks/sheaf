// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.Stroke
import kotlin.math.roundToInt

/** Units of ink to one dp at the default text size, over text and tables; kept in step with the core's `ink.rs`. */
internal const val INK_UNITS_PER_DP = 5f

/** How far outside the text's column the page's edges lie, in dp: ink may be written in the margin. */
private const val PAGE_MARGIN_DP = 48f

/**
 * How far above a picture its ink counts from, in units of ink: the room a picture had above it on a phone when all ink over
 * one was drawn at the page's width, so what was written then stays on its place.
 */
internal const val INK_ABOVE_PICTURE = 23f

/** The furthest from its block's corner ink may lie; the core moves points beyond it to the edge. */
private const val INK_REACH = 40_000

/**
 * The page ink lies on, in pixels: its text column runs from [left] to [right] in a view [width] wide, and [dp] is
 * one dp at the note's own text size. [pictures] are where its pictures lie: ink over one keeps to it, however large it is
 * shown and wherever it stands. [columns] are from where to where the lines go that stand beside a picture.
 */
internal data class InkPage(val left: Float, val right: Float, val width: Float, val dp: Float, val pictures: Map<BlockId, PicturePlace> = emptyMap(), val columns: Map<BlockId, Pair<Float, Float>> = emptyMap())

/** Whether ink over this block grows with the page, as the block does: it is a picture or a drawing. */
internal val BlockKind.growsWithPage: Boolean get() = this is BlockKind.Image || this is BlockKind.Drawing

/** Where some strokes of a block lie: their origin [x] in the view, and [scale] pixels to a unit. Their y counts from [y] under the block's top. */
internal class InkPlace(val x: Float, val scale: Float, val y: Float = 0f)

/**
 * The place of [block]'s ink on this page; [fromRight] for strokes kept by their distance from the right edge, as
 * those over a right-to-left line are. Ink written on a wider page is drawn smaller, just enough to fit.
 */
internal fun InkPage.place(block: Block, fromRight: Boolean): InkPlace {
    if (block.kind is BlockKind.Image) pictures[block.id]?.let { picture ->
        val scale = picture.width / DrawingCanvas.WIDTH
        return InkPlace(picture.x, scale, picture.y - INK_ABOVE_PICTURE * scale)
    }
    val (left, right) = columns[block.id] ?: (left to right)
    if (block.kind.growsWithPage) return InkPlace(left, (right - left) / DrawingCanvas.WIDTH)
    val margin = PAGE_MARGIN_DP * dp
    val edge = if (fromRight) right + margin else left - margin
    val room = if (fromRight) edge else width - edge
    var furthest = 0
    for (stroke in block.ink) {
        if (stroke.fromRight != fromRight) continue
        for (i in 0 until stroke.pointCount) furthest = maxOf(furthest, if (fromRight) -stroke.x(i) else stroke.x(i))
    }
    val scale = dp / INK_UNITS_PER_DP
    return InkPlace(edge, if (furthest * scale > room && room > 0f) room / furthest else scale)
}

/** Whether the stroke is kept by its distance from the page's right edge. */
internal val Stroke.fromRight: Boolean get() = x(0) < 0

/** [block]'s ink with where each part of it lies on this page. */
internal fun InkPage.placed(block: Block): List<Pair<InkPlace, List<Stroke>>> {
    if (block.ink.isEmpty()) return emptyList()
    if (block.kind.growsWithPage) return listOf(place(block, false) to block.ink)
    val (right, left) = block.ink.partition { it.fromRight }
    return buildList {
        if (left.isNotEmpty()) add(place(block, false) to left)
        if (right.isNotEmpty()) add(place(block, true) to right)
    }
}

/**
 * [stroke], drawn in the view with [perUnit] pixels to a unit, as ink over [block] whose top is at [top].
 * [rightToLeft] says the block reads from the right, so its ink keeps its distance from that side.
 */
internal fun InkPage.over(stroke: Stroke, perUnit: Float, block: Block, top: Float, rightToLeft: Boolean): Stroke {
    val fromRight = rightToLeft && !block.kind.growsWithPage
    val place = place(block, fromRight)
    val points = IntArray(stroke.points.size)
    for (i in 0 until stroke.pointCount) {
        val x = ((stroke.x(i) * perUnit - place.x) / place.scale).roundToInt()
        points[2 * i] = when {
            block.kind.growsWithPage -> x.coerceIn(-INK_REACH, INK_REACH)
            // Its side is told by the sign, so no point of it may cross over.
            fromRight -> x.coerceIn(-INK_REACH, -1)
            else -> x.coerceIn(0, INK_REACH)
        }
        points[2 * i + 1] = ((stroke.y(i) * perUnit - top - place.y) / place.scale).roundToInt().coerceIn(-INK_REACH, INK_REACH)
    }
    val width = (stroke.width * perUnit / place.scale).roundToInt().coerceIn(1, 400)
    return stroke.copy(width = width, points = points)
}

/** The ids of [block]'s strokes an eraser of [radius] pixels at [at] touches, the block's top being at [top]. */
internal fun InkPage.touched(block: Block, top: Float, at: Offset, radius: Float): List<String> = placed(block).flatMap { (place, strokes) ->
    val x = (at.x - place.x) / place.scale
    val y = (at.y - top - place.y) / place.scale
    strokes.filter { it.touches(x, y, radius / place.scale) }.map { it.id }
}

/** How far below its block's top [block]'s ink reaches, in pixels; 0 when none does. */
internal fun InkPage.inkBottom(block: Block): Float = placed(block).maxOfOrNull { (place, strokes) ->
    place.y + strokes.maxOf { s -> (0 until s.pointCount).maxOf { s.y(it) } + s.width } * place.scale
}?.coerceAtLeast(0f) ?: 0f

/**
 * Where each block's top is in the view, also for those scrolled just out of it, whose ink may still reach in: a lazy
 * list knows only what it shows, so heights are remembered as rows go by.
 */
internal class BlockTops {
    private val heights = HashMap<Any, Int>()
    private var width = -1

    /** One row the list shows: its [index] in the list, its [key], its top and its height. */
    class Row(val index: Int, val key: Any, val top: Int, val height: Int)

    /** The tops of [keys] (the blocks, the first being row [first] of the list) with [rows] on screen. */
    fun of(rows: List<Row>, keys: List<Any>, first: Int, viewWidth: Int): Map<Any, Float> {
        // Every line may break elsewhere at another width.
        if (viewWidth != width) heights.clear()
        width = viewWidth
        rows.forEach { heights[it.key] = it.height }
        val out = HashMap<Any, Float>()
        val shown = rows.filter { it.index in first..first + keys.size }
        val top = shown.firstOrNull() ?: rows.lastOrNull { it.index < first }?.let { above ->
            // Only what stands before the blocks is on screen: they start under it.
            Row(first, Unit, above.top + above.height, 0)
        } ?: return out
        for (row in shown) if (row.index - first < keys.size) out[row.key] = row.top.toFloat()
        var y = top.top.toFloat()
        for (i in top.index - first - 1 downTo 0) {
            y -= heights[keys[i]] ?: break
            out[keys[i]] = y
        }
        val last = shown.lastOrNull() ?: top
        y = (last.top + last.height).toFloat()
        for (i in last.index - first + shown.size.coerceAtMost(1) until keys.size) {
            out[keys[i]] = y
            y += heights[keys[i]] ?: break
        }
        return out
    }
}

/**
 * The block a stroke reaching from [top] to [bottom] was drawn on: the one behind its middle, or the nearest when
 * that is above or below them all. [tops] are the blocks' tops, in order, with their heights.
 */
internal fun blockUnder(top: Float, bottom: Float, tops: List<Triple<BlockId, Float, Float>>): BlockId? {
    val middle = (top + bottom) / 2
    return (tops.firstOrNull { (_, y, h) -> middle >= y && middle < y + h } ?: tops.minByOrNull { (_, y, h) -> if (middle < y) y - middle else middle - (y + h) })?.first
}
