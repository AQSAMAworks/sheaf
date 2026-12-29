// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.engine

import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import app.sheaf.core.model.Span
import app.sheaf.core.model.TextStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Calls the real Rust core through JNA, so it proves the native library loads and the bindings agree. */
class NoteEngineTest {
    private val engine = noteEngine()

    @Test
    fun editsRoundTripThroughRust() = engine.newNote().use { doc ->
        doc.setTitle("Ideas")
        val first = doc.insertBlock(parent = null, index = 0, kind = BlockKind.Heading(1), text = "Hello 🙂 world")
        doc.addStyle(first, start = 9, end = 14, style = TextStyle.Bold)

        val caret = doc.splitBlock(first, offset = 8)
        val blocks = doc.blocks()
        assertEquals(listOf("Hello 🙂", " world"), blocks.map { it.text })
        assertEquals(BlockKind.Paragraph, blocks[1].kind)
        assertEquals(Span("world", setOf(TextStyle.Bold)), blocks[1].spans.last())
        assertEquals(blocks[1].id, caret.block)

        val merged = doc.mergeIntoPrevious(blocks[1].id)
        assertEquals(8, merged?.offset)
        assertNull(doc.mergeIntoPrevious(first))
        assertEquals("Ideas\nHello 🙂 world", doc.plainText())
    }

    @Test
    fun blocksThatDidNotChangeAreTheSameOnes() = engine.newNote().use { doc ->
        doc.appendMarkdown("one\n\n- [ ] two\n- three\n    - inside three\n\nfour\n\nfive")
        // What was read bit by bit is what another reader finds.
        fun read() = doc.blocks().also { blocks -> engine.open(doc.exportSnapshot()).use { assertEquals(it.blocks(), blocks) } }
        val before = read()
        assertSame(before, doc.blocks())

        doc.tick(before[1].id, checked = true, now = 1)
        val ticked = read()
        assertTrue((ticked[1].kind as BlockKind.Todo).checked)
        for (i in listOf(0, 2, 3, 4, 5)) assertSame(before[i], ticked[i])

        // With what is nested in it, to the end and into another.
        doc.moveBlock(before[2].id, null, 4)
        assertEquals(listOf("one", "two", "four", "five", "three", "inside three"), read().map { it.text })
        assertSame(before[3], doc.blocks()[5])
        doc.moveBlock(before[2].id, before[0].id, 0)
        assertEquals(listOf(0, 1, 2, 0, 0, 0), read().map { it.depth })
        doc.deleteBlock(before[0].id)
        assertEquals(listOf("two", "four", "five"), read().map { it.text })
        doc.splitBlock(before[4].id, 2)
        assertEquals(listOf("two", "fo", "ur", "five"), read().map { it.text })
        while (doc.undo()) read()
        while (doc.redo()) read()
        assertEquals(listOf("two", "fo", "ur", "five"), doc.blocks().map { it.text })
    }

    @Test
    fun strokesCrossTheBoundaryIntact() = engine.newNote().use { doc ->
        val drawing = doc.insertBlock(null, 0, BlockKind.Drawing())
        val pen = Stroke("", InkTool.Pen, InkColor.Green, 12, intArrayOf(10, 20, 30, 1200), byteArrayOf(30, 90))
        val penId = doc.addStroke(drawing, pen)
        val markerId = doc.addStroke(drawing, Stroke("", InkTool.Marker, InkColor.Yellow, 40, intArrayOf(5, 5, 900, 40)))
        val strokes = (doc.block(drawing).kind as BlockKind.Drawing).strokes
        assertEquals(listOf(pen.withId(penId), Stroke(markerId, InkTool.Marker, InkColor.Yellow, 40, intArrayOf(5, 5, 900, 40))), strokes)
        assertEquals(1500, DrawingCanvas.height(strokes))
        assertEquals(90, strokes[0].pressureAt(1))
        assertEquals(1, doc.eraseStrokes(drawing, listOf(penId)))
        assertTrue(doc.undo())
        assertEquals(2, (doc.block(drawing).kind as BlockKind.Drawing).strokes.size)
        doc.clearDrawing(drawing)
        assertEquals(emptyList(), (doc.block(drawing).kind as BlockKind.Drawing).strokes)
        assertFalse(doc.block(drawing).kind.hasText)
    }

