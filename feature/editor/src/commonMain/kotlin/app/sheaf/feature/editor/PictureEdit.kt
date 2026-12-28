// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import kotlin.math.roundToLong
import app.sheaf.core.model.Block
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * How a picture is turned and cut. It is mirrored first, then turned by quarters, then tilted by [tilt] degrees and made
 * just large enough to leave no corner bare; [crop] is the part kept of that, as shares of its width and height.
 */
internal data class PictureShape(val turns: Int = 0, val mirrored: Boolean = false, val tilt: Float = 0f, val crop: Rect = All) {
    /** Turned a quarter to the right, with what is cut turning too. */
    fun turned() = copy(turns = (turns + 1) % 4, crop = Rect(1 - crop.bottom, crop.left, 1 - crop.top, crop.right))

    /** Mirrored from side to side as it is seen. */
    fun flipped() = copy(turns = (4 - turns) % 4, mirrored = !mirrored, tilt = if (tilt == 0f) 0f else -tilt, crop = Rect(1 - crop.right, crop.top, 1 - crop.left, crop.bottom))

    /** The size of a picture of [size] once turned, before it is cut. */
    fun frame(size: IntSize) = if (turns % 2 == 0) Size(size.width.toFloat(), size.height.toFloat()) else Size(size.height.toFloat(), size.width.toFloat())

    /** What is kept, in pixels of the turned picture. */
    fun kept(size: IntSize): Rect = frame(size).let { Rect(crop.left * it.width, crop.top * it.height, crop.right * it.width, crop.bottom * it.height) }

    /** How much larger the picture is made to fill its frame when it is tilted. */
    fun grown(size: IntSize): Float {
        val f = frame(size)
        val a = abs(tilt) * PI.toFloat() / 180
        return maxOf((f.width * cos(a) + f.height * sin(a)) / f.width, (f.width * sin(a) + f.height * cos(a)) / f.height)
    }

    /** Where a point of the picture as it came goes in the turned one. */
    fun toFrame(p: Offset, size: IntSize): Offset {
        val x = (p.x - size.width / 2f) * if (mirrored) -1 else 1
        val y = p.y - size.height / 2f
        val f = frame(size)
        return turn(Offset(x, y), turns * 90f + tilt) * grown(size) + Offset(f.width / 2, f.height / 2)
    }

    /** [toFrame] the other way. */
    fun fromFrame(p: Offset, size: IntSize): Offset {
        val f = frame(size)
        val q = turn((p - Offset(f.width / 2, f.height / 2)) / grown(size), -(turns * 90f + tilt))
        return Offset(q.x * (if (mirrored) -1 else 1) + size.width / 2f, q.y + size.height / 2f)
    }

    private fun turn(p: Offset, degrees: Float): Offset {
        val a = degrees * PI / 180
        val (c, s) = cos(a).toFloat() to sin(a).toFloat()
        return Offset(p.x * c - p.y * s, p.x * s + p.y * c)
    }

    companion object {
        val All = Rect(0f, 0f, 1f, 1f)
    }
}

/** How a picture's light and colours are changed, each from -1 to 1. */
internal data class PictureLook(val brightness: Float = 0f, val contrast: Float = 0f, val saturation: Float = 0f, val warmth: Float = 0f) {
    /** The change as a filter; null when there is none. */
    fun filter(): ColorFilter? = if (this == Plain) null else ColorFilter.colorMatrix(matrix())

    fun matrix(): ColorMatrix {
        val s = 1 + saturation * if (saturation > 0) .8f else 1f
        val c = 1 + contrast * if (contrast > 0) .7f else .55f
        val light = brightness * 80f
        val m = ColorMatrix().apply { setToSaturation(s) }
        // Colours are made stronger first, then contrast spreads them from the middle grey and light lifts them.
        val warm = floatArrayOf(1 + warmth * .16f, 1 + warmth * .03f, 1 - warmth * .16f)
        for (row in 0..2) {
            for (column in 0..2) m[row, column] = m[row, column] * c * warm[row]
            m[row, 4] = ((1 - c) * 127.5f + light) * warm[row]
        }
        return m
    }

    companion object {
        val Plain = PictureLook()
    }
}

/**
 * A picture as someone has edited it so far. [ink] is what is drawn on it, in units of which its width is
 * [DrawingCanvas.WIDTH], counted from its corner when it had the shape [inkOn]: turned with the picture only when it is
 * needed, so a slider that goes to and fro never wears it out.
 */
