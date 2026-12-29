// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Another device's edit arriving in the line someone is typing in. */
@OptIn(ExperimentalTestApi::class)
class FollowTextTest {
    private fun store() = noteEngine().openStore(Files.createTempDirectory("sheaf-follow").toString())
    private val phone = store()
    private val laptop = store()
    private val notes = NoteRepository(phone, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO, edits = Dispatchers.Main)

    /** A note both devices have. */
    private fun shared(markdown: String): NoteId = runBlocking { notes.importMarkdown(markdown) }.also { id ->
        val note = phone.outgoingNote(id)!!
        laptop.receiveNote("dav", id, note.bytes, note.createdAt, note.updatedAt)
    }

    /** Writes [text] at [at] in the first block on the laptop, and brings it here. */
    private fun arrives(id: NoteId, at: Int, text: String, into: NoteRepository = notes) {
        val there = laptop.openNote(id)
        val first = there.blocks().first()
        val table = first.kind as? BlockKind.Table
        if (table == null) there.insertText(first.id, at, text) else there.setTableCell(first.id, table.rows[0].id, table.columns[0], text + table.rows[0].cells[0])
        laptop.saveNote(id, there)
        there.close()
        val note = laptop.outgoingNote(id)!!
        runBlocking { into.receiveNote("dav", id, note.bytes, note.createdAt, note.updatedAt) }
    }

    @Test
    fun typingGoesOntoWhatTheOtherDeviceMadeOfTheText() {
        assertEquals(TextAndCaret("Hello big world!", 16), rebase("Hello world", "Hello world!", 12, "Hello big world"))
        assertNull(rebase("Hello world", "Hello", 5, "Hello wide world"), "both changed the same words")

        // Whatever two people do to different halves of a line, both are kept and the caret stays by the typed text.
        val random = Random(7)
        repeat(500) {
            val left = random.word()
            val right = random.word()
            val here = random.word()
            val there = random.word().uppercase()
            val shown = "$left|$right"
            val typed = "$left$here|$right"
            val now = "$left|$right$there"
            assertEquals(TextAndCaret("$left$here|$right$there", (left + here).length), rebase(shown, typed, (left + here).length, now))
            assertEquals(TextAndCaret("$there$left$here|$right", (there + left + here).length), rebase(shown, typed, (left + here).length, "$there$shown"))
        }
    }

    private fun Random.word() = List(nextInt(1, 5)) { "abcdefgh"[nextInt(8)] }.joinToString("")

    @Test
    fun aKeyPressedJustAsAnEditArrivesLosesNeither() = runBlocking {
        val id = shared("Buy milk\n")
        val editor = EditorController(notes.open(id))
        val line = editor.content.value.blocks.single().id
        arrives(id, 0, "Please: ")
        // The field hadn't been drawn again: what the keyboard says is about the old text.
        assertFalse(editor.onTextChange(line, "Buy milks", 9, shown = "Buy milk"))
        assertEquals("Please: Buy milks", editor.content.value.blocks.single().text)
        assertEquals(Caret(line, 17), editor.focus.value)
    }

    @Test
    fun theCaretStaysByItsWordsInALineAndInACell() {
        for (markdown in listOf("Buy milk\n", "| Buy milk | Two |\n| --- | --- |\n| a | b |\n")) {
            val id = shared(markdown)
            runDesktopComposeUiTest(width = 800, height = 900) {
                setContent { SheafTheme(strings = EnglishStrings) { NoteEditorScreen(notes, id, onBack = {}) } }
                settle()
                onNodeWithText("Buy milk", useUnmergedTree = true).performClick()
                settle()
                onNode(isFocused() and hasSetTextAction()).performTextInputSelection(TextRange(3))
                settle()
                arrives(id, 0, "Please: ")
                settle()
                onNode(isFocused() and hasSetTextAction()).performTextInput(" oat")
                settle()
                assertNotNull(onNode(hasText("Please: Buy oat milk") and hasSetTextAction()).fetchSemanticsNode())
            }
        }
    }

    @Test
    fun keysPressedInARowBeforeTheFieldIsDrawnAgainCountOnce() {
        val id = shared("Buy milk\n")
        // Edits arrive on whichever thread brings them, so the test can choose the moment.
        val here = NoteRepository(phone, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        runDesktopComposeUiTest(width = 800, height = 900) {
            setContent { SheafTheme(strings = EnglishStrings) { NoteEditorScreen(here, id, onBack = {}, onOpenNote = {}) } }
            settle()
            onNodeWithText("Buy milk").performClick()
            settle()
            val field = onNode(isFocused() and hasSetTextAction())
            field.performTextInputSelection(TextRange(8))
            settle()
            val type = field.fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor].action!!
            runOnUiThread {
                arrives(id, 0, "Please: ", into = here)
                type(AnnotatedString("a"))
                type(AnnotatedString("b"))
            }
            settle()
            onNodeWithText("Please: Buy milkab").assertExists()
            // The toolbar knows where the caret went too.
            onNodeWithContentDescription(EnglishStrings.format).performClick()
            settle()
            onNodeWithContentDescription(EnglishStrings.linkToNote).performClick()
            settle()
            onNodeWithText("Please: Buy milkab[[").assertExists()
        }
    }

    private fun ComposeUiTest.settle() = settleUi()
}
