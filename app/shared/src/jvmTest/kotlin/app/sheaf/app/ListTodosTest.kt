// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.doneLine
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** To-dos ticked on their note's row or card, with no note opened, and the date they are given. */
@OptIn(ExperimentalTestApi::class)
class ListTodosTest {
    private val s = EnglishStrings

    private fun AppHarness.todos(note: NoteId) = runBlocking { notes.todos(note) }

    private fun ComposeUiTest.placeOf(title: String) = onNode(hasText(title, substring = true) and !isToggleable()).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.tick(words: String) {
        onNode(isToggleable() and hasText(words)).performClick()
        settleUi()
    }

    @Test
    fun aToDoIsTickedInTheListAndItsNoteStaysWhereItIs() {
        for (layout in LibraryLayout.entries) for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val rtl = strings.rightToLeft
            val app = AppHarness { copy(defaultView = layout, theme = if (rtl) ThemeMode.Dark else ThemeMode.Light).let { if (rtl) it.arabic(dark = true) else it } }
            val list = app.note(if (rtl) "# تسوق\n\n- [ ] خبز\n- [ ] حليب\n- [ ] قهوة\n- [x] سكر" else "# Shopping\n\n- [ ] Bread\n- [ ] Milk\n- [ ] Coffee\n- [x] Sugar")
            Thread.sleep(3)
            app.note(if (rtl) "# أفكار\n\nنص عادي بلا مهام" else "# Ideas\n\nPlain words, and nothing to do")
            Thread.sleep(3)
            app.note(if (rtl) "# السفر\n\n- [ ] جواز السفر" else "# Trip\n\n- [ ] Passport")
            val (bread, name) = if (rtl) "خبز" to "تسوق" else "Bread" to "Shopping"
            app.run(density = 2f) {
                val before = placeOf(name)
                keepShot("ticks-${layout.name.lowercase()}-${if (rtl) "ar" else "en"}-1")
                tick(bread)
                val done = app.todos(list).first { it.text == bread }
                assertTrue(done.checked)
                assertTrue(System.currentTimeMillis() - assertNotNull(done.doneAt) < 60_000)
                assertEquals(before.top, placeOf(name).top, 1f, "$layout: ticking isn't writing, so the list keeps its order")
                keepShot("ticks-${layout.name.lowercase()}-${if (rtl) "ar" else "en"}-2")
                // No note was opened: the list's own title is still there.
                onNode(hasText(strings.allNotes) and isHeading()).assertExists()
            }
        }
    }

    @Test
    fun aHoldOnAToDoPicksItsNoteAndTicksNothing() {
        val app = AppHarness()
        val note = app.note("# Shopping\n\n- [ ] Bread\n- [ ] Milk")
        app.note("# Other\n\nWords")
        app.run {
            onNode(isToggleable() and hasText("Bread")).performTouchInput { longClick() }
            settleUi()
            onNodeWithText(s.selectedCount(1)).assertExists()
            assertTrue(app.todos(note).none { it.checked })
        }
    }

    /** The words of a to-do are part of the card: a tap in its middle opens the note, as everywhere else on it. */
    @Test
    fun aTapOnTheWordsOpensTheNoteAndTicksNothing() {
        val app = AppHarness()
        val note = app.note("# Shopping\n\n- [ ] Bread\n- [ ] Milk")
        app.note("# Other\n\nWords")
        app.run {
            val line = onNode(isToggleable() and hasText("Bread")).fetchSemanticsNode().boundsInRoot
            onRoot().performTouchInput { click(Offset(line.right + 60f, line.center.y)) }
            settleUi()
            onNodeWithContentDescription(s.backToNotes).assertExists()
            assertTrue(app.todos(note).none { it.checked })
        }
    }

    /** What is done to a to-do in its note counts for more than what was ticked here before. */
    @Test
    fun aToDoOpenedAgainElsewhereIsOpenOnItsCard() {
        val app = AppHarness()
        val note = app.note("# Shopping\n\n- [ ] Bread\n\nSome words")
        app.note("# Other\n\nWords")
        app.run {
            tick("Bread")
            mainClock.advanceTimeBy(3_000)
            settleUi()
            onNode(isToggleable()).assertDoesNotExist()
            onNodeWithText("Some words", substring = true).assertExists()
            runBlocking { app.notes.tick(note, app.todos(note).single().block, false) }
            settleUi()
            onNode(isToggleable() and hasText("Bread")).assertIsOff()
        }
    }

    /** Ticking leaves a note where it is; writing in it afterwards doesn't. */
    @Test
    fun aNoteWrittenInAfterATickMovesUp() {
        val app = AppHarness()
        val note = app.note("# Shopping\n\n- [ ] Bread\n- [ ] Milk")
        Thread.sleep(3)
        app.note("# Other\n\nWords")
        app.run {
            tick("Bread")
            assertTrue(placeOf("Shopping").top > placeOf("Other").top)
            Thread.sleep(3)
            runBlocking { app.notes.open(note).let { s -> s.edit { setTitle("Groceries") }; s.flush(); s.close() } }
            settleUi()
            assertTrue(placeOf("Groceries").top < placeOf("Other").top)
        }
    }

    @Test
    fun aNoteWithOnlyABlankToDoShowsItsWords() {
        val app = AppHarness()
        app.note("# Plan\n\nThe first words of it\n\n- [ ]")
        app.note("# Other\n\nWords")
        app.run { onNodeWithText("The first words of it", substring = true).assertExists() }
    }

    @Test
    fun turnedOffTheListShowsWordsAgain() {
        val app = AppHarness { copy(todosInLists = false) }
        app.note("# Shopping\n\n- [ ] Bread\n- [ ] Milk")
        app.run { onNode(isToggleable()).assertDoesNotExist() }
    }

    /** What is done can be looked back on, with its day, on the to-dos' own page. */
    @Test
    fun theToDosPageOpensWhatIsDone() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val app = AppHarness { if (strings.rightToLeft) arabic() else this }
            val note = app.note("# Shopping\n\n- [ ] Bread\n- [x] Sugar\n- [ ] Milk")
            runBlocking { app.notes.tick(note, app.todos(note).first { it.text == "Milk" }.block, true) }
            val at = app.todos(note).first { it.text == "Milk" }.doneAt!!
            // Markdown says that it is done, not when.
            assertNull(app.todos(note).first { it.text == "Sugar" }.doneAt)
            app.run(density = 2f, start = ShellStart(ShellRoute(ViewKey.Todos))) {
                onNode(hasText(strings.doneCount(2)) and hasClickAction()).performClick()
                settleUi()
                onNode(hasText(strings.doneLine(at), substring = true)).assertExists()
                keepShot("ticks-page-${if (strings.rightToLeft) "ar" else "en"}")
                onNode(isToggleable() and hasText("Milk")).performClick()
                settleUi()
                assertTrue(app.todos(note).none { it.text == "Milk" && it.checked })
            }
        }
    }
}
