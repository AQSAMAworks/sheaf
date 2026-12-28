// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.Stroke
import app.sheaf.core.model.TextStyle
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorControllerTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-editor").toString())

    private suspend fun TestScope.editor(newNote: NewNoteStyle? = null): EditorController {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        return EditorController(notes.open(notes.createNote()), newNote)
    }

    private val EditorController.blocks get() = content.value.blocks

    /** Types [text] one code point at a time at the end of block [index], as a keyboard would. */
    private fun EditorController.type(index: Int, text: String) {
        var i = 0
        while (i < text.length) {
            val next = i + Character.charCount(text.codePointAt(i))
            val block = blocks[index]
            onTextChange(block.id, block.text + text.substring(i, next), block.text.length + next - i)
            i = next
        }
    }

    @Test
    fun aNewNoteHasOneEmptyParagraphWithTheCaretInIt() = runTest {
        val editor = editor()
        val block = editor.blocks.single()
        assertEquals(BlockKind.Paragraph, block.kind)
        assertEquals(Caret(block.id, 0), editor.focus.value)
        editor.focusConsumed()
        assertNull(editor.focus.value)
    }

    @Test
    fun aNoteOnlyBeingReadRefusesEveryEdit() = runTest {
        val editor = editor()
        editor.setTitle("Kept")
        editor.type(0, "milk")
        editor.addChecklistAtEnd()
        val before = editor.content.value

        editor.readOnly = true
        val first = editor.blocks[0]
        editor.onSelection(first.id, 0, 4)
        assertFalse(editor.onTextChange(first.id, "milk and eggs", 13), "typing is refused, so the field redraws")
        editor.setTitle("Changed")
        editor.toggleStyle(TextStyle.Bold)
        editor.toggleStyle(first.id, 0, 4, TextStyle.Italic)
        editor.toggleKind(BlockKind.Bullet)
        editor.applyKind(BlockKind.Heading(1))
        editor.setChecked(editor.blocks[1].id, true)
        editor.onBackspaceAtStart(editor.blocks[1].id)
        editor.indent(editor.blocks[1].id)
        editor.addChecklistAtEnd()
        editor.addBlockAfter(null)
        editor.insertDivider()
        editor.insertImage("0".repeat(64))
        editor.delete(first.id)
        editor.setPinned(true)
        editor.focusEnd()
        assertFalse(editor.undo())
        assertFalse(editor.redo())
        assertEquals(before, editor.content.value)

        editor.readOnly = false
        editor.setTitle("Restored")
        assertEquals("Restored", editor.content.value.title, "editable again once restored")
    }

    @Test
    fun aNewChecklistTakesTheCaretEvenWhenItsStateLoadsAfterIt() = runTest {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        val session = notes.open(notes.createNote())
        session.edit { insertBlock(null, 0, BlockKind.Todo(checked = false)) }
        val editor = EditorController(session, NewNoteStyle.Title, readOnly = true)
        assertNull(editor.focus.value, "nothing to type in yet")
        editor.readOnly = false
        assertEquals(session.content.value.blocks.single().id, editor.focus.value?.block)
        // Once: a note made readable and editable again keeps the caret where it is.
        editor.focusConsumed()
        editor.readOnly = true
        editor.readOnly = false
        assertNull(editor.focus.value)
    }

    @Test
    fun anEmptyNoteOpenedOnlyToBeReadIsNotWrittenTo() = runTest {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        val id = notes.createNote()
        notes.trash(id)
        val session = notes.open(id)
        val before = session.content.value
        val editor = EditorController(session, readOnly = true)
        assertTrue(editor.blocks.isEmpty(), "no first line is made in a note in the trash")
        assertEquals(before, editor.content.value)
        assertFalse(editor.canUndo())
        assertNull(editor.focus.value)

        // Restored while open: now it gets the line to type in.
        editor.readOnly = false
        val block = editor.blocks.single()
        assertEquals(Caret(block.id, 0), editor.focus.value)
        assertFalse(editor.canUndo(), "the first line is the undo floor")

        // A note deleted for good is never given a line, whatever the screen sets.
        val other = notes.createNote()
        val gone = notes.open(other)
        notes.trash(other)
        notes.deleteForever(other)
        val ghost = EditorController(gone)
        assertTrue(ghost.blocks.isEmpty())
        ghost.readOnly = false
        assertTrue(ghost.blocks.isEmpty())
    }

    @Test
    fun aNoteDeletedForGoodWhileOpenRefusesEdits() = runTest {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        val id = notes.createNote()
        val editor = EditorController(notes.open(id))
        editor.setTitle("Beside the list")
        editor.type(0, "milk")
        editor.flush()
        val before = editor.content.value

        // Delete forever from the list, while the note is still open beside it; the screen hasn't caught up.
        notes.trash(id)
        notes.deleteForever(id)
        assertTrue(editor.gone.value)
        assertTrue(editor.readOnly, "read-only whatever the screen set")
        val first = editor.blocks[0]
        editor.onSelection(first.id, 4, 4)
        assertFalse(editor.onTextChange(first.id, "milk and eggs", 13), "typing is refused, so nothing is silently lost")
        editor.setTitle("Changed")
        editor.addChecklistAtEnd()
        editor.setPinned(true)
        assertEquals(before, editor.content.value)
        editor.readOnly = false
        assertTrue(editor.readOnly, "the screen can't make a deleted note editable again")

        // Emptying the trash does the same to a trashed note that is open.
        val other = notes.createNote()
        val second = EditorController(notes.open(other))
        second.setTitle("In the trash")
        second.flush()
        notes.trash(other)
        val kept = EditorController(notes.open(notes.createNote()))
        notes.emptyTrash()
        assertTrue(second.gone.value)
        assertFalse(second.onTextChange(second.blocks[0].id, "x", 1))
        assertFalse(kept.gone.value, "a note outside the trash is untouched")
        kept.setTitle("Still here")
        assertEquals("Still here", kept.content.value.title)
    }

    @Test
    fun theChecklistButtonReusesAnEmptyLastLineOrAddsOne() = runTest {
        val editor = editor()
        val first = editor.blocks.single().id
        editor.addChecklistAtEnd()
        assertEquals(BlockKind.Todo(false), editor.blocks.single().kind, "the empty line becomes the item")
        assertEquals(Caret(first, 0), editor.focus.value)

        editor.type(0, "milk")
        editor.addChecklistAtEnd()
        assertEquals(listOf("milk", ""), editor.blocks.map { it.text })
        assertEquals(BlockKind.Todo(false), editor.blocks.last().kind)
        assertEquals(Caret(editor.blocks.last().id, 0), editor.focus.value)
    }

    @Test
    fun theFormatBarActsOnTheFocusedBlock() = runTest {
        val editor = editor()
        editor.type(0, "milk and eggs")
        val id = editor.blocks.single().id
        assertNull(editor.selection.value, "nothing focused yet")
        editor.toggleKind(BlockKind.Todo(false))
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind, "no focus, no change")

        editor.onSelection(id, 9, 0)
        assertEquals(Selection(id, 0, 9), editor.selection.value, "ends come in either order")
        editor.toggleKind(BlockKind.Todo(false))
        assertEquals(BlockKind.Todo(false), editor.blocks.single().kind)
        editor.setChecked(id, true)
        editor.toggleKind(BlockKind.Todo(false))
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind, "a second press turns a checked item back too")

        editor.toggleKind(BlockKind.Heading(1))
        assertEquals(BlockKind.Heading(1), editor.blocks.single().kind)
        editor.toggleKind(BlockKind.Heading(2))
        assertEquals(BlockKind.Heading(2), editor.blocks.single().kind, "another level switches, not clears")

        editor.toggleStyle(TextStyle.Bold)
        assertEquals("milk and ", editor.blocks.single().spans.first { TextStyle.Bold in it.styles }.text)
        editor.toggleStyle(TextStyle.Bold)
        assertTrue(editor.blocks.single().spans.none { TextStyle.Bold in it.styles })

        editor.onBlur(BlockId("someone-else"))
        assertEquals(id, editor.selection.value?.block, "a blur from another block leaves this one")
        editor.onBlur(id)
        assertNull(editor.selection.value)
    }

    @Test
    fun diffFindsTheSmallestEdit() {
        assertEquals(TextEdit(2, 0, "b"), diff("ab", "abb", caret = 3))
        assertEquals(TextEdit(1, 0, "b"), diff("ab", "abb", caret = 2), "typed between the two letters")
        assertEquals(TextEdit(1, 1, ""), diff("abc", "ac", caret = 1))
        assertEquals(TextEdit(1, 3, "X"), diff("hello", "hXo", caret = 2), "a selection replaced")
        assertEquals(TextEdit(0, 0, "x"), diff("", "x", caret = 1))
    }

    @Test
    fun diffNeverSplitsAnEmoji() {
        // 😀 and 😃 share their high surrogate; the edit must replace both halves.
        assertEquals(TextEdit(1, 2, "😃"), diff("a😀", "a😃", caret = 3))
        // Same low surrogate, different high one.
        val a = "😀"
        val b = "🨀"
        assertEquals(TextEdit(0, 2, b), diff(a, b, caret = 2))
    }

    @Test
    fun typingGoesIntoTheEngineAndEmojiSurvive() = runTest {
        val editor = editor()
        editor.type(0, "hi 👋🏽 there")
        assertEquals("hi 👋🏽 there", editor.blocks.single().text)
        val id = editor.blocks.single().id
        val text = editor.blocks.single().text
        // Delete the whole emoji, as a text field does with one Backspace.
        val emoji = "👋🏽"
        val at = text.indexOf(emoji)
        editor.onTextChange(id, text.removeRange(at, at + emoji.length), at)
        assertEquals("hi  there", editor.blocks.single().text)

        // Half an emoji (a field that split a pair) is refused, and the note is unchanged.
        assertEquals(false, editor.onTextChange(id, "hi \uD83D there", 4))
        assertEquals("hi  there", editor.blocks.single().text)
    }

    @Test
    fun markdownShortcutsChangeTheBlock() = runTest {
        val cases = listOf(
            "# " to BlockKind.Heading(1),
            "## " to BlockKind.Heading(2),
            "### " to BlockKind.Heading(3),
            "- " to BlockKind.Bullet,
            "* " to BlockKind.Bullet,
            "1. " to BlockKind.Numbered(),
            "[] " to BlockKind.Todo(false),
            "[ ] " to BlockKind.Todo(false),
            "[x] " to BlockKind.Todo(true),
            "> " to BlockKind.Quote,
            "``` " to BlockKind.Code(),
        )
        for ((typed, kind) in cases) {
            val editor = editor()
            editor.type(0, typed)
            val block = editor.blocks.single()
            assertEquals(kind, block.kind, "after typing \"$typed\"")
            assertEquals("", block.text)
        }
    }

    @Test
    fun deletingBackToAShortcutDoesNotApplyIt() = runTest {
        val editor = editor()
        val id = editor.blocks.single().id
        editor.onTextChange(id, "#  x", 4) // pasted
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind)
        editor.onTextChange(id, "# x", 2)
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind)
    }

    @Test
    fun threeDashesMakeADividerAndANewLine() = runTest {
        val editor = editor()
        editor.type(0, "---")
        assertEquals(listOf(BlockKind.Divider, BlockKind.Paragraph), editor.blocks.map { it.kind })
        assertEquals(Caret(editor.blocks[1].id, 0), editor.focus.value)
    }

    @Test
    fun enterSplitsAndAMultiLinePasteMakesABlockPerLine() = runTest {
        val editor = editor()
        editor.type(0, "onetwo")
        val id = editor.blocks.single().id
        editor.onTextChange(id, "one\ntwo", 4)
        assertEquals(listOf("one", "two"), editor.blocks.map { it.text })
        assertEquals(Caret(editor.blocks[1].id, 0), editor.focus.value)

        val second = editor.blocks[1]
        editor.onTextChange(second.id, "a\nb\nctwo", 5)
        assertEquals(listOf("one", "a", "b", "ctwo"), editor.blocks.map { it.text })
        assertEquals(Caret(editor.blocks[3].id, 1), editor.focus.value)
    }

    @Test
    fun enterContinuesAListAndEndsItOnAnEmptyItem() = runTest {
        val editor = editor()
        editor.type(0, "- milk")
        val item = editor.blocks.single()
        editor.onTextChange(item.id, "milk\n", 5)
        assertEquals(listOf(BlockKind.Bullet, BlockKind.Bullet), editor.blocks.map { it.kind })

        val empty = editor.blocks[1]
        editor.onTextChange(empty.id, "\n", 1)
        assertEquals(listOf(BlockKind.Bullet, BlockKind.Paragraph), editor.blocks.map { it.kind })
        assertEquals(2, editor.blocks.size)
    }

    @Test
    fun backspaceAtStartUndoesTheKindThenMerges() = runTest {
        val editor = editor()
        editor.type(0, "first")
        editor.addBlockAfter(editor.blocks[0].id)
        editor.type(1, "# second")
        val second = editor.blocks[1]
        assertEquals(BlockKind.Heading(1), second.kind)

        editor.onBackspaceAtStart(second.id)
        assertEquals(BlockKind.Paragraph, editor.blocks[1].kind)
        assertEquals(2, editor.blocks.size)

        editor.onBackspaceAtStart(second.id)
        assertEquals(listOf("firstsecond"), editor.blocks.map { it.text })
        assertEquals(Caret(editor.blocks[0].id, 5), editor.focus.value)
    }

    @Test
    fun indentAndOutdentNestUnderTheBlockAbove() = runTest {
        val editor = editor()
        editor.type(0, "parent")
        editor.addBlockAfter(editor.blocks[0].id)
        editor.type(1, "child")
        val parent = editor.blocks[0]
        val child = editor.blocks[1]

        editor.indent(parent.id)
        assertEquals(0, editor.blocks[0].depth, "the first block has nothing to nest under")

        editor.indent(child.id)
        assertEquals(parent.id, editor.blocks[1].parent)
        assertEquals(1, editor.blocks[1].depth)

        editor.onBackspaceAtStart(child.id)
        assertNull(editor.blocks[1].parent, "Backspace at the start of a nested paragraph outdents it")
        assertEquals(listOf("parent", "child"), editor.blocks.map { it.text })
    }

    /** Types [text] at the caret, one letter at a time, reporting the caret back as the field does. */
    private fun EditorController.typeAtCaret(text: String) {
        for (c in text) {
            val at = selection.value!!
            val block = blocks.first { it.id == at.block }
            val next = block.text.substring(0, at.start) + c + block.text.substring(at.start)
            onTextChange(block.id, next, at.start + 1)
            onSelection(block.id, at.start + 1, at.start + 1)
        }
    }

    @Test
    fun boldWithOnlyACaretStylesWhatIsTypedNext() = runTest {
        val editor = editor()
        editor.type(0, "plain ")
        val id = editor.blocks.single().id
        editor.onSelection(id, 6, 6)
        editor.toggleStyle(TextStyle.Bold)
        assertEquals(setOf(TextStyle.Bold), editor.typingStyles(editor.content.value, editor.selection.value!!))
        assertEquals("plain ", editor.blocks.single().text, "nothing changes until something is typed")

        editor.typeAtCaret("bold")
        assertEquals(listOf("plain " to emptySet(), "bold" to setOf(TextStyle.Bold)), editor.blocks.single().spans.map { it.text to it.styles })

        // Turning it off at the end of bold text: what comes next is plain again.
        editor.toggleStyle(TextStyle.Bold)
        assertEquals(emptySet(), editor.typingStyles(editor.content.value, editor.selection.value!!))
        editor.typeAtCaret(" again")
        assertEquals(" again", editor.blocks.single().spans.last().text)
        assertEquals(emptySet(), editor.blocks.single().spans.last().styles)

        // Moving the caret drops what was chosen and not used.
        editor.toggleStyle(TextStyle.Italic)
        editor.onSelection(id, 0, 0)
        assertNull(editor.pending.value)
        editor.typeAtCaret("x")
        assertTrue(editor.blocks.single().spans.first().styles.isEmpty())

        // Back at the end, another style applies the same way.
        editor.onSelection(id, editor.blocks.single().text.length, editor.blocks.single().text.length)
        editor.toggleStyle(TextStyle.Underline)
        editor.typeAtCaret("u")
        assertEquals(setOf(TextStyle.Underline), editor.blocks.single().spans.last().styles)
    }

    @Test
    fun toggleStyleAddsThenRemoves() = runTest {
        val editor = editor()
        editor.type(0, "bold move")
        val id = editor.blocks.single().id
        editor.toggleStyle(id, 0, 4, TextStyle.Bold)
        assertEquals(setOf(TextStyle.Bold), editor.blocks.single().spans.first().styles)
        assertEquals("bold", editor.blocks.single().spans.first().text)

        editor.toggleStyle(id, 0, 4, TextStyle.Bold)
        assertTrue(editor.blocks.single().spans.all { TextStyle.Bold !in it.styles })
    }

    @Test
    fun checkingATodoAndDeletingTheLastBlock() = runTest {
        val editor = editor()
        editor.type(0, "[] call mum")
        val todo = editor.blocks.single()
        editor.setChecked(todo.id, true)
        assertTrue((editor.blocks.single().kind as BlockKind.Todo).checked)

        editor.delete(todo.id)
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind, "a note always keeps one block")
    }

    /** A list of to-dos "a", "b", "c" and a paragraph "p" after them. */
    private fun EditorController.checklist(): Map<String, BlockId> {
        type(0, "[] a")
        onTextChange(blocks[0].id, "a\n", 2)
        type(1, "b")
        onTextChange(blocks[1].id, "b\n", 2)
        type(2, "c")
        onTextChange(blocks[2].id, "c\n", 2)
        onTextChange(blocks[3].id, "\n", 1) // Enter on an empty item ends the list
        type(3, "p")
        assertEquals(listOf("a", "b", "c", "p"), blocks.map { it.text })
        assertEquals(BlockKind.Paragraph, blocks[3].kind)
        return blocks.associate { it.text to it.id }
    }

    @Test
    fun undoAndRedoGoThroughTheEngineAndKindChangesAreTheirOwnStep() = runTest {
        val editor = editor()
        editor.type(0, "milk")
        val id = editor.blocks.single().id
        editor.onSelection(id, 4, 4)
        editor.toggleKind(BlockKind.Todo(false))
        assertTrue(editor.canUndo())

        assertTrue(editor.undo())
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind, "the kind change undoes on its own")
        assertEquals("milk", editor.blocks.single().text, "the typing before it stays")
        assertEquals(Caret(id, 4), editor.focus.value, "the caret stays in its block")
        assertTrue(editor.content.value.canRedo)

        assertTrue(editor.redo())
        assertEquals(BlockKind.Todo(false), editor.blocks.single().kind)
        assertFalse(editor.content.value.canRedo)
    }

    @Test
    fun undoNeverTakesAwayTheFirstLineAndRedoStillWorks() = runTest {
        val editor = editor()
        assertFalse(editor.canUndo(), "a fresh note has nothing to undo")
        editor.type(0, "a")
        assertTrue(editor.canUndo())

        assertTrue(editor.undo())
        assertEquals("", editor.blocks.single().text)
        assertFalse(editor.undo(), "the empty first line stays")
        assertEquals(1, editor.blocks.size)
        assertFalse(editor.canUndo())

        assertTrue(editor.redo(), "what was undone can still come back")
        assertEquals("a", editor.blocks.single().text)
        assertTrue(editor.canUndo())
    }

    @Test
    fun aPasteUndoesOnItsOwn() = runTest {
        val editor = editor()
        editor.type(0, "hello ")
        val id = editor.blocks.single().id
        editor.onTextChange(id, "hello world wide web", 20)
        assertTrue(editor.undo())
        assertEquals("hello ", editor.blocks.single().text)
    }

    @Test
    fun enterIsAnUndoStepOfItsOwn() = runTest {
        val editor = editor()
        editor.type(0, "one")
        editor.onTextChange(editor.blocks[0].id, "one\n", 4)
        editor.type(1, "two")
        assertTrue(editor.undo())
        assertEquals(listOf("one", ""), editor.blocks.map { it.text })
        assertTrue(editor.undo())
        assertEquals(listOf("one"), editor.blocks.map { it.text })
    }

    @Test
    fun tickedItemsMoveToTheEndOfTheirListInOneUndoStep() = runTest {
        val editor = editor()
        val ids = editor.checklist()

        editor.setChecked(ids.getValue("a"), true, toBottom = true)
        assertEquals(listOf("b", "c", "a", "p"), editor.blocks.map { it.text }, "a ticked item goes to the end of its run")
        assertTrue((editor.blocks[2].kind as BlockKind.Todo).checked)

        editor.setChecked(ids.getValue("b"), true, toBottom = true)
        assertEquals(listOf("c", "a", "b", "p"), editor.blocks.map { it.text })

        editor.setChecked(ids.getValue("b"), false, toBottom = true)
        assertEquals(listOf("c", "b", "a", "p"), editor.blocks.map { it.text }, "unticked, it goes after the open items")
        assertEquals(BlockKind.Todo(false), editor.blocks[1].kind)

        assertTrue(editor.undo())
        assertEquals(listOf("c", "a", "b", "p"), editor.blocks.map { it.text }, "one undo puts back the tick and the move")
        assertTrue((editor.blocks[2].kind as BlockKind.Todo).checked)
    }

    @Test
    fun withoutTheSettingATickedItemStays() = runTest {
        val editor = editor()
        val ids = editor.checklist()
        editor.setChecked(ids.getValue("a"), true)
        assertEquals(listOf("a", "b", "c", "p"), editor.blocks.map { it.text })
        assertTrue((editor.blocks[0].kind as BlockKind.Todo).checked)
    }

    @Test
    fun aPictureGoesAfterTheLineThatHadTheCaret() = runTest {
        val editor = editor()
        editor.type(0, "hello")
        val first = editor.blocks.single().id
        editor.onSelection(first, 5, 5)
        editor.onBlur(first) // the picker takes focus
        editor.insertImage("abc")
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Image("abc"), BlockKind.Paragraph), editor.blocks.map { it.kind })
        val after = editor.blocks[2].id
        assertEquals(Caret(after, 0), editor.focus.value, "the caret goes to a new line under the picture")

        editor.onSelection(after, 0, 0)
        editor.insertImage("def")
        assertEquals(
            listOf(BlockKind.Paragraph, BlockKind.Image("abc"), BlockKind.Image("def"), BlockKind.Paragraph),
            editor.blocks.map { it.kind },
            "on an empty line the picture goes in its place and the line stays below",
        )
        assertEquals(after, editor.blocks[3].id)
        assertEquals(Caret(after, 0), editor.focus.value)

        assertTrue(editor.undo())
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Image("abc"), BlockKind.Paragraph), editor.blocks.map { it.kind })
    }

    private fun stroke(vararg xy: Int) = Stroke("", InkTool.Pen, InkColor.Blue, 8, xy, null)

    @Test
    fun aDrawingTakesStrokesOneUndoStepEachAndAnUntouchedOneGoesAwayOnClose() = runTest {
        val editor = editor()
        editor.type(0, "sketch")
        val first = editor.blocks.single().id
        editor.onSelection(first, 6, 6)
        editor.insertDrawing()
        val drawing = editor.drawing.value!!
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Drawing(), BlockKind.Paragraph), editor.blocks.map { it.kind })
        editor.closeDrawing()
        assertNull(editor.drawing.value)
        assertEquals(listOf(BlockKind.Paragraph), editor.blocks.map { it.kind }, "an empty new drawing is taken back out")

        editor.onSelection(first, 6, 6)
        editor.insertDrawing()
        val id = editor.drawing.value!!
        assertFalse(id == drawing, "a new drawing each time")
        val a = editor.addStroke(id, stroke(10, 10, 200, 300))!!
        val b = editor.addStroke(id, stroke(400, 400, 500, 520, 600, 610))!!
        assertEquals(listOf(a, b), (editor.blocks[1].kind as BlockKind.Drawing).strokes.map { it.id })
        editor.eraseStrokes(id, listOf(a))
        assertEquals(listOf(b), (editor.blocks[1].kind as BlockKind.Drawing).strokes.map { it.id })
        assertTrue(editor.undo())
        assertEquals(2, (editor.blocks[1].kind as BlockKind.Drawing).strokes.size, "the erase undoes on its own")
        editor.eraseStrokes(id, listOf(a, b))
        editor.closeDrawing()
        assertTrue(editor.blocks.any { it.id == id }, "a drawing once drawn on stays, even with every stroke erased")

        editor.readOnly = true
        editor.openDrawing(id)
        assertNull(editor.drawing.value, "a note only being read can't be drawn on")
        assertNull(editor.addStroke(id, stroke(1, 1, 2, 2)))
    }

    @Test
    fun theCanvasUndoesOnlyWhatWasDrawnOnIt() = runTest {
        val editor = editor()
        editor.type(0, "sketch")
        editor.insertDrawing()
        val id = editor.drawing.value!!
        val strokes = { (editor.blocks.first { it.id == id }.kind as BlockKind.Drawing).strokes.size }
        assertFalse(editor.canvasHistory.value.canUndo, "a blank canvas has nothing to undo")
        assertFalse(editor.undoDrawing())
        assertTrue(editor.blocks.any { it.id == id }, "the drawing itself is not the canvas's to undo")

        editor.addStroke(id, stroke(10, 10, 200, 300))
        editor.addStroke(id, stroke(400, 400, 500, 520))
        assertTrue(editor.undoDrawing())
        assertEquals(1, strokes())
        assertTrue(editor.redoDrawing())
        assertEquals(2, strokes())
        assertTrue(editor.undoDrawing())
        editor.addStroke(id, stroke(1, 1, 90, 90))
        assertFalse(editor.canvasHistory.value.canRedo, "a new stroke ends what could be redone")
        assertTrue(editor.undoDrawing())
        assertTrue(editor.undoDrawing())
        assertFalse(editor.undoDrawing())
        editor.closeDrawing()
        assertEquals(listOf(BlockKind.Paragraph), editor.blocks.map { it.kind }, "undone back to blank, a new drawing goes")
        assertEquals("sketch", editor.blocks.single().text)
    }

    @Test
    fun aNoteLetGoTakesNothingMore() = runTest {
        val editor = editor()
        editor.type(0, "kept")
        assertTrue(editor.isOpen)
        editor.release()
        assertFalse(editor.isOpen)
        // A drop or a picker that finishes late.
        editor.insertImage("abc")
        editor.insertMarkdown("late")
        assertFalse(editor.undo())
        assertEquals("kept", editor.blocks.single().text)
    }

    @Test
    fun enterWithNothingInTheSlashMenuBreaksTheLine() = runTest {
        val editor = editor()
        editor.type(0, "/zzz")
        assertTrue(slashChoices("zzz", EnglishStrings, attached = Attachable.entries).isEmpty())
        val block = editor.blocks.single()
        assertTrue(editor.onTextChange(block.id, "/zzz\n", 5, slashMatches = false))
        assertNull(editor.slash.value)
        assertEquals(listOf("/zzz", ""), editor.blocks.map { it.text })
    }

    @Test
    fun theSlashMenuPutsTheNameMeantFirst() {
        assertEquals(SlashChoice.Heading, slashChoices("he", EnglishStrings, attached = Attachable.entries).first(), "not Title, which answers to heading 1")
        assertEquals(SlashChoice.Title, slashChoices("h1", EnglishStrings, attached = Attachable.entries).first())
        // What can be inserted stays in one run, so its heading shows once.
        for (query in listOf("", "d", "i", "p", "l")) {
            val inserts = slashChoices(query, EnglishStrings, attached = Attachable.entries).map { it.inserts }
            assertTrue(inserts.zipWithNext().count { (a, b) -> a != b } <= 1, "/$query")
        }
    }

    @Test
    fun onlyWebMailAndPhoneLinksOpen() {
        for (link in listOf("https://example.org", "HTTP://example.org/a:b", "mailto:me@example.com", "tel:+123")) assertTrue(canOpenLink(link), link)
        for (link in listOf("javascript:alert(1)", "file:///etc/passwd", "intent://x#Intent;end", "content://a/b", "example.org", ":x", "https:", " https://a")) {
            assertFalse(canOpenLink(link), link)
        }
    }

    @Test
    fun draggingABlockMovesItWithItsChildrenInOneStep() = runTest {
        val editor = editor()
        editor.insertMarkdown("one\n\n- two\n  - two child\n\nthree")
        val names = { editor.blocks.map { it.text } }
        assertEquals(listOf("", "one", "two", "two child", "three"), names())
        val two = editor.blocks[2].id
        val one = editor.blocks[1].id
        assertTrue(editor.moveBlockBefore(two, one))
        assertEquals(listOf("", "two", "two child", "one", "three"), names())
        assertEquals(two, editor.blocks[2].parent, "the child came along")
        assertFalse(editor.moveBlockBefore(two, editor.blocks[2].id), "a block can't go inside itself")
        assertFalse(editor.moveBlockBefore(two, one), "dropping where it already is does nothing")
        assertTrue(editor.moveBlockBefore(two, null))
        assertEquals(listOf("", "one", "three", "two", "two child"), names())
        assertTrue(editor.undo())
        assertEquals(listOf("", "two", "two child", "one", "three"), names(), "a move is one undo step")

        val child = editor.blocks[2].id
        assertTrue(editor.moveUp(child), "the first child moves out of its parent, above it")
        assertEquals(listOf("", "two child", "two", "one", "three"), names())
        assertNull(editor.blocks[1].parent)
        assertTrue(editor.moveDown(child))
        assertEquals(listOf("", "two", "two child", "one", "three"), names())
        assertTrue(editor.moveDown(child))
        assertEquals(listOf("", "two", "one", "two child", "three"), names())
        val last = editor.blocks.last().id
        assertFalse(editor.moveDown(last), "the last block has nowhere further down to go")
    }

    @Test
    fun droppedTextLandsAfterTheCaretAsBlocksInOneStep() = runTest {
        val editor = editor()
        editor.setTitle("Plan")
        editor.type(0, "top")
        editor.addBlockAfter(editor.blocks[0].id)
        editor.type(1, "bottom")
        val top = editor.blocks[0].id
        editor.onSelection(top, 3, 3)
        editor.insertMarkdown("# Dropped\n\n- [ ] item")
        assertEquals(listOf("top", "Dropped", "item", "bottom"), editor.blocks.map { it.text })
        assertEquals(BlockKind.Heading(1), editor.blocks[1].kind)
        assertEquals(BlockKind.Todo(false), editor.blocks[2].kind)
        assertEquals(Caret(editor.blocks[2].id, 4), editor.focus.value)
        assertTrue(editor.undo())
        assertEquals(listOf("top", "bottom"), editor.blocks.map { it.text })

        val untitled = editor()
        untitled.insertMarkdown("# Trip\n\nPack light")
        assertEquals("Trip", untitled.content.value.title, "a Markdown file dropped into an untitled note names it")
        assertEquals(listOf("", "Pack light"), untitled.blocks.map { it.text })
    }

    @Test
    fun theSlashMenuOpensFiltersAndTurnsTheLineInOneStep() = runTest {
        val editor = editor()
        editor.type(0, "Buy")
        val id = editor.blocks.single().id
        assertNull(editor.slash.value)
        editor.type(0, "/")
        assertNull(editor.slash.value, "a slash inside a word is just a slash")
        editor.onTextChange(id, "Buy", 3)
        editor.type(0, " /to")
        assertEquals(SlashQuery(id, 4, "to"), editor.slash.value, "after a space it opens and follows the query")
        assertEquals(listOf(SlashChoice.Checklist, SlashChoice.Toggle), slashChoices("to", EnglishStrings, attached = Attachable.entries).take(2))
        editor.applySlash(BlockKind.Todo(false))
        assertNull(editor.slash.value)
        assertEquals("Buy ", editor.blocks.single().text, "the slash and the query are gone")
        assertEquals(BlockKind.Todo(false), editor.blocks.single().kind)
        assertTrue(editor.undo())
        assertEquals("Buy /to", editor.blocks.single().text, "one undo step brings both back")
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind)

        // An empty line: "/" opens at its start; Escape closes it for good; a divider goes in above the line.
        editor.addBlockAfter(id)
        val line = editor.blocks[1].id
        editor.type(1, "/")
        assertEquals(SlashQuery(line, 0, ""), editor.slash.value)
        editor.dismissSlash()
        editor.type(1, "d")
        assertNull(editor.slash.value, "closed with Escape, it stays closed for that slash")
        editor.onTextChange(line, "", 0)
        editor.type(1, "/div")
        editor.applySlash(BlockKind.Divider)
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Divider, BlockKind.Paragraph), editor.blocks.map { it.kind })
        assertEquals("", editor.blocks[2].text)

        // Enter from a soft keyboard while the menu is open is counted, not a new line.
        editor.type(2, "/")
        val before = editor.blocks.size
        val block = editor.blocks[2]
        assertFalse(editor.onTextChange(block.id, block.text + "\n", block.text.length + 1))
        assertEquals(before, editor.blocks.size)
        assertEquals(1, editor.slash.value?.enter)

        // A drawing chosen this way opens on the canvas.
        editor.applySlash(BlockKind.Drawing())
        assertTrue(editor.drawing.value != null)
        assertTrue(slashChoices("", ArabicStrings, attached = emptyList()).none { it == SlashChoice.Picture })
        assertEquals(SlashChoice.Drawing, slashChoices("رسم", ArabicStrings, attached = Attachable.entries).first(), "Arabic names find their block")
        assertEquals(SlashChoice.Subheading, slashChoices("h3", ArabicStrings, attached = Attachable.entries).first())
    }

    @Test
    fun linksAreFoundAsTheTextIsShown() {
        val text = "See https://example.org/a_(b)), www.sheaf.app. or mail me@example.com; not a@b."
        val links = findLinks(text)
        assertEquals(
            listOf("https://example.org/a_(b)", "https://www.sheaf.app", "mailto:me@example.com"),
            links.map { it.target },
        )
        assertEquals("https://example.org/a_(b)", text.substring(links[0].start, links[0].end))
        assertTrue(findLinks("no links here, just a.b and 3.14").isEmpty())
    }

    @Test
    fun headingShortcutsSetTheFocusedBlocksKind() = runTest {
        val editor = editor()
        editor.type(0, "plan")
        val id = editor.blocks.single().id
        editor.onSelection(id, 2, 2)
        editor.applyKind(BlockKind.Heading(1))
        assertEquals(BlockKind.Heading(1), editor.blocks.single().kind)
        editor.applyKind(BlockKind.Heading(1))
        assertEquals(BlockKind.Heading(1), editor.blocks.single().kind, "a second press keeps it, unlike the toggles")
        editor.applyKind(BlockKind.Heading(3))
        assertEquals(BlockKind.Heading(3), editor.blocks.single().kind)
        editor.applyKind(BlockKind.Paragraph)
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind)
        assertEquals("plan", editor.blocks.single().text)
    }

    @Test
    fun aNewNoteStartsAsTheSettingSays() = runTest {
        val title = editor(NewNoteStyle.Title)
        assertTrue(title.titleFocus.value)
        assertNull(title.focus.value)
        assertEquals(BlockKind.Paragraph, title.blocks.single().kind)

        val heading = editor(NewNoteStyle.Heading)
        assertEquals(BlockKind.Heading(2), heading.blocks.single().kind)
        assertEquals(Caret(heading.blocks.single().id, 0), heading.focus.value)
        assertFalse(heading.titleFocus.value)
        assertFalse(heading.canUndo(), "the first line, heading or not, is not an undo step")

        val body = editor(NewNoteStyle.Body)
        assertEquals(BlockKind.Paragraph, body.blocks.single().kind)
        assertEquals(Caret(body.blocks.single().id, 0), body.focus.value)
    }

    @Test
    fun aNewChecklistStartsInItsFirstToDo() = runTest {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        val id = notes.createNote()
        notes.open(id).edit { insertBlock(null, 0, BlockKind.Todo(checked = false)) }
        val editor = EditorController(notes.open(id), NewNoteStyle.Title)
        assertEquals(Caret(editor.blocks.single().id, 0), editor.focus.value)
        assertFalse(editor.titleFocus.value)
        assertNull(EditorController(notes.open(id)).focus.value, "an old one opens for reading")
    }

    @Test
    fun aDuplicateKeepsStylesAndWhatIsNested() = runTest {
        val editor = editor()
        editor.insertMarkdown("- [x] Pack **warm** socks\n  - two pairs\n- [ ] Tickets\n")
        val first = editor.blocks.first { it.text == "Pack warm socks" }
        val before = editor.markdown()
        assertTrue(editor.duplicate(first.id))
        assertEquals(listOf("Pack warm socks", "two pairs", "Pack warm socks", "two pairs", "Tickets"), editor.blocks.map { it.text }.filter { it.isNotEmpty() })
        val copy = editor.blocks.filter { it.text == "Pack warm socks" }[1]
        assertEquals(first.kind, copy.kind)
        assertEquals(first.spans, copy.spans)
        assertEquals(copy.id, editor.blocks.filter { it.text == "two pairs" }[1].parent)
        // One step takes the whole copy away.
        editor.undo()
        assertEquals(before, editor.markdown())
    }

    @Test
    fun aLineMovesByWholeStepsAndTurnsBackAfterTheSameDistance() {
        val travel = LineTravel(30f)
        assertEquals(listOf(0, -1, 0, -3), listOf(-20f, -15f, -20f, -70f).map(travel::by))
        assertEquals(0, travel.by(10f))
        assertEquals(1, travel.by(45f))
    }

    @Test
    fun aPlaceIsNamedMovedAndCopiedAndEachIsOneStepBack() = runTest {
        val editor = editor()
        editor.type(0, "We sat here")
        editor.insertPlace(BlockKind.Place(33_337_900, 44_393_300, 16, "Baghdad", "map1"), "Shabandar\nCafé")
        assertEquals(listOf("We sat here", "Shabandar Café", ""), editor.blocks.map { it.text })
        val place = editor.blocks[1]
        // Moved without a name of its own, it keeps the one it has.
        val moved = BlockKind.Place(33_340_000, 44_400_000, 17, "Elsewhere", "")
        editor.changePlace(place.id, moved, "")
        assertEquals(moved to "Shabandar Café", editor.blocks[1].let { it.kind to it.text })
        editor.undo()
        assertEquals(place.kind to place.text, editor.blocks[1].let { it.kind to it.text })
        assertTrue(editor.duplicate(place.id))
        assertEquals(listOf(place.kind to place.text, place.kind to place.text), editor.blocks.subList(1, 3).map { it.kind to it.text })
        editor.undo()
        editor.undo()
        assertEquals(listOf("We sat here"), editor.blocks.map { it.text })
    }

    @Test
    fun aMapThatCameLateIsKeptForThePlaceItWasDrawnFor() = runTest {
        val editor = editor()
        val kind = BlockKind.Place(33_337_900, 44_393_300, 16, "Baghdad", "")
        editor.insertPlace(kind, "Café")
        val id = editor.blocks.first { it.kind is BlockKind.Place }.id
        editor.keepMap(id, kind.copy(latitude = 0), "wrong")
        assertEquals("", (editor.blocks.first { it.id == id }.kind as BlockKind.Place).map)
        editor.keepMap(id, kind, "right")
        assertEquals("right", (editor.blocks.first { it.id == id }.kind as BlockKind.Place).map)
    }

    /** Lines and a picture selected together go together, as one step, and keep what is nested in them. */
    @Test
    fun whatIsSelectedMovesTogether() = runTest {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        val picture = notes.putAttachment(byteArrayOf(1, 2, 3), "image/png")
        val editor = EditorController(notes.open(notes.importMarkdown("one\n\n- two\n  - inner\n\n![](sheaf:$picture)\n\nthree\n\nfour")))
        fun order() = editor.blocks.map { if (it.kind is BlockKind.Image) "picture" else it.text }
        assertEquals(listOf("one", "two", "inner", "picture", "three", "four"), order())
        val two = editor.blocks[1].id
        val image = editor.blocks[3].id
        editor.range.select(Caret(two, 1), Caret(image, 1))

        assertTrue(editor.moveChosen(up = false))
        assertEquals(listOf("one", "three", "two", "inner", "picture", "four"), order())
        assertTrue(editor.moveChosen(up = false))
        assertFalse(editor.moveChosen(up = false), "the end of the note")
        repeat(3) { editor.moveChosen(up = true) }
        assertFalse(editor.moveChosen(up = true), "its beginning")
        assertEquals(listOf("two", "inner", "picture", "one", "three", "four"), order())
        assertEquals(two, editor.blocks[1].parent)
        assertTrue(editor.range.isActive, "still selected, to go on moving")

        assertTrue(editor.moveBlocks(editor.range.lines()!!.blocks.map { it.id }, before = null))
        assertEquals(listOf("one", "three", "four", "two", "inner", "picture"), order())
        assertFalse(editor.moveBlocks(listOf(two), before = editor.blocks[4].id), "not into itself")
        editor.undo()
        assertEquals(listOf("two", "inner", "picture", "one", "three", "four"), order())
    }
}

