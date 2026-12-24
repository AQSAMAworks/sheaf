// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.ThemeMode
import app.sheaf.feature.notes.SettingsPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A sheet with more to show than fits comes up half-way, and a pull on it takes it to the top. */
@OptIn(ExperimentalTestApi::class)
class TallSheetTest {
    private val s = EnglishStrings

    @Test
    fun theFontsPullUpToTheTop() = pullsUp(ShellStart(route = ShellRoute(detail = DetailKey.Settings, settingsPage = SettingsPage.Appearance.name)), "fonts", s.arabicFont) {
        onAllNodes(hasText(s.arabicFont)).onFirst().performScrollTo().performClick()
    }

    private fun withNote() = AppHarness(change = { copy(theme = ThemeMode.Light) }).apply { note("# Bread\n\nFlour and water") }

    private val AppHarness.inNote get() = ShellStart(route = ShellRoute().open(all().first().id))

    @Test
    fun theEmojiPullUpToTheTop() = withNote().let { app ->
        pullsUp(app.inNote, "emoji", s.emoji, app) { onAllNodes(hasContentDescription(s.addEmoji)).onFirst().performClick() }
    }

    /** It has nothing more to show, so it opens whole instead of promising more. */
    @Test
    fun aNotesLookOpensAsTallAsItIs() = withNote().let { app ->
        app.run(start = app.inNote) {
            onAllNodes(hasContentDescription(s.noteLook)).onFirst().performClick()
            settleUi()
            keepShot("tall-look")
            fun top() = onAllNodes(hasText(s.lookColor)).onLast().fetchSemanticsNode().boundsInRoot.top
            val before = top()
            onAllNodes(hasText(s.paperGrid)).onLast().assertIsDisplayed()
            onAllNodes(isRoot()).onLast().performTouchInput { swipe(Offset(centerX, bottom - 60f), Offset(centerX, bottom - 560f), durationMillis = 300) }
            settleUi()
            assertEquals(before, top(), 1f)
        }
    }

    private fun pullsUp(start: ShellStart, name: String, title: String, app: AppHarness = AppHarness(change = { copy(theme = ThemeMode.Light) }), open: ComposeUiTest.() -> Unit) = app.run(start = start) {
        open()
        settleUi()
        fun top() = onAllNodes(hasText(title)).onLast().fetchSemanticsNode().boundsInRoot.top
        val half = top()
        keepShot("tall-$name-half")
        // A finger on what the sheet holds, pulling up.
        onAllNodes(isRoot()).onLast().performTouchInput { swipe(Offset(centerX, bottom - 60f), Offset(centerX, bottom - 560f), durationMillis = 300) }
        settleUi()
        keepShot("tall-$name-full")
        assertTrue(top() < half - 200, "it rose from $half to ${top()}")
        assertTrue(top() < 160, "to the top, not ${top()}")
    }
}
