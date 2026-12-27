// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import app.sheaf.core.model.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Notes put in someone's own order, in the list and in the gallery. */
@OptIn(ExperimentalTestApi::class)
class ArrangeNotesTest {
    private val s = EnglishStrings

    private fun library(titles: List<String>, change: AppSettings.() -> AppSettings = { this }) = AppHarness(change = change).also { app ->
        // The last one made is the first in the list.
        titles.reversed().forEach {
            app.note("# $it\n\nWords about it")
            Thread.sleep(2)
        }
    }

    private fun AppHarness.order(view: NoteView = NoteView.All) = runBlocking { notes.view(view, NoteSort.Manual).first() }.map { it.title }

    private fun ComposeUiTest.placeOf(title: String) = onNode(hasText(title, substring = true)).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.drag(from: Offset, to: Offset, hold: Boolean = false, stay: Int = 0) {
        onRoot().performTouchInput {
            down(from)
            if (hold) advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            for (i in 1..10) moveTo(from + (to - from) * (i / 10f), delayMillis = 30)
        }
        repeat(stay) { mainClock.advanceTimeByFrame() }
        onRoot().performTouchInput { up() }
        settleUi()
    }

    private fun ComposeUiTest.arrange(s: SheafStrings) {
        onNodeWithContentDescription(s.viewOptions).performClick()
        settleUi()
        onNodeWithText(s.sortManual).performClick()
        settleUi()
        onNodeWithText(s.arrangeNotesHint).assertIsDisplayed()
    }

    @Test
    fun aNoteIsCarriedByItsHandleAndStaysThere() {
        val app = library(listOf("One", "Two", "Three", "Four"))
        app.run {
            arrange(s)
            val from = placeOf("Three")
            val to = placeOf("One")
            drag(Offset(from.right - 30f, from.center.y), Offset(from.right - 30f, to.top + 4f))
            assertEquals(listOf("Three", "One", "Two", "Four"), app.order())
            assertTrue(placeOf("Three").top < placeOf("One").top)
            // A tap opens nothing meanwhile, and the finger still scrolls the page anywhere but on a handle.
            onNode(hasText("Two", substring = true)).performClick()
            settleUi()
            onNodeWithText(s.done).performClick()
            settleUi()
            onNodeWithText(s.arrangeNotesHint).assertDoesNotExist()
            assertTrue(placeOf("Three").top < placeOf("One").top)
        }
        // A note edited or added since doesn't upset it.
        app.note("# Newest")
        assertEquals(listOf("Newest", "Three", "One", "Two", "Four"), app.order())
    }

