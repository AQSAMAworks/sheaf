// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.PictureSide
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** A picture is made larger and smaller, and put on either side of the page, on a phone's screen. */
@OptIn(ExperimentalTestApi::class)
class PictureSizeTest {
    private val s = EnglishStrings
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-picture-size").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )

    private fun note(pictures: Int = 1): NoteId = runBlocking {
        val shown = (1..pictures).map { "![](sheaf:${notes.putAttachment(landscape(it, if (pictures == 1) 600 else 400, 400), "image/jpeg")})" }.joinToString("\n\n")
        notes.importMarkdown("# Trip\n\nHere\n\n$shown\n\nThere\n\nAnd back\n")
    }

    private fun screen(id: NoteId, strings: SheafStrings = s, act: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 390, height = 844) {
        setContent { SheafTheme(strings = strings) { NoteEditorScreen(notes, id, onBack = {}, settings = AppSettings()) } }
        settleUi()
        act()
    }

    private fun kinds(id: NoteId) = runBlocking { notes.open(id).let { session -> session.content.value.blocks.map { it.kind }.also { session.close() } } }
    private fun picture(id: NoteId) = kinds(id).filterIsInstance<BlockKind.Image>().first()

    private fun ComposeUiTest.place(n: Int = 0, strings: SheafStrings = s) = onAllNodesWithContentDescription(strings.picture).fetchSemanticsNodes()[n].boundsInRoot

    private fun ComposeUiTest.sizing() {
        onAllNodesWithContentDescription(s.picture).onFirst().performTouchInput {
            down(center)
            moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
            up()
        }
        settleUi()
        onNodeWithText(s.pictureSize).performTouchInput { click() }
        settleUi()
    }

    @Test
    fun theBarSetsItsWidthAndItsSide() {
        val id = note()
        screen(id) {
            sizing()
            onNodeWithContentDescription(s.pictureWidth(50)).performClick()
            settleUi()
            assertEquals(50, picture(id).width)
            val middle = place()
            assertEquals(195f, middle.center.x, 2f)
            onNodeWithContentDescription(s.pictureLeft).performClick()
            settleUi()
            assertEquals(PictureSide.Left, picture(id).side)
            assertTrue(place().left < middle.left - 60)
            onNodeWithContentDescription(s.pictureRight).performClick()
            settleUi()
            assertTrue(place().right > middle.right + 60)
            assertEquals(middle.width, place().width, 1f)
            onNodeWithContentDescription(s.done).performClick()
            settleUi()
            onNodeWithContentDescription(s.pictureRight).assertDoesNotExist()
            assertEquals(BlockKind.Image(picture(id).attachment, 50, PictureSide.Right), picture(id))
        }
    }

    @Test
    fun aCornerIsPulledInOneStepToUndo() {
        val id = note()
        screen(id) {
            sizing()
            val before = place()
            onRoot().performTouchInput {
                down(before.bottomRight + Offset(-4f, -4f))
                repeat(10) { moveBy(Offset(-9f, -6f), delayMillis = 20) }
                up()
            }
            settleUi()
            // In the middle of the page both sides come in.
            assertEquals(195f, place().center.x, 2f)
            assertTrue(picture(id).width in 40..60, "${picture(id)}")
            onNodeWithContentDescription(s.done).performClick()
            settleUi()
            onNodeWithContentDescription(s.undo).performClick()
            settleUi()
            assertEquals(0, picture(id).width)
            assertEquals(before.width, place().width, 1f)
        }
    }

    @Test
    fun twoFingersChangeItsSize() {
        val id = note()
        screen(id) {
            val before = place()
            onRoot().performTouchInput {
                down(0, before.center - Offset(100f, 0f))
                down(1, before.center + Offset(100f, 0f))
                repeat(10) {
                    updatePointerBy(0, Offset(5f, 0f))
                    updatePointerBy(1, Offset(-5f, 0f))
                    move(20)
                }
                up(0)
                up(1)
            }
            settleUi()
            assertEquals(50, picture(id).width)
            assertEquals(before.width / 2, place().width, 4f)
        }
    }

    @Test
    fun carriedToAnotherLineItStandsOnTheSideItIsLetGoOn() {
        val id = note()
        screen(id) {
            sizing()
            onNodeWithContentDescription(s.pictureWidth(33)).performClick()
            settleUi()
            onNodeWithContentDescription(s.done).performClick()
            settleUi()
            val from = place().center
            onRoot().performTouchInput {
                down(from)
                moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
                for (i in 1..10) moveTo(from + Offset(14f * i, 0f), delayMillis = 30)
                up()
            }
            settleUi()
            assertEquals(PictureSide.Right, picture(id).side)
            assertEquals(33, picture(id).width)
        }
    }