internal data class PictureEdit(val shape: PictureShape = PictureShape(), val look: PictureLook = PictureLook.Plain, val ink: List<Stroke> = emptyList(), val inkOn: PictureShape = shape) {
    /** The ink where it lies on the picture as it is now. */
    fun inkNow(size: IntSize): List<Stroke> = if (inkOn == shape) ink else carried(ink, size, inkOn, shape)

    /** The height of the picture as it is now, in units of ink. */
    fun tall(size: IntSize): Float = shape.kept(size).let { it.height / it.width * DrawingCanvas.WIDTH }
}

/** [ink] drawn on a picture of [size] cut as [from], where it lies on the same picture cut as [to]. */
internal fun carried(ink: List<Stroke>, size: IntSize, from: PictureShape, to: PictureShape): List<Stroke> = InkWay.between(size, from, to).carry(ink)

/**
 * Where ink goes when its picture is cut another way: from [corner], [right] for each unit to the right and [down] for each
 * down. Pictures are turned, mirrored and cut, never stretched.
 */
internal data class InkWay(val corner: Offset, val right: Offset, val down: Offset) {
    val scale: Float get() = right.getDistance()

    fun carry(p: Offset): Offset = corner + right * p.x + down * p.y

    /** This way, and then [next]. */
    fun then(next: InkWay) = InkWay(next.carry(corner), next.turned(right), next.turned(down))

    private fun turned(p: Offset) = right * p.x + down * p.y

    fun carry(ink: List<Stroke>): List<Stroke> = ink.along(this)

    companion object {
        val Same = InkWay(Offset.Zero, Offset(1f, 0f), Offset(0f, 1f))

        /** From a picture of [size] cut as [from] to the same picture cut as [to]. */
        fun between(size: IntSize, from: PictureShape, to: PictureShape): InkWay {
            val (a, b) = from.kept(size) to to.kept(size)
            val (perA, perB) = a.width / DrawingCanvas.WIDTH to DrawingCanvas.WIDTH / b.width
            fun carry(p: Offset) = (to.toFrame(from.fromFrame(p * perA + a.topLeft, size), size) - b.topLeft) * perB
            // Over the whole width, so that what a float leaves out doesn't tell.
            val (corner, right, down) = Triple(carry(Offset.Zero), carry(Offset(WIDE, 0f)), carry(Offset(0f, WIDE)))
            return InkWay(corner, (right - corner) / WIDE, (down - corner) / WIDE)
        }

        private const val WIDE = DrawingCanvas.WIDTH.toFloat()
    }
}

/**
 * How an edited picture was cut from the one it was made from: the [way] of ink back to that one, and how [tall] the edited one
 * is in units of ink, below which nothing lies on it. Kept with the picture, as whole numbers of [FINE] to one.
 */
internal data class PictureCut(val way: InkWay, val tall: Float) {
    fun encode(): String = with(way) { listOf(corner.x, corner.y, right.x, right.y, down.x, down.y, tall) }.joinToString(",") { (it.toDouble() * FINE).roundToLong().toString() }

    companion object {
        private const val FINE = 100_000

        /** What was kept, or null when there is nothing in it to go by. It may come from anywhere. */
        fun decode(kept: String): PictureCut? {
            val n = kept.split(',').map { ((it.toLongOrNull() ?: return null).toDouble() / FINE).toFloat() }
            if (n.size != 7 || n.any { abs(it) > 1_000_000f } || n[6] <= 0f) return null
            val way = InkWay(Offset(n[0], n[1]), Offset(n[2], n[3]), Offset(n[4], n[5]))
            return PictureCut(way, n[6]).takeIf { way.scale in .001f..1000f }
        }
    }
}

private fun List<Stroke>.along(way: InkWay): List<Stroke> {
    val scale = way.scale
    // A box can't stand askew, so one goes by its middle; on its side it swaps its sides, but words are always read upright.
    val sideways = abs(way.right.y) > abs(way.right.x)
    return map { s ->
        if (!s.tool.isClosed && s.tool != InkTool.Text) return@map s.mapped(way::carry).copy(width = (s.width * scale).roundToInt().coerceIn(1, MAX_WIDTH))
        val box = s.box
        val at = way.carry(box.center)
        val half = if (sideways && s.tool != InkTool.Text) Offset(box.height, box.width) * scale / 2f else Offset(box.width, box.height) * scale / 2f
        val width = if (s.tool == InkTool.Text) (s.width * scale).roundToInt().coerceIn(MIN_LETTERS, MAX_LETTERS) else (s.width * scale).roundToInt().coerceIn(1, MAX_WIDTH)
        val (tl, br) = at - half to at + half
        s.copy(width = width, points = intArrayOf(tl.x.roundToInt(), tl.y.roundToInt(), br.x.roundToInt(), br.y.roundToInt()))
    }
}

