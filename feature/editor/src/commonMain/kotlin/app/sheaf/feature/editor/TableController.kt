// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.engine.NoteDocument
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A cell of a table, by its row's and column's ids, so it stays the same cell when rows move around it. */
data class TableCell(val table: BlockId, val row: String, val column: String)

/** Where the caret should go in a cell. [offset] counts UTF-16 units and is kept within the cell's text. */
data class CellCaret(val cell: TableCell, val offset: Int)

/**
 * The rules of tables, beside [EditorController]'s for lines of text: typing in a cell, moving between cells, and
 * adding, moving and deleting rows and columns. Each change to the rows and columns is one undo step. Like the
 * editor's, the caret moves by asking: [focus] says where it should go, and the cell's field takes it there.
 */
class TableController internal constructor(private val editor: EditorController) {
    private val _cell = MutableStateFlow<TableCell?>(null)

    /** The cell being typed in, or null. */
    val cell: StateFlow<TableCell?> = _cell.asStateFlow()

    /** Where the caret is in [cell]. */
    private var caret = 0

    private val _focus = MutableStateFlow<CellCaret?>(null)

    /** Where the caret should go next, or null to leave it where it is. */
    val focus: StateFlow<CellCaret?> = _focus.asStateFlow()

    /** The UI moved the caret where [focus] asked; stop asking. */
    fun focusConsumed() {
        _focus.value = null
    }

    /** The field of [cell] has focus, with the caret at [offset]. The table counts as the block with the caret. */
    fun onSelection(cell: TableCell, offset: Int) {
        caret = offset
        _cell.value = cell
        editor.onSelection(cell.table, 0, 0)
    }

    /** The field of [cell] lost focus. Another cell may already have taken it. */
    fun onBlur(cell: TableCell) {
        if (_cell.value != cell) return
        _cell.value = null
        editor.onBlur(cell.table)
    }

    /** Asks for the caret at [offset] in [cell], at its end by default. */
    fun requestFocus(cell: TableCell, offset: Int = Int.MAX_VALUE) {
        if (!editor.readOnly && text(cell) != null) _focus.value = CellCaret(cell, offset)
    }

    /** The cell whose menu was asked for from the keyboard. */
    private val _menu = MutableStateFlow<TableCell?>(null)
    internal val menu: StateFlow<TableCell?> = _menu.asStateFlow()

    /** The menu key or Shift+F10: opens the menu of [cell]'s row and column, to work with the arrow keys. */
    internal fun openMenu(cell: TableCell) {
        if (!editor.readOnly) _menu.value = cell
    }

    internal fun closeMenu() {
        _menu.value = null
    }

    /** What closes the menu now open over a cell that keeps the caret, so Escape can. */
    internal var dismissOpenMenu: (() -> Unit)? = null

    /** Puts the caret in the first cell of [table]. */
    fun enter(table: BlockId) {
        at(table, 0, 0)?.let(::requestFocus)
    }

    /**
     * Backspace at the start of the line [id]: when a table with words in it comes just before, the caret goes to the
     * end of its last cell, and the line goes if it was empty. Returns false when no such table does.
     */
    internal fun enterFromBelow(id: BlockId): Boolean {
        val blocks = editor.content.value.blocks
        val at = blocks.indexOfFirst { it.id == id }
        val above = blocks.getOrNull(at - 1) ?: return false
        val table = above.kind as? BlockKind.Table ?: return false
        if (table.isBlank) return false
        if (blocks[at].text.isEmpty() && blocks.none { it.parent == id }) editor.step { deleteBlock(id) }
        at(above.id, table.rows.lastIndex, table.columns.lastIndex)?.let { requestFocus(it) }
        return true
    }

