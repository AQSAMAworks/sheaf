// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkFill
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** The box round a stroke's points, in canvas units. */
internal val Stroke.box: Rect get() = bounds.let { Rect(it[0].toFloat(), it[1].toFloat(), it[2].toFloat(), it[3].toFloat()) }

/** How round a rectangle's corners are; the core's `drawing.rs` works out the same. */
internal fun cornerRadius(width: Float, height: Float): Float = min(min(width, height) * .18f, 40f)

/** The line round a shape, or along a line or an arrow, without the arrow's head. */
internal fun Stroke.outline(): Path = Path().apply {
    val b = box
    when (tool) {
        InkTool.Rectangle -> {
            val r = cornerRadius(b.width, b.height)
            moveTo(b.left + r, b.top)
            lineTo(b.right - r, b.top)
            quadraticTo(b.right, b.top, b.right, b.top + r)
            lineTo(b.right, b.bottom - r)
            quadraticTo(b.right, b.bottom, b.right - r, b.bottom)
            lineTo(b.left + r, b.bottom)
            quadraticTo(b.left, b.bottom, b.left, b.bottom - r)
            lineTo(b.left, b.top + r)
            quadraticTo(b.left, b.top, b.left + r, b.top)
            close()
        }
        InkTool.Ellipse -> addOval(b)
        InkTool.Diamond -> {
            moveTo(b.center.x, b.top)
            lineTo(b.right, b.center.y)
            lineTo(b.center.x, b.bottom)
            lineTo(b.left, b.center.y)
            close()
        }
        else -> {
            moveTo(x(0).toFloat(), y(0).toFloat())
            lineTo(x(pointCount - 1).toFloat(), y(pointCount - 1).toFloat())
        }
    }
}

/** The head of an arrow, at its second point; null for an arrow that goes nowhere. */
internal fun Stroke.arrowHead(): Path? {
    val (x0, y0) = x(0).toFloat() to y(0).toFloat()
    val (x1, y1) = x(1).toFloat() to y(1).toFloat()
    val along = hypot(x1 - x0, y1 - y0)
    if (along == 0f) return null
    val long = min(width * 4f + 18f, along * .6f)
    val turn = atan2(y1 - y0, x1 - x0)
    return Path().apply {
        for ((i, side) in listOf(-1f, 1f).withIndex()) {
            val a = turn + PI.toFloat() - side * .45f
            val (x, y) = x1 + long * cos(a) to y1 + long * sin(a)
            if (i == 0) {
                moveTo(x, y)
                lineTo(x1, y1)
            } else {
                lineTo(x, y)
            }
        }
    }
}

/** The corners of a closed shape, or enough of its rim, in turn. */
internal fun Stroke.rim(): List<Offset> {
    val b = box
    return when (tool) {
        InkTool.Diamond -> listOf(b.topCenter, b.centerRight, b.bottomCenter, b.centerLeft)
        InkTool.Ellipse -> List(32) { i ->
            val a = i * 2 * PI / 32
            Offset(b.center.x + b.width / 2 * cos(a).toFloat(), b.center.y + b.height / 2 * sin(a).toFloat())
        }
        else -> listOf(b.topLeft, b.topRight, b.bottomRight, b.bottomLeft)
    }
}

/** How far ([x], [y]) is from the rim of a closed shape. */
internal fun Stroke.fromRim(x: Float, y: Float): Float {
    val rim = rim()
    return rim.indices.minOf { i ->
        val (a, b) = rim[i] to rim[(i + 1) % rim.size]
        distanceToSegment(x, y, a.x, a.y, b.x, b.y)
    }
}

/** Whether ([x], [y]) is inside a closed shape, filled or not. */
internal fun Stroke.holds(x: Float, y: Float): Boolean {
    val rim = rim()
    var inside = false
    for (i in rim.indices) {
        val (a, b) = rim[i] to rim[(i + 1) % rim.size]
        if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) inside = !inside
    }
    return inside
}

/** Two points on the canvas's own grid of whole units. */
private fun points(from: Offset, to: Offset): IntArray = intArrayOf(from.x.roundToInt(), from.y.roundToInt(), to.x.roundToInt(), to.y.roundToInt())

/** The same stroke with every point where [to] puts it. */
internal inline fun Stroke.mapped(to: (Offset) -> Offset): Stroke {
    val out = IntArray(points.size)
    for (i in 0 until pointCount) to(Offset(x(i).toFloat(), y(i).toFloat())).let {
        out[2 * i] = it.x.roundToInt()
        out[2 * i + 1] = it.y.roundToInt()
    }
    return copy(points = out)
}

