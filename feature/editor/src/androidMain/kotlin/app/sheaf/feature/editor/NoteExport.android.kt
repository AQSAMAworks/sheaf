// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Android's own PDF writer: pages in points, text kept as real text (it can be selected and searched). */
internal actual fun pdfSink(width: Float, height: Float): PdfSink = object : PdfSink {
    private val document = PdfDocument()
    private var count = 0
    override val unit: Float = 1f

    override fun page(draw: DrawScope.() -> Unit) {
        val info = PdfDocument.PageInfo.Builder(width.roundToInt(), height.roundToInt(), ++count).create()
        val page = document.startPage(info)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(page.canvas), Size(width, height)) { draw() }
        document.finishPage(page)
    }

    override fun finish(): ByteArray {
        val out = ByteArrayOutputStream()
        try {
            document.writeTo(out)
        } finally {
            document.close()
        }
        return out.toByteArray()
    }
}

internal actual fun ImageBitmap.encodePng(): ByteArray {
    val out = ByteArrayOutputStream()
    asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

internal actual fun ImageBitmap.encodeJpeg(): ByteArray {
    val out = ByteArrayOutputStream()
    asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 92, out)
    return out.toByteArray()
}

internal actual fun isPhoto(path: String): Boolean = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    when (bounds.outMimeType) {
        "image/jpeg", "image/heic", "image/heif" -> true
        "image/png", "image/gif" -> false
        // Others may have clear parts or not: a small copy tells.
        else -> loadPicture(path, 64, 64, exact = false)?.asAndroidBitmap()?.hasAlpha() == false
    }
}.getOrDefault(false)

internal actual fun pictureSize(path: String): IntSize? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val size = if (pictureTurn(path).isSideways) IntSize(bounds.outHeight, bounds.outWidth) else IntSize(bounds.outWidth, bounds.outHeight)
    size.takeIf { it.width > 0 && it.height > 0 }
}.getOrNull()

/** How a photo is turned and mirrored to stand upright: cameras save the sensor's rows and note the turn in EXIF. */
private class Turn(val degrees: Int, val mirrored: Boolean) {
    val isSideways: Boolean get() = degrees % 180 != 0
    val isNone: Boolean get() = degrees == 0 && !mirrored
}

private fun pictureTurn(path: String): Turn = runCatching {
    when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Turn(0, true)
        ExifInterface.ORIENTATION_ROTATE_180 -> Turn(180, false)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> Turn(180, true)
        ExifInterface.ORIENTATION_TRANSPOSE -> Turn(270, true)
        ExifInterface.ORIENTATION_ROTATE_90 -> Turn(90, false)
        ExifInterface.ORIENTATION_TRANSVERSE -> Turn(90, true)
        ExifInterface.ORIENTATION_ROTATE_270 -> Turn(270, false)
        else -> Turn(0, false)
    }
}.getOrDefault(Turn(0, false))

internal actual fun decodePicture(bytes: ByteArray): ImageBitmap? = readPicture { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }

internal actual fun loadPicture(path: String, maxWidth: Int, maxHeight: Int, exact: Boolean): ImageBitmap? = readPicture {
    val turn = pictureTurn(path)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@readPicture null
    // The box it must fit, in the sensor's own rows and columns.
    val (boxWidth, boxHeight) = if (turn.isSideways) maxHeight to maxWidth else maxWidth to maxHeight
    val fit = minOf(1f, boxWidth.toFloat() / bounds.outWidth, boxHeight.toFloat() / bounds.outHeight)
    val targetWidth = (bounds.outWidth * fit).roundToInt().coerceAtLeast(1)
    val targetHeight = (bounds.outHeight * fit).roundToInt().coerceAtLeast(1)
    // The decoder only samples by powers of two: the largest that still leaves at least the size wanted, so at
    // most twice it is decoded, then scaled down to the size and the larger copy let go.
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetWidth && bounds.outHeight / (sample * 2) >= targetHeight) sample *= 2
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        // A JPEG has no transparency: half the memory, and nothing lost on paper. One that is kept keeps all its colours.
        if (!exact && bounds.outMimeType == "image/jpeg") inPreferredConfig = Bitmap.Config.RGB_565
    }
    val decoded = BitmapFactory.decodeFile(path, options) ?: return@readPicture null
    val bitmap = if (decoded.width > targetWidth || decoded.height > targetHeight) {
        Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true).also { if (it !== decoded) decoded.recycle() }
    } else {
        decoded
    }
    if (turn.isNone) return@readPicture bitmap.asImageBitmap()
    val upright = Matrix().apply {
        if (turn.mirrored) postScale(-1f, 1f)
        postRotate(turn.degrees.toFloat())
    }
    Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, upright, true).also { if (it !== bitmap) bitmap.recycle() }.asImageBitmap()
}
