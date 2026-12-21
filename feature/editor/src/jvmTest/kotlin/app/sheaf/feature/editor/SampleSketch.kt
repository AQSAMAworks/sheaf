// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A hand-drawn-looking route map, made of strokes so the captures and export tests need no fixtures: a sun, hills,
 * a winding route with a marker wash over part of it, a start ring and a star at the end. It sits on the 2000-unit
 * wide canvas and is about 1000 units tall.
 */
internal fun sampleSketch(): List<Stroke> {
    val strokes = mutableListOf<Stroke>()
    fun stroke(tool: InkTool, color: InkColor, width: Int, points: List<Pair<Double, Double>>, pressure: ((Int) -> Int)? = null) {
        val xy = IntArray(points.size * 2)
        points.forEachIndexed { i, (x, y) ->
            xy[i * 2] = x.toInt()
            xy[i * 2 + 1] = y.toInt()
        }
        val p = pressure?.let { f -> ByteArray(points.size) { f(it).coerceIn(0, 100).toByte() } }
        strokes += Stroke("", tool, color, width, xy, p)
    }
    fun ring(cx: Double, cy: Double, r: Double, from: Double = 0.0, sweep: Double = 2 * PI, wobble: Double = 0.0) =
        (0..48).map { i ->
            val a = from + sweep * i / 48
            val rr = r + wobble * sin(a * 3)
            cx + rr * cos(a) to cy + rr * sin(a)
        }

    // The sun, with short rays.
    stroke(InkTool.Pen, InkColor.Orange, 10, ring(300.0, 230.0, 90.0, wobble = 1.5))
    for (k in 0 until 8) {
        val a = k * PI / 4
        stroke(InkTool.Pen, InkColor.Orange, 8, listOf(300 + 125 * cos(a) to 230 + 125 * sin(a), 300 + 170 * cos(a) to 230 + 170 * sin(a)))
    }
    // Two hills on the horizon.
    stroke(InkTool.Pen, InkColor.Green, 10, ring(780.0, 860.0, 330.0, from = PI, sweep = PI))
    stroke(InkTool.Pen, InkColor.Green, 10, ring(1420.0, 900.0, 420.0, from = PI * 1.08, sweep = PI * 0.84))
    // The route: a winding line that gets heavier as the pen presses harder.
    val route = (0..80).map { i ->
        val x = 220.0 + i * 19.5
        x to 780.0 - (x - 220) * 0.28 + 70 * sin(x / 150)
    }
    stroke(InkTool.Marker, InkColor.Yellow, 34, route.subList(20, 62))
    stroke(InkTool.Pen, InkColor.Blue, 10, route) { 35 + (40 * sin(it / 9.0)).toInt() }
    // Where it starts.
    stroke(InkTool.Pen, InkColor.Red, 10, ring(route.first().first, route.first().second, 38.0))
    // And a star where it ends.
    val (ex, ey) = route.last()
    val star = (0..10).map { i ->
        val r = if (i % 2 == 0) 70.0 else 30.0
        val a = -PI / 2 + i * PI / 5
        ex + r * cos(a) to ey - 40 + r * sin(a)
    }
    stroke(InkTool.Pen, InkColor.Purple, 9, star)
    // A loose underline in ink, as if beneath a caption.
    stroke(InkTool.Pen, InkColor.Ink, 6, (0..20).map { i -> 1180.0 + i * 30 to 140.0 + 8 * sin(i / 2.0) })
    return strokes
}