    /**
     * The field of [cell] now holds [text] with the caret at [caret]. Returns false when the change was refused, so the
     * field redraws from the note. A line break at the end of what was typed is a soft keyboard's Enter: see [onEnter].
     * [shown] is as in [EditorController.onTextChange].
     */
    fun onTextChange(cell: TableCell, text: String, caret: Int, shown: String? = null): Boolean {
        val old = text(cell) ?: return false
        if (shown != null && shown != old) {
            if (text == shown) return false
            val meant = rebase(shown, text, caret, old) ?: return false
            if (onTextChange(cell, meant.text, meant.caret)) requestFocus(cell, meant.caret)
            return false
        }
        if (text == old) return true
        if (editor.readOnly) return false
        val change = diff(old, text, caret)
        val inserted = change.inserted
        if (inserted.hasLoneSurrogate()) return false
        // Cells copied from a spreadsheet or another table: each goes into a cell of its own.
        if ('\t' in inserted && fill(cell, change, old)) return false
        val lineAtEnd = inserted.isNotEmpty() && inserted.indexOf('\n') == inserted.lastIndex && caret == change.start + inserted.length
        if (lineAtEnd && inserted.length > EditorController.PASTE_LENGTH && change.removed == 0) {
            // A line pasted with its end (as one spreadsheet cell comes) is words for this cell, not Enter.
            write(cell, text.removeRange(caret - 1, caret), pasted = true)
            requestFocus(cell, caret - 1)
            return false
        }
        if (lineAtEnd) {
            // A word the keyboard corrected as Enter was pressed comes along with it.
            val typed = text.removeRange(caret - 1, caret)
            if (typed != old) write(cell, typed, pasted = false)
            onEnter(cell)
            return false
        }
        write(cell, text, pasted = change.inserted.length > EditorController.PASTE_LENGTH)
        return true
    }

    /**
     * Puts a pasted [change] of tabs and lines into the cells from [cell] on, adding the rows and columns it needs, in
     * one undo step. The first value joins what [cell] held ([old]); the others take their cells over. Returns false,
     * with nothing changed, when it would grow the table past its limits.
     */
    private fun fill(cell: TableCell, change: TextEdit, old: String): Boolean {
        val table = table(cell.table) ?: return false
        val (row, column) = place(cell) ?: return false
        val values = pastedCells(change.inserted)
        val rows = row + values.size
        val columns = column + values.maxOf { it.size }
        if (rows > BlockKind.Table.MAX_ROWS || columns > BlockKind.Table.MAX_COLUMNS) return false
        // The first value joins the words already in its cell.
        val first = old.replaceRange(change.start, change.start + change.removed, values[0][0])
        val whole = listOf(listOf(first) + values[0].drop(1)) + values.drop(1)
        editor.step { fillTable(cell.table, cell.row, cell.column, whole) }
        at(cell.table, rows - 1, column + values.last().lastIndex)?.let { requestFocus(it) }
        return true
    }

    /** Shift+Enter: a line break in [cell] in place of the selection from [start] to [end]. */
    fun insertLineBreak(cell: TableCell, start: Int, end: Int) {
        val old = text(cell) ?: return
        if (editor.readOnly) return
        write(cell, old.replaceRange(start, end, "\n"), pasted = false)
        requestFocus(cell, start + 1)
    }

    private fun write(cell: TableCell, text: String, pasted: Boolean) {
        val change: NoteDocument.() -> Unit = { setTableCell(cell.table, cell.row, cell.column, text) }
        // A paste is an undo step of its own; typing groups by time in the engine.
        if (pasted) editor.step(change = change) else editor.editText(cell.table, change)
    }

    /** Enter: the cell below, in a row added for it when this is the last. */
    fun onEnter(cell: TableCell) {
        val (row, column) = place(cell) ?: return
        val below = at(cell.table, row + 1, column)
        if (below != null) requestFocus(below) else addRow(cell.table, column)
    }

    /** Tab: the next cell, on to the next row after the last column, in a row added after the very last cell. */
    fun next(cell: TableCell) {
        val (row, column) = place(cell) ?: return
        val next = at(cell.table, row, column + 1) ?: at(cell.table, row + 1, 0)
        if (next != null) requestFocus(next) else addRow(cell.table, 0)
    }

    /** Shift+Tab: the cell before, back to the row above from the first column. */
    fun previous(cell: TableCell) {
        before(cell)?.let { requestFocus(it) }
    }

    /** An arrow key past the end of [cell]'s text ([forward]) or its start: the caret goes into the neighbouring cell. */
    fun step(cell: TableCell, forward: Boolean) {
        val (row, column) = place(cell) ?: return
        if (forward) {
            val next = at(cell.table, row, column + 1) ?: at(cell.table, row + 1, 0)
            if (next != null) requestFocus(next, 0) else leave(cell.table, below = true)
        } else {
            before(cell)?.let { requestFocus(it) } ?: leave(cell.table, below = false)
        }
    }

    /** Up or Down from [cell]'s first or last line: the cell above or below, or out of the table past its edge. */
    fun stepRow(cell: TableCell, down: Boolean) {
        val (row, column) = place(cell) ?: return
        val to = at(cell.table, if (down) row + 1 else row - 1, column)
        if (to != null) requestFocus(to) else leave(cell.table, below = down)
    }

