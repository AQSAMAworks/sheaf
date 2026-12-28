// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.designsystem.doneLine
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.Stamp
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.math.ceil
import kotlin.time.Instant

/** What a note can be exported as. */
enum class ExportFormat(val extension: String, val mimeType: String) {
    Pdf("pdf", "application/pdf"),
    Image("png", "image/png"),
}

/** An exported note, or a file it holds: [bytes], named after [title] by whoever delivers it. */
class ExportedFile(val title: String, val extension: String, val mimeType: String, val bytes: ByteArray) {
    constructor(title: String, format: ExportFormat, bytes: ByteArray) : this(title, format.extension, format.mimeType, bytes)

    fun named(title: String) = ExportedFile(title, extension, mimeType, bytes)
}

/**
 * How an exported file leaves the app, given by the platform around the editor: the share sheet, a save dialog, or
 * both. With none provided, the editor offers no export.
 */
interface ExportDelivery {
    /** Whether [share] hands the file to other apps (Android's share sheet); a desktop only saves. */
    val canShare: Boolean

    suspend fun share(file: ExportedFile)

    /** Asks where to keep the file and writes it there. False when the person cancelled. */
    suspend fun save(file: ExportedFile): Boolean

    /** Keeps the file where the settings say, without asking unless they say to ask. */
    suspend fun keep(file: ExportedFile): Kept = if (save(file)) Kept.Saved(null) else Kept.Cancelled
}

/** How keeping a file went. */
sealed interface Kept {
    /** It is in [place], in words a person knows it by; null when they picked the place themselves. */
    data class Saved(val place: String?) : Kept

    data object Cancelled : Kept

    /** The folder chosen in settings can't be written to any more. */
    data object FolderGone : Kept
}

val LocalExportDelivery = staticCompositionLocalOf<ExportDelivery?> { null }

/** A PDF being written a page at a time. [unit] is the pixels per point its pages are drawn at. */
internal interface PdfSink {
    val unit: Float

    /** Adds a page and draws it with [draw], on a scope the size of the page in pixels. */
    fun page(draw: DrawScope.() -> Unit)

    fun finish(): ByteArray
}

/**
 * A PDF of pages [width] by [height] points. Android writes real, selectable text through its own PDF writer; the
 * desktop has none in its graphics library, so its pages are pictures of the page at print resolution.
 */
internal expect fun pdfSink(width: Float, height: Float): PdfSink

internal expect fun ImageBitmap.encodePng(): ByteArray

/** As a photo is kept: a little is lost, nothing that is seen. */
internal expect fun ImageBitmap.encodeJpeg(): ByteArray

/** Whether the picture of the file [path] is a photo, with nothing clear in it and no sharp edges to keep. */
internal expect fun isPhoto(path: String): Boolean

/** The width and height in pixels of the picture in the file at [path], read without decoding it; null when it can't be read. */
internal expect fun pictureSize(path: String): IntSize?

/** The picture [bytes] are, or null when they are none. */
internal expect fun decodePicture(bytes: ByteArray): ImageBitmap?

/**
 * The picture in the file at [path], scaled to fit within [maxWidth] by [maxHeight] pixels (never enlarged), in
 * 16-bit colour where the platform allows it and the picture has no transparency; null when it can't be read.
 */
internal expect fun loadPicture(path: String, maxWidth: Int, maxHeight: Int, exact: Boolean = false): ImageBitmap?

/**
 * [read]'s picture, or null when the file can't be read as one, which prints as a frame. Running out of memory is
 * no such thing: it is passed on, so an export never quietly leaves out a picture the note has.
 */
internal inline fun readPicture(read: () -> ImageBitmap?): ImageBitmap? = try {
    read()
} catch (_: Exception) {
    null
}

/** The page a PDF prints on: the paper of this device's region, with three-quarter-inch margins. */
private const val PdfMargin = 54f

/** A picture of a note: a phone-friendly column, drawn at twice its size in points. */
private const val ImageWidth = 560f
private const val ImageMargin = 36f
private const val ImageUnit = 2f

/** A picture of one table or drawing. */
private const val AloneMargin = 12f
private const val AloneUnit = 3f

/** The tallest picture made, in points; a longer note says it goes on and points to the PDF (about 10,000 pixels). */
private const val ImageMaxHeight = 5000f

/** The line under the title: the folder, then the day the note was last edited. */
internal fun printMeta(strings: SheafStrings, folder: String?, updatedAt: Long?): String? {
    val date = updatedAt?.let {
        val time = Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.currentSystemDefault())
        strings.stamp(Stamp.Date(time.day, time.month.number, time.year))
    }
    return listOfNotNull(folder?.takeIf { it.isNotBlank() }, date).joinToString("  ·  ").ifEmpty { null }
}

/**
 * Exports a note with [title] and [blocks] as [format]. Pictures are read through [attachmentPath]. Runs off the
 * main thread; text is measured with [fonts], the app's font resolver, and set in [family]. With [alone] the blocks are
 * one table or drawing by itself: [title] only names the file, and a picture of it is close cut and finer.
 */
internal suspend fun exportNote(
    title: String,
    blocks: List<Block>,
    meta: String?,
    strings: SheafStrings,
    format: ExportFormat,
    fonts: FontFamily.Resolver,
    paper: Paper,
    attachmentPath: suspend (String) -> String?,
    family: FontFamily? = null,
    alone: Boolean = false,
    covers: List<String> = emptyList(),
    /** Whether a ticked to-do says when it was done. */
    doneDates: Boolean = false,
): ExportedFile = withContext(Dispatchers.Default) {
    // Only each picture's size is read now; it is decoded when its page is drawn, at the size it prints.
    val pictures = HashMap<String, PrintPicture>()
    for (block in coverBlocks(covers) + blocks) {
        val hash = when (val kind = block.kind) {
            is BlockKind.Image -> kind.attachment
            is BlockKind.Place -> kind.map.ifEmpty { continue }
            else -> continue
        }
        if (hash in pictures) continue
        val path = attachmentPath(hash) ?: continue
        val size = pictureSize(path) ?: continue
        pictures[hash] = PrintPicture(size.width, size.height) { w, h -> loadPicture(path, w, h) }
    }
    val note = PrintNote(if (alone) "" else title, blocks, meta.takeUnless { alone }, strings.rightToLeft, pictures, family, covers = covers, doneLine = { if (doneDates) strings.doneLine(it) else null }) { if (it is BlockKind.Place) strings.place else strings.recording }
    val measurer = TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr, cacheSize = 0)
    val bytes = when (format) {
        ExportFormat.Pdf -> {
            val sink = pdfSink(paper.width, paper.height)
            val spec = PageSpec(paper.width, paper.height, PdfMargin, sink.unit)
            val layout = layoutNote(note, spec, measurer, strings::pageNumber, strings.imageContinues)
            for (i in 0 until layout.pageCount) sink.page { layout.drawPage(this, i) }
            sink.finish()
        }
        ExportFormat.Image -> {
            val unit = if (alone) AloneUnit else ImageUnit
            val spec = PageSpec(ImageWidth, Float.POSITIVE_INFINITY, if (alone) AloneMargin else ImageMargin, unit, maxHeight = ImageMaxHeight)
            val layout = layoutNote(note, spec, measurer, null, strings.imageContinues)
            val width = ceil(ImageWidth * unit).toInt()
            layout.pageBitmap(0, width, ceil(layout.tallHeight).toInt().coerceAtLeast(1)).encodePng()
        }
    }
    ExportedFile(title.ifBlank { strings.untitled }, format, bytes)
}
