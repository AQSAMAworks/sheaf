// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.LibraryLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** The list's view options, held open and chosen from by the finger that opened them. */
@OptIn(ExperimentalTestApi::class)
class HoldMenuTest {
    private fun ComposeUiTest.holdThenSlideTo(s: SheafStrings, line: String) {
        val button = onNodeWithContentDescription(s.viewOptions)
        val from = button.fetchSemanticsNode().boundsInRoot.center
        button.performTouchInput {
            down(center)
            moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
        }
        settleUi()
        val to = onNodeWithText(line).fetchSemanticsNode().boundsInRoot.center
        button.performTouchInput { repeat(8) { moveBy((to - from) / 8f) } }
        settleUi()
        keepShot("hold-menu-${if (s.rightToLeft) "ar" else "en"}")
        button.performTouchInput { up() }
        settleUi()
    }

    @Test
    fun theFingerThatHeldTheMenuOpenChoosesFromIt() {
        for (s in listOf(EnglishStrings, ArabicStrings)) {
            val app = AppHarness { (if (s.rightToLeft) arabic() else this).copy(defaultView = LibraryLayout.List) }
            repeat(4) { app.note("# Note $it\n\nWords") }
            app.run {
                holdThenSlideTo(s, s.layoutGallery)
                assertEquals(LibraryLayout.Gallery, runBlocking { app.settings.settings.first() }.defaultView)
                onNodeWithText(s.layoutGallery).assertDoesNotExist()
            }
        }
    }

    @Test
    fun letGoOnTheButtonTheMenuStays() {
        val s = EnglishStrings
        val app = AppHarness()
        app.note("# Note")
        app.run {
            onNodeWithContentDescription(s.viewOptions).performTouchInput {
                down(center)
                moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
                up()
            }
            settleUi()
            onNodeWithText(s.layoutGallery).assertIsDisplayed()
        }
    }
}