    /** The caret leaves [table] for the line of text just after or before it. Returns false when there is none. */
    fun leave(table: BlockId, below: Boolean): Boolean {
        val blocks = editor.content.value.blocks
        val at = blocks.indexOfFirst { it.id == table }
        val line = blocks.getOrNull(if (below) at + 1 else at - 1)?.takeIf { at >= 0 && it.kind.hasText } ?: return false
        editor.requestFocus(line.id, if (below) 0 else line.text.length)
        return true
    }

    /** Backspace in a cell with nothing before the caret: a table still blank goes, and a line takes its place. */
    fun onBackspaceAtStart(cell: TableCell): Boolean {
        val table = table(cell.table) ?: return false
        if (editor.readOnly || !table.isBlank) return false
        delete(cell.table)
        return true
    }

    fun canAddRow(table: BlockKind.Table): Boolean = table.rows.size < BlockKind.Table.MAX_ROWS

    fun canAddColumn(table: BlockKind.Table): Boolean = table.columns.size < BlockKind.Table.MAX_COLUMNS

    /** A blank row at the end, with the caret in its cell at [column]. */
    fun addRow(id: BlockId, column: Int = 0) {
        val table = table(id) ?: return
        insertRow(id, table.rows.size, column)
    }

    /** A blank column at the end, with the caret in its cell at [row]. */
    fun addColumn(id: BlockId, row: Int = 0) {
        val table = table(id) ?: return
        insertColumn(id, table.columns.size, row)
    }

    /** A blank row above or [below] [cell]'s, with the caret in it. */
    fun insertRow(cell: TableCell, below: Boolean) {
        val (row, column) = place(cell) ?: return
        insertRow(cell.table, if (below) row + 1 else row, column)
    }

    /** A blank column before or [after] [cell]'s, with the caret in it. */
    fun insertColumn(cell: TableCell, after: Boolean) {
        val (row, column) = place(cell) ?: return
        insertColumn(cell.table, if (after) column + 1 else column, row)
    }

    private fun insertRow(id: BlockId, index: Int, column: Int) {
        val table = table(id) ?: return
        if (editor.readOnly || !canAddRow(table)) return
        editor.step { insertTableRow(id, index) }
        at(id, index, column)?.let { requestFocus(it) }
    }

    private fun insertColumn(id: BlockId, index: Int, row: Int) {
        val table = table(id) ?: return
        if (editor.readOnly || !canAddColumn(table)) return
        editor.step { insertTableColumn(id, index) }
        at(id, row, index)?.let { requestFocus(it) }
    }

    /** Whether [cell]'s row can move by [by] rows (-1 up, 1 down). */
    fun canMoveRow(cell: TableCell, by: Int): Boolean {
        val (row, column) = place(cell) ?: return false
        return at(cell.table, row + by, column) != null
    }

    fun canMoveColumn(cell: TableCell, by: Int): Boolean {
        val (row, column) = place(cell) ?: return false
        return at(cell.table, row, column + by) != null
    }

    fun moveRow(cell: TableCell, by: Int) {
        val (row, _) = place(cell) ?: return
        if (editor.readOnly || !canMoveRow(cell, by)) return
        editor.step { moveTableRow(cell.table, cell.row, row + by) }
        keep(cell)
    }

    fun moveColumn(cell: TableCell, by: Int) {
        val (_, column) = place(cell) ?: return
        if (editor.readOnly || !canMoveColumn(cell, by)) return
        editor.step { moveTableColumn(cell.table, cell.column, column + by) }
        keep(cell)
    }

    /** Whether [cell]'s table has another row, so this one can be deleted. The last goes with the table. */
    fun canDeleteRow(cell: TableCell): Boolean = (table(cell.table)?.rows?.size ?: 0) > 1

    fun canDeleteColumn(cell: TableCell): Boolean = (table(cell.table)?.columns?.size ?: 0) > 1

    /** Deletes [cell]'s row; the caret goes to the row that takes its place, or the last one. */
    fun deleteRow(cell: TableCell) {
        val (row, column) = place(cell) ?: return
        if (editor.readOnly || !canDeleteRow(cell)) return
        editor.step { deleteTableRow(cell.table, cell.row) }
        nearest(cell.table, row, column)?.let { requestFocus(it) }
    }

