// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration

/** The menus at the caret and links to notes, through the screen with a real mouse and keyboard. */
@OptIn(ExperimentalTestApi::class)
class NoteLinkUiTest {
    private val strings = EnglishStrings
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-link-ui").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )
    private val opened = mutableListOf<NoteId>()
    private val browsed = mutableListOf<String>()

    private fun add(markdown: String): NoteId = runBlocking { notes.importMarkdown(markdown) }

    private fun screen(id: NoteId, height: Int = 900, act: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 800, height = height) {
        setContent {
            val browser = object : UriHandler {
                override fun openUri(uri: String) {
                    browsed += uri
                }
            }
            CompositionLocalProvider(LocalUriHandler provides browser) {
                SheafTheme(strings = strings) { NoteEditorScreen(notes, id, onBack = {}, onOpenNote = { opened += it }) }
            }
        }
        settle()
        act()
        settle()
    }

    private fun ComposeUiTest.settle() = settleUi()

    /** The line reading [text], with the caret at [caret]. */
    private fun ComposeUiTest.line(text: String, caret: Int = text.length) = onNode(hasText(text) and hasSetTextAction()).also {
        it.requestFocus()
        settle()
        it.performTextInputSelection(TextRange(caret))
        settle()
    }

    /** The field with the focus. */
    private fun ComposeUiTest.typing() = onNode(isFocused() and hasSetTextAction())

    /**
     * Runs [act] where the editor writes a link once its note is made. In the app keys arrive on that thread too; from the
     * test's own, a key could land in the middle of that write.
     */
    private fun onMainThread(act: () -> Unit) = SwingUtilities.invokeAndWait(act)

    @Test
    fun aClickInTheMenuLinksTheNoteAndTheLineKeepsTheFocus() {
        val trip = add("# Weekend trip\n")
        val here = add("# Plan\n\nSee\n")
        screen(here) {
            line("See").performTextInput(" [[week")
            settle()
            onNodeWithText("Weekend trip").performClick()
            settle()
            val line = onNode(hasText("See Weekend trip ") and hasSetTextAction())
            line.assertIsFocused()
            line.performTextInput("soon")
            settle()
        }
        assertEquals("# Plan\n\nSee [Weekend trip](sheaf://note/${trip.value}) soon\n", runBlocking { notes.exportMarkdown(here) })
    }

    @Test
    fun enterRightAfterTypingMakesOneNoteInTheSameFolder() {
        val here = add("# Plan\n\nSee\n")
        val folder = runBlocking { notes.createFolder("Home").also { notes.moveNote(here, it) } }
        screen(here) {
            line("See").performTextInput(" [[Packing list")
            // Twice, and before the list has had time to come.
            onMainThread {
                typing().performKeyInput { pressKey(Key.Enter) }
                typing().performKeyInput { pressKey(Key.Enter) }
            }
            settle()
        }
        val made = runBlocking { notes.notes.first() }.filter { it.title == "Packing list" }
        assertEquals(listOf(folder), made.map { it.folder })
        assertTrue("[Packing list](sheaf://note/${made.single().id.value})" in runBlocking { notes.exportMarkdown(here) })
        assertTrue(opened.isEmpty(), "linked without leaving")
    }

    @Test
    fun theBarNamesTheNoteAsItIsNowAndOpensIt() {
        val trip = add("# Renamed since\n")
        val here = add("# Plan\n\nSee [the trip](sheaf://note/${trip.value})\n")
        screen(here) {
            line("See the trip", caret = 8)
            onNodeWithText("Renamed since").performClick()
            settle()
            assertEquals(listOf(trip), opened)
            runBlocking { notes.trash(trip) }
            settle()
            onNodeWithText(strings.linkedNoteTrashed).assertExists()
            runBlocking { notes.deleteForever(trip) }
            settle()
            onNodeWithText(strings.linkedNoteGone).performClick()
            settle()
        }
        assertEquals(listOf(trip), opened, "a note that is gone doesn't open")
        assertTrue(browsed.isEmpty(), "a link to a note never leaves the app")
    }

