// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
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
            block("h", picture("h")),
        )
        val rows = PageShape(phone, emptyMap()).rows(shown)
        assertEquals(listOf("a b", "line", "c", "toggle", "d e", "f", "g", "h"), rows.map { row -> row.blocks.joinToString(" ") { it.id.value } })
        assertEquals(listOf(true, false, false, false, true, false, false, false), rows.map { it.isMosaic })
        // While the page is written over each has a row of its own.
        assertEquals(shown.map { it.id }, PageShape(phone, emptyMap(), together = false).rows(shown).map { it.head.id })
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