    @Test
    fun oneOfARowStandsAloneOnceItHasASizeAndGoesBackWithoutIt() {
        val id = note(2)
        screen(id) {
            assertEquals(place(0).top, place(1).top)
            sizing()
            onNodeWithContentDescription(s.pictureWidth(50)).performClick()
            settleUi()
            assertTrue(place(1).top > place(0).bottom)
            onNodeWithContentDescription(s.done).performClick()
            settleUi()
            onAllNodesWithContentDescription(s.picture).onFirst().performTouchInput {
                down(center)
                moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
                up()
            }
            settleUi()
            onNodeWithText(s.pictureSizeAuto).performClick()
            settleUi()
            assertEquals(place(0).top, place(1).top)
        }
    }

    /** A note with a picture [width] hundredths wide on its left, and [lines] nested under it. */
    private fun placed(width: Int, side: PictureSide, vararg lines: String): NoteId = note().also { id ->
        runBlocking {
            val session = notes.open(id)
            session.edit {
                val picture = blocks().first { it.kind is BlockKind.Image }
                setKind(picture.id, (picture.kind as BlockKind.Image).copy(width = width, side = side))
                lines.forEachIndexed { i, line -> insertText(insertBlock(picture.id, i, BlockKind.Paragraph), 0, line) }
            }
            session.flush()
            session.close()
        }
    }

    private fun lines(id: NoteId) = runBlocking { notes.open(id).let { session -> session.content.value.blocks.filter { it.parent != null }.map { it.text }.also { session.close() } } }

    /** Holds the picture and goes sideways by [step] ten times, with what [each] sees, and lets go unless told not to. */
    private fun ComposeUiTest.slide(step: Float, each: (Int) -> Unit = {}) {
        val from = place().center
        onRoot().performTouchInput {
            down(from)
            moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
        }
        mainClock.advanceTimeBy(100)
        settleUi()
        // Past the least a finger moves before it counts.
        onRoot().performTouchInput { moveTo(from + Offset(if (step > 0) 20f else -20f, 0f), delayMillis = 16) }
        settleUi()
        for (i in 1..10) {
            onRoot().performTouchInput { moveTo(from + Offset(step * i, 0f), delayMillis = 16) }
            settleUi()
            each(i)
        }
        onRoot().performTouchInput { up() }
        settleUi()
    }

    /** Lines with nothing on them keep a picture nowhere: it goes with the finger, stays where it is let go, and they stay too. */
    @Test
    fun nextToEmptyLinesAPictureStandsAnywhere() {
        val id = placed(33, PictureSide.Left, "", "")
        screen(id) {
            val before = place()
            slide(9f) { i -> assertEquals(before.left + 9f * i, place().left, 16f, "after $i") }
            val stands = place().left
            assertTrue(stands in before.left + 75f..before.left + 105f, "$stands")
            assertEquals(listOf("", ""), lines(id))
            sizing()
            onNodeWithContentDescription(s.pictureCenter).performClick()
            settleUi()
            assertEquals(PictureSide.Center, picture(id).side)
            assertEquals(195f, place().center.x, 2f)
            assertEquals(listOf("", ""), lines(id))
        }
    }