    @Test
    fun tablesCrossTheBoundaryIntact() = engine.newNote().use { doc ->
        val id = doc.insertBlock(null, 0, BlockKind.Table())
        fun table() = doc.block(id).kind as BlockKind.Table
        val new = table()
        assertEquals(3 to 2, new.rows.size to new.columns.size)
        assertTrue(new.isBlank)
        assertFalse(new.hasText)

        val (row, column) = new.rows[1].id to new.columns[1]
        doc.setTableCell(id, row, column, "120 🙂")
        doc.moveTableRow(id, row, 0)
        doc.moveTableColumn(id, column, 0)
        val added = doc.insertTableColumn(id, 1)
        assertEquals(listOf("120 🙂", "", ""), table().rows[0].cells)
        assertEquals("120 🙂", table().cell(row, column))
        assertNull(table().cell(row, "gone"))
        doc.deleteTableColumn(id, added)
        doc.deleteTableRow(id, new.rows[0].id)
        assertEquals(2 to 2, table().rows.size to table().columns.size)
        assertTrue(doc.undo())
        assertEquals(3, table().rows.size)

        // The limits the app shows are the engine's.
        while (table().rows.size < BlockKind.Table.MAX_ROWS) doc.insertTableRow(id, 0)
        assertFailsWith<EngineException> { doc.insertTableRow(id, 0) }
        while (table().columns.size < BlockKind.Table.MAX_COLUMNS) doc.insertTableColumn(id, 0)
        assertFailsWith<EngineException> { doc.insertTableColumn(id, 0) }
        assertFailsWith<EngineException> { doc.setTableCell(id, "gone", column, "x") }
        Unit
    }

    @Test
    fun badInputThrowsAndLeavesTheNoteAlone() = engine.newNote().use { doc ->
        val id = doc.insertBlock(null, 0, BlockKind.Paragraph, "🙂")
        val before = doc.version()
        assertFailsWith<EngineException> { doc.insertText(id, 1, "x") }
        assertFailsWith<EngineException> { doc.insertText(id, -1, "x") }
        assertEquals(before.toList(), doc.version().toList())
    }

    @Test
    fun twoCopiesConverge() {
        val a = engine.newNote()
        val id = a.insertBlock(null, 0, BlockKind.Todo(checked = false), "milk")
        val b = engine.open(a.exportSnapshot())

        a.insertText(id, 4, " and eggs")
        b.setKind(id, BlockKind.Todo(checked = true))
        b.import(a.exportUpdates(b.version()))
        a.import(b.exportUpdates(a.version()))

        assertEquals(a.blocks(), b.blocks())
        assertEquals(BlockKind.Todo(checked = true), a.block(id).kind)
        assertEquals("milk and eggs", a.block(id).text)
        a.close()
        b.close()
    }

    @Test
    fun undoAndRedoKeepRemoteChanges() = engine.newNote().use { mine ->
        engine.newNote().use { theirs ->
            assertFalse(mine.canUndo)
            val line = mine.insertBlock(null, 0, BlockKind.Paragraph, "shared")
            theirs.import(mine.exportUpdates())
            mine.newUndoStep()
            mine.insertText(line, 6, " and mine")
            theirs.setTitle("Theirs")
            mine.import(theirs.exportUpdates(mine.version()))

            assertTrue(mine.canUndo)
            assertTrue(mine.undo())
            assertEquals(listOf("shared"), mine.blocks().map { it.text })
            assertEquals("Theirs", mine.title)
            assertTrue(mine.canRedo)
            assertTrue(mine.redo())
            assertEquals(listOf("shared and mine"), mine.blocks().map { it.text })
            assertFalse(mine.redo())
        }
    }
}

/** A mistake in the core ends one call, not the app, and says only where it was. */
class CoreFaultTest {
    @kotlin.test.Test
    fun aFaultComesBackAsAnException() {
        val e = kotlin.test.assertFailsWith<EngineException> { noteEngine().breakOnPurpose() }
        kotlin.test.assertTrue(e.fault!!.startsWith("crates/sheaf-core/src/fault.rs:"), e.fault)
        kotlin.test.assertNull(e.cause)
        noteEngine().newNote().use { }
    }
}
