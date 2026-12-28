// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A held note goes where the finger goes, however long the finger stays before it moves: it is never let go for that. */
@OptIn(ExperimentalTestApi::class)
abstract class HoldAndCarry(private val map: Boolean) {
    private val s = EnglishStrings

    private fun library(layout: LibraryLayout = LibraryLayout.List, change: AppSettings.() -> AppSettings = { this }) =
        AppHarness { copy(defaultView = layout).trying(Experiment.NoteMap, map).change() }

    private fun AppHarness.order() = runBlocking { notes.view(NoteView.All, NoteSort.Manual).first() }.map { it.title }

    private fun ComposeUiTest.placeOf(title: String) = onNode(hasText(title, substring = true)).fetchSemanticsNode().boundsInRoot

    /** As a thumb does it: down, a tremble, a rest in which the page answers the hold, and only then the way there. */
    private fun ComposeUiTest.holdThenCarry(from: Offset, to: Offset, rest: Long, drift: Offset = Offset.Zero) {
        onRoot().performTouchInput { down(from) }
        if (drift != Offset.Zero) onRoot().performTouchInput { repeat(4) { moveBy(drift / 4f, delayMillis = 20) } }
        repeat(8) {
            mainClock.advanceTimeBy(rest / 8)
            onRoot().performTouchInput { moveBy(Offset(if (it % 2 == 0) 1.5f else -1f, .5f), delayMillis = rest / 8) }
            waitForIdle()
        }
        settleUi()
        for (i in 1..12) {
            onRoot().performTouchInput { moveTo(from + (to - from) * (i / 12f), delayMillis = 16) }
            mainClock.advanceTimeByFrame()
            waitForIdle()
        }
        onRoot().performTouchInput { up() }
        settleUi()
    }

    @Test
    fun aHoldGoesOnIntoACarryWithoutLettingGo() {
        for (layout in LibraryLayout.entries) for (rest in listOf(560L, 1600L)) {
            val app = library(layout)
            listOf("Ddd", "Ccc", "Bbb", "Aaa").forEach { app.note("# $it\n\nWords about it"); Thread.sleep(2) }
            app.run {
                val a = placeOf("Aaa")
                val b = placeOf("Bbb")
                val grab = if (layout == LibraryLayout.List) Offset(a.left + 60f, a.center.y) else a.center + Offset(0f, 10f)
                val step = if (layout == LibraryLayout.List) Offset(0f, b.center.y - a.center.y + 8f) else b.center - a.center + Offset(0f, 8f)
                holdThenCarry(grab, grab + step, rest)
                assertEquals(listOf("Bbb", "Aaa", "Ccc", "Ddd"), app.order(), "$layout after $rest")
                onNodeWithText(s.selectedCount(1)).assertDoesNotExist()
            }
        }
    }

    /** A thumb that has crept nearly as far as a scroll takes before the hold is felt still carries the note, not the page. */
    @Test
    fun aThumbThatCreepsBeforeTheHoldStillCarries() {
        for (layout in LibraryLayout.entries) for (drift in listOf(Offset(0f, 15f), Offset(0f, -15f), Offset(15f, 0f), Offset(-15f, 0f))) {
            val app = library(layout)
            (12 downTo 1).forEach { app.note("# Note ${'a' + it}\n\nWords about it"); Thread.sleep(2) }
            app.run {
                val a = placeOf("Note b")
                val b = placeOf("Note c")
                val grab = if (layout == LibraryLayout.List) Offset(a.left + 60f, a.center.y) else a.center + Offset(0f, 10f)
                val step = if (layout == LibraryLayout.List) Offset(0f, b.center.y - a.center.y + 20f) else b.center - a.center + Offset(0f, 8f)
                holdThenCarry(grab, grab + step, 560L, drift)
                assertEquals(listOf("Note c", "Note b"), app.order().take(2), "$layout after $drift")
            }
        }
    }

