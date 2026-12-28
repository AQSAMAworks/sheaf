// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.frames.ClockFrames
import app.sheaf.core.designsystem.frames.Frame
import app.sheaf.core.designsystem.frames.FramePlace
import app.sheaf.core.designsystem.frames.FrameSource
import app.sheaf.core.model.LibraryLayout
import app.sheaf.feature.notes.SettingsPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The test of smoothness, started from its page: it goes through the app, comes back, and leaves the notes alone. */
@OptIn(ExperimentalTestApi::class)
class SmoothnessFlowTest {
    private val page = ShellStart(route = ShellRoute(detail = DetailKey.Settings, settingsPage = SettingsPage.Developer.name))

    private fun app(change: app.sheaf.core.model.AppSettings.() -> app.sheaf.core.model.AppSettings = { this }) = AppHarness(
        frames = {
            val scope = rememberCoroutineScope()
            remember { ClockFrames(scope, { 60f }, listOf("device" to "Test")) }
        },
        change = { change().copy(developer = true) },
    ).apply { repeat(40) { note("# Note $it\n\nA line of words for note $it, long enough to fill the row it is in.") } }

    private fun ComposeUiTest.shown(text: String) = onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    /** The clock is moved by hand: while frames are counted the app never rests, and a click would wait out the whole test. */
    private fun ComposeUiTest.start(s: SheafStrings) {
        mainClock.autoAdvance = false
        onAllNodes(hasText(s.testSmoothness)).onFirst().performClick()
        frames("the test begins", 5_000) { shown(s.tapToStop) }
    }

    private fun ComposeUiTest.frames(what: String, atMost: Long, until: () -> Boolean) {
        repeat((atMost / 16).toInt()) {
            mainClock.advanceTimeByFrame()
            if (until()) return
            Thread.sleep(1)
        }
        error("still waiting: $what")
    }

    private fun ComposeUiTest.walk(s: SheafStrings) {
        start(s)
        frames("the test ends", 60_000) { !shown(s.tapToStop) }
        mainClock.autoAdvance = true
        settleUi()
    }

    @Test
    fun itGoesThroughTheAppAndSaysHowItWent() {
        val app = app()
        val before = app.all()
        app.run(start = page) {
            walk(EnglishStrings)
            val s = EnglishStrings
            for (place in listOf(FramePlace.Library, FramePlace.Note, FramePlace.Sidebar, FramePlace.Calendar)) assertTrue(shown(s.framePlace(place)), "$place")
            onAllNodes(hasText(s.copyReport)).onFirst().performScrollTo()
            keepShot("smoothness-en")
        }
        assertEquals(before, app.all(), "it only looks")
    }

    @Test
    fun itWorksInTheGalleryAndInArabic() {
        app { arabic(dark = true).copy(defaultView = LibraryLayout.Gallery) }.run(start = page) {
            walk(ArabicStrings)
            onAllNodes(hasText(ArabicStrings.copyReport)).onFirst().performScrollTo()
            keepShot("smoothness-ar")
        }
    }

    @Test
    fun aTouchStopsItAndNothingIsKept() {
        app().run(start = page) {
            val s = EnglishStrings
            start(s)
            onAllNodes(hasText(s.tapToStop)).onFirst().performClick()
            frames("back on its page", 5_000) { shown(s.testSmoothnessHint) && !shown(s.tapToStop) }
            mainClock.autoAdvance = true
            settleUi()
            assertTrue(!shown(s.lastTest))
        }
    }

    @Test
    fun theGaugeFloatsOverTheApp() {
        val source = object : FrameSource {
            override val rate = 120f
            override val fastest = 120f
            override val canAskForFastest = true

            override fun listen(onFrame: (Frame) -> Unit): () -> Unit {
                val tick = 1_000_000_000L / 120
                repeat(60) { onFrame(Frame(it * tick, took = if (it % 13 == 0) 11_000_000 else 3_000_000L + it % 5 * 700_000L, budget = tick)) }
                return {}
            }
        }
        AppHarness(frames = { source }, change = { copy(frameMeter = true) }).apply { note("# One\n\nWords") }.run {
            waitUntil("the gauge has counted", 5_000) { onAllNodes(hasText("120", substring = true), useUnmergedTree = true).fetchSemanticsNodes(false).isNotEmpty() }
            keepShot("smoothness-gauge")
        }
    }
}
