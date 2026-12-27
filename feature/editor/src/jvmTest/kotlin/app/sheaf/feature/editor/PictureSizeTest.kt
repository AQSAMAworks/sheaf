// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.EnglishStrings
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

    private fun screen(id: NoteId, act: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 390, height = 844) {
        setContent { SheafTheme(strings = s) { NoteEditorScreen(notes, id, onBack = {}, settings = AppSettings()) } }
        settleUi()
        act()
    }

    private fun kinds(id: NoteId) = runBlocking { notes.open(id).let { session -> session.content.value.blocks.map { it.kind }.also { session.close() } } }
    private fun picture(id: NoteId) = kinds(id).filterIsInstance<BlockKind.Image>().first()

    private fun ComposeUiTest.place(n: Int = 0) = onAllNodesWithContentDescription(s.picture).fetchSemanticsNodes()[n].boundsInRoot

    private fun ComposeUiTest.sizing() {
        onAllNodesWithContentDescription(s.picture).onFirst().performTouchInput {
            down(center)
            moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
            up()
        }
        settleUi()
        onNodeWithText(s.pictureSize).performClick()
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
}
