// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import kotlin.math.roundToInt
import app.sheaf.core.model.InkFill
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import androidx.compose.ui.graphics.drawscope.Stroke as LineStyle

/**
 * How Sheaf draws ink, everywhere a drawing shows: in the note, on the canvas, and in an exported page. Strokes are
 * smoothed the same way the core renders a drawing's picture (`drawing.rs`): quadratic curves through the midpoints
 * between recorded points, so a line passes close to every point without corners.
 */
internal object Ink {
    /** How opaque a marker is. */
    const val MARKER_ALPHA = 0x55 / 255f
    const val MARKER_ALPHA_DARK = 0x80 / 255f

    /** The widths each tool offers, thinnest first, in canvas units (2000 to the canvas's width). */
    val penWidths = intArrayOf(5, 10, 18)
    val markerWidths = intArrayOf(18, 34, 56)

    /** The sizes of letters written on a canvas. */
    val letterSizes = intArrayOf(60, 88, 140)

    /** How much of its colour a shape's light wash has. */
    const val TINT_ALPHA = 0x2E / 255f
    const val TINT_ALPHA_DARK = 0x46 / 255f

    /** What [tool] offers of thin, middling and thick. */
    fun widths(tool: InkTool): IntArray = when (tool) {
        InkTool.Marker -> markerWidths
        InkTool.Text -> letterSizes
        else -> penWidths
    }

    /** The colours offered, in the order the palette shows them. */
    val colors = InkColor.entries

    /**
     * The tone of [color] as ARGB on paper that is dark or light. Ink and paper trade places on dark paper so a
     * drawing reads the same; the colours lighten there to keep their contrast.
     */
    fun argb(color: InkColor, darkPaper: Boolean): Long = if (darkPaper) {
        when (color) {
            InkColor.Ink -> 0xFFE6E1E5
            InkColor.Paper -> 0xFF141218
            InkColor.Red -> 0xFFFF8A80
            InkColor.Orange -> 0xFFFFB74D
            InkColor.Yellow -> 0xFFFFE066
            InkColor.Green -> 0xFF81C995
            InkColor.Blue -> 0xFF8AB4F8
            InkColor.Purple -> 0xFFD7AEFB
        }
    } else {
        when (color) {
            InkColor.Ink -> 0xFF1C1B1F
            InkColor.Paper -> 0xFFFFFFFF
            InkColor.Red -> 0xFFC62828
            InkColor.Orange -> 0xFFE65C00
            InkColor.Yellow -> 0xFFF2B705
            InkColor.Green -> 0xFF2E7D32
            InkColor.Blue -> 0xFF1565C0
            InkColor.Purple -> 0xFF7B1FA2
        }
    }

    /** How much pressure widens a pen stroke: 0.4 times at the lightest touch, 1.6 at the hardest, 1 at 50. */
    fun pressureScale(pressure: Int): Float = .4f + 1.2f * pressure.coerceIn(0, 100) / 100f
}

/** A piece of a smoothed stroke: a quadratic curve from (x0, y0) through the control (cx, cy) to (x1, y1). */
internal class InkSegment(
    val x0: Float,
    val y0: Float,
    val cx: Float,
    val cy: Float,
    val x1: Float,
    val y1: Float,
    /** The recorded point whose pressure this piece takes. */
    val point: Int,
)

/** The stroke as smoothed pieces; empty for a single point (a dot) or a stroke that never moved. */
internal fun Stroke.segments(): List<InkSegment> {
    val n = pointCount
    if (n < 2 || (1 until n).all { x(it) == x(0) && y(it) == y(0) }) return emptyList()
    fun mx(i: Int) = (x(i) + x(i + 1)) / 2f
    fun my(i: Int) = (y(i) + y(i + 1)) / 2f
    if (n == 2) return listOf(InkSegment(x(0).toFloat(), y(0).toFloat(), mx(0), my(0), x(1).toFloat(), y(1).toFloat(), 0))
    val out = ArrayList<InkSegment>(n)
    var fx = x(0).toFloat()
    var fy = y(0).toFloat()
    for (i in 1 until n - 1) {
        val last = i == n - 2
        val tx = if (last) x(n - 1).toFloat() else mx(i)
        val ty = if (last) y(n - 1).toFloat() else my(i)
        out += InkSegment(fx, fy, x(i).toFloat(), y(i).toFloat(), tx, ty, i)
        fx = tx
        fy = ty
    }
    return out
}

/** Whether the stroke's width follows pressure: a pen stroke from a device that reported it. */
internal val Stroke.pressured: Boolean get() = tool == InkTool.Pen && pressure != null

/** A stroke ready to draw in canvas units: one path, or one per piece when its width follows pressure. */
internal class InkPiece(
    val path: Path?,
    val width: Float,
    val dot: Offset?,
    /** The inside of a shape, under its line. */
    val inside: Boolean = false,
    val dash: PathEffect? = null,
    val words: TextLayoutResult? = null,
)

/** Letters on a canvas are laid out in its units, so they break where they did whatever the size they are shown at. */
private val OneToOne = Density(1f)

