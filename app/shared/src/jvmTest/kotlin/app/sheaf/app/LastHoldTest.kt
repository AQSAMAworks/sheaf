// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteView
import app.sheaf.feature.notes.SettingsPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** The Developer page tells a finger that lifted from a touch the system took away. */
@OptIn(ExperimentalTestApi::class)
class LastHoldTest {
    private val s = EnglishStrings
    private val letGo = s.holdEnds[0]
    private val carried = s.holdEnds[1]
    private val stopped = s.holdEnds[7]

    private fun ComposeUiTest.touch(block: TouchInjectionScope.() -> Unit) = onAllNodes(isRoot()).onFirst().performTouchInput(block)

    private fun ComposeUiTest.holdOn(title: String) {
        val at = onAllNodes(hasText(title, substring = true)).onFirst().fetchSemanticsNode().boundsInRoot.center
        touch { down(at) }
        mainClock.advanceTimeBy(600)
        touch { moveBy(Offset(1f, 0f), delayMillis = 600) }
        settleUi()
    }

    /** What the page says of the last hold. */
    private fun assertSaid(words: String, about: String) = AppHarness { copy(developer = true) }.run(start = ShellStart(ShellRoute(detail = DetailKey.Settings, settingsPage = SettingsPage.Developer.name))) {
        onNodeWithText(s.lastHold, substring = true).performScrollTo()
        val said = onAllNodes(hasText(s.lastHold, substring = true)).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }.joinToString()
        assertEquals(true, words in said, "$about: $said")
    }

    @Test
    fun aNoteThatIsCarriedInItsList() {
        for (layout in LibraryLayout.entries) for (moves in listOf(false, true)) for (taken in listOf(false, true)) {
            val app = AppHarness { copy(defaultView = layout) }
            listOf("Ccc", "Bbb", "Aaa").forEach { app.note("# $it\n\nWords about it"); Thread.sleep(2) }
            val about = "$layout, moved $moves, taken $taken"
            app.run {
                holdOn("Aaa")
                if (moves) repeat(12) {
                    touch { moveBy(Offset(0f, 12f), delayMillis = 16) }
                    settleUi()
                }
                touch { if (taken) cancel() else up() }
                settleUi()
                // Taken away, it goes back to where it was.
                if (taken) assertEquals(listOf("Aaa", "Bbb", "Ccc"), runBlocking { app.notes.view(NoteView.All, NoteSort.Manual).first() }.map { it.title }, about)
                if (!moves) onNodeWithText(s.selectedCount(1)).assertExists()
            }
            assertSaid(if (taken) stopped else if (moves) carried else letGo, about)
        }
    }

    /** A pinned card, and the only note of a list, go straight to the platform's drag. */
    @Test
    fun aNoteThatOnlyLeavesItsList() {
        for (pinned in listOf(false, true)) for (taken in listOf(false, true)) {
            val app = AppHarness()
            val note = app.note("# Aaa\n\nWords about it")
            if (pinned) {
                app.note("# Bbb\n\nWords")
                app.note("# Ccc\n\nWords")
                runBlocking { app.notes.setPinned(note, true) }
            }
            app.run {
                holdOn("Aaa")
                touch { if (taken) cancel() else up() }
                settleUi()
                onNodeWithText(s.selectedCount(1)).assertExists()
            }
            assertSaid(if (taken) stopped else letGo, "pinned $pinned, taken $taken")
        }
    }

    /** The row picks the note before its time, and the finger is gone before anything else is heard of it. */
    @Test
    fun aFirmPressLetGoAtOnce() {
        for (alone in listOf(false, true)) {
            val app = AppHarness()
            app.note("# Aaa\n\nWords about it")
            if (!alone) app.note("# Bbb\n\nWords")
            app.run {
                val note = onAllNodes(hasText("Aaa", substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).onFirst()
                mainClock.autoAdvance = false
                val at = note.fetchSemanticsNode().boundsInRoot.center
                // It takes the test itself this long to be a hold that is told of.
                touch { down(at) }
                Thread.sleep(250)
                note.performSemanticsAction(SemanticsActions.OnLongClick)
                touch { up() }
                mainClock.autoAdvance = true
                settleUi()
                onNodeWithText(s.selectedCount(1)).assertExists()
            }
            assertSaid(letGo, "alone $alone")
        }
    }
}