private const val MAX_WIDTH = 400

/** The strokes left of [ink] on a picture [tall] units high: what was cut away with the picture goes, so nothing hangs over the note. */
internal fun trimmed(ink: List<Stroke>, tall: Float): List<Stroke> = ink.flatMap { s ->
    val all = Rect(0f, 0f, DrawingCanvas.WIDTH.toFloat(), tall)
    val box = s.box
    if (box.left >= all.left && box.right <= all.right && box.top >= all.top && box.bottom <= all.bottom) return@flatMap listOf(s)
    // A level line has no height, and is still on the picture.
    if (box.right < all.left || box.left > all.right || box.bottom < all.top || box.top > all.bottom) return@flatMap emptyList()
    if (s.tool.isShape) return@flatMap listOf(s)
    val runs = ArrayList<MutableList<Int>>()
    var open = false
    for (i in 0 until s.pointCount) {
        val on = s.x(i).toFloat() in all.left..all.right && s.y(i).toFloat() in all.top..all.bottom
        if (on) {
            if (!open) runs += mutableListOf<Int>()
            runs.last() += i
        }
        open = on
    }
    runs.mapIndexed { n, run ->
        s.copy(
            id = if (n == 0) s.id else "",
            points = IntArray(run.size * 2) { i -> if (i % 2 == 0) s.x(run[i / 2]) else s.y(run[i / 2]) },
            pressure = s.pressure?.let { p -> ByteArray(run.size) { p[run[it]] } },
        )
    }
}

/** The ink of [block] that lies on its picture, which is [size] large, counted from the picture's own corner. What is written beside it isn't the picture's. */
internal fun inkOnPicture(block: Block, size: IntSize): List<Stroke> {
    val tall = size.height.toFloat() / size.width * DrawingCanvas.WIDTH
    return block.ink.map { s -> s.mapped { it - Offset(0f, INK_ABOVE_PICTURE) } }.filter { trimmed(listOf(it), tall).isNotEmpty() }
}

/** Where a frame round part of a picture is held. */
internal enum class CropHandle(val x: Int, val y: Int) {
    TopLeft(-1, -1), Top(0, -1), TopRight(1, -1), Right(1, 0), BottomRight(1, 1), Bottom(0, 1), BottomLeft(-1, 1), Left(-1, 0);

    fun on(frame: Rect) = Offset(if (x < 0) frame.left else if (x > 0) frame.right else frame.center.x, if (y < 0) frame.top else if (y > 0) frame.bottom else frame.center.y)
}

/**
 * This frame with [handle] pulled to [to], inside [all] and never smaller than [least]; with a [ratio] of width to height it
 * keeps to that.
 */
internal fun Rect.pulled(handle: CropHandle, to: Offset, all: Rect, ratio: Float?, least: Float): Rect {
    val x = to.x.coerceIn(all.left, all.right)
    val y = to.y.coerceIn(all.top, all.bottom)
    if (ratio == null) {
        return Rect(
            if (handle.x < 0) minOf(x, right - least).coerceAtLeast(all.left) else left,
            if (handle.y < 0) minOf(y, bottom - least).coerceAtLeast(all.top) else top,
            if (handle.x > 0) maxOf(x, left + least).coerceAtMost(all.right) else right,
            if (handle.y > 0) maxOf(y, top + least).coerceAtMost(all.bottom) else bottom,
        )
    }
    // The side or corner across stays; from the middle of a side it grows both ways.
    val roomX = when {
        handle.x < 0 -> right - all.left
        handle.x > 0 -> all.right - left
        else -> 2 * minOf(center.x - all.left, all.right - center.x)
    }
    val roomY = when {
        handle.y < 0 -> bottom - all.top
        handle.y > 0 -> all.bottom - top
        else -> 2 * minOf(center.y - all.top, all.bottom - center.y)
    }
    val wantX = if (handle.x < 0) right - x else x - left
    val wantY = if (handle.y < 0) bottom - y else y - top
    val want = when {
        handle.y == 0 -> wantX
        handle.x == 0 -> wantY * ratio
        else -> maxOf(wantX, wantY * ratio)
    }
    val w = want.coerceAtLeast(maxOf(least, least * ratio)).coerceAtMost(minOf(roomX, roomY * ratio))
    val h = w / ratio
    val l = if (handle.x < 0) right - w else if (handle.x > 0) left else center.x - w / 2
    val t = if (handle.y < 0) bottom - h else if (handle.y > 0) top else center.y - h / 2
    return Rect(l, t, l + w, t + h)
}

