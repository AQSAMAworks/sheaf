// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.abs
import kotlin.math.roundToInt

/** How tall a note's map is for its width. */
internal const val MapShape = .44f

/** A length of time as a recorder shows it: "0:07", "12:40", "1:02:09". */
internal fun clock(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0) + 500) / 1000
    fun two(n: Long) = n.toString().padStart(2, '0')
    val hours = seconds / 3600
    val rest = "${if (hours > 0) two(seconds / 60 % 60) else seconds / 60 % 60}:${two(seconds % 60)}"
    return if (hours > 0) "$hours:$rest" else rest
}

/** Millionths of a degree as people write them, four places after the point: "33.3152° N, 44.3661° E", within 11 metres. */
internal fun coordinates(latitude: Int, longitude: Int): String {
    fun part(value: Int, plus: Char, minus: Char): String {
        val tenThousandths = (abs(value) / 100f).roundToInt()
        return "${tenThousandths / 10_000}.${(tenThousandths % 10_000).toString().padStart(4, '0')}° ${if (value < 0) minus else plus}"
    }
    return "${part(latitude, 'N', 'S')}, ${part(longitude, 'E', 'W')}"
}

/** The loudness at each of [bars] steps along a recording whose [levels] are kept as `0` to `z`, each 0 to 1. */
internal fun loudness(levels: String, bars: Int): FloatArray = FloatArray(bars) { bar ->
    if (levels.isEmpty()) return@FloatArray 0f
    val from = bar * levels.length / bars
    val until = maxOf(from + 1, (bar + 1) * levels.length / bars)
    var most = 0
    for (i in from until minOf(until, levels.length)) most = maxOf(most, levels[i].digitToIntOrNull(36) ?: 0)
    most / 35f
}

/**
 * The shape of a sound in [size], in bars [thick] wide: up to [played] of it in [color], the rest in [rest]. It runs
 * from the left in every language, as a clock's time does.
 */
internal fun DrawScope.drawLevels(levels: String, size: Size, color: Color, thick: Float, played: Float = 1f, rest: Color = color) {
    val step = thick * 1.9f
    val bars = ((size.width + step - thick) / step).toInt().coerceAtLeast(1)
    val heights = loudness(levels, bars)
    val spread = if (bars > 1) (size.width - thick) / (bars - 1) else 0f
    for (i in 0 until bars) {
        val height = maxOf(thick, size.height * heights[i])
        val x = i * spread
        drawRoundRect(if ((i + .5f) / bars <= played) color else rest, Offset(x, (size.height - height) / 2), Size(thick, height), CornerRadius(thick / 2))
    }
}

/** A map pin [size] wide whose point is at [at]. */
internal fun DrawScope.drawPin(at: Offset, size: Float, color: Color, hole: Color) {
    val r = size / 2
    val top = at.y - size * 1.32f
    val head = Offset(at.x, top + r)
    val pin = Path().apply {
        moveTo(at.x, at.y)
        cubicTo(at.x - r * .35f, at.y - r * .72f, at.x - r, head.y + r * .72f, at.x - r, head.y)
        cubicTo(at.x - r, head.y - r * .5523f, at.x - r * .5523f, top, at.x, top)
        cubicTo(at.x + r * .5523f, top, at.x + r, head.y - r * .5523f, at.x + r, head.y)
        cubicTo(at.x + r, head.y + r * .72f, at.x + r * .35f, at.y - r * .72f, at.x, at.y)
        close()
    }
    drawOval(Color.Black.copy(alpha = .22f), Offset(at.x - r * .45f, at.y - r * .12f), Size(r * .9f, r * .28f))
    drawPath(pin, color)
    drawCircle(hole, r * .38f, head)
}
