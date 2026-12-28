// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import kotlin.math.roundToInt
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.makeFromFileName

/**
 * Skia as the desktop ships it has no PDF writer, so each page is drawn at [PrintDpi] and kept as a compressed
 * picture in a small PDF written here. The pages print and read well, but their text can't be selected or searched.
 */
internal actual fun pdfSink(width: Float, height: Float): PdfSink = RasterPdf(width, height)

/** Print resolution of a desktop PDF page. */
private const val PrintDpi = 180f

private class RasterPdf(private val width: Float, private val height: Float) : PdfSink {
    override val unit: Float = PrintDpi / 72f
    private val pages = ArrayList<Triple<Int, Int, ByteArray>>()

    override fun page(draw: DrawScope.() -> Unit) {
        val w = (width * unit).roundToInt()
        val h = (height * unit).roundToInt()
        val bitmap = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(unit), LayoutDirection.Ltr, Canvas(bitmap), Size(w.toFloat(), h.toFloat())) { draw() }
        val argb = IntArray(w * h)
        bitmap.readPixels(argb)
        val rgb = ByteArray(w * h * 3)
        for (i in argb.indices) {
            val p = argb[i]
            rgb[i * 3] = (p shr 16).toByte()
            rgb[i * 3 + 1] = (p shr 8).toByte()
            rgb[i * 3 + 2] = p.toByte()
        }
        pages += Triple(w, h, deflate(rgb))
    }

    override fun finish(): ByteArray = writeImagePdf(width, height, pages)
}

private fun deflate(bytes: ByteArray): ByteArray {
    val deflater = Deflater(Deflater.BEST_COMPRESSION)
    deflater.setInput(bytes)
    deflater.finish()
    val out = ByteArrayOutputStream(bytes.size / 8)
    val buffer = ByteArray(64 * 1024)
    while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
    deflater.end()
    return out.toByteArray()
}

/**
 * A PDF whose pages, [width] by [height] points each, are the Flate-compressed RGB pictures in [pages] (pixel
 * width, pixel height, data), each filling its page.
 */
internal fun writeImagePdf(width: Float, height: Float, pages: List<Triple<Int, Int, ByteArray>>): ByteArray {
    val out = ByteArrayOutputStream()
    val offsets = ArrayList<Int>()
    fun ascii(text: String) = out.write(text.toByteArray(Charsets.ISO_8859_1))
    fun obj(body: () -> Unit) {
        offsets += out.size()
        ascii("${offsets.size} 0 obj\n")
        body()
        ascii("\nendobj\n")
    }
    val w = "%.2f".format(java.util.Locale.ROOT, width)
    val h = "%.2f".format(java.util.Locale.ROOT, height)
    ascii("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n")
    obj { ascii("<< /Type /Catalog /Pages 2 0 R >>") }
    val kids = pages.indices.joinToString(" ") { "${3 + it * 3} 0 R" }
    obj { ascii("<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>") }
    for ((i, page) in pages.withIndex()) {
        val first = 3 + i * 3
        obj {
            ascii("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] /Resources << /XObject << /P0 ${first + 2} 0 R >> >> /Contents ${first + 1} 0 R >>")
        }
        val content = "q $w 0 0 $h 0 0 cm /P0 Do Q".toByteArray(Charsets.ISO_8859_1)
        obj {
            ascii("<< /Length ${content.size} >>\nstream\n")
            out.write(content)
            ascii("\nendstream")
        }
        val (pw, ph, data) = page
        obj {
            ascii("<< /Type /XObject /Subtype /Image /Width $pw /Height $ph /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode /Length ${data.size} >>\nstream\n")
            out.write(data)
            ascii("\nendstream")
        }
    }
    val xref = out.size()
    ascii("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
    for (offset in offsets) ascii("%010d 00000 n \n".format(offset))
    ascii("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
    return out.toByteArray()
}

internal actual fun ImageBitmap.encodePng(): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes

internal actual fun ImageBitmap.encodeJpeg(): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.JPEG, JpegQuality)!!.bytes

private const val JpegQuality = 92

internal actual fun isPhoto(path: String): Boolean = runCatching {
    Data.makeFromFileName(path).use { data -> Codec.makeFromData(data).use { it.encodedImageFormat != EncodedImageFormat.PNG && it.encodedImageFormat != EncodedImageFormat.GIF && it.imageInfo.isOpaque } }
}.getOrDefault(false)

internal actual fun pictureSize(path: String): IntSize? = runCatching {
    // Only the start of the file is read for it. A camera held upright writes the picture on its side and says so.
    Data.makeFromFileName(path).use { data ->
        Codec.makeFromData(data).use { codec -> if (codec.encodedOrigin.swapsWidthHeight()) IntSize(codec.height, codec.width) else IntSize(codec.width, codec.height) }
    }.takeIf { it.width > 0 && it.height > 0 }
}.getOrNull()

internal actual fun decodePicture(bytes: ByteArray): ImageBitmap? = readPicture { Image.makeFromEncoded(bytes).toComposeImageBitmap() }

internal actual fun loadPicture(path: String, maxWidth: Int, maxHeight: Int, exact: Boolean): ImageBitmap? = readPicture {
    Image.makeFromEncoded(File(path).readBytes()).use { full ->
        val fit = minOf(1f, maxWidth.toFloat() / full.width, maxHeight.toFloat() / full.height)
        val w = (full.width * fit).roundToInt().coerceAtLeast(1)
        val h = (full.height * fit).roundToInt().coerceAtLeast(1)
        // Scaled into a bitmap of the size it prints; the full-size picture is released with [full].
        val bitmap = Bitmap()
        bitmap.allocPixels(ImageInfo.makeN32Premul(w, h))
        bitmap.peekPixels()!!.use { full.scalePixels(it, SamplingMode.CATMULL_ROM, false) }
        bitmap.setImmutable()
        bitmap.asComposeImageBitmap()
    }
}
