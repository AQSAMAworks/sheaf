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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorControllerTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-editor").toString())

    private suspend fun TestScope.editor(): EditorController {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        return EditorController(notes.open(notes.createNote()))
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
            "1. " to BlockKind.Numbered,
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
        assertEquals(BlockKind.Todo(true), editor.blocks.single().kind)

        editor.delete(todo.id)
        assertEquals(BlockKind.Paragraph, editor.blocks.single().kind, "a note always keeps one block")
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
            block("a", BlockKind.Numbered),
            block("a1", BlockKind.Numbered, parent = "a"),
            block("a2", BlockKind.Paragraph, parent = "a"),
            block("b", BlockKind.Numbered),
            block("p", BlockKind.Paragraph),
            block("c", BlockKind.Numbered),
        )
        val numbers = listNumbers(blocks)
        assertEquals(1, numbers[app.sheaf.core.model.BlockId("a")])
        assertEquals(1, numbers[app.sheaf.core.model.BlockId("a1")])
        assertEquals(2, numbers[app.sheaf.core.model.BlockId("b")], "a nested paragraph doesn't break the outer list")
        assertEquals(1, numbers[app.sheaf.core.model.BlockId("c")], "a paragraph between restarts the count")
    }
}