class NoteQueriesTest {
    private fun block(id: String, kind: BlockKind, text: String = "", parent: String? = null, depth: Int = 0) =
        app.sheaf.core.model.Block(
            id = BlockId(id),
            parent = parent?.let { BlockId(it) },
            depth = depth,
            kind = kind,
            spans = listOf(app.sheaf.core.model.Span(text)),
        )

    @Test
    fun findMatchesIgnoresCaseAndCountsUtf16() {
        val blocks = listOf(
            block("a", BlockKind.Paragraph, "😀Plan the PLAN"),
            block("d", BlockKind.Divider),
            block("b", BlockKind.Todo(false), "no match"),
        )
        val matches = findMatches("plan for today", blocks, "plan")
        assertEquals(
            listOf(FindMatch(null, 0, 4), FindMatch(BlockId("a"), 2, 6), FindMatch(BlockId("a"), 11, 15)),
            matches,
        )
        assertTrue(findMatches("plan", blocks, "  ").isEmpty(), "a blank query finds nothing")
    }

    @Test
    fun collapsedTogglesHideWhatIsNestedInThem() {
        val blocks = listOf(
            block("t", BlockKind.Toggle, "details"),
            block("t1", BlockKind.Paragraph, parent = "t", depth = 1),
            block("t2", BlockKind.Toggle, parent = "t", depth = 1),
            block("t21", BlockKind.Paragraph, parent = "t2", depth = 2),
            block("after", BlockKind.Paragraph),
        )
        assertEquals(blocks, visibleBlocks(blocks, emptySet()))
        assertEquals(listOf("t", "after"), visibleBlocks(blocks, setOf(BlockId("t"))).map { it.id.value })
        assertEquals(listOf("t", "t1", "t2", "after"), visibleBlocks(blocks, setOf(BlockId("t2"))).map { it.id.value })
        assertEquals(
            setOf(BlockId("t"), BlockId("t2")),
            togglesHiding(blocks, BlockId("t21"), setOf(BlockId("t"), BlockId("t2"))),
        )
    }

