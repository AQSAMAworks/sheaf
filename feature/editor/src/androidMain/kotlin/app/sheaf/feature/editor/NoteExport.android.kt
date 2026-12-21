// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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

internal actual fun pictureSize(path: String): IntSize? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    IntSize(bounds.outWidth, bounds.outHeight).takeIf { it.width > 0 && it.height > 0 }
}.getOrNull()

internal actual fun loadPicture(path: String, maxWidth: Int, maxHeight: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val fit = minOf(1f, maxWidth.toFloat() / bounds.outWidth, maxHeight.toFloat() / bounds.outHeight)
    val targetWidth = (bounds.outWidth * fit).roundToInt().coerceAtLeast(1)
    val targetHeight = (bounds.outHeight * fit).roundToInt().coerceAtLeast(1)
    // The decoder only samples by powers of two: the largest that still leaves at least the size wanted, so at
    // most twice it is decoded, then scaled down to the size and the larger copy let go.
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetWidth && bounds.outHeight / (sample * 2) >= targetHeight) sample *= 2
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        // A JPEG has no transparency: half the memory, and nothing lost on paper.
        if (bounds.outMimeType == "image/jpeg") inPreferredConfig = Bitmap.Config.RGB_565
    }
    val decoded = BitmapFactory.decodeFile(path, options) ?: return@runCatching null
    val bitmap = if (decoded.width > targetWidth || decoded.height > targetHeight) {
        Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true).also { if (it !== decoded) decoded.recycle() }
    } else {
        decoded
    }
    bitmap.asImageBitmap()
}.getOrNull()
