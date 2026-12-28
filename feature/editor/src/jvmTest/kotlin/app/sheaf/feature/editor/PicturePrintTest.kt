// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.graphics.ImageBitmap
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.CaptionLook
import app.sheaf.core.model.CaptionPlace
import app.sheaf.core.model.CaptionStyle
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.PictureLayout
import app.sheaf.core.model.PictureSide
import app.sheaf.core.model.Span
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Pictures on paper: whole whatever stands next to them, with the words beside and on them. */
class PicturePrintTest {
    private val shapes = mapOf("wide" to (900 to 300), "page" to (300 to 900), "phone" to (360 to 780), "square" to (500 to 500), "strip" to (240 to 1500))
    private val pictures = shapes.entries.mapIndexed { i, (name, size) ->
        name to PrintPicture(size.first, size.second) { w, h ->
            val fit = minOf(1f, w.toFloat() / size.first, h.toFloat() / size.second)
            decodePicture(landscape(i, (size.first * fit).toInt().coerceAtLeast(1), (size.second * fit).toInt().coerceAtLeast(1)))
        }
    }.toMap()

    private var next = 0
    private fun line(text: String, depth: Int = 0, kind: BlockKind = BlockKind.Paragraph) = Block(BlockId("b${next++}"), null, depth, kind, listOf(Span(text)))
    private fun picture(name: String, said: String = "", kind: (BlockKind.Image) -> BlockKind.Image = { it }) = line(said, kind = kind(BlockKind.Image(name)))

    private fun lay(blocks: List<Block>, rtl: Boolean = false, spec: PageSpec = PageSpec(595f, 842f, 54f, 2f), done: (Long) -> String? = { null }): PrintLayout {
        val measurer = TestLetters
        return layoutNote(PrintNote("Pictures", blocks, null, rtl, pictures, doneLine = done), spec, measurer, null, "…")
    }

    private fun PrintLayout.shot(name: String) {
        val only = System.getProperty("sheaf.shots") ?: return
        if (only !in name) return
        for (page in 0 until pageCount) {
            val image: ImageBitmap = pageBitmap(page, (spec.width * spec.unit).toInt(), (spec.height * spec.unit).toInt())
            File("build/hillclimb").apply { mkdirs() }.resolve("$name-$page.png").writeBytes(image.encodePng())
        }
    }

    @Test
    fun noPictureIsCutWhateverStandsNextToIt() {
        val note = listOf(
            line("Before"), picture("wide"), picture("page"), picture("phone"), picture("square"), picture("strip"),
            line("Between"), picture("strip"), line("After"), picture("page") { it.copy(layout = PictureLayout.Stack) }, picture("wide"),
        )
        val layout = lay(note)
        layout.shot("print-whole")
        val placed = layout.pages.flatten()
        val shown = placed.flatMap { p -> p.piece.pictures.map { (id, at) -> Triple(id, at, p) } }
        assertEquals(note.count { it.kind is BlockKind.Image }, shown.map { it.first }.toSet().size)
        for ((id, at, p) in shown) {
            val name = (note.first { it.id == id }.kind as BlockKind.Image).attachment
            val (w, h) = shapes.getValue(name)
            assertTrue(at.y >= -.5f && at.y + at.width * h / w <= p.piece.height + 1f, "$name: $at in ${p.piece.height}")
            assertEquals(0f to p.piece.height, p.from to p.to, "$name is on one page")
        }
    }

    @Test
    fun wordsBesideAPictureStayBesideIt() {
        val long = "Words that stand next to the picture and go on for more than one line of it. "
        fun note(rtl: Boolean) = listOf(
            line(if (rtl) "قبلها" else "Before"),
            picture("phone") { it.copy(width = 35, side = if (rtl) PictureSide.Right else PictureSide.Left) },
            line(if (rtl) "كلام بجانب الصورة يكمل على أكثر من سطر واحد لأن العمود ضيق" else long, 1),
            line(if (rtl) "بند" else "A point", 1, BlockKind.Bullet),
            line(if (rtl) "تم" else "Done", 1, BlockKind.Todo(true, 1_766_300_000_000)),
            line(if (rtl) "بعدها" else "After"),
            picture("square", if (rtl) "الميناء" else "The harbour") { it.copy(width = 40, side = PictureSide.Right, caption = CaptionStyle(CaptionPlace.Beside, CaptionLook.Plain, InkColor.Blue, 2)) },
            picture("wide", if (rtl) "عنوان" else "On it") { it.copy(caption = CaptionStyle(CaptionPlace.Bottom, CaptionLook.Halo, InkColor.Paper, 2)) },
            line(""),
            picture("wide", if (rtl) "فوقها" else "Over it") { it.copy(width = 60, caption = CaptionStyle(CaptionPlace.Above, CaptionLook.Band, InkColor.Green, 1)) },
        )
        for (rtl in listOf(false, true)) {
            val layout = lay(note(rtl), rtl) { if (rtl) "أُنجزت أمس" else "Done yesterday" }
            layout.shot("print-beside-${if (rtl) "ar" else "en"}")
            val beside = layout.pages.flatten().first { it.piece.pictures.isNotEmpty() }
            val at = beside.piece.pictures.values.single()
            assertEquals(if (rtl) layout.spec.contentWidth * 2 - at.width else 0f, at.x, 1f)
        }
        // One that was put in the middle stays there, with its words under it, and one put nowhere is where reading starts.
        for (rtl in listOf(false, true)) {
            fun piece(to: (BlockKind.Image) -> BlockKind.Image) = lay(listOf(picture("square", kind = to), line(long, 1)), rtl).let { it.spec.contentWidth * 2 to it.pages.flatten().first { p -> p.piece.pictures.isNotEmpty() }.piece }
            val (width, middle) = piece { it.copy(width = 70) }
            val at = middle.pictures.values.single()
            assertEquals(width / 2, at.x + at.width / 2, 1f)
            assertTrue(middle.height > at.width + 5f, "${middle.height}")
            assertEquals(if (rtl) width else 0f, piece { it }.second.pictures.values.single().let { if (rtl) it.x + it.width else it.x }, 1f)
        }
        // What is said under or over a picture is there with words beside it too, and leaves the picture whole.
        for (place in listOf(CaptionPlace.Below, CaptionPlace.Above)) {
            fun piece(said: String) = lay(listOf(picture("wide", said) { it.copy(width = 40, side = PictureSide.Left, caption = CaptionStyle(place)) }, line("Words", 1))).pages.flatten().first { it.piece.pictures.isNotEmpty() }.piece
            val (plain, with) = piece("") to piece("The harbour")
            assertTrue(with.height > plain.height + 5f, "$place")
            assertEquals(if (place == CaptionPlace.Above) with.height - plain.height else 0f, with.pictures.values.single().y, 1f, "$place")
        }
        // More words than the picture is tall go on under its foot, and on the next page.
        val much = lay(listOf(picture("phone") { it.copy(width = 35, side = PictureSide.Left) }) + List(14) { line(long.repeat(3), 1) })
        much.shot("print-much")
        assertEquals(2, much.pageCount)
        val first = much.pages[0].last()
        assertTrue(first.to >= first.piece.pictures.values.single().width * 780 / 360)
        assertEquals(first.to, much.pages[1].first().from)
    }
}
