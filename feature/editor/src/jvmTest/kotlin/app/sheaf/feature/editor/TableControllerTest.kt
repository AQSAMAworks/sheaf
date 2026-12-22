// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.TextStyle
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TableControllerTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-tables").toString())

    /** An editor on a note whose Markdown is [markdown], its caret in the first cell of its table when it has one. */
    private suspend fun TestScope.editor(markdown: String = TRIP): EditorController {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        val editor = EditorController(notes.open(notes.importMarkdown(markdown)))
        editor.settle()
        if (editor.tableId != null) {
            editor.tables.enter(editor.tableId!!)
            editor.settle()
        }
        return editor
    }

    private val EditorController.blocks get() = content.value.blocks
    private val EditorController.tableId: BlockId? get() = blocks.firstOrNull { it.kind is BlockKind.Table }?.id
    private val EditorController.table get() = blocks.firstNotNullOf { it.kind as? BlockKind.Table }
    private val EditorController.words get() = table.rows.map { it.cells }
    private val EditorController.at: Pair<Int, Int>?
        get() = tables.cell.value?.let { cell -> table.rows.indexOfFirst { it.id == cell.row } to table.columns.indexOf(cell.column) }

    private fun EditorController.cell(row: Int, column: Int) = TableCell(tableId!!, table.rows[row].id, table.columns[column])

    /** What the fields do with a request for the caret: the asked one takes focus, and the one that had it loses it. */
    private fun EditorController.settle() {
        tables.focus.value?.let { wanted ->
            val text = table.cell(wanted.cell.row, wanted.cell.column)!!
            tables.onSelection(wanted.cell, wanted.offset.coerceAtMost(text.length))
            tables.focusConsumed()
        }
        focus.value?.let { caret ->
            tables.cell.value?.let(tables::onBlur)
            onSelection(caret.block, caret.offset, caret.offset)
            focusConsumed()
        }
    }

    private fun EditorController.press(key: TableController.(TableCell) -> Unit) {
        tables.key(tables.cell.value!!)
        settle()
    }

    private fun EditorController.write(text: String) = tables.onTextChange(tables.cell.value!!, text, text.length)

    @Test
    fun tabGoesThroughEveryCellAndAddsARowAfterTheLast() = runTest {
        val editor = editor()
        val visited = mutableListOf(editor.at)
        repeat(5) {
            editor.press { next(it) }
            visited += editor.at
        }
        assertEquals(listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1, 2 to 0, 2 to 1), visited.toList())
        assertEquals(3, editor.table.rows.size)

        editor.press { next(it) }
        assertEquals(3 to 0, editor.at, "the caret is in the new row's first cell")
        assertEquals(listOf("", ""), editor.words.last())
        editor.press { previous(it) }
        assertEquals(2 to 1, editor.at)

        editor.undo()
        editor.settle()
        assertEquals(3, editor.table.rows.size, "the row Tab added is one undo step")
        assertEquals(2 to 1, editor.at)
    }

    @Test
    fun shiftTabStopsAtTheFirstCell() = runTest {
        val editor = editor()
        editor.press { previous(it) }
        assertEquals(0 to 0, editor.at)
    }

    @Test
    fun enterGoesDownTheColumnAndAddsARowAtItsFoot() = runTest {
        val editor = editor()
        editor.press { next(it) }
        repeat(3) { editor.press { onEnter(it) } }
        assertEquals(3 to 1, editor.at)
        assertEquals(4, editor.table.rows.size)
    }

    @Test
    fun aSoftKeyboardsEnterMovesDownAndKeepsTheWordItCorrected() = runTest {
        val editor = editor()
        assertFalse(editor.write("Items\n"), "the field redraws: the line break isn't the cell's")
        editor.settle()
        assertEquals(1 to 0, editor.at)
        assertEquals("Items", editor.words[0][0])

        // Shift+Enter is how a line break goes in.
        editor.tables.insertLineBreak(editor.cell(1, 0), 4, 4)
        assertEquals("Tent\n", editor.words[1][0])
    }

    @Test
    fun arrowsCrossCellsAndLeaveTheTablePastItsEdges() = runTest {
        val editor = editor()
        val above = editor.blocks.first()
        val below = editor.blocks.last()
        editor.press { step(it, forward = true) }
        editor.press { step(it, forward = true) }
        assertEquals(1 to 0, editor.at, "on from the end of one row to the start of the next")
        editor.press { stepRow(it, down = true) }
        assertEquals(2 to 0, editor.at)
        editor.press { stepRow(it, down = true) }
        assertNull(editor.tables.cell.value)
        assertEquals(below.id, editor.selection.value?.block)
        assertEquals(0, editor.selection.value?.start)

        editor.tables.enter(editor.tableId!!)
        editor.settle()
        editor.press { stepRow(it, down = false) }
        assertEquals(above.id, editor.selection.value?.block)
        assertEquals(above.text.length, editor.selection.value?.start)
    }

    @Test
    fun everyChangeToRowsAndColumnsIsOneUndoStepAndRedoes() = runTest {
        val changes = listOf<Pair<String, TableController.(TableCell) -> Unit>>(
            "insert a row above" to { insertRow(it, below = false) },
            "insert a row below" to { insertRow(it, below = true) },
            "insert a column before" to { insertColumn(it, after = false) },
            "insert a column after" to { insertColumn(it, after = true) },
            "move a row up" to { moveRow(it, -1) },
            "move a row down" to { moveRow(it, 1) },
            "move a column" to { moveColumn(it, 1) },
            "delete a row" to { deleteRow(it) },
            "delete a column" to { deleteColumn(it) },
            "add a row" to { addRow(it.table) },
            "add a column" to { addColumn(it.table) },
            "delete the table" to { delete(it.table) },
        )
        for ((name, change) in changes) {
            val editor = editor()
            editor.press { onEnter(it) }
            assertTrue(editor.write("Tents"), name)
            val before = editor.blocks
            editor.press(change)
            val after = editor.blocks
            assertTrue(before != after, name)
            assertTrue(editor.undo(), name)
            assertEquals(before, editor.blocks, "$name: undone in one step, with the typing before it kept")
            assertTrue(editor.redo(), name)
            assertEquals(after, editor.blocks, name)
        }
    }

    @Test
    fun aMovedRowKeepsTheCaretInItsCell() = runTest {
        val editor = editor()
        editor.press { onEnter(it) }
        val cell = editor.tables.cell.value
        editor.press { moveRow(it, -1) }
        assertEquals(cell, editor.tables.cell.value)
        assertEquals(0 to 0, editor.at)
        assertEquals(listOf("Tent", "120"), editor.words[0])
        editor.press { moveRow(it, -1) }
        assertEquals(0 to 0, editor.at, "nowhere further up to go")
    }

    @Test
    fun theLastRowAndColumnStay() = runTest {
        val editor = editor()
        repeat(5) { editor.press { deleteRow(it) } }
        repeat(5) { editor.press { deleteColumn(it) } }
        assertEquals(1, editor.table.rows.size)
        assertEquals(1, editor.table.columns.size)
        assertEquals(0 to 0, editor.at)
        assertFalse(editor.tables.canDeleteRow(editor.cell(0, 0)))
        assertFalse(editor.tables.canDeleteColumn(editor.cell(0, 0)))
    }

    @Test
    fun rowsAndColumnsStopAtTheLimits() = runTest {
        val editor = editor()
        repeat(BlockKind.Table.MAX_COLUMNS + 3) { editor.press { addColumn(it.table) } }
        assertEquals(BlockKind.Table.MAX_COLUMNS, editor.table.columns.size)
        assertFalse(editor.tables.canAddColumn(editor.table))
        repeat(BlockKind.Table.MAX_ROWS + 3) { editor.press { addRow(it.table) } }
        assertEquals(BlockKind.Table.MAX_ROWS, editor.table.rows.size)
    }

    @Test
    fun aTableInANoteOnlyBeingReadStaysAsItIs() = runTest {
        val editor = editor()
        val cell = editor.cell(1, 0)
        val before = editor.content.value
        editor.readOnly = true
        assertFalse(editor.tables.onTextChange(cell, "Tents", 5), "typing is refused, so the field redraws")
        with(editor.tables) {
            insertLineBreak(cell, 0, 0)
            onEnter(editor.cell(2, 0))
            next(editor.cell(2, 1))
            insertRow(cell, below = true)
            insertColumn(cell, after = true)
            moveRow(cell, 1)
            moveColumn(cell, 1)
            deleteRow(cell)
            deleteColumn(cell)
            delete(cell.table)
            assertNull(focus.value, "no cell takes the caret")
        }
        editor.insertTable()
        assertEquals(before, editor.content.value)
    }

    @Test
    fun aTableFromTheSlashMenuTakesTheCaretInOneUndoStep() = runTest {
        val editor = editor("")
        val line = editor.blocks.single()
        editor.onTextChange(line.id, "/", 1)
        assertNotNull(editor.slash.value)
        editor.applySlash(BlockKind.Table())
        assertNull(editor.focus.value)
        editor.settle()
        assertEquals(3, editor.table.rows.size)
        assertEquals(2, editor.table.columns.size)
        assertEquals(0 to 0, editor.at)
        assertEquals(listOf(true, false), editor.blocks.map { it.kind is BlockKind.Table }, "the line stays below to write on")
        assertEquals("", editor.blocks.last().text)
        editor.undo()
        assertNull(editor.tableId)
    }

    @Test
    fun aTableFromTheToolbarGoesAfterTheLineWithTheCaret() = runTest {
        val editor = editor("One\n\nTwo\n")
        editor.onSelection(editor.blocks[0].id, 3, 3)
        editor.insertTable()
        editor.settle()
        assertTrue(editor.blocks[1].kind is BlockKind.Table)
        assertEquals(0 to 0, editor.at)
        editor.undo()
        assertEquals(listOf("One", "Two"), editor.blocks.map { it.text })
    }

    @Test
    fun formattingIsNotForCells() = runTest {
        val editor = editor()
        val before = editor.content.value
        editor.toggleStyle(TextStyle.Bold)
        editor.toggleKind(BlockKind.Bullet)
        editor.applyKind(BlockKind.Heading(1))
        assertEquals(before, editor.content.value, "the table and its words stay as they are")
    }

    @Test
    fun backspaceBelowATableGoesIntoItAndNeverDeletesItsWords() = runTest {
        val editor = editor("$TABLE\nAfter\n")
        val words = editor.words
        val after = editor.blocks.last()
        editor.onBackspaceAtStart(after.id)
        editor.settle()
        assertEquals(2 to 1, editor.at)
        assertEquals(words, editor.words)
        assertEquals("After", editor.blocks.last().text)

        editor.onTextChange(after.id, "", 0)
        editor.onBackspaceAtStart(after.id)
        assertEquals(1, editor.blocks.size, "the line went once it was empty")
        assertEquals(words, editor.words)
    }

    @Test
    fun backspaceInABlankTableDeletesItAndLeavesALine() = runTest {
        val editor = editor("One\n")
        editor.onSelection(editor.blocks[0].id, 3, 3)
        editor.insertTable()
        editor.settle()
        assertTrue(editor.tables.onBackspaceAtStart(editor.tables.cell.value!!))
        assertEquals(listOf<BlockKind>(BlockKind.Paragraph, BlockKind.Paragraph), editor.blocks.map { it.kind })
        assertEquals(Caret(editor.blocks[1].id, 0), editor.focus.value)

        val filled = editor()
        assertFalse(filled.tables.onBackspaceAtStart(filled.cell(1, 1)), "a table with words stays")
    }

    @Test
    fun findAndTheCountsReadTheCells() = runTest {
        val editor = editor()
        val found = findMatches("", editor.blocks, "tent")
        assertEquals(listOf<TableCell?>(editor.cell(1, 0)), found.map { it.cell })
        val alone = editor("$TABLE\n")
        assertEquals(6, noteStats("", alone.blocks).words)
    }

    private companion object {
        const val TABLE = "| Item | Cost |\n| --- | --- |\n| Tent | 120 |\n| Stove | 45 |\n"
        const val TRIP = "Before\n\n$TABLE\nAfter\n"
    }

    @Test
    fun deletingATableKeepsWhatWasNestedUnderIt() = runTest {
        val editor = editor("# Trip\n\n| a | b |\n| --- | --- |\n| 1 | 2 |\n\nFirst\n\nSecond\n")
        val table = editor.tableId!!
        val (first, second) = editor.blocks.filter { it.kind == BlockKind.Paragraph }.map { it.id }
        editor.indent(first)
        assertNull(editor.blocks.first { it.id == first }.parent, "a line doesn't nest under a table")
        // An older version, or another device, could have nested them.
        editor.step { moveBlock(first, table, 0) }
        editor.step { moveBlock(second, table, 1) }
        editor.tables.delete(table)
        assertEquals(listOf("First" to null, "Second" to null), editor.blocks.takeLast(2).map { it.text to it.parent })
        editor.undo()
        assertEquals(listOf(table, table), editor.blocks.takeLast(2).map { it.parent }, "one undo puts it all back")
    }

    @Test
    fun cellsFromASpreadsheetFillTheirOwnCells() = runTest {
        val editor = editor("| a | b |\n| --- | --- |\n| 1 | 2 |\n")
        editor.press { next(it) }
        editor.press { next(it) }
        editor.press { next(it) }
        assertEquals(1 to 1, editor.at)
        assertFalse(editor.tables.onTextChange(editor.cell(1, 1), "2x\ty\r\n3\t4\n".replace("\r\n", "\n"), 9))
        editor.settle()
        assertEquals(listOf(listOf("a", "b", ""), listOf("1", "2x", "y"), listOf("", "3", "4")), editor.words)
        assertEquals(2 to 2, editor.at)
        editor.undo()
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), editor.words, "a paste is one undo step")
    }

    @Test
    fun aPasteTooBigForTheTableStaysInItsCell() = runTest {
        val editor = editor("| a |\n| --- |\n| 1 |\n")
        val wide = List(BlockKind.Table.MAX_COLUMNS + 1) { "x" }.joinToString("\t")
        assertTrue(editor.tables.onTextChange(editor.cell(1, 0), wide, wide.length))
        assertEquals(wide, editor.words[1][0])
        assertEquals(1, editor.table.columns.size)
    }

    @Test
    fun aPastedLineWithItsEndIsNotEnter() = runTest {
        val editor = editor("| a |\n| --- |\n|  |\n")
        val pasted = "A cell copied whole\n"
        editor.tables.onTextChange(editor.cell(1, 0), pasted, pasted.length)
        editor.settle()
        assertEquals(listOf(listOf("a"), listOf("A cell copied whole")), editor.words)
        assertEquals(1 to 0, editor.at)
    }

    @Test
    fun quotedSpreadsheetCellsKeepTheirLineBreaks() {
        assertEquals(listOf(listOf("a", "two\nlines"), listOf("say \"hi\"", "")), pastedCells("a\t\"two\nlines\"\r\n\"say \"\"hi\"\"\"\t\r\n"))
        assertEquals(listOf(listOf("5\" pipe", "\"odd")), pastedCells("5\" pipe\t\"odd"))
    }
}
