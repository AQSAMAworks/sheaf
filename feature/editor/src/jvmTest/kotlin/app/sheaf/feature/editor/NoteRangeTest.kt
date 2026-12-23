// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The rules of a selection that runs across lines, without any drawing. */
class NoteRangeTest {
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-range").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
    )

    private fun editor(markdown: String, readOnly: Boolean = false) = runBlocking {
        EditorController(notes.open(notes.importMarkdown("# T\n\n$markdown")), readOnly = readOnly)
    }

    private fun EditorController.line(text: String): Block = content.value.blocks.first { it.text == text }

    private fun EditorController.lines() = content.value.blocks.map { it.text }

    /** Selects from after [from] in the line [a] to after [to] in the line [b]. */
    private fun EditorController.select(a: String, from: Int, b: String, to: Int) = range.select(Caret(line(a).id, from), Caret(line(b).id, to))

    private fun EditorController.body() = markdown().substringAfter("# T\n\n")

    @Test
    fun typingOverLinesJoinsWhatIsLeftInOneStep() {
        val e = editor("First line\n\nSecond line\n\nThird line")
        e.select("Third line", 5, "First line", 5) // dragged upwards: it reads the same
        assertTrue(e.range.replace("-"))
        assertEquals(listOf("First- line"), e.lines())
        assertFalse(e.range.isActive)
        assertEquals(6, e.focus.value?.offset)
        assertTrue(e.undo())
        assertEquals(listOf("First line", "Second line", "Third line"), e.lines())
    }

    @Test
    fun theKeyboardSpeaksToTheWholeSelection() {
        val e = editor("One\n\nTwo\n\nThree")
        val id = e.line("Three").id
        e.range.selectAll()
        assertTrue(e.range.isAll())
        // The field only knows its own line: a letter typed into it, or one taken off its end.
        assertFalse(e.onTextChange(id, "Threex", 6))
        assertEquals(listOf("x"), e.lines())
        e.undo()
        e.range.selectAll()
        assertFalse(e.onTextChange(id, "Thre", 4))
        assertEquals(listOf(""), e.lines())
        e.undo()
        e.select("One", 1, "Three", 2)
        assertFalse(e.onTextChange(id, "Three\n", 6))
        assertEquals(listOf("O", "ree"), e.lines())
    }

    @Test
    fun deletingEverythingLeavesAPlainLine() {
        val e = editor("## Heading\n\n- [ ] Task\n\n---\n\n| a | b |\n| --- | --- |\n| c | d |")
        e.range.selectAll()
        assertTrue(e.range.delete())
        assertEquals(BlockKind.Paragraph, e.content.value.blocks.single().kind)
        assertEquals("", e.content.value.blocks.single().text)
    }

    @Test
    fun picturesAtBothEndsGoAndLeaveALineToWriteOn() {
        val e = editor("---\n\nWords\n\n---")
        e.range.selectAll()
        e.range.delete()
        assertEquals(listOf(BlockKind.Paragraph), e.content.value.blocks.map { it.kind })
    }

    @Test
    fun whatIsNestedUnderALineThatGoesStays() {
        val e = editor("- One\n- Two\n  - Two a\n  - Two b\n- Three")
        e.select("One", 3, "Two a", 5)
        e.range.delete()
        assertEquals(listOf("One", "Two b", "Three"), e.lines())
        e.undo()
        assertEquals(listOf("One", "Two", "Two a", "Two b", "Three"), e.lines())
        // A line and all under it.
        e.select("Two", 0, "Two b", 5)
        e.range.delete()
        assertEquals(listOf("One", "", "Three"), e.lines())
    }

    @Test
    fun stylesAndKindsGoToEveryLine() {
        val e = editor("One\n\nTwo **bold**\n\nThree")
        e.select("One", 1, "Three", 2)
        e.toggleStyle(TextStyle.Bold)
        assertEquals("O**ne**\n\n**Two bold**\n\n**Th**ree", e.body().trim())
        assertEquals(setOf<TextStyle>(TextStyle.Bold), e.range.styles())
        e.toggleStyle(TextStyle.Bold)
        assertEquals("One\n\nTwo bold\n\nThree", e.body().trim())
        assertTrue(e.range.isActive, "the selection stays for the next choice")
        e.toggleKind(BlockKind.Todo(false))
        assertEquals("- [ ] One\n- [ ] Two bold\n- [ ] Three", e.body().trim())
        assertTrue(e.range.kind() is BlockKind.Todo)
        e.toggleKind(BlockKind.Todo(false))
        assertEquals("One\n\nTwo bold\n\nThree", e.body().trim())
        e.undo()
        e.undo()
        assertEquals("One\n\nTwo bold\n\nThree", e.body().trim())
    }

    @Test
    fun copiedLinesReadWellElsewhereAndComeBackAsTheyWere() {
        val markdown = "- [ ] Milk\n- [x] **Fresh** bread\n  - Rye\n\n1. One\n2. Two\n\n| a | b | c |\n| --- | --- | --- |\n| 1 | 2 | 3 |\n\nEnd"
        val e = editor(markdown)
        e.range.selectAll()
        val clip = e.range.copy()!!
        assertEquals("☐ Milk\n☑ Fresh bread\n    • Rye\n1. One\n2. Two\na\tb\tc\n1\t2\t3\nEnd", clip.text)
        // Into the middle of a line of another note, as its text field reports a paste.
        val other = editor("Before after")
        other.onTextChange(other.line("Before after").id, "Before " + clip.text + "after", 7 + clip.text.length)
        assertEquals(listOf("Before Milk", "Fresh bread", "Rye", "One", "Two", "", "Endafter"), other.lines())
        assertEquals(1, other.content.value.blocks[2].depth)
        assertEquals(Caret(other.line("Endafter").id, 3), other.focus.value)
        other.undo()
        assertEquals(listOf("Before after"), other.lines())
        // On an empty line they take its place, kinds and all.
        val blank = editor("x")
        blank.onTextChange(blank.line("x").id, "", 0)
        blank.onTextChange(blank.line("").id, clip.text, clip.text.length)
        assertEquals(e.body(), blank.body())
        // Text from elsewhere is text.
        val plain = editor("x")
        plain.onTextChange(plain.line("x").id, "xhello\nthere you", 16)
        assertEquals(listOf("xhello", "there you"), plain.lines())
    }

    @Test
    fun partOfOneLineIsOnlyItsWords() {
        val e = editor("- [ ] Buy **two** loaves")
        val line = e.content.value.blocks.single()
        e.range.select(Caret(line.id, 4), Caret(line.id, 7))
        val clip = e.range.copy()!!
        assertEquals("two", clip.text)
        assertEquals(BlockKind.Paragraph, clip.blocks.single().kind)
        e.range.paste("one")
        assertEquals("Buy one loaves", e.lines().single())
    }

    @Test
    fun aNoteOnlyReadIsCopiedAndNotChanged() {
        val e = editor("One\n\nTwo", readOnly = true)
        e.range.selectAll()
        assertEquals("One\nTwo", e.range.copy()?.text)
        e.toggleStyle(TextStyle.Bold)
        assertFalse(e.range.delete())
        assertEquals(listOf("One", "Two"), e.lines())
    }

    @Test
    fun aSelectionWhoseLineIsGoneIsNone() {
        val e = editor("One\n\nTwo")
        e.range.selectAll()
        e.delete(e.line("Two").id)
        assertNull(e.range.lines())
        assertFalse(e.range.delete())
    }
}