    @Test
    fun aHoldAnywhereOnACardCarriesItInTheGallery() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val app = library(listOf("Aaa", "Bbb", "Ccc", "Ddd")) { copy(defaultView = LibraryLayout.Gallery).let { if (strings.rightToLeft) it.arabic() else it } }
            app.run {
                arrange(strings)
                val a = placeOf("Aaa")
                val b = placeOf("Bbb")
                assertEquals(strings.rightToLeft, a.left > b.left, "the first card is on the side reading starts from")
                drag(a.center + Offset(0f, 10f), b.center + Offset(0f, 14f), hold = true)
                assertEquals(listOf("Bbb", "Aaa", "Ccc", "Ddd"), app.order(), strings.toString())
                assertEquals(b.left, placeOf("Aaa").left, .5f)
            }
        }
    }

    @Test
    fun aHoldInAnyListMovesANoteAndCanBeUndone() {
        for (layout in LibraryLayout.entries) {
            val app = library(listOf("Aaa", "Bbb", "Ccc", "Ddd")) { copy(defaultView = layout) }
            app.run {
                val a = placeOf("Aaa")
                val b = placeOf("Bbb")
                val grab = if (layout == LibraryLayout.List) Offset(a.left + 60f, a.center.y) else a.center + Offset(0f, 10f)
                val step = if (layout == LibraryLayout.List) Offset(0f, b.center.y - a.center.y + 8f) else b.center - a.center + Offset(0f, 8f)
                drag(grab, grab + step, hold = true)
                assertEquals(NoteSort.Manual, runBlocking { app.settings.settings.first() }.sort, "$layout")
                assertEquals(listOf("Bbb", "Aaa", "Ccc", "Ddd"), app.order(), "$layout")
                // Carrying a note doesn't leave it picked.
                onNodeWithText(s.selectedCount(1)).assertDoesNotExist()
                onNodeWithText(s.undoAction).performClick()
                settleUi()
                assertEquals(NoteSort.Edited, runBlocking { app.settings.settings.first() }.sort, "$layout")
                assertTrue(placeOf("Aaa").let { it.top <= placeOf("Bbb").top && it.left <= placeOf("Bbb").left }, "$layout")
            }
        }
    }

    /** As a note goes sideways to the edge the folders are behind, the tab there comes out to meet it, beside the finger. */
    @Test
    fun theFoldersComeToMeetANoteAtTheEdge() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val app = library(List(8) { "Note ${'a' + it}" }) { copy(defaultView = LibraryLayout.Gallery, theme = if (strings.rightToLeft) ThemeMode.Dark else ThemeMode.Light).let { if (strings.rightToLeft) it.arabic() else it } }
            app.run {
                val card = placeOf("Note e")
                val way = if (strings.rightToLeft) 1f else -1f
                val tab = hasText(strings.folders) and SemanticsMatcher("not the drawer's heading") { SemanticsProperties.Heading !in it.config }
                onNode(tab).assertDoesNotExist()
                onRoot().performTouchInput {
                    down(card.center)
                    advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                    moveBy(Offset(way * 2f, 30f), delayMillis = 30)
                }
                settleUi()
                val rest = onNode(tab).fetchSemanticsNode().boundsInRoot
                keepShot("edge-lifted-${if (strings.rightToLeft) "ar" else "en"}")
                assertEquals(card.center.y + 30f, rest.center.y, 40f, "beside the finger")
                onRoot().performTouchInput { repeat(10) { moveBy(Offset(way * 3f, 0f), delayMillis = 30) } }
                settleUi()
                keepShot("edge-near-${if (strings.rightToLeft) "ar" else "en"}")
                assertTrue(onNode(tab).fetchSemanticsNode().boundsInRoot.height > rest.height, "it grows")
                onRoot().performTouchInput { up() }
                settleUi()
                onNode(tab).assertDoesNotExist()
            }
        }
    }

    @Test
    fun aHoldLetGoWhereItIsPicksTheNoteAndMovesNothing() {
        val app = library(listOf("Aaa", "Bbb", "Ccc")) { copy(defaultView = LibraryLayout.Gallery) }
        app.run {
            val before = placeOf("Aaa")
            onRoot().performTouchInput {
                down(before.center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                moveBy(Offset(2f, 1f))
                up()
            }
            settleUi()
            onNodeWithText(s.selectedCount(1)).assertIsDisplayed()
            // Nothing on the page moves for the marks to show.
            assertEquals(before, placeOf("Aaa"))
            assertEquals(NoteSort.Edited, runBlocking { app.settings.settings.first() }.sort)
        }
    }

    @Test
    fun aPageWithNothingToScrollGivesUnderTheFingerAndComesBack() {
        library(listOf("Only")).run {
            val before = placeOf("Only")
            onRoot().performTouchInput {
                down(Offset(200f, 500f))
                repeat(10) { moveBy(Offset(0f, 20f), delayMillis = 16) }
            }
            mainClock.advanceTimeByFrame()
            val pulled = placeOf("Only")
            assertTrue(pulled.top > before.top + 20f, "${before.top} to ${pulled.top}")
            assertTrue(pulled.top < before.top + 150f, "it resists: ${before.top} to ${pulled.top}")
            onRoot().performTouchInput { up() }
            settleUi()
            assertEquals(before.top, placeOf("Only").top, 0.5f)
        }
    }

    @Test
    fun aLongListScrollsUnderACarriedNote() {
        val app = library((1..40).map { "Note number $it." })
        app.run {
            arrange(s)
            val from = placeOf("number 2.")
            drag(Offset(from.right - 30f, from.center.y), Offset(from.right - 30f, 800f), stay = 200)
            val at = app.order().indexOf("Note number 2.")
            assertTrue(at > 25, "it was at $at")
            onNode(hasText("number 2.", substring = true)).assertIsDisplayed()
            assertEquals(app.order().filter { it != "Note number 2." }, (1..40).filter { it != 2 }.map { "Note number $it." })
        }
    }

    @Test
    fun aScreenReaderMovesNotesAndPinnedOnesKeepTogether() {
        val app = library(listOf("One", "Two", "Three", "Four"))
        runBlocking { app.all().filter { it.title == "Two" || it.title == "Four" }.forEach { app.notes.setPinned(it.id, true) } }
        app.run {
            arrange(s)
            fun act(title: String, label: String): Boolean {
                // The tab over the pinned notes names them too.
                val action = onNode(hasText(title)).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)?.firstOrNull { it.label == label } ?: return false
                action.action()
                settleUi()
                return true
            }
            assertTrue(act("Three", s.moveToTop))
            val (first, second) = app.order(NoteView.Pinned)
            assertTrue(act(second, s.moveUp))
            assertTrue(!act(second, s.moveUp), "it is the first of the pinned")
            assertEquals(listOf(second, first), app.order(NoteView.Pinned))
            assertEquals(listOf("Three", "One"), app.order().filter { it == "One" || it == "Three" })
        }
    }

    @Test
    fun captures() {
        val titles = listOf("قائمة السوق", "رحلة العلا", "أفكار المشروع", "وصفة الكبسة", "كتب للقراءة", "اجتماع الثلاثاء")
        for (dark in listOf(false, true)) for (layout in LibraryLayout.entries) {
            library(titles) { arabic(dark).copy(defaultView = layout) }.run(density = 2f) {
                arrange(ArabicStrings)
                val from = placeOf("وصفة الكبسة")
                val start = Offset(from.left + 60f, if (layout == LibraryLayout.List) from.center.y else from.top + 40f)
                onRoot().performTouchInput {
                    down(start)
                    for (i in 1..10) moveTo(start + Offset(12f, -11f * i), delayMillis = 30)
                }
                keepShot("arrange-${layout.name.lowercase()}-ar-${if (dark) "dark" else "light"}")
                onRoot().performTouchInput { up() }
                settleUi()
            }
        }
        library(listOf("Market list", "Trip to AlUla", "Project ideas", "Reading")).run(density = 2f) {
            onNodeWithContentDescription(s.viewOptions).performClick()
            keepShot("arrange-menu-en")
            onNodeWithText(s.sortManual).performClick()
            settleUi()
            onNodeWithText(s.done).performClick()
            keepShot("arrange-done-en")
        }
        library(listOf("Market list", "Trip to AlUla", "Project ideas", "Reading")) { copy(sort = NoteSort.Manual) }.run(width = 1000, height = 700) {
            onNodeWithContentDescription(s.arrangeNotes).performClick()
            keepShot("arrange-wide-en")
        }
    }
}