    @Test
    fun eachLineTakesTheDirectionOfItsFirstLetter() {
        assertEquals(androidx.compose.ui.text.style.TextDirection.Rtl, directionOf("12 مرحبا hello"))
        assertEquals(androidx.compose.ui.text.style.TextDirection.Ltr, directionOf("42 hello مرحبا"))
        assertNull(directionOf("123 !"), "no letter yet: the line keeps the note's direction")
    }

    @Test
    fun statsCountWordsAndCodePoints() {
        val stats = noteStats("Two words", listOf(block("a", BlockKind.Paragraph, "and 😀 three"), block("d", BlockKind.Divider)))
        assertEquals(5, stats.words)
        assertEquals(9 + 11, stats.characters, "the emoji counts once")
        assertEquals(2, stats.blocks)
    }
}

class ListNumbersTest {
    private fun block(id: String, kind: BlockKind, parent: String? = null) =
        app.sheaf.core.model.Block(
            id = app.sheaf.core.model.BlockId(id),
            parent = parent?.let { app.sheaf.core.model.BlockId(it) },
            depth = if (parent == null) 0 else 1,
            kind = kind,
            spans = emptyList(),
        )

    @Test
    fun numbersCountWithinARunAndRestartAfterABreak() {
        val blocks = listOf(
            block("a", BlockKind.Numbered()),
            block("a1", BlockKind.Numbered(), parent = "a"),
            block("a2", BlockKind.Paragraph, parent = "a"),
            block("b", BlockKind.Numbered()),
            block("p", BlockKind.Paragraph),
            block("c", BlockKind.Numbered()),
        )
        val numbers = listNumbers(blocks)
        assertEquals(1, numbers[app.sheaf.core.model.BlockId("a")])
        assertEquals(1, numbers[app.sheaf.core.model.BlockId("a1")])
        assertEquals(2, numbers[app.sheaf.core.model.BlockId("b")], "a nested paragraph doesn't break the outer list")
        assertEquals(1, numbers[app.sheaf.core.model.BlockId("c")], "a paragraph between restarts the count")
    }
}
