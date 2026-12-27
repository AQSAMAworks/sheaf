// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Span
import app.sheaf.core.model.Stroke
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InkPlacesTest {
    private val phone = InkPage(left = 40f, right = 740f, width = 800f, dp = 2f)
    private val desktop = InkPage(left = 400f, right = 1120f, width = 1500f, dp = 1f)

    private fun block(kind: BlockKind = BlockKind.Paragraph, text: String = "word", ink: List<Stroke> = emptyList()) =
        Block(BlockId("b"), null, 0, kind, listOf(Span(text)), ink)

    private fun stroke(vararg points: Int) = Stroke("s", InkTool.Pen, InkColor.Ink, 10, points)

    /** Where a point of [ink] shows on this page, less where the block's column starts (or ends, [fromRight]). */
    private fun InkPage.shows(ink: Stroke, of: Block, fromRight: Boolean = false): Pair<Float, Float> {
        val place = placed(of.copy(ink = listOf(ink))).single().first
        return (place.x + ink.x(0) * place.scale - if (fromRight) right else left) / dp to ink.y(0) * place.scale / dp
    }

    private fun near(a: Pair<Float, Float>, b: Pair<Float, Float>) = abs(a.first - b.first) < .3f && abs(a.second - b.second) < .3f

    @Test
    fun inkStaysOnItsWordWhateverTheWidthAndTheTextSize() {
        // 60 dp into the line and 10 dp down, written on the phone.
        val ink = phone.over(stroke(160, 320), perUnit = 1f, block = block(), top = 300f, rightToLeft = false)
        assertTrue(near(60f to 10f, phone.shows(ink, block())))
        assertTrue(near(60f to 10f, desktop.shows(ink, block())))
        assertTrue(near(60f to 10f, phone.copy(dp = 2.6f).shows(ink, block())))
    }

    @Test
    fun inkOverALineThatReadsFromTheRightKeepsItsDistanceFromThatSide() {
        val arabic = block(text = "كلمة")
        val ink = phone.over(stroke(700, 300), 1f, arabic, top = 300f, rightToLeft = true)
        assertTrue(ink.fromRight)
        assertTrue(near(-20f to 0f, desktop.shows(ink, arabic, fromRight = true)))
        // A stroke running past the far edge stays on its own side of zero.
        val long = phone.over(stroke(700, 300, 799, 300, 900, 300), 1f, arabic, 300f, rightToLeft = true)
        assertTrue((0 until long.pointCount).all { long.x(it) < 0 })
    }

    @Test
    fun inkOverAPictureGrowsWithIt() {
        val picture = block(BlockKind.Image("hash"), "")
        // The middle of the picture, a quarter of its width down.
        val ink = phone.over(stroke(390, 475), 1f, picture, top = 300f, rightToLeft = true)
        assertEquals(1000 to 500, ink.x(0) to ink.y(0))
        val place = desktop.placed(picture.copy(ink = listOf(ink))).single().first
        assertEquals(760f to 180f, place.x + ink.x(0) * place.scale to ink.y(0) * place.scale)
    }

    @Test
    fun inkKeepsToItsPictureWhateverItsSizeAndPlace() {
        val picture = block(BlockKind.Image("hash"), "")
        val large = phone.copy(pictures = mapOf(picture.id to PicturePlace(40f, 16f, 700f)))
        val small = phone.copy(pictures = mapOf(picture.id to PicturePlace(500f, 8f, 200f)))
        // A quarter into the picture and half its width down.
        val ink = large.over(stroke(40 + 175, 300 + 16 + 350), 1f, picture, top = 300f, rightToLeft = false)
        val place = small.placed(picture.copy(ink = listOf(ink))).single().first
        assertTrue(near(550f to 108f, place.x + ink.x(0) * place.scale to place.y + ink.y(0) * place.scale))
        assertEquals(listOf("s"), small.touched(picture.copy(ink = listOf(ink)), 300f, Offset(550f, 408f), 3f))
    }

    @Test
    fun inkFromAWiderPageShrinksToFit() {
        val wide = desktop.over(stroke(410, 0, 1400, 50), 1f, block(), top = 0f, rightToLeft = false)
        val place = phone.placed(block(ink = listOf(wide))).single().first
        assertTrue(place.x + wide.x(1) * place.scale <= phone.width + 1f)
        val back = desktop.placed(block(ink = listOf(wide))).single().first
        assertTrue(abs(back.x + wide.x(1) * back.scale - 1400f) < 1f)
    }

    @Test
    fun theEraserFindsInkWhereItIsSeen() {
        val ink = phone.over(stroke(160, 320, 200, 320), 1f, block(), top = 300f, rightToLeft = false)
        val on = block(ink = listOf(ink))
        assertEquals(listOf("s"), phone.touched(on, 300f, Offset(180f, 330f), radius = 12f))
        assertEquals(emptyList(), phone.touched(on, 300f, Offset(180f, 380f), radius = 12f))
        assertTrue(abs(phone.inkBottom(on) - 30f) < 1f)
    }

    @Test
    fun aBlockScrolledOutOfSightStillHasATop() {
        val tops = BlockTops()
        val keys = listOf("a", "b", "c", "d")
        fun row(i: Int, top: Int, height: Int) = BlockTops.Row(i, if (i in 2..5) keys[i - 2] else "x$i", top, height)
        // The title and the header, then a and b.
        assertEquals(mapOf<Any, Float>("a" to 80f, "b" to 130f, "c" to 230f), tops.of(listOf(row(0, 0, 50), row(1, 50, 30), row(2, 80, 50), row(3, 130, 100)), keys, 2, 800))
        // Scrolled on: only d and what follows it show.
        tops.of(listOf(row(3, -20, 100), row(4, 80, 40), row(5, 120, 60)), keys, 2, 800)
        val below = tops.of(listOf(row(5, -10, 60), row(6, 50, 200)), keys, 2, 800)
        assertEquals(mapOf<Any, Float>("a" to -200f, "b" to -150f, "c" to -50f, "d" to -10f), below)
        // Only the title in sight: the first block starts under it. Heights at another width no longer hold.
        assertEquals(mapOf<Any, Float>("a" to 900f), tops.of(listOf(row(0, 0, 900)), keys, 1, 500))
    }

    @Test
    fun aStrokeBelongsToTheBlockBehindItsMiddle() {
        val a = BlockId("a")
        val b = BlockId("b")
        val tops = listOf(Triple(a, 100f, 40f), Triple(b, 140f, 40f))
        assertEquals(a, blockUnder(90f, 150f, tops))
        assertEquals(b, blockUnder(139f, 170f, tops))
        assertEquals(a, blockUnder(0f, 20f, tops))
        assertEquals(b, blockUnder(300f, 900f, tops))
        assertNull(blockUnder(0f, 1f, emptyList()))
    }
}
