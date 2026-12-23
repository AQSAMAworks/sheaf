// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.Span
import app.sheaf.core.model.TextStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Typing a link to a note and a sum, as [EditorController] rules them. */
class NoteLinksTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-links").toString())
    private val target = NoteId("0123456789abcdef0123456789abcdef")

    private fun TestScope.repository() = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))

    private suspend fun TestScope.editor(): EditorController = repository().let { EditorController(it.open(it.createNote())) }

    private val EditorController.first get() = content.value.blocks.first()

    /** Types [text] a character at a time at [at] in [block], as a keyboard would, with the caret following. */
    private fun EditorController.type(text: String, block: BlockId = first.id, at: Int = blockText(block).length) {
        text.forEachIndexed { i, c ->
            val now = blockText(block)
            onTextChange(block, now.substring(0, at + i) + c + now.substring(at + i), at + i + 1, slashMatches = false)
            onSelection(block, at + i + 1, at + i + 1)
        }
    }

    private fun EditorController.blockText(id: BlockId) = content.value.blocks.first { it.id == id }.text

    @Test
    fun onlyAWellFormedNoteAddressLeadsToANote() {
        assertEquals(target, linkedNote(noteLinkUrl(target)))
        val id = target.value
        val others = listOf(
            "sheaf://note/", "sheaf://note/$id/edit", "sheaf://note/$id?x=1", "sheaf://note/${id.uppercase()}", "sheaf://note/${id.dropLast(1)}",
            "sheaf://trash/$id", "sheaf:note/$id", " sheaf://note/$id", "https://sheaf/note/$id", id, "",
        )
        for (other in others) assertNull(linkedNote(other), other)
        // The platform is never handed one, good or bad.
        for (link in others.filter { it.startsWith("sheaf") } + noteLinkUrl(target)) assertFalse(canOpenLink(link), link)
    }

    @Test
    fun twoBracketsOpenTheNotesAndFollowTheTitleWithItsSpaces() = runTest {
        val editor = editor()
        val id = editor.first.id
        editor.type("See [")
        assertNull(editor.slash.value)
        editor.type("[")
        assertEquals(SlashQuery(id, 4, "", mark = "[["), editor.slash.value)
        editor.type("weekend tr/ip")
        assertEquals("weekend tr/ip", editor.slash.value?.query, "a title has spaces, and a slash in it opens no other menu")
        editor.type("]")
        assertNull(editor.slash.value, "a closing bracket ends it")
        editor.type(" [[ x")
        assertNull(editor.slash.value, "brackets with a space after them are just brackets")
        editor.setCode(id)
        editor.type(" [[")
        assertNull(editor.slash.value, "code keeps its brackets")
    }

    private fun EditorController.setCode(id: BlockId) {
        requestFocus(id)
        onSelection(id, 0, 0)
        applyKind(BlockKind.Code())
    }

    @Test
    fun pickingANoteWritesItsTitleAsALinkInOneUndoStep() = runTest {
        val editor = editor()
        val id = editor.first.id
        editor.type("See [[trip")
        editor.applyNoteLink(editor.slash.value!!, target, "Weekend\n trip ")
        val link = setOf(TextStyle.Link(noteLinkUrl(target)))
        assertEquals(listOf(Span("See ", emptySet()), Span("Weekend trip", link), Span(" ", emptySet())), editor.first.spans)
        assertEquals(Caret(id, 17), editor.focus.value, "after the space, ready to go on")
        assertNull(editor.slash.value)
        // Going on doesn't grow the link.
        editor.type("soon")
        assertEquals("Weekend trip", editor.first.spans.single { it.styles == link }.text)
        editor.undo()
        editor.undo()
        assertEquals("See [[trip", editor.first.text)
        assertTrue(editor.first.spans.all { it.styles.isEmpty() })
    }

    @Test
    fun inTheMiddleOfALineTheTextAfterItStays() = runTest {
        val editor = editor()
        editor.type("Ask  about it")
        editor.type("[[", at = 4)
        editor.applyNoteLink(editor.slash.value!!, target, "Sara")
        assertEquals("Ask Sara about it", editor.first.text, "no second space")
        assertEquals(Caret(editor.first.id, 8), editor.focus.value)
    }

    @Test
    fun aNoteMadeWhileMoreWasTypedIsLinkedWhereItsNameNowIs() = runTest {
        val editor = editor()
        editor.type("[[Ideas")
        val open = editor.slash.value!!
        editor.dismissSlash()
        editor.type("Oh, ", at = 0)
        editor.applyNoteLink(open, target, "Ideas")
        assertEquals("Oh, Ideas ", editor.first.text)
        // Nothing is left to replace: the note exists, the line is left alone.
        editor.applyNoteLink(open, target, "Ideas")
        assertEquals("Oh, Ideas ", editor.first.text)
    }

    @Test
    fun escapeLeavesTheBracketsUntilTheyAreTypedAgain() = runTest {
        val editor = editor()
        editor.type("[[tr")
        editor.dismissSlash()
        assertNull(editor.slash.value)
        editor.type("ip")
        assertNull(editor.slash.value)
        assertEquals("[[trip", editor.first.text)
        editor.type(" [[x")
        assertEquals(SlashQuery(editor.first.id, 7, "x", mark = "[["), editor.slash.value)
    }

    @Test
    fun theBlockMenuLeadsToTheNotes() = runTest {
        val editor = editor()
        editor.type("See /link")
        assertEquals(SlashChoice.NoteLink, slashChoices("link", EnglishStrings, attached = Attachable.entries).first())
        assertEquals(SlashChoice.NoteLink, slashChoices("رابط", ArabicStrings, attached = Attachable.entries).first())
        assertTrue(slashChoices("link", EnglishStrings, attached = Attachable.entries, links = false).none { it == SlashChoice.NoteLink })
        editor.startNoteLink()
        assertEquals("See [[", editor.first.text)
        assertEquals(SlashQuery(editor.first.id, 4, "", mark = "[["), editor.slash.value)
        assertEquals(Caret(editor.first.id, 6), editor.focus.value)
    }

    @Test
    fun theFormatPanelStartsALinkAtTheCaret() = runTest {
        val editor = editor()
        editor.type("See ")
        editor.startNoteLinkAtCaret()
        assertEquals("See [[", editor.first.text)
        assertEquals(SlashQuery(editor.first.id, 4, "", mark = "[["), editor.slash.value)
        assertEquals(Caret(editor.first.id, 6), editor.focus.value)
        editor.undo()
        assertEquals("See ", editor.first.text, "the mark is one undo step of its own")
    }

    @Test
    fun aLinkSurvivesClosingTheNoteAndShowsBesideTheOther() = runTest {
        val notes = repository()
        val there = notes.importMarkdown("# Trip\n\nThere\n")
        val here = notes.importMarkdown("# Plan\n\nBefore. See\n")
        val session = notes.open(here)
        val editor = EditorController(session)
        editor.type(" [[tr")
        assertEquals(listOf(there), notes.linkTargets("tr", from = here, limit = 6).first().map { it.id })
        editor.applyNoteLink(editor.slash.value!!, there, "Trip")
        session.close()
        val back = notes.backlinks(there).first().single()
        assertEquals(here, back.id)
        assertEquals("Trip", back.snippet.substring(back.link))
    }

    @Test
    fun aSumsResultIsWrittenInOneUndoStep() = runTest {
        val editor = editor()
        val id = editor.first.id
        editor.type("Tickets 12*3=")
        assertEquals("36", editor.sum.value?.text)
        editor.applySum()
        assertEquals("Tickets 12*3=36", editor.first.text)
        assertEquals(Caret(id, 15), editor.focus.value)
        assertNull(editor.sum.value)
        editor.undo()
        assertEquals("Tickets 12*3=", editor.first.text)
    }

    @Test
    fun enterFromASoftKeyboardTakesTheResultAndBreaksTheLineWithoutOne() = runTest {
        val editor = editor()
        val id = editor.first.id
        editor.type("2 + 3 =")
        assertFalse(editor.onTextChange(id, "2 + 3 =\n", 8), "the field redraws from the note")
        assertEquals("2 + 3 = 5", editor.first.text, "spaced as the sum is")
        assertTrue(editor.onTextChange(id, "2 + 3 = 5\n", 10))
        assertEquals(2, editor.content.value.blocks.size)
    }

    @Test
    fun aResultGoesWhenIgnored() = runTest {
        val editor = editor()
        val id = editor.first.id
        editor.type("1+1=")
        editor.type("?")
        assertNull(editor.sum.value, "typed on")
        editor.type(" 1+1=")
        assertEquals("2", editor.sum.value?.text)
        editor.dismissSum()
        assertNull(editor.sum.value)
        assertEquals("1+1=? 1+1=", editor.first.text)
        editor.type(" 1+2=")
        editor.onSelection(id, 0, 0)
        assertNull(editor.sum.value, "the caret went elsewhere")
        editor.type(" 1+3=")
        editor.onBlur(id)
        assertNull(editor.sum.value)
        editor.workOutSums = false
        editor.type(" 1+4=")
        assertNull(editor.sum.value, "switched off")
    }

    @Test
    fun codeLinksAndTheMiddleOfAWordAreNotSums() = runTest {
        val editor = editor()
        val id = editor.first.id
        editor.type("a 1+1b", at = 0)
        editor.type("=", at = 5)
        assertNull(editor.sum.value, "a letter follows")
        editor.toggleStyle(id, 0, 6, TextStyle.Code)
        editor.type("=", at = 5)
        assertNull(editor.sum.value)
        editor.setCode(id)
        editor.type(" 1+1=")
        assertNull(editor.sum.value)
    }

    @Test
    fun valuesNamedAboveAreUsedAndThoseBelowAreNot() = runTest {
        val notes = repository()
        val editor = EditorController(notes.open(notes.importMarkdown("rent = 500\n\n- الإيجار = ٥٠٠\n\n```\nfood = 9\n```\n\nx\n\nlater = 7\n")))
        val line = editor.content.value.blocks.first { it.text == "x" }.id
        editor.type(" rent*12=", line)
        assertEquals("6000", editor.sum.value?.text)
        editor.type(" later*2=", line)
        assertNull(editor.sum.value)
        editor.type(" food*2=", line)
        assertNull(editor.sum.value, "code names nothing")
        editor.type(" الإيجار*٢=", line)
        assertEquals("١٠٠٠", editor.sum.value?.text)
    }

    @Test
    fun aNegativeResultKeepsItsMinusInFrontInAnArabicLine() = runTest {
        val editor = editor()
        editor.type("الباقي 5-8=")
        assertEquals("-3", editor.sum.value?.text)
        editor.applySum()
        assertEquals("الباقي 5-8=\u200E-3", editor.first.text)
        editor.undo()
        assertEquals("الباقي 5-8=", editor.first.text)
    }
}
