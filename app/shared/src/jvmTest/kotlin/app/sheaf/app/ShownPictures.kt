// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface

/** Flat little scenes for the notes that ReadmeScreenshots.kt shows, drawn here so that none is anybody's photo. */
internal object ShownPictures {
    private fun fill(argb: Long, alpha: Int = 255) = Paint().apply {
        color = argb.toInt()
        this.alpha = alpha
        isAntiAlias = true
    }

    private fun line(argb: Long, wide: Float) = fill(argb).apply {
        mode = PaintMode.STROKE
        strokeWidth = wide
        strokeCap = PaintStrokeCap.ROUND
    }

    private fun draw(width: Int, height: Int, scene: Canvas.(Float, Float) -> Unit): ByteArray {
        val surface = Surface.makeRasterN32Premul(width, height)
        surface.canvas.scene(width.toFloat(), height.toFloat())
        return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    private fun Canvas.sky(w: Float, h: Float, vararg colors: Long) {
        val stops = Array(colors.size) { Color4f(colors[it].toInt()) }
        drawRect(Rect.makeWH(w, h), Paint().apply { shader = Shader.makeLinearGradient(0f, 0f, 0f, h, Gradient(Gradient.Colors(stops, null, FilterTileMode.CLAMP))) })
    }

    /** What lies under a wavy line across the whole width. */
    private fun ridge(w: Float, h: Float, base: Float, rise: Float, waves: Double, from: Double): Path = PathBuilder().moveTo(0f, h).apply {
        for (i in 0..80) lineTo(w * i / 80, base - rise * (sin(i / 80.0 * PI * waves + from) + .35 * sin(i / 80.0 * PI * waves * 2.7 + from * 2)).toFloat())
    }.lineTo(w, h).closePath().detach()

    /** A bay in the evening, with a sail on it. */
    val coast: ByteArray by lazy {
        draw(1600, 1200) { w, h ->
            sky(w, h, 0xFF5B7DB1, 0xFFF3A982, 0xFFFBD9A5)
            drawCircle(w * .66f, h * .47f, 92f, fill(0xFFFFF1CF))
            drawCircle(w * .66f, h * .47f, 150f, fill(0xFFFFF1CF, 60))
            drawPath(ridge(w, h, h * .55f, 46f, 2.4, 1.0), fill(0xFF7A7FA6, 190))
            drawRect(Rect.makeXYWH(0f, h * .58f, w, h * .42f), fill(0xFF3F7F95))
            for (i in 0..8) drawRRect(RRect.makeXYWH(w * .66f - 170f + i * 13, h * .6f + i * 34, 340f - i * 26, 9f, 5f), fill(0xFFFFE3B0, 190 - i * 17))
            for (i in 0..22) drawRRect(RRect.makeXYWH((i * 379 % 1500).toFloat(), h * .62f + i * 19, 90f + i * 5, 6f, 3f), fill(0xFFFFFFFF, 45))
            drawPath(PathBuilder().moveTo(420f, 660f).lineTo(420f, 470f).lineTo(540f, 650f).closePath().detach(), fill(0xFFFFFAF0))
            drawPath(PathBuilder().moveTo(405f, 660f).lineTo(405f, 510f).lineTo(330f, 650f).closePath().detach(), fill(0xFFF2D6B3))
            drawPath(PathBuilder().moveTo(310f, 672f).lineTo(560f, 672f).lineTo(520f, 714f).lineTo(350f, 714f).closePath().detach(), fill(0xFF7B3F35))
            drawPath(PathBuilder().moveTo(w, h * .4f).lineTo(w * .9f, h * .46f).lineTo(w * .86f, h * .6f).lineTo(w * .78f, h * .7f).lineTo(w * .74f, h).lineTo(w, h).closePath().detach(), fill(0xFF2F4A4A))
            drawPath(ridge(w, h, h * .93f, 30f, 1.6, 2.2), fill(0xFF26403F))
        }
    }

    /** A street of tall houses on a hill, with its tram. */
    val street: ByteArray by lazy {
        draw(1200, 1200) { w, h ->
            sky(w, h, 0xFF9CCBE6, 0xFFE4F1F2)
            val walls = listOf(0xFFF2C14E, 0xFFF7EDE2, 0xFFE07A5F, 0xFF81B29A, 0xFFF4D9C6, 0xFF6D9DC5)
            walls.forEachIndexed { i, wall ->
                val x = i * 200f
                val top = 250f + listOf(60, 0, 110, 30, 140, 70)[i]
                drawRect(Rect.makeXYWH(x, top, 200f, h), fill(wall))
                drawPath(PathBuilder().moveTo(x - 6, top).lineTo(x + 100, top - 70).lineTo(x + 206, top).closePath().detach(), fill(0xFFB5523B))
                for (row in 0..3) for (column in 0..1) {
                    val left = x + 34 + column * 78
                    val y = top + 50 + row * 150
                    drawRRect(RRect.makeXYWH(left, y, 54f, 88f, 27f, 27f, 4f, 4f), fill(0xFFFDFBF5))
                    drawRRect(RRect.makeXYWH(left + 7, y + 8, 40f, 74f, 20f, 20f, 2f, 2f), fill(0xFF3D5467))
                    if ((row + column + i) % 3 == 0) drawRRect(RRect.makeXYWH(left - 6, y + 82, 66f, 14f, 7f), fill(0xFF3F7D58))
                }
            }
            drawRect(Rect.makeXYWH(0f, 990f, w, 210f), fill(0xFF6B6570))
            for (rail in listOf(1080f, 1130f)) drawRect(Rect.makeXYWH(0f, rail, w, 8f), fill(0xFFBDB6BC))
            drawLine(0f, 610f, w, 640f, line(0xFF3A3A44, 5f))
            drawLine(640f, 742f, 690f, 632f, line(0xFF3A3A44, 8f))
            drawRRect(RRect.makeXYWH(360f, 740f, 520f, 330f, 34f), fill(0xFFFFC93C))
            drawRRect(RRect.makeXYWH(360f, 930f, 520f, 140f, 0f, 0f, 34f, 34f), fill(0xFFFFFFFF))
            for (i in 0..3) drawRRect(RRect.makeXYWH(392f + i * 116, 780f, 98f, 120f, 12f), fill(0xFF2F4858))
            for (x in listOf(470f, 770f)) {
                drawCircle(x, 1078f, 42f, fill(0xFF2B2B33))
                drawCircle(x, 1078f, 16f, fill(0xFFBDB6BC))
            }
        }
    }

    /** Hills behind hills, early. */
    val hills: ByteArray by lazy {
        draw(1200, 1500) { w, h ->
            sky(w, h, 0xFFF9D5A7, 0xFFFBE8D3, 0xFFE8F0EC)
            drawCircle(w * .3f, h * .28f, 84f, fill(0xFFFFFAEC))
            listOf(0xFFB9C9C0, 0xFF8FB0A2, 0xFF5F8D7C, 0xFF3C6B5D, 0xFF234B43).forEachIndexed { i, colour ->
                drawPath(ridge(w, h, h * (.46f + i * .11f), 62f - i * 6, 1.7 + i * .5, i * 1.9), fill(colour))
            }
            for (i in 0..13) {
                val x = 60f + i * 84f
                val foot = h * .97f - (i * 53 % 90)
                val tall = 150f + i * 41 % 70
                drawPath(PathBuilder().moveTo(x - 42, foot).lineTo(x, foot - tall).lineTo(x + 42, foot).closePath().detach(), fill(0xFF17362F))
            }
        }
    }

    /** Eggs in tomatoes, from above. */
    val pan: ByteArray by lazy {
        draw(1500, 1000) { w, h ->
            clear(0xFFE9D8C3.toInt())
            for (i in 0..7) drawRect(Rect.makeXYWH(0f, i * 130f, w, 4f), fill(0xFFCDB79D))
            drawRRect(RRect.makeXYWH(1080f, 440f, 460f, 96f, 48f), fill(0xFF2C2A2E))
            drawCircle(720f, 490f, 430f, fill(0xFF2C2A2E))
            drawCircle(720f, 490f, 388f, fill(0xFF43404A))
            drawCircle(720f, 490f, 366f, fill(0xFFC8452D))
            for (i in 0..46) {
                val a = i * 2.4
                val r = 40.0 + i * 6.7
                drawCircle(720f + (r * cos(a)).toFloat(), 490f + (r * sin(a)).toFloat(), 22f + i * 7 % 26, fill(if (i % 3 == 0) 0xFFDE6A42 else 0xFFB23A26, 170))
            }
            listOf(580f to 380f, 850f to 400f, 700f to 640f, 900f to 640f, 520f to 590f).forEachIndexed { i, (x, y) ->
                for (k in 0..6) drawCircle(x + (44 * cos(k * .9 + i)).toFloat(), y + (40 * sin(k * .9 + i)).toFloat(), 46f, fill(0xFFFFFBF2))
                drawCircle(x, y, 40f, fill(0xFFF6A81C))
                drawCircle(x - 12, y - 12, 11f, fill(0xFFFFD873))
            }
            for (i in 0..38) {
                val a = i * 1.7
                val r = 60.0 + i * 7.6
                val x = 720f + (r * cos(a)).toFloat()
                val y = 490f + (r * sin(a)).toFloat()
                drawOval(Rect.makeXYWH(x, y, 26f, 13f), fill(if (i % 2 == 0) 0xFF4E8A3E else 0xFF6DA753))
            }
            drawCircle(170f, 210f, 120f, fill(0xFFF7F2E8))
            drawCircle(170f, 210f, 92f, fill(0xFF7FA650))
            for (i in 0..9) drawCircle(170f + (56 * cos(i * .63)).toFloat(), 210f + (56 * sin(i * .63)).toFloat(), 17f, fill(0xFF33502A))
        }
    }

    /** Three pots on a sill. */
    val plants: ByteArray by lazy {
        draw(1200, 1000) { w, h ->
            sky(w, h, 0xFFEAF2E3, 0xFFD5E5CF)
            drawRect(Rect.makeXYWH(0f, 820f, w, 180f), fill(0xFFC79A6B))
            drawRect(Rect.makeXYWH(0f, 820f, w, 22f), fill(0xFFB08455))
            listOf(Triple(260f, 0xFFD9694A, 9), Triple(620f, 0xFFF3EBDD, 13), Triple(960f, 0xFF5C7C8A, 7)).forEachIndexed { n, (x, pot, leaves) ->
                for (i in 0 until leaves) {
                    val a = PI * (1.12 + .76 * i / (leaves - 1))
                    val long = 250 + (i * 71 + n * 40) % 170
                    val tipX = x + (long * cos(a)).toFloat()
                    val tipY = 640f + (long * 1.15 * sin(a)).toFloat()
                    val across = 34f
                    val leaf = PathBuilder().moveTo(x, 650f)
                        .quadTo((x + tipX) / 2 - across, (650f + tipY) / 2 - across, tipX, tipY)
                        .quadTo((x + tipX) / 2 + across, (650f + tipY) / 2 + across, x, 650f).closePath().detach()
                    drawPath(leaf, fill(listOf(0xFF3F7D58, 0xFF5E9C6B, 0xFF2F6049)[(i + n) % 3]))
                }
                drawPath(PathBuilder().moveTo(x - 110, 640f).lineTo(x + 110, 640f).lineTo(x + 82, 850f).lineTo(x - 82, 850f).closePath().detach(), fill(pot))
                drawRRect(RRect.makeXYWH(x - 122, 622f, 244f, 46f, 10f), fill(pot))
                drawRect(Rect.makeXYWH(x - 112, 668f, 224f, 9f), fill(0xFF000000, 26))
            }
        }
    }

    /** A tent under the stars. */
    val night: ByteArray by lazy {
        draw(1500, 1000) { w, h ->
            sky(w, h, 0xFF10193A, 0xFF2C3E70, 0xFF6B6FA3)
            for (i in 0..120) drawCircle((i * 397 % 1500).toFloat(), (i * 211 % 640).toFloat(), 1.5f + i % 4, fill(0xFFFFFFFF, 90 + i * 31 % 160))
            drawCircle(1160f, 210f, 82f, fill(0xFFFDF3D0))
            drawCircle(1196f, 188f, 72f, fill(0xFF1D2A56))
            drawPath(ridge(w, h, h * .66f, 90f, 2.2, .6), fill(0xFF1C2747))
            drawPath(ridge(w, h, h * .8f, 34f, 1.4, 2.0), fill(0xFF121B33))
            drawCircle(640f, 800f, 250f, fill(0xFFF7B24A, 34))
            drawPath(PathBuilder().moveTo(420f, 880f).lineTo(640f, 590f).lineTo(860f, 880f).closePath().detach(), fill(0xFFF2A541))
            drawPath(PathBuilder().moveTo(640f, 590f).lineTo(860f, 880f).lineTo(930f, 850f).closePath().detach(), fill(0xFFC97B2B))
            drawPath(PathBuilder().moveTo(570f, 880f).lineTo(640f, 660f).lineTo(710f, 880f).closePath().detach(), fill(0xFFFFE2A6))
        }
    }

    /** A few streets, a park and the river, as the small map a place keeps. */
    val town: ByteArray by lazy {
        draw(960, 480) { w, h ->
            clear(0xFFF2EFE9.toInt())
            for (i in 0..13) for (j in 0..6) drawRect(Rect.makeXYWH(i * 74f + 10, j * 74f + 12, 34f + i * j % 3 * 9, 30f + (i + j) % 3 * 9), fill(0xFFD9D0C9))
            drawRRect(RRect.makeXYWH(610f, 40f, 210f, 150f, 14f), fill(0xFFC8E6BE))
            for (i in 0..13) drawLine(i * 74f, 0f, i * 74f + 40, h, line(0xFFFFFFFF, 11f))
            for (j in 0..6) drawLine(0f, j * 74f, w, j * 74f + 26, line(0xFFFFFFFF, 11f))
            drawLine(0f, 250f, w, 190f, line(0xFFFCD6A4, 20f))
            drawPath(PathBuilder().moveTo(-20f, 430f).cubicTo(280f, 300f, 520f, 520f, 980f, 330f).detach(), line(0xFFAAD3DF, 62f))
        }
    }

    val scenes: List<ByteArray> get() = listOf(coast, street, hills, pan, plants, night, town)
}