/** The words of an [InkTool.Text] in letters [size] units tall, in lines no longer than [room]. */
internal fun inkWords(letters: TextMeasurer, text: String, size: Int, room: Float): TextLayoutResult {
    val direction = directionOf(text) ?: TextDirection.Ltr
    return letters.measure(
        AnnotatedString(text),
        TextStyle(fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = FontWeight.Medium, textDirection = direction, textAlign = TextAlign.Start),
        constraints = Constraints(maxWidth = room.roundToInt().coerceAtLeast(size)),
        density = OneToOne,
        layoutDirection = LayoutDirection.Ltr,
    )
}

internal fun Stroke.pieces(letters: TextMeasurer): List<InkPiece> {
    if (tool == InkTool.Text) return listOf(InkPiece(null, width.toFloat(), box.topLeft, words = inkWords(letters, text, width, box.width + 2)))
    if (tool.isShape) {
        val path = outline()
        val w = width.toFloat()
        val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(w * 3, w * 2.5f)) else null
        return buildList {
            if (isFilled) add(InkPiece(path, w, null, inside = true))
            add(InkPiece(path, w, null, dash = dash))
            if (tool == InkTool.Arrow) arrowHead()?.let { add(InkPiece(it, w, null)) }
        }
    }
    val segments = segments()
    if (segments.isEmpty()) return listOf(InkPiece(null, width.toFloat(), Offset(x(0).toFloat(), y(0).toFloat())))
    if (!pressured) {
        val path = Path()
        path.moveTo(segments[0].x0, segments[0].y0)
        for (s in segments) path.quadraticTo(s.cx, s.cy, s.x1, s.y1)
        return listOf(InkPiece(path, width.toFloat(), null))
    }
    return segments.map { s ->
        val path = Path()
        path.moveTo(s.x0, s.y0)
        path.quadraticTo(s.cx, s.cy, s.x1, s.y1)
        InkPiece(path, width * Ink.pressureScale(pressureAt(s.point)), null)
    }
}

/**
 * Draws [strokes] in canvas units scaled by [scale] pixels per unit, on [paper]. Ink colours take the tone that
 * reads on that paper. [faded] strokes (about to be erased) show faintly. [cache] keeps each stroke's paths between
 * frames, and [letters] measures the words among them.
 */
internal fun DrawScope.drawInk(
    strokes: List<Stroke>,
    scale: Float,
    paper: Color,
    letters: TextMeasurer,
    cache: MutableMap<Stroke, List<InkPiece>>? = null,
    faded: Set<String> = emptySet(),
) {
    val dark = paper.luminance() < .4f
    withTransform({ scale(scale, scale, pivot = Offset.Zero) }) {
        for (stroke in strokes) {
            val pieces = cache?.getOrPut(stroke) { stroke.pieces(letters) } ?: stroke.pieces(letters)
            var color = if (stroke.color == app.sheaf.core.model.InkColor.Paper) paper else Color(Ink.argb(stroke.color, dark))
            // A wash over dark paper needs more of its colour to show as much as it does on white.
            if (stroke.tool == InkTool.Marker) color = color.copy(alpha = if (dark) Ink.MARKER_ALPHA_DARK else Ink.MARKER_ALPHA)
            if (stroke.id in faded) color = color.copy(alpha = color.alpha * .25f)
            for (piece in pieces) {
                val dot = piece.dot
                if (piece.words != null) {
                    // The platform's paint keeps the last style it was given, so letters ask to be filled.
                    drawText(piece.words, color = color, topLeft = dot!!, drawStyle = Fill)
                } else if (piece.inside) {
                    val fill = when (stroke.fill) {
                        InkFill.Tint -> color.copy(alpha = color.alpha * if (dark) Ink.TINT_ALPHA_DARK else Ink.TINT_ALPHA)
                        InkFill.Paper -> paper.copy(alpha = color.alpha)
                        else -> color
                    }
                    drawPath(piece.path!!, fill)
                } else if (dot != null) {
                    drawCircle(color, radius = piece.width / 2, center = dot)
                } else {
                    drawPath(piece.path!!, color, style = LineStyle(width = piece.width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = piece.dash))
                }
            }
        }
    }
}

/** Distance from (px, py) to the segment from (ax, ay) to (bx, by). */
internal fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val length = dx * dx + dy * dy
    val t = if (length == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / length).coerceIn(0f, 1f)
    val x = ax + t * dx - px
    val y = ay + t * dy - py
    return kotlin.math.sqrt(x * x + y * y)
}

/** Whether a stroke eraser of [radius] at ([x], [y]) touches [stroke], all in canvas units. */
internal fun Stroke.touches(x: Float, y: Float, radius: Float): Boolean {
    if (tool == InkTool.Text) return holds(x, y) || fromRim(x, y) <= radius / 2
    if (tool.isClosed) return isFilled && holds(x, y) || fromRim(x, y) <= radius + width / 2f
    val reach = radius + width / 2f * (if (pressured) 1.6f else 1f)
    if (pointCount == 1) return distanceToSegment(x, y, x(0).toFloat(), y(0).toFloat(), x(0).toFloat(), y(0).toFloat()) <= reach
    for (i in 0 until pointCount - 1) {
        if (distanceToSegment(x, y, x(i).toFloat(), y(i).toFloat(), x(i + 1).toFloat(), y(i + 1).toFloat()) <= reach) return true
    }
    return false
}
