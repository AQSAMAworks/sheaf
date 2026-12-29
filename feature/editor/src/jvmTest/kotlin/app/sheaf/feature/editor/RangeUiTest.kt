// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration

/** Selecting across a note's lines with a finger, a mouse and a keyboard. */
@OptIn(ExperimentalTestApi::class)
class RangeUiTest {
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-range-ui").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )

    private val felt = ArrayList<HapticFeedbackType>()

    private val hand = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }

    @Suppress("DEPRECATION")
    private val clipboard = object : ClipboardManager {
        private var text: AnnotatedString? = null

        override fun setText(annotatedString: AnnotatedString) {
            text = annotatedString
        }

        override fun getText() = text
    }

    private inner class Note(val test: ComposeUiTest, val lines: () -> List<String>, val s: SheafStrings) {
        fun field(text: String) = test.onNode(hasText(text) and hasSetTextAction())

        /** Where the letter at [offset] of the line [text] is on the screen. */
        fun at(text: String, offset: Int): Offset {
            val node = field(text).fetchSemanticsNode()
            val layouts = ArrayList<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
            val box: Rect = layouts.single().getBoundingBox(offset)
            return node.boundsInRoot.topLeft + box.center
        }

        fun bar(label: String) = test.onNode(hasText(label) and hasAnyAncestor(hasTestTag("range:bar")))

        fun settle() = test.settleUi()
    }

    private fun note(markdown: String, strings: SheafStrings = EnglishStrings, height: Int = 800, act: Note.() -> Unit) {
        val id = runBlocking { notes.importMarkdown(markdown) }
        val lines = { runBlocking { notes.open(id) }.content.value.blocks.map { it.text } }
        runDesktopComposeUiTest(width = 390, height = height) {
            setContent {
                @Suppress("DEPRECATION")
                CompositionLocalProvider(LocalHapticFeedback provides hand, LocalClipboardManager provides clipboard) {
                    SheafTheme(strings = strings) { NoteEditorScreen(notes, id, onBack = {}, onOpenNote = {}) }
                }
            }
            settleUi()
            Note(this, lines, strings).act()
        }
    }

    private fun Note.drag(from: Offset, to: List<Offset>, hold: Boolean = false) {
        test.onRoot().performTouchInput {
            down(from)
            if (hold) advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            for (point in to) {
                moveTo(point)
                advanceEventTime(50)
            }
            up()
        }
        settle()
    }

    @Test
    fun aHoldTakesAWordAndItsHandleReachesOtherLines() = note("# T\n\nThe first line\n\nThe second line\n\nThe third line\n") {
        test.onRoot().performTouchInput { longClick(at("The first line", 5)) }
        settle()
        test.onNodeWithTag("range:bar").assertIsDisplayed()
        // The handle hangs under the end of "first", which is where the finger takes it.
        val end = at("The first line", 9)
        drag(end + Offset(8f, 24f), listOf(end + Offset(8f, 40f), at("The third line", 3) + Offset(8f, 24f)))
        assertTrue(felt.isNotEmpty(), "each line it passes to is felt")
        bar(s.cut).performClick()
        settle()
        assertEquals(listOf("The  third line"), lines())
    }

    @Test
    fun aHoldThatGoesOnTakesWholeLinesWithTheFinger() = note("# T\n\nThe first line\n\nThe second line\n\nThe third line\n") {
        drag(at("The first line", 5), listOf(at("The second line", 5), at("The third line", 5)), hold = true)
        test.onNodeWithTag("range:bar").assertIsDisplayed()
        test.onNode(isFocused()).performTextInput("X")
        settle()
        assertEquals(listOf("The X line"), lines())
    }

    @Test
    fun selectAllTakesTheWholeNoteAndATapLetsGo() = note("# T\n\nOne two\n\n- [ ] Three\n\nFour\n") {
        test.onRoot().performTouchInput { longClick(at("One two", 1)) }
        settle()
        bar(s.selectAll).performClick()
        settle()
        bar(s.selectAll).assertDoesNotExist()
        test.onRoot().performTouchInput { click(at("Four", 2)) }
        settle()
        test.onNodeWithTag("range:bar").assertDoesNotExist()
        assertEquals(listOf("One two", "Three", "Four"), lines())
    }

    @Test
    fun aScrollKeepsTheSelection() = note("# T\n\n" + (1..60).joinToString("\n\n") { "Line number $it" }) {
        test.onRoot().performTouchInput { longClick(at("Line number 2", 1)) }
        settle()
        bar(s.selectAll).performClick()
        settle()
        val from = at("Line number 12", 3)
        drag(from, listOf(from - Offset(0f, 60f), from - Offset(0f, 160f)))
        test.onNodeWithTag("range:bar").assertIsDisplayed()
        bar(s.cut).performClick()
        settle()
        assertEquals(listOf(""), lines())
    }

    @Test
    fun aMouseSelectsFromLineToLine() = note("# T\n\nThe first line\n\nThe second line\n") {
        test.onRoot().performMouseInput {
            moveTo(at("The first line", 4) - Offset(3f, 0f))
            press()
            moveTo(at("The first line", 7))
            moveTo(at("The second line", 4) - Offset(3f, 0f))
            release()
        }
        settle()
        test.onNode(isFocused()).performKeyInput { pressKey(Key.Delete) }
        settle()
        assertEquals(listOf("The second line"), lines())
    }

    @Test
    fun theKeyboardSelectsCopiesAndPastes() = note("# T\n\nOne\n\n- [ ] Two\n\nThree\n") {
        field("One").requestFocus()
        settle()
        test.onNode(isFocused()).performKeyInput {
            pressKey(Key.MoveEnd)
            withKeyDown(Key.ShiftLeft) {
                pressKey(Key.DirectionRight)
                pressKey(Key.DirectionDown)
            }
        }
        settle()
        test.onNode(isFocused()).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.B) } }
        settle()
        test.onNode(isFocused()).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.A) } }
        settle()
        test.onNode(isFocused()).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
        test.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) }
        settle()
        // From the end of the last line, back over it and up to the end of "One".
        test.onNode(isFocused()).performKeyInput {
            withKeyDown(Key.ShiftLeft) {
                pressKey(Key.DirectionUp)
                pressKey(Key.DirectionUp)
            }
        }
        settle()
        test.onNode(isFocused()).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.V) } }
        settle()
        assertEquals(listOf("OneOne", "Two", "Three"), lines())
    }

    @Test
    fun arabicLinesAreSelectedTheSameWay() = note("# عنوان\n\nالسطر الأول هنا\n\nالسطر الثاني هنا\n\nالسطر الثالث هنا\n", ArabicStrings) {
        drag(at("السطر الأول هنا", 8), listOf(at("السطر الثاني هنا", 8), at("السطر الثالث هنا", 8)), hold = true)
        bar(s.cut).performClick()
        settle()
        assertEquals(listOf("السطر  هنا"), lines())
    }

    /** The grip at the selection's edge carries every line in it. */
    @Test
    fun theGripMovesAllThatIsSelected() = note("# T\n\nThe first line\n\nThe second line\n\nThe third line\n\nThe fourth line\n") {
        test.onRoot().performTouchInput { longClick(at("The first line", 5)) }
        settle()
        val end = at("The first line", 9)
        drag(end + Offset(8f, 24f), listOf(end + Offset(8f, 40f), at("The second line", 3) + Offset(8f, 24f)))
        val grips = test.onAllNodes(hasContentDescription(s.moveSelection))
        grips.assertCountEquals(2)
        val from = grips.onFirst().fetchSemanticsNode().boundsInRoot.center
        val to = at("The fourth line", 0)
        test.onRoot().performTouchInput {
            down(from)
            repeat(10) { moveBy(Offset(0f, (to.y + 30f - from.y) / 10)) }
        }
        settle()
        picture("carry-lines")
        test.onRoot().performTouchInput { up() }
        settle()
        assertEquals(listOf("The third line", "The fourth line", "The first line", "The second line"), lines())
        test.onNodeWithTag("range:bar").assertIsDisplayed()
    }

    private fun Note.picture(name: String) {
        if (System.getProperty("sheaf.shots") == null) return
        val bytes = org.jetbrains.skia.Image.makeFromBitmap(test.onRoot().captureToImage().asSkiaBitmap()).encodeToData()!!.bytes
        java.io.File("build/hillclimb").apply { mkdirs() }.resolve("$name.png").writeBytes(bytes)
    }
}
