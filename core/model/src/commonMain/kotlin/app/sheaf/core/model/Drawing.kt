// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/** What drew a stroke. */
enum class InkTool {
    /** Solid ink, thinner or thicker with pressure where the device reports it. */
    Pen,

    /** A translucent highlighter of even width. */
    Marker,

    /** A straight line between its two points. */
    Line,

    /** A line with a head at its second point. */
    Arrow,
    Rectangle,
    Ellipse,
    Diamond,

    /** Words, from their first corner to the opposite one; the stroke's width is the size of the letters. */
    Text;

    /** Whether it is drawn from two points and not along a path. */
    val isShape: Boolean get() = this >= Line

    /** Whether it has an inside. */
    val isClosed: Boolean get() = this == Rectangle || this == Ellipse || this == Diamond
}

/** What a closed shape is filled with. */
enum class InkFill {
    None,

    /** A light wash of its colour, through which what is under it shows. */
    Tint,

    /** The paper's colour, so that the shape covers what is under it. */
    Paper,
    Solid,
}

/** A stroke's colour by name; each screen picks the tone of it that reads on its own paper. */
enum class InkColor {
    /** Black on light paper, near white on dark. */
    Ink,

    /** The paper's own colour, to draw over other strokes. */
    Paper,
    Red,
    Orange,
    Yellow,
    Green,
    Blue,
    Purple,
}

/**
 * One stroke of a drawing, in canvas units: the canvas is [DrawingCanvas.WIDTH] wide. [points] holds x and y of
 * each point in turn; [pressure] one value from 0 to 100 per point (50 a normal press), or null when the device
 * gave none. A shape has two points, the corners of its box or the ends of its line, and may have a [fill] and a
 * [dashed] line; [text] is what an [InkTool.Text] says. [id] is stable across devices, and empty for a stroke not added yet.
 */
class Stroke(
    val id: String,
    val tool: InkTool,
    val color: InkColor,
    val width: Int,
    val points: IntArray,
    val pressure: ByteArray? = null,
    val fill: InkFill = InkFill.None,
    val dashed: Boolean = false,
    val text: String = "",
) {
    val pointCount: Int get() = points.size / 2

    fun x(i: Int): Int = points[2 * i]

    fun y(i: Int): Int = points[2 * i + 1]

    /** Pressure at point [i], 0 to 100; 50 when the device gave none. */
    fun pressureAt(i: Int): Int = pressure?.getOrNull(i)?.toInt()?.and(0xFF) ?: 50

    fun withId(id: String): Stroke = copy(id = id)

    /** The same stroke with some of it changed. */
    fun copy(
        id: String = this.id,
        color: InkColor = this.color,
        width: Int = this.width,
        points: IntArray = this.points,
        pressure: ByteArray? = this.pressure,
        fill: InkFill = this.fill,
        dashed: Boolean = this.dashed,
        text: String = this.text,
    ): Stroke = Stroke(id, tool, color, width, points, pressure, fill, dashed, text)

    /** The least and the most x and y of its points: left, top, right, bottom. */
    val bounds: IntArray by lazy(LazyThreadSafetyMode.NONE) {
        val b = intArrayOf(Int.MAX_VALUE, Int.MAX_VALUE, Int.MIN_VALUE, Int.MIN_VALUE)
        for (i in 0 until pointCount) {
            b[0] = minOf(b[0], x(i))
            b[1] = minOf(b[1], y(i))
            b[2] = maxOf(b[2], x(i))
            b[3] = maxOf(b[3], y(i))
        }
        b
    }

    override fun equals(other: Any?): Boolean = other is Stroke && id == other.id && tool == other.tool &&
        color == other.color && width == other.width && points.contentEquals(other.points) &&
        (pressure ?: EMPTY).contentEquals(other.pressure ?: EMPTY) && fill == other.fill && dashed == other.dashed && text == other.text

    override fun hashCode(): Int = ((id.hashCode() * 31 + tool.hashCode()) * 31 + color.hashCode()) * 31 + points.contentHashCode()

    override fun toString(): String = "Stroke($id, $tool, $color, $width, $pointCount points)"

    private companion object {
        val EMPTY = ByteArray(0)
    }
}

/** The canvas every drawing is made on, kept in step with the engine's `drawing.rs`. */
object DrawingCanvas {
    /** Every canvas is this many units wide. */
    const val WIDTH = 2000

    /** The least height: half the width. */
    const val MIN_HEIGHT = 1000

    /** The most a canvas grows to; points below it stay on its edge. */
    const val MAX_HEIGHT = 8000

    private const val STEP = 250
    private const val BOTTOM_ROOM = 120

    /** How tall a canvas holding [strokes] is: enough to keep a little room under the lowest point. */
    fun height(strokes: List<Stroke>): Int {
        var lowest = 0
        for (s in strokes) for (i in 0 until s.pointCount) lowest = maxOf(lowest, s.y(i))
        val needed = lowest + BOTTOM_ROOM
        val stepped = (needed + STEP - 1) / STEP * STEP
        return stepped.coerceIn(MIN_HEIGHT, MAX_HEIGHT)
    }
}