/** The largest frame of [ratio] in [all] whose middle is as near to this one's as can be. */
internal fun Rect.shaped(ratio: Float, all: Rect): Rect {
    val w = minOf(all.width, all.height * ratio)
    val h = w / ratio
    val x = (center.x - w / 2).coerceIn(all.left, maxOf(all.left, all.right - w))
    val y = (center.y - h / 2).coerceIn(all.top, maxOf(all.top, all.bottom - h))
    return Rect(x, y, x + w, y + h)
}

/** This frame moved by [by], and made [zoom] times smaller about its middle, inside [all]. */
internal fun Rect.moved(by: Offset, zoom: Float, all: Rect, least: Float): Rect {
    val k = (1 / zoom).coerceIn(minOf(1f, least / minOf(width, height)), minOf(all.width / width, all.height / height))
    val (w, h) = width * k to height * k
    val x = (center.x + by.x - w / 2).coerceIn(all.left, maxOf(all.left, all.right - w))
    val y = (center.y + by.y - h / 2).coerceIn(all.top, maxOf(all.top, all.bottom - h))
    return Rect(x, y, x + w, y + h)
}

/** Draws [part] of the turned [picture], which was [size] large as it came, over [out] from the corner. */
internal fun DrawScope.drawTurned(picture: ImageBitmap, size: IntSize, shape: PictureShape, part: Rect, out: Size, filter: ColorFilter?, quality: FilterQuality = FilterQuality.Medium) {
    val frame = shape.frame(size)
    val grown = shape.grown(size)
    withTransform({
        clipRect(0f, 0f, out.width, out.height)
        scale(out.width / part.width, out.height / part.height, Offset.Zero)
        translate(frame.width / 2 - part.left, frame.height / 2 - part.top)
        rotate(shape.turns * 90f + shape.tilt, Offset.Zero)
        scale(if (shape.mirrored) -grown else grown, grown, Offset.Zero)
        translate(-size.width / 2f, -size.height / 2f)
    }) { drawImage(picture, dstSize = size, colorFilter = filter, filterQuality = quality) }
}

/** The longest side an edited picture keeps, in pixels: more than any screen shows, and no more than memory holds. */
internal const val EDITED_SIDE = 3072

/**
 * The picture of the file [path] with [edit] made to it, as a file: null when it can't be read. With [letters] what is drawn
 * on it becomes part of it, on [paper]; otherwise the note keeps that apart.
 */
internal fun editedPicture(path: String, edit: PictureEdit, letters: TextMeasurer? = null, paper: Color = Color.White): Pair<ByteArray, String>? {
    val size = pictureSize(path) ?: return null
    val kept = edit.shape.kept(size)
    // Only as much of the picture is read as the part that is kept needs.
    val fit = minOf(1f, EDITED_SIDE / (maxOf(kept.width, kept.height) * edit.shape.grown(size)))
    val read = (maxOf(size.width, size.height) * fit).roundToInt().coerceIn(1, 4096)
    val picture = loadPicture(path, read, read, exact = true) ?: return null
    val scale = minOf(EDITED_SIDE / maxOf(kept.width, kept.height), hypot(picture.width.toFloat(), picture.height.toFloat()) / hypot(size.width.toFloat(), size.height.toFloat()))
    val w = (kept.width * scale).roundToInt().coerceAtLeast(1)
    val h = (kept.height * scale).roundToInt().coerceAtLeast(1)
    val out = ImageBitmap(w, h)
    val area = Size(w.toFloat(), h.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), area) {
        drawTurned(picture, size, edit.shape, kept, area, edit.look.filter(), FilterQuality.High)
        if (letters != null) drawInk(edit.inkNow(size), w / DrawingCanvas.WIDTH.toFloat(), paper, letters)
    }
    // A drawing or a screenshot keeps its sharp edges and its clear parts; a photo would only be several times as large.
    return if (isPhoto(path)) out.encodeJpeg() to "image/jpeg" else out.encodePng() to "image/png"
}