/** The box round all of these, their lines' width in it too. */
internal fun List<Stroke>.box(): Rect? = takeIf { it.isNotEmpty() }?.map { s -> if (s.tool == InkTool.Text) s.box else s.box.inflate(s.width / 2f) }
    ?.reduce { a, b -> Rect(min(a.left, b.left), min(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }

/** Whether these keep their proportions when they are made larger: anything but a single box. */
internal val List<Stroke>.keepsShape: Boolean get() = singleOrNull()?.tool?.isClosed != true

/** What is drawn in [from] drawn in [to] instead. Letters grow with their box; lines keep their thickness. */
internal fun Stroke.fitted(from: Rect, to: Rect): Stroke {
    val sx = if (from.width > 0f) to.width / from.width else 1f
    val sy = if (from.height > 0f) to.height / from.height else 1f
    val moved = mapped { Offset(to.left + (it.x - from.left) * sx, to.top + (it.y - from.top) * sy) }
    return if (tool == InkTool.Text) moved.copy(width = (width * sy).roundToInt().coerceIn(MIN_LETTERS, MAX_LETTERS)) else moved
}

/** The least and the most a letter can be, in canvas units. */
internal const val MIN_LETTERS = 20
internal const val MAX_LETTERS = 400

/** How near an end of a line has to come to a shape to hold on to it, in canvas units. */
private const val HOLDS_ON = 46f

/**
 * [all] after what is in [moved] has been changed by [change]. The ends of lines and arrows that touch a shape among them
 * go with it, as they do on a board with pins, and so do the words written in one.
 */
internal fun changedTogether(all: List<Stroke>, moved: Set<String>, change: (Stroke) -> Stroke): List<Stroke> {
    val held = all.filter { it.id in moved && (it.tool.isClosed || it.tool == InkTool.Text) }
    return all.map { s ->
        if (s.id in moved) return@map change(s)
        if (s.tool == InkTool.Text) {
            val middle = s.box.center
            val (from, to) = held.lastOrNull { it.tool.isClosed && it.holds(middle.x, middle.y) }?.let { it.box to change(it).box } ?: return@map s
            val by = Offset(to.left + (middle.x - from.left) * to.width / from.width, to.top + (middle.y - from.top) * to.height / from.height) - middle
            return@map if (by == Offset.Zero) s else s.mapped { it + by }
        }
        if (s.tool != InkTool.Arrow && s.tool != InkTool.Line) return@map s
        val ends = List(2) { i ->
            val at = Offset(s.x(i).toFloat(), s.y(i).toFloat())
            val on = held.lastOrNull { it.holds(at.x, at.y) || it.fromRim(at.x, at.y) < HOLDS_ON } ?: return@List at
            val (from, to) = on.box to change(on).box
            Offset(
                if (from.width > 0) to.left + (at.x - from.left) * to.width / from.width else at.x + to.left - from.left,
                if (from.height > 0) to.top + (at.y - from.top) * to.height / from.height else at.y + to.top - from.top,
            )
        }
        points(ends[0], ends[1]).let { if (it.contentEquals(s.points)) s else s.copy(points = it) }
    }
}

/** Where the end of a line at [at] goes: to the middle of a side of a shape near it, or of the shape itself; null when none is near. */
internal fun heldBy(shapes: List<Stroke>, at: Offset): Offset? = shapes.asReversed().firstNotNullOfOrNull { s ->
    if (!s.tool.isClosed) return@firstNotNullOfOrNull null
    val b = s.box
    listOf(b.topCenter, b.centerRight, b.bottomCenter, b.centerLeft).filter { (it - at).getDistance() < HOLDS_ON }.minByOrNull { (it - at).getDistance() }
}

/**
 * The shape a finger draws from [from] to [to]: a line close to straight across, up or at half of a right angle is made so,
 * and a box close to a square is one. Its ends hold on to the [shapes] they come near.
 */
internal fun shapeBetween(tool: InkTool, from: Offset, to: Offset, shapes: List<Stroke> = emptyList()): IntArray {
    if (!tool.isShape || tool == InkTool.Text) return points(from, to)
    if (!tool.isClosed) {
        val start = heldBy(shapes, from) ?: from
        heldBy(shapes, to)?.let { if (it != start) return points(start, it) }
        val long = (to - start).getDistance()
        val turn = atan2(to.y - start.y, to.x - start.x)
        val eighth = (PI / 4).toFloat()
        val near = (turn / eighth).roundToInt() * eighth
        return if (abs(turn - near) < .07f) points(start, start + Offset(cos(near), sin(near)) * long) else points(start, to)
    }
    val (w, h) = abs(to.x - from.x) to abs(to.y - from.y)
    val side = maxOf(w, h)
    if (abs(w - h) > side * .06f) return points(from, to)
    return points(from, from + Offset(if (to.x < from.x) -side else side, if (to.y < from.y) -side else side))
}

/**
 * What someone meant who drew [path] by hand and then held still: a line, a rectangle, an ellipse or a diamond, as its two
 * points; null when it is none of them.
 */
internal fun meant(path: List<Offset>): Pair<InkTool, IntArray>? {
    if (path.size < 6) return null
    val box = Rect(path.minOf { it.x }, path.minOf { it.y }, path.maxOf { it.x }, path.maxOf { it.y })
    val across = hypot(box.width, box.height)
    if (across < 60f) return null
    val (first, last) = path.first() to path.last()
    val chord = (last - first).getDistance()
    if (chord > across * .8f) {
        val off = path.maxOf { distanceToSegment(it.x, it.y, first.x, first.y, last.x, last.y) }
        return if (off < chord * .09f) InkTool.Line to shapeBetween(InkTool.Line, first, last) else null
    }
    if (chord > across * .3f || box.width < across * .12f || box.height < across * .12f) return null
    val ends = shapeBetween(InkTool.Rectangle, box.topLeft, box.bottomRight)
    return listOf(InkTool.Ellipse, InkTool.Rectangle, InkTool.Diamond)
        .map { tool ->
            val shape = Stroke("", tool, InkColor.Ink, 1, points(box.topLeft, box.bottomRight))
            tool to sqrt(path.map { shape.fromRim(it.x, it.y).let { d -> d * d } }.average()).toFloat() / across
        }
        .minBy { it.second }
        .takeIf { it.second < .055f }
        ?.let { it.first to ends }
}

/** The topmost of these at ([x], [y]) within [reach]; a shape without a fill is taken by its rim, or by its inside when [inside]. */
internal fun List<Stroke>.at(x: Float, y: Float, reach: Float, inside: Boolean): Stroke? =
    lastOrNull { it.touches(x, y, reach) } ?: if (inside) filter { it.tool.isClosed && it.holds(x, y) }.minByOrNull { it.box.width * it.box.height } else null

/** Whether the shape covers what is under it, or shows it. */
internal val Stroke.isFilled: Boolean get() = tool.isClosed && fill != InkFill.None
