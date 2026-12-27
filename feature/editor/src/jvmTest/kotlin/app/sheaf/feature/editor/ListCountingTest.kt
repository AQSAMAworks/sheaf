// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Span
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Numbered lists as someone changes them: moving lines about, putting things between them and giving them numbers. */
class ListCountingTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-counting").toString())

    private suspend fun TestScope.note(markdown: String): EditorController {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        return EditorController(notes.open(notes.importMarkdown(markdown)))
    }

    private val EditorController.blocks get() = content.value.blocks

    private fun EditorController.id(text: String) = blocks.first { it.text == text }.id

    /** The lines as they show: "1 a, 2 b, text". */
    private val EditorController.shown: String
        get() {
            val numbers = listNumbers(blocks)
            return blocks.joinToString { b -> listOfNotNull(numbers[b.id]?.toString(), b.text).joinToString(" ") }
        }

    private fun EditorController.type(id: BlockId, text: String) {
        for (c in text) {
            val now = block(id)!!.text
            val at = if (now.endsWith("|")) now.length - 1 else now.length
            onTextChange(id, now.substring(0, at) + c + now.substring(at), at + 1)
        }
    }

    private val list = "1. a\n2. b\n3. c\n\nx\n\ny\n"

    @Test
    fun aLineMovedInItsListCountsWhereItLands() = runTest {
        val note = note(list)
        note.moveBlockBefore(note.id("a"), note.id("c"))
        assertEquals("1 b, 2 a, 3 c, x, y", note.shown)
        note.moveDown(note.id("a"))
        assertEquals("1 b, 2 c, 3 a, x, y", note.shown)
    }

    @Test
    fun aLineMovedOutOfItsListGoesOnFromIt() = runTest {
        val note = note(list)
        note.moveBlockBefore(note.id("b"), note.id("y"))
        assertEquals("1 a, 2 c, x, 3 b, y", note.shown)
        // It goes on whatever the list above does later.
        note.moveBlockBefore(note.id("c"), note.id("y"))
        assertEquals("1 a, x, 2 b, 3 c, y", note.shown)
        // One undo takes back one move.
        note.undo()
        assertEquals("1 a, 2 c, x, 3 b, y", note.shown)
        note.undo()
        assertEquals("1 a, 2 b, 3 c, x, y", note.shown)
        // Above every list there is nothing to go on from.
        note.moveBlockBefore(note.id("x"), note.id("a"))
        note.moveBlockBefore(note.id("c"), note.id("x"))
        assertEquals("1 c, x, 1 a, 2 b, y", note.shown)
    }

    @Test
    fun whatIsPutInsideAListDoesNotStartItAgain() = runTest {
        val note = note(list)
        note.moveBlockBefore(note.id("x"), note.id("c"))
        assertEquals("1 a, 2 b, x, 3 c, y", note.shown)
        note.onBackspaceAtStart(note.id("b"))
        assertEquals("1 a, b, x, 2 c, y", note.shown)
        note.delete(note.id("a"))
        assertEquals("b, x, 1 c, y", note.shown)
    }

    @Test
    fun aListKeepsWhereItBeginsWhenItsFirstLineGoes() = runTest {
        val note = note("x\n\n5. a\n6. b\n7. c\n\ny\n")
        note.moveDown(note.id("a"))
        assertEquals("x, 5 b, 6 a, 7 c, y", note.shown)
        note.delete(note.id("b"))
        assertEquals("x, 5 a, 6 c, y", note.shown)
        // Put above its first line, a line begins it.
        note.moveBlockBefore(note.id("c"), note.id("a"))
        assertEquals("x, 5 c, 6 a, y", note.shown)
        note.moveBlockBefore(note.id("c"), null)
        assertEquals("x, 5 a, y, 6 c", note.shown)
    }

    @Test
    fun aTypedNumberIsKept() = runTest {
        val note = note(list)
        note.type(note.id("y").also { id -> note.onTextChange(id, "", 0) }, "4. ")
        assertEquals("1 a, 2 b, 3 c, x, 4 ", note.shown)
        assertEquals(BlockKind.Numbered(goesOn = true), note.blocks.last().kind)
        val last = note.blocks.last().id
        note.type(last, "12) ")
        assertEquals(BlockKind.Numbered(12), note.blocks.last().kind)
        assertEquals("", note.blocks.last().text)
        note.type(last, "٧- ")
        assertEquals(BlockKind.Numbered(7), note.blocks.last().kind)
        // What was typed comes back before the line is numbered again.
        note.undo()
        assertEquals("٧- ", note.blocks.last().text)
    }

    @Test
    fun aYearIsNoNumber() = runTest {
        val note = note("x\n")
        val id = note.id("x")
        note.onTextChange(id, "", 0)
        note.type(id, "2024. ")
        assertEquals(BlockKind.Paragraph, note.blocks.single().kind)
    }

    @Test
    fun aNumberCanBeChangedAndPutBack() = runTest {
        val note = note(list)
        note.setNumber(note.id("b"), 10)
        assertEquals("1 a, 10 b, 11 c, x, y", note.shown)
        note.setNumber(note.id("b"), 2)
        assertEquals("1 a, 2 b, 3 c, x, y", note.shown)
        assertEquals(BlockKind.Numbered(), note.block(note.id("b"))!!.kind)
        assertNull(numberAbove(note.blocks, note.id("a")))
        assertEquals(3, numberAbove(note.blocks, note.id("c")))
        note.duplicate(note.id("a"))
        assertEquals("1 a, 2 a, 3 b, 4 c, x, y", note.shown)
    }

    @Test
    fun mostOfItsWordsSayWhichWayALineReads() {
        assertEquals(TextDirection.Rtl, directionOf("Sheaf تطبيق ملاحظات"))
        assertEquals(TextDirection.Ltr, directionOf("The word كتاب means book"))
        assertEquals(TextDirection.Rtl, directionOf("انظر https://example.com/a-long/address"))
        assertEquals(TextDirection.Ltr, directionOf("app قفل"))
        assertNull(directionOf("12. ٣ — "))
    }

    @Test
    fun aLineWithoutWordsGoesAsItsListAndThenAsTheNote() {
        fun line(id: String, kind: BlockKind, text: String) = Block(BlockId(id), null, 0, kind, if (text.isEmpty()) emptyList() else listOf(Span(text)))
        val blocks = listOf(
            line("a", BlockKind.Paragraph, "سطر"),
            line("b", BlockKind.Paragraph, "سطر آخر"),
            line("c", BlockKind.Paragraph, ""),
            line("d", BlockKind.Numbered(), "English item"),
            line("e", BlockKind.Numbered(), ""),
            line("f", BlockKind.Numbered(), ""),
        )
        val reads = NoteDirection("", blocks, LayoutDirection.Ltr)
        assertEquals(LayoutDirection.Rtl, reads.of(BlockId("c")))
        assertEquals(LayoutDirection.Ltr, reads.of(BlockId("f")))
        assertEquals(LayoutDirection.Rtl, NoteDirection("", emptyList(), LayoutDirection.Rtl).most)
        assertEquals(LayoutDirection.Rtl, NoteDirection("English", blocks.take(2), LayoutDirection.Ltr).most)
    }
}
