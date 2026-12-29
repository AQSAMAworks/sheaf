// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkFill
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.Stroke
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** The canvas under a finger: shapes, words, choosing and changing. */
@OptIn(ExperimentalTestApi::class)
class InkCanvasTest {
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-canvas").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )

    @BeforeTest
    @AfterTest
    fun theToolsAsTheyBegin() {
        InkChoice.tool = DrawTool.Pen
        InkChoice.color = InkColor.Ink
        InkChoice.width = 1
        InkChoice.fill = InkFill.None
        InkChoice.dashed = false
        InkChoice.shape = DrawTool.Rectangle
        InkChoice.styles = true
    }

    private fun canvas(strings: SheafStrings = EnglishStrings, dark: Boolean = false, act: ComposeUiTest.(NoteId) -> Unit) = runDesktopComposeUiTest(width = 780, height = 1688) {
        val id = runBlocking { notes.createNote() }
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f)) {
                SheafTheme(darkTheme = dark, strings = strings) { NoteEditorScreen(notes, id, onBack = {}, isNew = true, startDrawing = true) }
            }
        }
        settleUi()
        act(id)
    }

    private fun strokes(id: NoteId): List<Stroke> = runBlocking {
        notes.open(id).let { session -> (session.content.value.blocks.first { it.kind is BlockKind.Drawing }.kind as BlockKind.Drawing).strokes.also { session.close() } }
    }

    private fun ComposeUiTest.paper(strings: SheafStrings = EnglishStrings) = onNodeWithContentDescription(strings.drawingCanvas, substring = true)

    private fun ComposeUiTest.draw(from: Offset, to: Offset, strings: SheafStrings = EnglishStrings) {
        paper(strings).performTouchInput {
            down(from)
            for (i in 1..8) moveTo(from + (to - from) * (i / 8f), delayMillis = 16)
            up()
        }
        settleUi()
    }

    private fun ComposeUiTest.tap(at: Offset, strings: SheafStrings = EnglishStrings) {
        paper(strings).performTouchInput { down(at); up() }
        settleUi()
    }

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performClick()
        settleUi()
    }

    private fun ComposeUiTest.shape(tool: DrawTool, strings: SheafStrings = EnglishStrings) {
        press(strings.shapes + ", " + toolName(strings, InkChoice.shape))
        onNodeWithText(toolName(strings, tool)).performClick()
        settleUi()
    }

    private fun ComposeUiTest.shot(name: String) {
        val only = System.getProperty("sheaf.shots") ?: return
        if (only !in name) return
        val file = File("build/hillclimb/$name.png").also { it.parentFile.mkdirs() }
        ImageIO.write((this as DesktopComposeUiTest).captureToImage().toAwtImage(), "png", file)
    }

    @Test
    fun aPlanIsDrawnWithShapesWordsAndArrows() {
        for ((strings, dark, words) in listOf(Triple(EnglishStrings, false, listOf("Idea", "Plan")), Triple(ArabicStrings, true, listOf("فكرة", "خطة")))) {
            canvas(strings, dark) { id ->
                shape(DrawTool.Rectangle, strings)
                press(strings.inkFill(InkFill.Tint))
                press(strings.colorBlue)
                draw(Offset(60f, 100f), Offset(320f, 240f), strings)
                shot("canvas-in-hand-${strings.language}")
                shape(DrawTool.Ellipse, strings)
                press(strings.colorGreen)
                draw(Offset(440f, 420f), Offset(700f, 580f), strings)
                shape(DrawTool.Arrow, strings)
                press(strings.colorInk)
                draw(Offset(190f, 250f), Offset(430f, 500f), strings)
                press(strings.inkText)
                tap(Offset(if (strings.rightToLeft) 240f else 140f, 170f), strings)
                onNode(isFocused()).performTextInput(words[0])
                shot("canvas-words-${strings.language}")
                val field = onNode(isFocused()).fetchSemanticsNode().boundsInRoot
                assertTrue(field.left >= 50f && field.right <= 330f, "the words are written in their box, not $field")
                // A touch beside them ends the writing and does nothing else.
                tap(Offset(600f, 60f), strings)
                tap(Offset(if (strings.rightToLeft) 620f else 520f, 500f), strings)
                onNode(isFocused()).performTextInput(words[1])
                press(strings.inkSelect)
                val drawn = strokes(id)
                assertEquals(listOf(InkTool.Rectangle, InkTool.Ellipse, InkTool.Arrow, InkTool.Text, InkTool.Text), drawn.map { it.tool })
                assertEquals(listOf(InkFill.Tint, InkFill.Tint), drawn.take(2).map { it.fill })
                // The arrow holds on to both shapes, in the middle of their sides.
                assertEquals(drawn[0].box.bottomCenter.x, drawn[2].x(0).toFloat(), 1f)
                assertEquals(drawn[1].box.left, drawn[2].x(1).toFloat(), 1f)
                // Moved, the circle takes the end of the arrow with it.
                draw(Offset(700f, 500f), Offset(700f, 700f), strings)
                val moved = strokes(id)
                assertTrue(moved[1].y(0) > drawn[1].y(0) + 300)
                assertEquals(moved[1].box.centerLeft.y, moved[2].y(1).toFloat(), 2f)
                assertEquals(drawn[2].y(0), moved[2].y(0))
                shot("canvas-chosen-${strings.language}")
                press(strings.undo)
                assertEquals(drawn.map { it.points.toList() }, strokes(id).map { it.points.toList() })
            }
        }
    }

    @Test
    fun aCircleHeldStillIsMadeRound() = canvas { id ->
        paper().performTouchInput {
            down(Offset(600f, 400f))
            for (i in 1..40) {
                val a = i * 2 * PI / 40
                val off = if (i % 2 == 0) 0 else 8
                moveTo(Offset(400f + (200 + off) * cos(a).toFloat(), 400f + (190 + off) * sin(a).toFloat()), delayMillis = 16)
            }
        }
        mainClock.advanceTimeBy(700)
        settleUi()
        paper().performTouchInput { up() }
        settleUi()
        val round = strokes(id).single()
        assertEquals(InkTool.Ellipse, round.tool)
        shot("canvas-round")
        // Lifted at once, a hand's circle stays one.
        paper().performTouchInput {
            down(Offset(600f, 1000f))
            for (i in 1..40) moveTo(Offset(400f + 200 * cos(i * 2 * PI / 40).toFloat(), 1000f + 90 * sin(i * 2 * PI / 40).toFloat()), delayMillis = 16)
            up()
        }
        settleUi()
        assertEquals(listOf(InkTool.Ellipse, InkTool.Pen), strokes(id).map { it.tool })
    }

    @Test
    fun whatIsChosenIsCopiedColouredAndTakenAway() = canvas { id ->
        shape(DrawTool.Diamond)
        draw(Offset(100f, 200f), Offset(400f, 460f))
        // What was just drawn is in hand: a colour goes to it.
        press(EnglishStrings.colorRed)
        press(EnglishStrings.strokeBold)
        assertEquals(InkColor.Red to Ink.penWidths[2], strokes(id).single().let { it.color to it.width })
        press(EnglishStrings.duplicate)
        assertEquals(2, strokes(id).size)
        press(EnglishStrings.delete)
        assertEquals(1, strokes(id).size)
        press(EnglishStrings.undo)
        assertEquals(2, strokes(id).size)
        // The tools fold to one row.
        press(EnglishStrings.inkStyle + ", " + EnglishStrings.colorRed)
        shot("canvas-folded")
        onNodeWithContentDescription(EnglishStrings.colorBlue).assertDoesNotExist()
    }
}