    fun deleteColumn(cell: TableCell) {
        val (row, column) = place(cell) ?: return
        if (editor.readOnly || !canDeleteColumn(cell)) return
        editor.step { deleteTableColumn(cell.table, cell.column) }
        nearest(cell.table, row, column)?.let { requestFocus(it) }
    }

    /** Deletes the whole table in one undo step. The caret goes to an empty line in its place, or the line after it. */
    fun delete(id: BlockId) {
        val blocks = editor.content.value.blocks
        val block = blocks.find { it.id == id } ?: return
        if (editor.readOnly || block.kind !is BlockKind.Table) return
        val next = blocks.getOrNull(blocks.indexOf(block) + 1)?.takeIf { it.kind.hasText && it.parent == block.parent }
        val index = blocks.filter { it.parent == block.parent }.indexOf(block)
        val line = editor.step {
            with(editor) { deleteAlone(block) }
            next?.id ?: insertBlock(block.parent, index, BlockKind.Paragraph)
        }
        editor.requestFocus(line)
    }

    /**
     * Notes where the caret is, for [EditorController.undo] and redo: the returned call puts it back in the same cell,
     * or in the nearest one when that went.
     */
    internal fun cellKeeper(): () -> Unit {
        val cell = _cell.value ?: return {}
        val (row, column) = place(cell) ?: return {}
        val offset = caret
        return { if (text(cell) != null) requestFocus(cell, offset) else nearest(cell.table, row, column)?.let { requestFocus(it) } }
    }

    /** Asks for the caret again after [cell]'s row or column moved. */
    private fun keep(cell: TableCell) = requestFocus(cell, if (_cell.value == cell) caret else Int.MAX_VALUE)

    internal fun block(id: BlockId): Block? = editor.block(id)

    private fun table(id: BlockId): BlockKind.Table? = editor.block(id)?.kind as? BlockKind.Table

    /** The text of [cell], or null once its row, its column or the table is gone. */
    internal fun text(cell: TableCell): String? = table(cell.table)?.cell(cell.row, cell.column)

    private fun place(cell: TableCell): Pair<Int, Int>? {
        val table = table(cell.table) ?: return null
        val row = table.rows.indexOfFirst { it.id == cell.row }
        val column = table.columns.indexOf(cell.column)
        return if (row < 0 || column < 0) null else row to column
    }

    private fun at(id: BlockId, row: Int, column: Int): TableCell? {
        val table = table(id) ?: return null
        return TableCell(id, table.rows.getOrNull(row)?.id ?: return null, table.columns.getOrNull(column) ?: return null)
    }

    private fun nearest(id: BlockId, row: Int, column: Int): TableCell? {
        val table = table(id) ?: return null
        return at(id, row.coerceAtMost(table.rows.lastIndex), column.coerceAtMost(table.columns.lastIndex))
    }

    private fun before(cell: TableCell): TableCell? {
        val (row, column) = place(cell) ?: return null
        val table = table(cell.table) ?: return null
        return at(cell.table, row, column - 1) ?: at(cell.table, row - 1, table.columns.lastIndex)
    }
}

/**
 * The rows and cells of text copied from a spreadsheet: tabs between cells and a line for each row. A cell in quotes
 * may hold tabs, line breaks and doubled quotes of its own.
 */
internal fun pastedCells(text: String): List<List<String>> {
    val rows = mutableListOf(mutableListOf<String>())
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    val source = text.replace("\r\n", "\n").replace('\r', '\n').removeSuffix("\n")
    while (i < source.length) {
        val c = source[i]
        when {
            quoted && c == '"' && source.getOrNull(i + 1) == '"' -> {
                cell.append('"')
                i++
            }
            quoted && c == '"' -> quoted = false
            // A quote opens a cell only when it closes again right at a cell's end; otherwise it is just a quote.
            c == '"' && !quoted && cell.isEmpty() && closesAtCellEnd(source, i) -> quoted = true
            !quoted && (c == '\t' || c == '\n') -> {
                rows.last() += cell.toString()
                cell.clear()
                if (c == '\n') rows += mutableListOf<String>()
            }
            else -> cell.append(c)
        }
        i++
    }
    rows.last() += cell.toString()
    return rows
}

private fun closesAtCellEnd(text: String, open: Int): Boolean {
    var i = open + 1
    while (i < text.length) {
        if (text[i] == '"') {
            if (text.getOrNull(i + 1) == '"') i++ else return text.getOrNull(i + 1).let { it == null || it == '\t' || it == '\n' }
        }
        i++
    }
    return false
}