    @Test
    fun ctrlClickOpensALinkAndNothingElse() {
        val trip = add("# Trip\n")
        val gone = "f".repeat(32)
        val here = add("# Plan\n\n[one](sheaf://note/${trip.value}) www.example.org [two](sheaf://note/$gone) [bad](sheaf://trash/x) plain\n")
        screen(here) {
            val text = "one www.example.org two bad plain"
            val line = line(text, caret = 0)
            fun ctrlClick(word: String) {
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                line.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(layouts)
                val at: Offset = layouts.single().getBoundingBox(text.indexOf(word) + 1).center
                line.performKeyInput { withKeyDown(Key.CtrlLeft) { line.performMouseInput { click(at) } } }
                settle()
            }
            ctrlClick("one")
            assertEquals(listOf(trip), opened)
            ctrlClick("www.example.org")
            assertEquals(listOf("https://www.example.org"), browsed)
            ctrlClick("bad")
            ctrlClick("plain")
            ctrlClick("two")
            onNodeWithText(strings.linkedNoteGone).assertExists()
        }
        assertEquals(1, opened.size)
        assertEquals(1, browsed.size)
    }

    @Test
    fun notesThatLinkHereAreListedAtTheEndAndFollowChanges() {
        val here = add("# Trip\n\nThere\n")
        screen(here) {
            assertTrue(onAllNodesWithText(strings.linkedFrom).fetchSemanticsNodes().isEmpty())
            val plan = add("# Plan\n\nBook first. Then see [the trip](sheaf://note/${here.value}).\n")
            settle()
            onNodeWithText(strings.linkedFrom).assertExists()
            onNodeWithText("Then see the trip.", substring = true).performClick()
            settle()
            assertEquals(listOf(plan), opened)
            runBlocking { notes.trash(plan) }
            settle()
            assertTrue(onAllNodesWithText(strings.linkedFrom).fetchSemanticsNodes().isEmpty())
        }
    }

    @Test
    fun tabEnterAndATapTakeASumAndOtherwiseKeepTheirMeaning() {
        val here = add("# Costs\n\nx\n")
        screen(here) {
            fun type(text: String) = typing().performTextInput(text).also { settle() }
            fun press(key: Key) = typing().performKeyInput { pressKey(key) }.also { settle() }
            line("x")
            type(" 12*3=")
            press(Key.Tab)
            type(", 2+2=")
            onNodeWithContentDescription(strings.insertResult("4")).performClick()
            settle()
            type(", 5+5=")
            press(Key.Escape)
            onNodeWithContentDescription(strings.insertResult("10")).assertDoesNotExist()
            type(" 6+6=")
            press(Key.Enter)
            press(Key.Enter)
            type("y")
        }
        assertEquals("# Costs\n\nx 12\\*3=36, 2+2=4, 5+5= 6+6=12\n\ny\n", runBlocking { notes.exportMarkdown(here) })
    }

    @Test
    fun theLinkButtonShowsTheNotesBeforeAnythingIsTyped() {
        add("# Weekend trip\n")
        val here = add("# Plan\n\nSee x\n")
        screen(here) {
            line("See x", caret = 4)
            onNodeWithContentDescription(strings.format).performClick()
            settle()
            onNodeWithContentDescription(strings.linkToNote).performMouseInput { click() }
            settle()
            onNodeWithText("Weekend trip").assertExists()
        }
    }

    @Test
    fun aMouseOnTheFormatPanelLeavesTheSelectionInTheText() {
        // Tall, the panel lists its styles in rows; short, in a strip that scrolls sideways.
        for (height in listOf(900, 420)) {
            val here = add("# Plan\n\nSee x\n")
            screen(here, height) {
                line("See x")
                onNodeWithContentDescription(strings.format).performClick()
                settle()
                typing().performTextInputSelection(TextRange(0, 3))
                settle()
                onNodeWithContentDescription(strings.bold).performMouseInput { click() }
                settle()
                onNodeWithText(strings.quote).performMouseInput { click() }
                settle()
                typing().assertExists()
            }
            assertEquals("# Plan\n\n> **See** x\n", runBlocking { notes.exportMarkdown(here) }, "at $height")
        }
    }
}
