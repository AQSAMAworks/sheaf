// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration

/** The line's handle on a phone, by touch: a tap opens its menu, a drag moves the line, and a checkbox beside it is left alone. */
@OptIn(ExperimentalTestApi::class)
class HandleTest {
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-handle").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )

    private val felt = ArrayList<HapticFeedbackType>()

    private val hand = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }

    private fun screen(strings: SheafStrings, act: ComposeUiTest.(NoteId) -> Unit) {
        val id = runBlocking { notes.importMarkdown("- [ ] Milk\n- [ ] Bread\n- [ ] Tea\n") }
        runDesktopComposeUiTest(width = 390, height = 800) {
            setContent {
                CompositionLocalProvider(LocalHapticFeedback provides hand) {
                    SheafTheme(strings = strings) { NoteEditorScreen(notes, id, onBack = {}, onOpenNote = {}) }
                }
            }
            settle()
            onNode(hasText("Milk") and hasSetTextAction()).requestFocus()
            settle()
            act(id)
        }
    }

    private fun ComposeUiTest.settle() = settleUi()

    private fun todos(id: NoteId) = runBlocking { notes.open(id) }.content.value.blocks.filter { it.kind is BlockKind.Todo }

    @Test
    fun aTapOffersToDuplicateTheLine() = screen(EnglishStrings) { id ->
        onNodeWithContentDescription(EnglishStrings.dragToMove).performClick()
        settle()
        onNodeWithText(EnglishStrings.duplicateLine).performClick()
        settle()
        assertEquals(listOf("Milk", "Milk", "Bread", "Tea"), todos(id).map { it.text })
    }

    @Test
    fun aDragMovesTheLine() = screen(EnglishStrings) { id ->
        val row = onNode(hasText("Tea") and hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        onNodeWithContentDescription(EnglishStrings.dragToMove).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, (row.bottom + 20f) / 10f - 10f)) }
            up()
        }
        settle()
        assertEquals("Milk", todos(id).last().text)
    }

    @Test
    fun aSwipeFromTheEdgeOnItsWayBackIsNeitherFeltNorADrag() = screen(EnglishStrings) { id ->
        val tea = onNode(hasText("Tea") and hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        onNodeWithContentDescription(EnglishStrings.dragToMove).performTouchInput {
            down(center)
            // Sideways into the page, as Back goes, and only then down past the other lines.
            repeat(10) { moveBy(Offset(-14f, 1f)) }
            repeat(10) { moveBy(Offset(0f, tea.bottom / 10f)) }
            up()
        }
        settle()
        assertEquals(emptyList(), felt)
        assertEquals(listOf("Milk", "Bread", "Tea"), todos(id).map { it.text })
    }

    @Test
    fun aDragIsFeltAsItLiftsAndAsItLands() = screen(EnglishStrings) {
        onNodeWithContentDescription(EnglishStrings.dragToMove).performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(0f, 14f)) }
            up()
        }
        settle()
        assertEquals(HapticFeedbackType.GestureThresholdActivate, felt.first())
        assertEquals(HapticFeedbackType.GestureEnd, felt.last())
        // Never two at once: that is what a buzz is.
        assertEquals(1, felt.count { it == HapticFeedbackType.GestureThresholdActivate })
    }

    @Test
    fun anEnglishLinesCheckboxInArabicKeepsItsWholeWidth() = screen(ArabicStrings) { id ->
        // The box is 20dp wide in the middle of its 48dp of touch: its very edge, beside the handle, still ticks it.
        onAllNodes(isToggleable() and hasContentDescription("Milk", substring = true)).onFirst().performTouchInput { click(Offset(centerX - 9f, centerY)) }
        settle()
        assertEquals(true, (todos(id).first { it.text == "Milk" }.kind as BlockKind.Todo).checked)
    }
}
