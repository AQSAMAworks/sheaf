// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/** What drew a stroke. */
enum class InkTool {
    /** Solid ink, thinner or thicker with pressure where the device reports it. */
    Pen,

    /** A translucent highlighter of even width. */
    Marker,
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
 * gave none. [id] is stable across devices, and empty for a stroke not added yet.
 */
class Stroke(
    val id: String,
    val tool: InkTool,
    val color: InkColor,
    val width: Int,
    val points: IntArray,
    val pressure: ByteArray? = null,
) {
    val pointCount: Int get() = points.size / 2

    fun x(i: Int): Int = points[2 * i]

    fun y(i: Int): Int = points[2 * i + 1]

    /** Pressure at point [i], 0 to 100; 50 when the device gave none. */
    fun pressureAt(i: Int): Int = pressure?.getOrNull(i)?.toInt()?.and(0xFF) ?: 50

    fun withId(id: String): Stroke = Stroke(id, tool, color, width, points, pressure)

    override fun equals(other: Any?): Boolean = other is Stroke && id == other.id && tool == other.tool &&
        color == other.color && width == other.width && points.contentEquals(other.points) &&
        (pressure ?: EMPTY).contentEquals(other.pressure ?: EMPTY)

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
