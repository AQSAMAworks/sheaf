// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Renders a full sample note (every block kind, a picture and a drawing) in English and Arabic to a PNG and a PDF,
 * checks their size, pages and that they are not blank, and keeps them in `build/hillclimb/` for review: the
 * pictures as they are, and each PDF page drawn the same way as `export-<lang>-pdf-p<n>.png`.
 */
class NoteExportTest {
    private val out = File("build/hillclimb").apply { mkdirs() }

    private class Sample(val notes: NoteRepository, val title: String, val blocks: List<Block>)

    private fun sample(strings: SheafStrings, longer: Int = 0): Sample = runBlocking {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-export").toString())
        val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val arabic = strings.rightToLeft
        val more = buildString {
            repeat(longer) { i ->
                append(
                    if (arabic) "فقرة ${i + 1}: نكتب هنا ما نريد أن نتذكره من الرحلة، مع بعض التفاصيل الصغيرة التي تضيع عادة.\n\n"
                    else "Paragraph ${i + 1}: notes from the road, with the small details that usually get lost along the way.\n\n",
                )
            }
        }
        val id = notes.importMarkdown(
            if (arabic) {
                "# رحلة نهاية الأسبوع\n\nنغادر صباح الجمعة ونعود مساء السبت، والخطة **بسيطة** و*مرنة*.\n\n" +
                    "## الأغراض\n\n- [ ] شاحن الهاتف\n- [ ] سترة خفيفة\n- [x] التذاكر\n\n" +
                    "## الطريق\n\n1. الانطلاق عند السابعة\n2. استراحة في منتصف الطريق\n   - قهوة\n\n" +
                    "> لا تنسَ أن تأخذ صورًا عند الغروب.\n\n" +
                    "> [!NOTE]\n> الفندق يقبل الدفع نقدًا فقط.\n\n" +
                    "```\nwifi: guest-2026\n```\n\n---\n\n" + more + "Mixed line: the hotel is فندق الواحة.\n"
            } else {
                "# Weekend trip\n\nWe leave Friday morning and come back Saturday night; the plan is **simple** and *loose*. " +
                    "See [the map](https://example.org/map) and `gate B`.\n\n" +
                    "## Packing\n\n- [ ] Phone charger\n- [ ] Light jacket\n- [x] Tickets\n\n" +
                    "## Route\n\n1. Leave at seven\n2. Stop halfway for lunch\n   - Coffee\n\n" +
                    "> Take photos at sunset.\n\n" +
                    "> [!NOTE]\n> The hotel only takes cash.\n\n" +
                    "```\nwifi: guest-2026\nport: 8080\n```\n\n---\n\n" + more + "- نلتقي عند المحطة.\n"
            },
        )
        val picture = notes.putAttachment(samplePicture(), "image/png")
        val session = notes.open(id)
        session.edit {
            val top = blocks().filter { it.parent == null }
            insertBlock(null, top.indexOfFirst { it.kind == BlockKind.Paragraph } + 1, BlockKind.Image(picture))
            val beforeQuote = blocks().filter { it.parent == null }.indexOfFirst { it.kind == BlockKind.Quote }
            val drawing = insertBlock(null, beforeQuote, BlockKind.Drawing())
            for (stroke in sampleSketch()) addStroke(drawing, stroke)
        }
        val content = session.content.value
        session.close()
        Sample(notes, content.title, content.blocks)
    }

