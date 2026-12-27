// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.PictureSide
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MosaicTest {
    private val phone = 336f

    private fun counts(width: Float, vararg aspects: Float) = mosaicRows(aspects.toList(), width).map { it.count() }

    @Test
    fun picturesStandTogetherByTheirShape() {
        val tall = 3f / 4
        val wide = 4f / 3
        assertEquals(listOf(2), counts(phone, tall, tall))
        assertEquals(listOf(2), counts(phone, wide, wide))
        assertEquals(listOf(3), counts(phone, tall, tall, tall))
        // The first of three wide ones is the large one.
        assertEquals(listOf(1, 2), counts(phone, wide, wide, wide))
        assertEquals(listOf(2, 2), counts(phone, 1f, 1f, 1f, 1f))
        // A wide page has room for more of them in a row.
        assertEquals(listOf(3), counts(720f, wide, 1f, tall))
        // A panorama takes a row of its own.
        assertEquals(listOf(1, 2), counts(phone, 2.6f, tall, tall))
    }

    @Test
    fun everyPictureHasItsPlaceInOrderAndNoRowIsAStrip() {
        val random = Random(4)
        repeat(300) {
            val aspects = List(random.nextInt(1, 24)) { .5f + random.nextFloat() * 2.1f }
            val width = if (it % 2 == 0) phone else 720f
            val rows = mosaicRows(aspects, width)
            assertEquals(aspects.indices.toList(), rows.flatten())
            for (row in rows) {
                val height = (width - MosaicGap * (row.count() - 1)) / aspects.slice(row).sum()
                assertTrue(height > 62f, "$height for ${aspects.slice(row)} of $aspects")
                assertTrue(height < 420f || aspects.size == 1, "$height for ${aspects.slice(row)} of $aspects")
            }
        }
    }

    private fun block(id: String, kind: BlockKind, parent: String? = null, depth: Int = 0, ink: List<Stroke> = emptyList()) =
        Block(BlockId(id), parent?.let(::BlockId), depth, kind, emptyList(), ink)

    private fun picture(id: String) = BlockKind.Image(id)

    @Test
    fun onlyNeighboursOfOneDepthStandTogether() {
        val mark = Stroke("s", InkTool.Pen, InkColor.entries.first(), 20, intArrayOf(1, 1, 2, 2), null)
        val shown = listOf(
            block("a", picture("a")),
            block("b", picture("b")),
            block("line", BlockKind.Paragraph),
            block("c", picture("c")),
            block("toggle", BlockKind.Toggle),
            block("d", picture("d"), "toggle", 1),
            block("e", picture("e"), "toggle", 1),
            block("f", picture("f")),
            block("g", picture("g"), ink = listOf(mark)),
            // One given a size or a side of its own stands alone.
            block("h", BlockKind.Image("h", width = 50)),
            block("i", BlockKind.Image("i", side = PictureSide.Left)),
            block("j", picture("j")),
            block("k", picture("k")),
        )
        val rows = PageShape(phone, emptyMap()).rows(shown)
        assertEquals(listOf("a b", "line", "c", "toggle", "d e", "f g", "h", "i", "j k"), rows.map { row -> row.blocks.joinToString(" ") { it.id.value } })
        assertEquals(listOf(true, false, false, false, true, true, false, false, true), rows.map { it.isMosaic })
    }

    @Test
    fun everyPictureKnowsWhereItLiesForTheInkOverIt() {
        val shown = listOf(
            block("line", BlockKind.Paragraph),
            block("a", picture("a")),
            block("b", picture("b")),
            block("c", BlockKind.Image("c", width = 50, side = PictureSide.Right)),
            block("tall", picture("tall")),
        )
        val shape = PageShape(300f, mapOf("a" to 1f, "b" to 2f, "c" to 1.5f, "tall" to .2f))
        val rows = shape.rows(shown)
        val places = shape.places(rows, left = 20f, dp = 2f, rightToLeft = false)
        val tall = (300f - MosaicGap) / 3
        fun near(x: Float, y: Float, width: Float, of: String) {
            val place = places.getValue(BlockId(of))
            for ((want, got) in listOf(x to place.x, y to place.y, width to place.width)) assertTrue(kotlin.math.abs(want - got) < .1f, "$of: $place")
        }
        // Right under a line of text, which has left its own room.
        near(20f, 0f, tall * 2, "a")
        near(20f + (tall + MosaicGap) * 2, 0f, tall * 4, "b")
        near(20f + 300f, 16f, 300f, "c")
        // Cut to its middle, so its top is above what shows.
        val shownHeight = 440f
        near(20f + (300f - 440f * .45f), 16f + (shownHeight - 440f * .45f / .2f), 440f * .45f * 2, "tall")
        // In a note that reads from the right the first of them stands there.
        assertTrue(shape.places(rows, 20f, 2f, rightToLeft = true).let { it.getValue(BlockId("a")).x > it.getValue(BlockId("b")).x })
    }

    @Test
    fun aGroupKnowsItsFirstAndItsLastRow() {
        val shown = List(7) { block("p$it", picture("p$it")) }
        val rows = PageShape(phone, emptyMap()).rows(shown)
        assertTrue(rows.size > 1)
        assertEquals(listOf(0), rows.indices.filter { rows[it].opens })
        assertEquals(listOf(rows.lastIndex), rows.indices.filter { rows[it].closes })
        assertEquals(shown.map { it.id }, rows.flatMap { row -> row.blocks.map { it.id } })
    }
}
