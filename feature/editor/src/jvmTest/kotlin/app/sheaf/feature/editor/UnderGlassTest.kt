// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.GlassWindow
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.GlassLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/** Under glass a note runs beneath the bars that float over it. What is read or written never ends up there. */
@OptIn(ExperimentalTestApi::class)
class UnderGlassTest {
    private fun open(markdown: String, strings: SheafStrings = EnglishStrings, act: ComposeUiTest.() -> Unit) {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-glass").toString())
        val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val note = runBlocking { notes.importMarkdown(markdown) }
        runDesktopComposeUiTest(width = 390, height = 844) {
            setContent {
                SheafTheme(strings = strings, glass = GlassLook.Clear) {
                    GlassWindow { NoteEditorScreen(notes, note, onBack = {}, onNew = {}) }
                }
            }
            settleUi()
            act()
        }
    }

    private fun ComposeUiTest.bounds(text: String): Rect = onNode(hasText(text, substring = true) and hasSetTextAction()).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.named(description: String): Rect = onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot

    private val lines = "# Long\n\n" + (1..40).joinToString("\n\n") { "Line $it." }

    @Test
    fun theNoteStartsBelowTheButtonsAndEndsAboveTheBar() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) open(lines, strings) {
            assertTrue(bounds("Long").top >= named(strings.backToNotes).bottom, "the title starts at ${bounds("Long")}")
            onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Line 40."))
            settleUi()
            assertTrue(bounds("Line 40.").bottom <= named(strings.format).top, "the last line ends at ${bounds("Line 40.")}")
        }
    }

    @Test
    fun theLineBeingWrittenComesOutFromUnderThePanel() = open(lines) {
        // The lowest line that is still whole above the bar, where the panel is going to be.
        val bar = named(EnglishStrings.format).top
        val low = (1..40).last { runCatching { bounds("Line $it.").bottom <= bar }.getOrDefault(false) }
        onNode(hasText("Line $low.") and hasSetTextAction()).requestFocus()
        settleUi()
        onNodeWithContentDescription(EnglishStrings.format).performClick()
        settleUi()
        val panel = onNodeWithText(EnglishStrings.styleTitle).fetchSemanticsNode().boundsInRoot
        val written = onNode(isFocused() and hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        assertTrue(panel.top < bar - 100f, "the panel is open: $panel")
        assertTrue(written.bottom <= panel.top, "the line is at $written and the panel at $panel")
    }

    @Test
    fun theCaretInAParagraphLongerThanThePageComesOutToo() = open("# Long\n\n" + "Many words in one paragraph. ".repeat(120)) {
        val field = onNode(hasText("Many words", substring = true) and hasSetTextAction())
        field.requestFocus()
        settleUi()
        val laidOut = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laidOut) }
        val text = laidOut.single()
        // The line just above the bar, where the panel is going to be.
        val bar = named(EnglishStrings.format).top
        val top = field.fetchSemanticsNode().positionInRoot.y
        val at = text.getOffsetForPosition(Offset(100f, bar - top - 40f))
        field.performTextInputSelection(TextRange(at))
        settleUi()
        val caret = { text.getCursorRect(at).translate(0f, field.fetchSemanticsNode().positionInRoot.y) }
        assertTrue(caret().bottom <= bar && caret().bottom > bar - 80f, "the caret starts low on the page: ${caret()}, the bar at $bar")
        onNodeWithContentDescription(EnglishStrings.format).performClick()
        settleUi()
        val panel = onNodeWithText(EnglishStrings.styleTitle).fetchSemanticsNode().boundsInRoot
        assertTrue(caret().bottom <= panel.top, "the caret is at ${caret()} and the panel at $panel")
    }

    @Test
    fun theSelectionsBarKeepsClearOfTheButtonsAndTheToolbar() = open(lines) {
        val top = named(EnglishStrings.backToNotes).bottom
        val foot = { named(EnglishStrings.format).top }
        val bar = { onNodeWithTag("range:bar").fetchSemanticsNode().boundsInRoot }
        fun hold(line: Int) {
            val at = bounds("Line $line.")
            onRoot().performTouchInput { longClick(Offset(at.left + 20f, at.center.y)) }
            settleUi()
        }
        // The highest line there is no room over, then the lowest there is no room under.
        onNode(hasScrollToIndexAction()).performScrollToIndex(12)
        settleUi()
        hold((1..40).first { runCatching { bounds("Line $it.").top >= top }.getOrDefault(false) })
        assertTrue(bar().top >= top && bar().bottom <= foot(), "the bar is at ${bar()} under $top")
        onNode(hasText(EnglishStrings.selectAll) and hasAnyAncestor(hasTestTag("range:bar"))).performClick()
        settleUi()
        assertTrue(bar().top >= top && bar().bottom <= foot(), "with all selected it is at ${bar()} under $top")
        hold((1..40).last { runCatching { bounds("Line $it.").bottom <= foot() }.getOrDefault(false) })
        assertTrue(bar().top >= top && bar().bottom <= foot(), "the bar is at ${bar()} over ${foot()}")
    }
}