    private fun samplePicture(): ByteArray {
        val surface = Surface.makeRasterN32Premul(1200, 700)
        val canvas = surface.canvas
        canvas.drawRect(Rect.makeWH(1200f, 700f), Paint().apply { color = 0xFF9CC9D9.toInt() })
        canvas.drawCircle(860f, 280f, 90f, Paint().apply { color = 0xFFFFF1CC.toInt() })
        canvas.drawCircle(250f, 900f, 480f, Paint().apply { color = 0xFF5C8A6E.toInt() })
        canvas.drawCircle(950f, 1000f, 560f, Paint().apply { color = 0xFF3F6B55.toInt() })
        return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    /** The desktop's font resolver; Compose's text only starts with a composition, so one is made for it. */
    @OptIn(ExperimentalTestApi::class)
    private val fonts: FontFamily.Resolver by lazy {
        var resolver: FontFamily.Resolver? = null
        runDesktopComposeUiTest(width = 10, height = 10) {
            setContent { resolver = LocalFontFamilyResolver.current }
            waitForIdle()
        }
        resolver!!
    }

    private fun export(sample: Sample, strings: SheafStrings, format: ExportFormat): ExportedFile = runBlocking {
        exportNote(
            sample.title,
            sample.blocks,
            printMeta(strings, if (strings.rightToLeft) "المنزل" else "Home", 1_766_300_000_000),
            strings,
            format,
            fonts,
            Paper.A4,
            sample.notes::attachmentPath,
        )
    }

    /** The share of pixels that aren't (near) white. */
    private fun inked(png: ByteArray): Double {
        val bitmap = org.jetbrains.skia.Bitmap.makeFromImage(Image.makeFromEncoded(png))
        var dark = 0
        var all = 0
        for (y in 0 until bitmap.height step 3) {
            for (x in 0 until bitmap.width step 3) {
                val c = bitmap.getColor(x, y)
                if ((c shr 16 and 0xFF) < 235 || (c shr 8 and 0xFF) < 235 || (c and 0xFF) < 235) dark++
                all++
            }
        }
        return dark.toDouble() / all
    }

    @Test
    fun aNoteExportsToAPictureAndAPdfInBothLanguages() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val sample = sample(strings, longer = 14)

            val image = export(sample, strings, ExportFormat.Image)
            assertEquals("png", image.format.extension)
            File(out, "export-$lang.png").writeBytes(image.bytes)
            val picture = Image.makeFromEncoded(image.bytes)
            assertEquals(1120, picture.width, "a picture is 560 points wide at 2x")
            assertTrue(picture.height in 1500..10_000, "the whole note in one tall picture, was ${picture.height}")
            assertTrue(inked(image.bytes) > .03, "the picture has the note on it")

            val pdf = export(sample, strings, ExportFormat.Pdf)
            File(out, "export-$lang.pdf").writeBytes(pdf.bytes)
            val text = String(pdf.bytes, Charsets.ISO_8859_1)
            assertTrue(text.startsWith("%PDF-1.4"))
            assertTrue(text.trimEnd().endsWith("%%EOF"))
            val pages = Regex("/Count (\\d+)").find(text)!!.groupValues[1].toInt()
            assertTrue(pages >= 2, "a long note runs onto more pages, was $pages")
            assertEquals(pages, Regex("/Type /Page ").findAll(text).count())

            // The same pages drawn as pictures, to look at.
            val measurer = TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr)
            val pictures = mapOf(
                (sample.blocks.first { it.kind is BlockKind.Image }.kind as BlockKind.Image).attachment to
                    PrintPicture.of(Image.makeFromEncoded(samplePicture()).toComposeImageBitmap()),
            )
            val note = PrintNote(sample.title, sample.blocks, printMeta(strings, if (strings.rightToLeft) "المنزل" else "Home", 1_766_300_000_000), strings.rightToLeft, pictures)
            val spec = PageSpec(Paper.A4.width, Paper.A4.height, 54f, 1.5f)
            val layout = layoutNote(note, spec, measurer, strings::pageNumber, strings.imageContinues)
            assertEquals(pages, layout.pageCount, "the PDF has a page for each laid out")
            for (i in 0 until layout.pageCount) {
                val png = layout.pageBitmap(i, (spec.width * spec.unit).toInt(), (spec.height * spec.unit).toInt()).encodePng()
                File(out, "export-$lang-pdf-p${i + 1}.png").writeBytes(png)
                assertTrue(inked(png) > .01, "page ${i + 1} is not blank")
            }
        }
    }

    @Test
    fun aVeryLongNoteStopsAtTheTallestPictureAndSaysSo() {
        val sample = sample(EnglishStrings, longer = 400)
        val image = export(sample, EnglishStrings, ExportFormat.Image)
        val picture = Image.makeFromEncoded(image.bytes)
        assertTrue(picture.height <= 10_000, "capped at 10,000 pixels, was ${picture.height}")
        assertTrue(picture.height > 9_000, "filled up to the cap, was ${picture.height}")
        val pdf = export(sample, EnglishStrings, ExportFormat.Pdf)
        val pages = Regex("/Count (\\d+)").find(String(pdf.bytes, Charsets.ISO_8859_1))!!.groupValues[1].toInt()
        assertTrue(pages > 10, "the PDF keeps all of it, was $pages pages")
    }

    @Test
    fun aTableLongerThanAPageSplitsBetweenItsRowsUnderItsHeader() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val markdown = buildString {
                append(if (strings.rightToLeft) "# مصاريف الرحلة\n\nما دفعناه حتى الآن.\n\n| البند | التكلفة | ملاحظة |\n" else "# Trip costs\n\nWhat we have paid so far.\n\n| Item | Cost | Note |\n")
                append("| --- | --- | --- |\n")
                for (i in 1..60) {
                    append(
                        if (strings.rightToLeft) "| بند $i | ${i * 7} | ${if (i % 4 == 0) "دُفع نقدًا عند الوصول، والإيصال في المغلف الأزرق" else "دُفع"} |\n"
                        else "| Item $i | ${i * 7} | ${if (i % 4 == 0) "Paid in cash on arrival, with the receipt in the blue envelope" else "Paid"} |\n",
                    )
                }
            }
            val store = noteEngine().openStore(Files.createTempDirectory("sheaf-export-table").toString())
            val blocks = runBlocking {
                val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
                val session = notes.open(notes.importMarkdown(markdown))
                session.content.value.blocks.also { session.close() }
            }
            val spec = PageSpec(Paper.A4.width, Paper.A4.height, 54f, 1.5f)
            val room = (spec.height - 2 * spec.margin) * spec.unit
            val layout = layoutNote(
                PrintNote(if (strings.rightToLeft) "مصاريف الرحلة" else "Trip costs", blocks, null, strings.rightToLeft, emptyMap()),
                spec,
                TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr),
                strings::pageNumber,
                strings.imageContinues,
            )
            assertTrue(layout.pageCount >= 2, "sixty rows run onto more pages, was ${layout.pageCount}")
            val table = layout.pages.last().last().piece
            val all = layout.pages.flatten().filter { it.piece === table }
            val (headers, parts) = all.withIndex().partition { (i, part) -> i > 0 && part.from == 0f }.let { (a, b) -> a.map { it.value } to b.map { it.value } }
            assertEquals(layout.pageCount, parts.size, "a part on every page")
            assertEquals(layout.pageCount - 1, headers.size, "the header again on every page after the first")
            assertTrue(headers.all { it.y == 0f && it.to == table.repeats }, "at the top of the page")
            assertEquals(0f, parts.first().from)
            assertEquals(table.height, parts.last().to)
            for ((a, b) in parts.zipWithNext()) {
                assertEquals(a.to, b.from, "nothing is lost or repeated between pages")
                assertTrue(a.to in table.cuts, "a page ends between two rows")
            }
            assertTrue(parts.all { it.y + it.to - it.from <= room + .5f }, "no part runs into the margin")
            assertEquals(blocks.firstNotNullOf { it.kind as? BlockKind.Table }.rows.size - 1, table.cuts.size, "a place to split after each row but the header")

            for (i in 0 until layout.pageCount) {
                val png = layout.pageBitmap(i, (spec.width * spec.unit).toInt(), (spec.height * spec.unit).toInt()).encodePng()
                File(out, "export-table-$lang-p${i + 1}.png").writeBytes(png)
                assertTrue(inked(png) > .01, "page ${i + 1} is not blank")
            }
        }
    }
}
