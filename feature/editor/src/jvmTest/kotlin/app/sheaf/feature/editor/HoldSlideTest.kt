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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration

/** Hold, slide, let go: the toolbar over the keyboard and the menus in the note, by one finger that is never lifted. */
@OptIn(ExperimentalTestApi::class)
class HoldSlideTest {
    private val strings = EnglishStrings

    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-slide").toString()),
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

    private var asked = 0

    private fun screen(markdown: String, focus: String, act: ComposeUiTest.(NoteId) -> Unit) {
        val id = runBlocking { notes.importMarkdown(markdown) }
        val media = NoteMedia(choosePictures = { _, _ -> asked++ }, photograph = { _, _ -> asked += 10 })
        runDesktopComposeUiTest(width = 390, height = 800) {
            setContent {
                CompositionLocalProvider(LocalHapticFeedback provides hand) {
                    SheafTheme(strings = strings) { NoteEditorScreen(notes, id, media = media, onBack = {}, onOpenNote = {}) }
                }
            }
            settleUi()
            onNode(hasText(focus) and hasSetTextAction()).requestFocus()
            settleUi()
            act(id)
        }
    }

    private fun blocks(id: NoteId) = runBlocking { notes.open(id) }.content.value.blocks

    private fun ComposeUiTest.middle(label: String) = onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot.center

    /** From the middle of [from], held or not, to the middle of each of [through], without letting go. */
    private fun ComposeUiTest.slide(from: String, vararg through: String, held: Boolean = true) {
        val start = middle(from)
        onNodeWithContentDescription(from).performTouchInput {
            down(center)
            // The clock runs only up to the next event.
            if (held) moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
        }
        waitForIdle()
        var at = start
        for (label in through) {
            // Ticks closer together than a hand can move are left out, by the real clock (GatedHaptics).
            Thread.sleep(40)
            val to = middle(label)
            onNodeWithContentDescription(from).performTouchInput { repeat(6) { moveBy((to - at) / 6f) } }
            at = to
            waitForIdle()
        }
    }

    private fun ComposeUiTest.lift(from: String) {
        onNodeWithContentDescription(from).performTouchInput { up() }
        settleUi()
    }

    @Test
    fun aHeldFingerSlidesAlongTheToolbarAndChoosesByLettingGo() = screen("Milk\n", "Milk") { id ->
        slide(strings.checklist, strings.bulletedList, strings.numberedList)
        assertEquals(listOf(HapticFeedbackType.LongPress, HapticFeedbackType.SegmentFrequentTick, HapticFeedbackType.SegmentFrequentTick), felt)
        onNodeWithTag("slide:label").assertIsDisplayed()
        assertEquals(BlockKind.Paragraph, blocks(id).first().kind)
        lift(strings.checklist)
        assertEquals(BlockKind.Numbered(), blocks(id).first().kind)
        assertEquals(HapticFeedbackType.Confirm, felt.last())
        onNodeWithTag("slide:label").assertDoesNotExist()
    }

    @Test
    fun aFingerThatSetsOffAlongTheToolbarSlidesToo() = screen("Milk\n", "Milk") { id ->
        slide(strings.checklist, strings.bulletedList, held = false)
        lift(strings.checklist)
        assertEquals(BlockKind.Bullet, blocks(id).first().kind)
    }

    @Test
    fun lettingGoOffTheToolbarChoosesNothing() = screen("Milk\n", "Milk") { id ->
        slide(strings.checklist, strings.numberedList)
        onNodeWithContentDescription(strings.checklist).performTouchInput { moveBy(Offset(0f, -200f)) }
        lift(strings.checklist)
        assertEquals(BlockKind.Paragraph, blocks(id).first().kind)
    }

    @Test
    fun aTapIsStillATap() = screen("Milk\n", "Milk") { id ->
        onNodeWithContentDescription(strings.bulletedList).performClick()
        settleUi()
        assertEquals(BlockKind.Bullet, blocks(id).first().kind)
        assertEquals(emptyList(), felt)
    }

    @Test
    fun restingOnAttachOpensItsMenuUnderTheSameFinger() = screen("Milk\n", "Milk") {
        slide(strings.attach)
        val to = onNodeWithText(strings.takePicture).fetchSemanticsNode().boundsInRoot.center
        val from = middle(strings.attach)
        onNodeWithContentDescription(strings.attach).performTouchInput { repeat(6) { moveBy((to - from) / 6f) } }
        assertEquals(0, asked)
        lift(strings.attach)
        assertEquals(10, asked)
        onNodeWithText(strings.takePicture).assertDoesNotExist()
    }

    @Test
    fun aMenuHeldOpenAndLetGoOfStaysForATap() = screen("Milk\n", "Milk") {
        slide(strings.attach)
        lift(strings.attach)
        onNodeWithText(strings.choosePictures).performClick()
        settleUi()
        assertEquals(1, asked)
    }

    @Test
    fun aNumberIsChangedByATapOnIt() = screen("1. Milk\n2. Bread\n\nand\n\n1. Tea\n2. Salt\n", "Milk") { id ->
        fun numbers() = listNumbers(blocks(id)).values.sorted()
        assertEquals(listOf(1, 1, 2, 2), numbers())
        onAllNodesWithContentDescription(strings.lineNumber(1))[1].performClick()
        settleUi()
        onNodeWithText(strings.countOn(3)).performClick()
        settleUi()
        assertEquals(listOf(1, 2, 3, 4), numbers())
        onNodeWithContentDescription(strings.lineNumber(3)).performClick()
        settleUi()
        onNodeWithText(strings.changeNumber).performClick()
        settleUi()
        onNode(hasText("3") and hasSetTextAction()).performTextReplacement("٧")
        onNodeWithText(strings.done).performClick()
        settleUi()
        assertEquals(listOf(1, 2, 7, 8), numbers())
    }
}
