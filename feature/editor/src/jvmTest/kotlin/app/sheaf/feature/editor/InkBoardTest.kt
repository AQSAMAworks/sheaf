// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.input.TextFieldValue
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkFill
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a finger does with what is drawn, with numbers. */
class InkBoardTest {
    private var next = 0
    private val kept = mutableListOf<Stroke>()
    private var steps = 0
    private val board: InkBoard = InkBoard(
        object : InkTarget {
            override fun add(stroke: Stroke) = change(emptyList(), listOf(stroke)).single()

            override fun change(gone: Collection<String>, put: List<Stroke>): List<String> {
                steps++
                kept.removeAll { it.id in gone }
                val ids = put.map { s ->
                    val at = kept.indexOfFirst { it.id == s.id }
                    val named = if (s.id.isEmpty()) s.withId("n${next++}") else s
                    if (at < 0) kept += named else kept[at] = named
                    named.id
                }
                show()
                return ids
            }
        },
        TestLetters,
    )

    private fun show() = board.show(kept.toList())

    private fun shape(id: String, tool: InkTool, vararg at: Int, fill: InkFill = InkFill.None, text: String = "", width: Int = 10) = Stroke(id, tool, InkColor.Ink, width, at, fill = fill, text = text).also {
        kept += it
        show()
    }

    private fun drag(from: Offset, to: Offset, inside: Boolean = true) {
        assertTrue(board.take(from, 40f, 20f, inside))
        board.moveTo(from + (to - from) / 2f)
        board.moveTo(to)
        board.letGo()
    }

    private fun points(id: String) = kept.single { it.id == id }.points.toList()

    @Test
    fun aShapeIsMovedAndItsArrowsGoWithIt() {
        shape("box", InkTool.Rectangle, 200, 200, 600, 400)
        shape("far", InkTool.Rectangle, 1200, 200, 1600, 400)
        shape("arrow", InkTool.Arrow, 600, 300, 1200, 300)
        board.choose(listOf("box"))
        drag(Offset(400f, 300f), Offset(450f, 500f))
        assertEquals(listOf(250, 400, 650, 600), points("box"))
        assertEquals(listOf(650, 500, 1200, 300), points("arrow"))
        assertEquals(1, steps, "one step to undo")
        // It stops at the paper's edge, whole.
        drag(Offset(450f, 500f), Offset(-900f, 500f))
        assertEquals(listOf(5, 400, 405, 600), points("box"))
    }

    @Test
    fun cornersMakeItLarger() {
        shape("box", InkTool.Ellipse, 200, 200, 600, 400)
        shape("pen", InkTool.Pen, 1000, 1000, 1100, 1100, 1200, 1000, 1300, 1100)
        board.choose(listOf("box"))
        // The handle stands outside of the box, by its line and the frame's room.
        val corner = board.handles(20f).getValue(InkHandle.BottomRight)
        assertEquals(Offset(625f, 425f), corner)
        drag(corner, corner + Offset(200f, 0f))
        assertEquals(listOf(200, 200, 800, 400), points("box"))
        // What was drawn by hand keeps its proportions.
        board.choose(listOf("pen"))
        val hand = board.handles(20f).getValue(InkHandle.BottomRight)
        drag(hand, hand + Offset(310f, 0f))
        val box = kept.single { it.id == "pen" }.box
        assertEquals(3f, box.width / box.height, .15f)
        assertEquals(600f, box.width, 12f)
    }

    @Test
    fun theEndOfALineTurnsAndHoldsOnToAShape() {
        shape("box", InkTool.Diamond, 1000, 1000, 1400, 1400)
        shape("line", InkTool.Line, 100, 100, 500, 100)
        board.choose(listOf("line"))
        assertEquals(setOf(InkHandle.Start, InkHandle.End), board.handles(20f).keys)
        drag(Offset(500f, 100f), Offset(985f, 1190f))
        assertEquals(listOf(100, 100, 1000, 1200), points("line"))
        // Held by its beginning, the end stays.
        drag(Offset(100f, 100f), Offset(995f, 300f))
        assertEquals(listOf(1000, 300, 1000, 1200), points("line").let { listOf(1000, it[1], it[2], it[3]) })
    }

    @Test
    fun wordsBreakAgainWhenTheyAreMadeNarrow() {
        shape("words", InkTool.Text, 100, 100, 900, 219, text = "Some words on a line", width = 88)
        board.choose(listOf("words"))
        val side = board.handles(20f).getValue(InkHandle.Right)
        drag(side, side - Offset(400f, 0f))
        val now = kept.single()
        assertEquals(500, now.x(1))
        assertTrue(now.box.height > 220f, "${now.box}")
        assertEquals(88, now.width)
    }