    /** A pinned card lies outside the list that is put in order, so a hold takes it straight to the platform's drag. */
    @Test
    fun aPinnedCardIsPickedUpByTheFirstHold() {
        for (layout in LibraryLayout.entries) {
            val app = library(layout)
            val ids = listOf("Ccc", "Bbb", "Aaa").map { app.note("# $it\n\nWords about it") }
            app.note("# Other\n\nWords")
            app.note("# Another\n\nWords")
            ids.forEach { runBlocking { app.notes.setPinned(it, true) }; Thread.sleep(2) }
            app.run {
                val card = onAllNodes(hasText("Aaa", substring = true)).fetchSemanticsNodes().first().boundsInRoot
                onRoot().performTouchInput { down(card.center) }
                mainClock.advanceTimeBy(600)
                onRoot().performTouchInput { moveBy(Offset(1f, 0f), delayMillis = 600) }
                settleUi()
                onRoot().performTouchInput { repeat(8) { moveBy(Offset(0f, 8f), delayMillis = 16) } }
                settleUi()
                // Accepted only while the app is dragging notes of its own.
                PlatformDrag(this).begin(card.center)
            }
        }
    }

    /** Several picked notes leave the list as one stack under the finger, and are put down together, one after another. */
    @Test
    fun severalAreCarriedTogetherAndPutDownTogether() {
        for (layout in LibraryLayout.entries) for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val app = library(layout) { if (strings.rightToLeft) arabic(dark = true) else this }
            listOf("Fff", "Eee", "Ddd", "Ccc", "Bbb", "Aaa").forEach { app.note("# $it\n\nWords about it, and a few more to fill the card"); Thread.sleep(2) }
            app.run(density = 2f) {
                onRoot().performTouchInput { longClick(placeOf("Aaa").center) }
                settleUi()
                onNode(hasText("Ccc", substring = true)).performTouchInput { click() }
                onNode(hasText("Ddd", substring = true)).performTouchInput { click() }
                settleUi()
                val name = "stack-${if (map) "map-" else ""}${layout.name.lowercase()}-${if (strings.rightToLeft) "ar" else "en"}"
                val from = placeOf("Ccc").center
                val to = placeOf("Eee").center + Offset(0f, 40f)
                onRoot().performTouchInput { down(from) }
                mainClock.advanceTimeBy(600)
                onRoot().performTouchInput { moveBy(Offset(1f, 0f), delayMillis = 600) }
                settleUi()
                mainClock.autoAdvance = false
                onRoot().performTouchInput { moveBy(Offset(0f, 40f), delayMillis = 16) }
                repeat(6) { mainClock.advanceTimeByFrame() }
                keepShotNow("$name-1")
                for (i in 1..10) {
                    onRoot().performTouchInput { moveTo(from + (to - from) * (i / 10f), delayMillis = 30) }
                    mainClock.advanceTimeBy(48)
                }
                mainClock.autoAdvance = true
                keepShot("$name-2")
                onRoot().performTouchInput { up() }
                settleUi()
                keepShot("$name-3")
                val order = app.order()
                val at = order.indexOf("Ccc")
                assertEquals(listOf("Ccc", "Aaa", "Ddd"), order.subList(at, at + 3), "$layout: $order")
                assertEquals(listOf("Bbb", "Eee", "Fff"), order - setOf("Ccc", "Aaa", "Ddd"))
                assertTrue(at > 0, "$layout: $order")
                onNodeWithText(strings.selectedCount(3)).assertDoesNotExist()
            }
        }
    }

    /** A stack picked up and put back where it was is still picked, and the list keeps its order. */
    @Test
    fun aStackPutBackChangesNothing() {
        for (layout in LibraryLayout.entries) {
            val app = library(layout)
            listOf("Ddd", "Ccc", "Bbb", "Aaa").forEach { app.note("# $it\n\nWords about it"); Thread.sleep(2) }
            app.run {
                val before = app.order()
                onRoot().performTouchInput { longClick(placeOf("Aaa").center) }
                settleUi()
                onNode(hasText("Bbb", substring = true)).performTouchInput { click() }
                settleUi()
                val at = placeOf("Bbb").center
                holdThenCarry(at, at + Offset(0f, 24f), 560L)
                assertEquals(before, app.order(), "$layout")
                onNodeWithText(s.selectedCount(2)).assertExists()
            }
        }
    }

    /** A thumb that rolls askew goes further than a scroll takes and scrolls nothing: the note it picks is one it carries. */
    @Test
    fun aHoldThatPicksCarriesThoughTheThumbRolledAway() {
        for ((layout, drift) in listOf(LibraryLayout.List to Offset(14f, 14f), LibraryLayout.List to Offset(-14f, -14f), LibraryLayout.Gallery to Offset(14f, 14f))) {
            val app = library(layout)
            (12 downTo 1).forEach { app.note("# Note ${'a' + it}\n\nWords about it"); Thread.sleep(2) }
            app.run {
                val a = placeOf("Note b")
                val b = placeOf("Note c")
                val grab = if (layout == LibraryLayout.List) Offset(a.left + 60f, a.center.y) else a.center + Offset(0f, 10f)
                val step = if (layout == LibraryLayout.List) Offset(0f, b.center.y - a.center.y + 20f) else b.center - a.center + Offset(0f, 8f)
                holdThenCarry(grab, grab + step, 560L, drift)
                assertEquals(listOf("Note c", "Note b"), app.order().take(2), "$layout after $drift")
            }
        }
    }

    /** Android tells a row of a firm press before the time for a hold is up, and the finger may set off as soon as it feels that. */
    @Test
    fun aHoldTheRowKnowsOfEarlyCarriesAtOnce() {
        for (layout in LibraryLayout.entries) {
            val app = library(layout)
            listOf("Ddd", "Ccc", "Bbb", "Aaa").forEach { app.note("# $it\n\nWords about it"); Thread.sleep(2) }
            app.run {
                val a = placeOf("Aaa")
                val b = placeOf("Bbb")
                val grab = if (layout == LibraryLayout.List) Offset(a.left + 60f, a.center.y) else a.center + Offset(0f, 10f)
                val step = if (layout == LibraryLayout.List) Offset(0f, b.center.y - a.center.y + 8f) else b.center - a.center + Offset(0f, 8f)
                firmPress(grab, "Aaa")
                for (i in 1..12) {
                    onRoot().performTouchInput { moveTo(grab + step * (i / 12f), delayMillis = 16) }
                    mainClock.advanceTimeByFrame()
                }
                onRoot().performTouchInput { up() }
                mainClock.autoAdvance = true
                settleUi()
                assertEquals(listOf("Bbb", "Aaa", "Ccc", "Ddd"), app.order(), "$layout")
                onNodeWithText(s.selectedCount(1)).assertDoesNotExist()
            }
        }
    }

    /** Down on a note at [place], which is told of a hold well before its time. The clock stands still after it. */
    private fun ComposeUiTest.firmPress(place: Offset, title: String) {
        mainClock.autoAdvance = false
        onRoot().performTouchInput { down(place) }
        repeat(6) { mainClock.advanceTimeByFrame() }
        onRoot().performTouchInput { moveBy(Offset(1f, 0f), delayMillis = 100) }
        onAllNodes(hasText(title, substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).onFirst().performSemanticsAction(SemanticsActions.OnLongClick)
        repeat(2) { mainClock.advanceTimeByFrame() }
    }

    /** Where notes have no order of their own to be put in, the first hold takes one straight to the platform's drag: in time, or early. */
    @Test
    fun theFirstHoldTakesANoteFromEveryOtherPage() {
        val pages = mapOf(
            "to-dos" to ShellStart(ShellRoute(ViewKey.Todos)),
            "calendar" to ShellStart(ShellRoute(ViewKey.Calendar)),
            "a single note" to ShellStart(),
        )
        for ((page, start) in pages) for (firm in listOf(false, true)) {
            val app = library()
            app.note("# Aaa\n\n- [ ] Bread")
            if (page != "a single note") app.note("# Bbb\n\n- [ ] Milk")
            app.run(start = start) {
                val at = onAllNodes(hasText("Aaa", substring = true)).onFirst().fetchSemanticsNode().boundsInRoot.let { Offset(it.left + 20f, it.top + 12f) }
                if (firm) {
                    firmPress(at, "Aaa")
                } else {
                    onRoot().performTouchInput { down(at) }
                    mainClock.advanceTimeBy(600)
                    onRoot().performTouchInput { moveBy(Offset(1f, 0f), delayMillis = 600) }
                    settleUi()
                }
                onRoot().performTouchInput { repeat(8) { moveBy(Offset(0f, 8f), delayMillis = 16) } }
                mainClock.autoAdvance = true
                settleUi()
                // Accepted only while the app is dragging notes of its own.
                PlatformDrag(this).begin(at)
            }
        }
    }
}

/** The list as it is without the map of the notes. */
class HoldAndCarryTest : HoldAndCarry(map = false)

/** And with the map under it, which two fingers on the list lead to: one finger is none the wiser. */
class HoldAndCarryOverMapTest : HoldAndCarry(map = true)