    /** What is written next to a picture, or taken away again, moves it nowhere: from the first letter to the last, at any side. */
    @Test
    fun writingNextToAPictureNeverMovesIt() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) for (width in listOf(0, 33, 45)) for (at in listOf(0, 30, 50, 70, 100)) {
            val id = placed(width, PictureSide(at), "")
            screen(id, strings) {
                val which = "$width% wide at $at, ${strings.language}"
                val before = place(strings = strings)
                onNodeWithText(strings.writeHere, useUnmergedTree = true).performClick()
                settleUi()
                for (typed in listOf("a", "nd then a good deal more of it")) {
                    onNode(isFocused()).performTextInput(typed)
                    settleUi()
                    assertEquals(before, place(strings = strings), "after \"$typed\", $which")
                }
                val words = onNodeWithText("and then a good deal more of it").fetchSemanticsNode().boundsInRoot
                assertTrue(words.left >= before.right || words.right <= before.left || words.top >= before.bottom, "$words next to $before, $which")
                assertTrue(words.width >= 100f, "$words has room, $which")
                onNode(isFocused()).performTextClearance()
                settleUi()
                assertEquals(before, place(strings = strings), "with its words gone, $which")
                assertEquals(PictureSide(at), picture(id).side)
            }
        }
    }

    /** Next to words it goes with the finger and stays where it is let go; where they would have no room they go on under it. */
    @Test
    fun nextToWordsAPictureStandsWhereItIsLetGo() {
        val id = placed(33, PictureSide.Left, "What it shows")
        screen(id) {
            fun words() = onNodeWithText("What it shows").fetchSemanticsNode().boundsInRoot
            val before = place()
            slide(9f) { i ->
                assertEquals(before.left + 9f * i, place().left, 16f, "after $i")
                assertEquals(PictureSide.Left, picture(id).side)
            }
            assertTrue(place().left in before.left + 75f..before.left + 105f, "${place()}")
            assertTrue(words().left >= place().right)
            slide(17f)
            assertEquals(PictureSide.Right, picture(id).side)
            assertEquals(390f - before.left, place().right, 1f)
            assertTrue(words().right <= place().left)
            onNodeWithContentDescription(s.undo).performClick()
            settleUi()
            assertTrue(place().left in before.left + 75f..before.left + 105f, "${place()}")
            sizing()
            onNodeWithContentDescription(s.pictureWidth(100)).assertDoesNotExist()
            onNodeWithContentDescription(s.pictureCenter).performClick()
            settleUi()
            assertEquals(PictureSide.Center, picture(id).side)
            assertEquals(195f, place().center.x, 2f)
            assertTrue(words().top >= place().bottom, "${words()} under ${place()}")
        }
    }

    /** One that was never put anywhere stands where reading starts when lines are next to it, and can still be put in the middle. */
    @Test
    fun oneThatWasNeverPutAnywhereCanStillStandInTheMiddle() {
        for (words in listOf("", "What it shows")) {
            val id = placed(0, PictureSide.Center, words)
            screen(id) {
                val before = place()
                assertTrue(before.center.x < 150f, "$before")
                sizing()
                assertEquals(before.left, place().left, 1f, "asking for its size moves it nowhere")
                onNodeWithContentDescription(s.pictureCenter).performClick()
                settleUi()
                assertEquals(195f, place().center.x, 2f)
            }
            val other = placed(0, PictureSide.Center, words)
            screen(other) {
                val from = place()
                slide((195f - from.center.x) / 10)
                assertEquals(PictureSide.Center, picture(other).side)
                assertEquals(195f, place().center.x, 3f)
            }
        }
    }

    /** Carried up over another line, it lands where the line showed it would, with empty lines or words beside it. */
    @Test
    fun carriedItLandsWhereTheLineShowed() {
        for (words in listOf("", "Said")) {
            val id = placed(33, PictureSide.Left, words)
            screen(id) {
                val from = place().center
                val line = onNodeWithText("Here").fetchSemanticsNode().boundsInRoot
                onRoot().performTouchInput {
                    down(from)
                    moveBy(Offset(0f, 1f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
                    for (i in 1..10) moveTo(from + (Offset(203f, line.top + 4f) - from) * (i / 10f), delayMillis = 30)
                }
                settleUi()
                onRoot().performTouchInput { up() }
                settleUi()
                assertEquals(PictureSide.Center, picture(id).side, "with \"$words\" beside it")
                assertTrue(place().top < onNodeWithText("Here").fetchSemanticsNode().boundsInRoot.top)
                assertEquals(195f, place().center.x, 2f)
            }
        }
    }

    /** The line round a small picture is the picture's own, and what opens its options lies beside it. */
    @Test
    fun aSmallPictureIsNotHidden() {
        val id = placed(15, PictureSide.Left)
        screen(id) {
            val picture = place()
            assertTrue(picture.width < 70f)
            assertTrue(onNodeWithContentDescription(s.pictureOptions).fetchSemanticsNode().boundsInRoot.left >= picture.right - 1f)
            onNodeWithContentDescription(s.pictureOptions).performClick()
            settleUi()
            onNodeWithText(s.pictureSize).performClick()
            settleUi()
            assertEquals(picture.width, place().width, .5f)
            assertTrue(onNodeWithText(s.percent(15)).fetchSemanticsNode().boundsInRoot.bottom <= place().top)
        }
    }
}