    @Test
    fun aTapChoosesAShapeByItsInsideAndABoxWhatIsInIt() {
        shape("box", InkTool.Rectangle, 200, 200, 900, 900)
        shape("small", InkTool.Ellipse, 400, 400, 500, 500)
        board.tap(Offset(450f, 450f), 20f)
        assertEquals(listOf("small"), board.chosen.map { it.id })
        board.tap(Offset(700f, 700f), 20f)
        assertEquals(listOf("box"), board.chosen.map { it.id })
        board.tap(Offset(1500f, 700f), 20f)
        assertEquals(emptyList(), board.chosen)
        board.begin(Offset(300f, 300f))
        board.moveTo(Offset(600f, 600f))
        board.letGo()
        assertEquals(listOf("small"), board.chosen.map { it.id })
        assertEquals(0, steps)
        board.toBack()
        assertEquals(listOf("small", "box"), kept.map { it.id })
        assertTrue(board.isBehind)
        board.duplicate()
        assertEquals(listOf(460, 460, 560, 560), board.chosen.single().points.toList())
        board.restyle { it.copy(fill = InkFill.Solid) }
        assertEquals(InkFill.Solid, kept.last().fill)
        board.remove()
        assertEquals(2, kept.size)
    }

    @Test
    fun wordsAreWrittenChangedAndLeftOut() {
        board.write(Offset(300f, 300f), 20f, 88, InkColor.Blue, rightToLeft = false)
        board.written(TextFieldValue("Hello there"))
        board.keepWriting()
        val words = kept.single()
        assertEquals("Hello there", words.text)
        assertEquals(300, words.x(0))
        assertTrue(words.box.width in 300f..900f, "${words.box}")
        // Arabic goes the other way from the finger.
        board.write(Offset(1500f, 900f), 20f, 88, InkColor.Ink, rightToLeft = false)
        board.written(TextFieldValue("أهلًا"))
        board.keepWriting()
        assertEquals(1500, kept.last().x(1))
        // Tapped twice words open again, and emptied they go.
        board.tap(Offset(350f, 310f), 20f)
        board.tap(Offset(350f, 310f), 20f)
        assertEquals("Hello there", board.writing?.value?.text)
        assertFalse(board.shown.any { it.text == "Hello there" }, "not under its own field")
        board.written(TextFieldValue(" "))
        board.keepWriting()
        assertEquals(listOf("أهلًا"), kept.map { it.text })
        board.write(Offset(300f, 300f), 20f, 88, InkColor.Blue, rightToLeft = false)
        board.keepWriting()
        assertEquals(1, kept.size)
    }

    @Test
    fun wordsInAShapeAreInItsMiddleAndGoWithIt() {
        shape("box", InkTool.Rectangle, 200, 200, 900, 600)
        board.write(Offset(300f, 300f), 20f, 88, InkColor.Ink, rightToLeft = false)
        board.written(TextFieldValue("Middle"))
        board.keepWriting()
        val words = kept.last()
        assertEquals(550f, words.box.center.x, 2f)
        assertEquals(400f, words.box.center.y, 2f)
        board.choose(listOf("box"))
        drag(Offset(300f, 300f), Offset(400f, 500f))
        assertEquals(650f, kept.last().box.center.x, 2f)
        assertEquals(600f, kept.last().box.center.y, 2f)
    }

    @Test
    fun aHandThatHoldsStillMeantAShape() {
        fun wobble(i: Int) = 9f * sin(i * 1.3f)
        val circle = List(60) { i -> (i * 2 * PI / 58).let { Offset(500f + (300 + wobble(i)) * cos(it).toFloat(), 500f + (290 + wobble(i)) * sin(it).toFloat()) } }
        assertEquals(InkTool.Ellipse, meant(circle)?.first)
        fun along(vararg corners: Pair<Float, Float>) = corners.toList().zipWithNext().flatMap { (a, b) -> List(20) { i -> Offset(a.first + (b.first - a.first) * i / 20 + wobble(i), a.second + (b.second - a.second) * i / 20 + wobble(i + 3)) } }
        assertEquals(InkTool.Rectangle, meant(along(100f to 100f, 800f to 110f, 790f to 500f, 105f to 490f, 100f to 120f))?.first)
        assertEquals(InkTool.Diamond, meant(along(500f to 100f, 900f to 400f, 500f to 700f, 100f to 400f, 490f to 110f))?.first)
        val line = meant(List(30) { Offset(100f + it * 30, 200f + wobble(it)) })
        assertEquals(InkTool.Line, line?.first)
        assertEquals(line!!.second[1], line.second[3], "nearly level is level")
        // Handwriting is left as it is.
        assertNull(meant(List(60) { Offset(100f + it * 12, 300f + 90 * sin(it * .7f)) }))
        assertNull(meant(along(100f to 100f, 500f to 100f, 500f to 600f)))
    }

    @Test
    fun aBoxCloseToASquareIsOne() {
        assertEquals(listOf(100, 100, 500, 500), shapeBetween(InkTool.Rectangle, Offset(100f, 100f), Offset(500f, 485f)).toList())
        assertEquals(listOf(100, 100, 500, 400), shapeBetween(InkTool.Rectangle, Offset(100f, 100f), Offset(500f, 400f)).toList())
    }
}
