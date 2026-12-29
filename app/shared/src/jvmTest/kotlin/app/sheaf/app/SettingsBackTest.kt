// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.AppSettings
import app.sheaf.feature.notes.SettingsPage
import app.sheaf.feature.notes.SettingsScreen
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A page of settings under a Back gesture that is taken back, frame by frame. */
@OptIn(ExperimentalTestApi::class)
class SettingsBackTest {
    private val s = EnglishStrings

    /** How far the page is from its place at each frame after the finger lets go of a gesture that got to [reached]. */
    private fun afterCancelling(reached: Float, easesBack: Boolean): List<Float> {
        val away = ArrayList<Float>()
        runDesktopComposeUiTest(400, 850) {
            var progress by mutableFloatStateOf(0f)
            var page by mutableStateOf<SettingsPage?>(SettingsPage.Experiments)
            setContent {
                SheafTheme(strings = s) {
                    SettingsScreen(AppSettings(), {}, {}, false, {}, {}, "1", page, { page = it }, backProgress = { progress })
                }
            }
            waitForIdle()
            val title = { onNodeWithText(s.experimentsIntro).getBoundsInRoot().left.value }
            val rest = title()
            mainClock.autoAdvance = false
            var at = 0f
            while (at < reached) {
                at += .1f
                progress = at
                mainClock.advanceTimeByFrame()
            }
            assertTrue(abs(title() - rest) > 1f, "the page follows the finger")
            // Android brings the progress back to 0 itself before it says the gesture was cancelled; older ones don't.
            while (easesBack && at > .05f) {
                at -= .1f
                progress = at.coerceAtLeast(0f)
                mainClock.advanceTimeByFrame()
            }
            progress = 0f
            repeat(60) {
                mainClock.advanceTimeByFrame()
                away += abs(title() - rest)
            }
            assertEquals(SettingsPage.Experiments, page)
        }
        return away
    }

    private fun assertComesHomeOnce(away: List<Float>) {
        away.zipWithNext().forEachIndexed { i, (before, after) ->
            assertTrue(after <= before + .01f, "the page moved away again at frame ${i + 1}: $away")
        }
        assertEquals(0f, away.last(), .01f)
    }

    @Test
    fun aCancelledGestureBringsThePageBackWithoutAWiggle() = assertComesHomeOnce(afterCancelling(.6f, easesBack = true))

    @Test
    fun aGestureLetGoAtOnceGlidesBack() = assertComesHomeOnce(afterCancelling(.6f, easesBack = false))
}
