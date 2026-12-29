// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(ExperimentalTestApi::class, InternalTestApi::class, InternalComposeUiApi::class)

package app.sheaf.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.InternalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.ThemeMode
import java.nio.file.Files
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

/** What someone sees in each frame of a movement: that nothing jumps, and that no frame of it is empty. */
class SmoothTest {
    private val s = EnglishStrings
    private var keyboard by mutableIntStateOf(0)

    private class Edges(override val top: Int = 0, private val foot: () -> Int = { 0 }) : PlatformInsets {
        override val left = 0
        override val right = 0
        override val bottom get() = foot()
    }

    private val phone = object : PlatformWindowInsets {
        override val ime = Edges { keyboard }
        override val navigationBars = Edges { BAR }
        override val statusBars = Edges(30)
        override val systemBars = Edges(30) { BAR }
    }

    private fun app(block: suspend SkikoComposeUiTest.() -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = noteEngine().openStore(Files.createTempDirectory("smooth").toString())
            val notes = NoteRepository(store, scope, Dispatchers.IO)
            val settings = SettingsRepository(store, scope, Dispatchers.IO)
            runBlocking {
                settings.update { it.copy(language = AppLanguage.English, theme = ThemeMode.Light) }
                val words = (1..60).map { "Line number $it has a few words in it." }
                val tall = "Tall one starts. " + "It goes on for many lines, so that it is taller than the room over a keyboard. ".repeat(5)
                notes.createFolder("Papers")
                notes.importMarkdown("# Long one\n\n" + words.joinToString("\n\n"))
                notes.importMarkdown("# With much\n\n" + (words.take(6) + tall + words.takeLast(20)).joinToString("\n\n"))
                notes.importMarkdown("# With a table\n\n" + words.take(6).joinToString("\n\n") + "\n\n| Head | Other |\n| --- | --- |\n| Low cell | More |\n\n" + words.takeLast(20).joinToString("\n\n"))
            }
            SkikoComposeUiTest(390, HEIGHT, EmptyCoroutineContext, EmptyCoroutineContext, density = Density(1f), semanticsOwnerListener = null, windowInsets = phone, useStandardTestDispatcherForComposition = true).runTest {
                setContent { SheafRoot(notes = notes, settings = settings) }
                settleUi()
                block()
            }
        } finally {
            scope.cancel()
        }
    }

    private fun SkikoComposeUiTest.press(what: SemanticsMatcher) {
        val click = checkNotNull(onAllNodes(what and hasClickAction()).onFirst().fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        runOnUiThread { click() }
    }

    private fun SkikoComposeUiTest.bounds(what: SemanticsMatcher) = onAllNodes(what).onFirst().fetchSemanticsNode().let { it.positionInRoot.y to it.positionInRoot.y + it.size.height }

    /** Moves the keyboard as Android does, a height for each frame, and calls [each] with what it was and is. */
    private fun SkikoComposeUiTest.slide(to: Int, each: (before: Int, now: Int) -> Unit) {
        mainClock.autoAdvance = false
        val from = keyboard
        for (frame in 1..30) {
            val before = keyboard
            keyboard = (from + (to - from) * (1 - (1 - minOf(1f, frame / 18f)).pow(3))).roundToInt()
            mainClock.advanceTimeByFrame()
            each(before, keyboard)
        }
        mainClock.autoAdvance = true
        settleUi()
    }

    private fun writingOn(line: Int) = writingIn("Long one", "Line number $line has")

    private fun writingIn(note: String, words: String, whole: Boolean = true) = app {
        press(hasText(note, substring = true))
        settleUi()
        val written = hasText(words, substring = true) and hasSetTextAction()
        onAllNodes(written or hasContentDescription(words, substring = true)).onFirst().performClick()
        mainClock.autoAdvance = false
        repeat(2) { mainClock.advanceTimeByFrame() }
        var (top, _) = bounds(written)
        val hide = hasContentDescription(s.hideKeyboard)
        fun moves(before: Int, now: Int) {
            val (nowTop, nowBottom) = bounds(written)
            assertTrue(abs(nowTop - top) <= abs(now - before) + 1.5f, "the line went from $top to $nowTop as the keyboard went from $before to $now")
            top = nowTop
            if (now > BAR) {
                val tools = onAllNodes(hide).fetchSemanticsNodes(atLeastOneRootRequired = false).firstOrNull()?.boundsInRoot ?: return
                // They come up into their bar by a quarter of its height.
                assertTrue(tools.bottom <= HEIGHT - now + 16, "the tools end at ${tools.bottom} over a keyboard of $now")
                if (whole) assertTrue(nowBottom <= HEIGHT - now, "the line ends at $nowBottom under a keyboard of $now")
            }
        }
        slide(to = 340, ::moves)
        val there = bounds(written).first
        assertTrue(abs(there - top) <= 1.5f, "the line went from $top to $there once the keyboard was up")
        val tools = onAllNodes(hide).onFirst().fetchSemanticsNode().boundsInRoot
        if (whole) assertTrue(bounds(written).second <= tools.top, "the line is under the tools")
        slide(to = 0, ::moves)
        assertTrue(abs(bounds(written).first - top) <= 1.5f)
    }

    @Test
    fun aLineLowOnThePageRidesTheKeyboard() = writingOn(line = 9)

    @Test
    fun aCellOfATableRidesTheKeyboard() = writingIn("With a table", "Low cell")

    @Test
    fun aTallParagraphDoesNotJumpOnTheWay() = writingIn("With much", "Tall one starts", whole = false)

    @Test
    fun aLineThatIsClearOfTheKeyboardStaysWhereItIs() = writingOn(line = 2)

    /** How much there is to see: how far the picture's light is from being all the same. */
    private fun SkikoComposeUiTest.ink(): Double {
        val picture = captureToImage().asSkiaBitmap()
        var sum = 0.0
        var squares = 0.0
        var count = 0
        for (y in 0 until picture.height step 3) for (x in 0 until picture.width step 3) {
            val colour = picture.getColor(x, y)
            val light = 0.3 * (colour shr 16 and 255) + 0.59 * (colour shr 8 and 255) + 0.11 * (colour and 255)
            sum += light
            squares += light * light
            count++
        }
        return sqrt((squares / count - (sum / count) * (sum / count)).coerceAtLeast(0.0))
    }

    private fun SkikoComposeUiTest.neverEmpty(name: String, act: () -> Unit) {
        val before = ink()
        mainClock.autoAdvance = false
        act()
        val frames = List(30) { mainClock.advanceTimeByFrame(); ink() }
        mainClock.autoAdvance = true
        settleUi()
        val least = minOf(before, ink())
        assertTrue(frames.min() > least * 0.7, "$name: a frame of ${frames.min()} between pages of $least or more: $frames")
    }

    @Test
    fun noFrameIsEmptyOnTheWayThroughTheSettings() = app {
        press(hasContentDescription(s.openMenu))
        settleUi()
        neverEmpty("opening the settings") { press(hasText(s.settings) or hasContentDescription(s.settings)) }
        neverEmpty("opening a page") { press(hasText(s.appearance)) }
        neverEmpty("going back") { press(hasContentDescription(s.back)) }
        neverEmpty("closing the settings") { press(hasContentDescription(s.back)) }
    }

    /** The light of every fourth point of the screen. */
    private fun SkikoComposeUiTest.look(): List<Int> {
        val picture = captureToImage().asSkiaBitmap()
        return buildList {
            for (y in 0 until picture.height step 4) for (x in 0 until picture.width step 4) picture.getColor(x, y).let { add((it shr 16 and 255) + (it shr 8 and 255) + (it and 255)) }
        }
    }

    private fun apart(one: List<Int>, other: List<Int>): Double = one.indices.sumOf { abs(one[it] - other[it]) }.toDouble() / one.size

    @Test
    fun aPageFromTheDrawerComesOverItAndNeverOverTheListAlone() = app {
        val list = look()
        for (what in listOf(s.settings, s.manageFolders, s.newNote)) {
            press(hasContentDescription(s.openMenu))
            settleUi()
            val drawer = look()
            mainClock.autoAdvance = false
            // The drawer's own, not one on the page beside it.
            val button = onAllNodes((hasText(what) or hasContentDescription(what)) and hasClickAction()).fetchSemanticsNodes().filter { it.boundsInRoot.width > 0f }.minBy { it.positionInRoot.x }
            runOnUiThread { checkNotNull(button.config[SemanticsActions.OnClick].action)() }
            val frames = List(40) { mainClock.advanceTimeByFrame(); look() }
            mainClock.autoAdvance = true
            settleUi()
            val page = look()
            // Until the page is over it the drawer is there: every frame is some of the drawer and some of the page.
            val least = minOf(apart(drawer, list), apart(page, list)) * 0.6
            frames.forEachIndexed { i, frame -> assertTrue(apart(frame, list) > least, "$what: frame $i is ${apart(frame, list)} from the bare list, of $least") }
            assertTrue(apart(frames.first(), drawer) < apart(drawer, list) * 0.2, "$what: the drawer went at once")
            press(hasContentDescription(s.back) or hasContentDescription(s.backToNotes))
            settleUi()
            assertTrue(onAllNodes(hasContentDescription(s.openMenu) and hasClickAction()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty(), "$what: no list after Back")
            assertTrue(look().let { apart(it, list) < apart(it, drawer) * 0.6 }, "$what: the drawer is still open after Back")
        }
    }

    @Test
    fun theRowsOfOneListAreGoneWithIt() = app {
        val before = look()
        mainClock.autoAdvance = false
        press(hasText(s.todos) or hasContentDescription(s.todos))
        val frames = List(5) { mainClock.advanceTimeByFrame(); look() }
        mainClock.autoAdvance = true
        settleUi()
        val after = look()
        // Where only the first list had ink, on its white sheets.
        val ink = before.indices.filter { before[it] < 400 && after[it] > 600 }
        assertTrue(ink.size > 20, "too little to go by: ${ink.size}")
        val left = ink.count { frames.last()[it] < 600 }
        assertTrue(left < ink.size / 10, "$left of ${ink.size} points still show the list that was left")
    }

    private companion object {
        const val HEIGHT = 844
        const val BAR = 24
    }
}
