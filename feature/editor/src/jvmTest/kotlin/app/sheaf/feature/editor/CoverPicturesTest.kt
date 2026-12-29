// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.CoverLook
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** The pictures a note opens with. */
@OptIn(ExperimentalTestApi::class)
class CoverPicturesTest {
    private val s = EnglishStrings
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-covers").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )

    private fun put(i: Int, w: Int, h: Int) = runBlocking { notes.putAttachment(landscape(i % 5, w, h + i), "image/jpeg") }

    private fun note(covers: List<String> = emptyList(), look: CoverLook? = null): NoteId = runBlocking {
        val id = notes.importMarkdown("# Trip\n\nHere\n\nThere\n")
        val session = notes.open(id)
        session.edit { setDetails(NoteDetails(covers = covers, coverLook = look?.name)) }
        session.close()
        id
    }

    private fun details(id: NoteId) = runBlocking { notes.open(id).let { session -> session.content.value.details.also { session.close() } } }

    private fun screen(id: NoteId, media: NoteMedia = NoteMedia.None, act: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 390, height = 844) {
        setContent { SheafTheme(strings = s) { NoteEditorScreen(notes, id, onBack = {}, media = media, settings = AppSettings()) } }
        settleUi()
        act()
    }

    private fun ComposeUiTest.cover(at: Int, of: Int) = onNodeWithContentDescription(s.coverPicture(at, of)).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.hold(at: Int, of: Int) {
        onNodeWithContentDescription(s.coverPicture(at, of)).performTouchInput {
            down(center)
            moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
            up()
        }
        settleUi()
    }

    @Test
    fun oneTakesItsOwnShapeAndSeveralStandAsSquaresBesideTheFirst() {
        for (shape in listOf(.4f, .6f, .75f, 1f, 1.33f, 1.5f, 1.78f, 3f)) for (width in listOf(280f, 358f, 720f)) for (count in 1..6) {
            val most = 420f
            val tiles = coverTiles(listOf(shape) + List(count - 1) { 1.5f }, width, most)
            val name = "$count of $shape in $width: $tiles"
            assertEquals(minOf(count, CoverSquares + 1), tiles.size, name)
            val first = tiles.first()
            assertTrue(first.height <= most + .01f, name)
            assertTrue(tiles.all { it.width > 0f && it.height > 0f && it.x >= 0f && it.x + it.width <= width + .01f }, name)
            for (small in tiles.drop(1)) {
                assertTrue(small.width * small.height < first.width * first.height, name)
                assertTrue(small.height / small.width in .99f..1.65f, name)
            }
            tiles.drop(1).lastOrNull()?.let { assertEquals(first.height, it.y + it.height, .01f, name) }
        }
        // What fits is not cut.
        assertEquals(1.5f, coverTiles(listOf(1.5f), 358f, 420f).single().let { it.width / it.height }, .01f)
        assertEquals(1.5f, coverTiles(listOf(1.5f, 1f, 1f), 358f, 420f).first().let { it.width / it.height }, .01f)
    }

    @Test
    fun aCoverIsChosenUnderTheTitleAndStandsOverIt() {
        val id = note()
        val pictures = NoteMedia(choosePictures = { _, take -> repeat(3) { take(landscape(it, 600, 400), "image/jpeg") } })
        screen(id, pictures) {
            onNodeWithContentDescription(s.addCover).performClick()
            settleUi()
            assertEquals(3, details(id).covers.size)
            val first = cover(1, 3)
            val title = onNode(hasText("Trip")).fetchSemanticsNode().boundsInRoot
            assertTrue(first.bottom < title.top)
            assertTrue(cover(2, 3).left > first.right && cover(2, 3).width < first.width)
            onNodeWithContentDescription(s.addCover).assertDoesNotExist()
        }
    }

    @Test
    fun aHoldMakesASmallOneTheLargeAndTakesOneOff() {
        val covers = List(3) { put(it, 600, 400) }
        val id = note(covers)
        screen(id) {
            hold(3, 3)
            onNodeWithText(s.coverFirst).performClick()
            settleUi()
            assertEquals(listOf(covers[2], covers[0], covers[1]), details(id).covers)
            hold(1, 3)
            onNodeWithText(s.removeFromCover).performClick()
            settleUi()
            assertEquals(listOf(covers[0], covers[1]), details(id).covers)
        }
    }

    @Test
    fun turnedLikePagesEachIsWholeAndTheCoverTakesItsHeight() {
        val covers = listOf(put(0, 600, 400), put(1, 400, 400))
        val id = note(covers)
        screen(id) {
            hold(1, 2)
            onNodeWithText(s.coverPages).performClick()
            settleUi()
            assertEquals(CoverLook.Pages.name, details(id).coverLook)
            val first = cover(1, 2)
            assertEquals(1.5f, first.width / first.height, .02f)
            val title = { onNode(hasText("Trip")).fetchSemanticsNode().boundsInRoot.top }
            val before = title()
            // The next one shows at the edge.
            assertTrue(cover(2, 2).left < 390f)
            onRoot().performTouchInput {
                down(first.center)
                repeat(10) { moveBy(Offset(-25f, 0f), delayMillis = 16) }
                up()
            }
            settleUi()
            assertEquals(1f, cover(2, 2).let { it.width / it.height }, .02f)
            assertEquals(cover(2, 2).height - first.height, title() - before, 2f)
        }
    }

    @Test
    fun aTapOpensItAndItIsTakenOffThere() {
        val covers = List(2) { put(it, 600, 400) }
        val id = note(covers)
        screen(id) {
            onNodeWithContentDescription(s.coverPicture(2, 2)).performClick()
            settleUi()
            onNodeWithText(s.pictureNumber(2, 2)).assertExists()
            onNodeWithContentDescription(s.deletePicture).performClick()
            settleUi()
            assertEquals(listOf(covers[0]), details(id).covers)
            assertNull(details(id).coverLook)
        }
    }

    @Test
    fun itIsPrintedAboveTheTitle() = runBlocking {
        val covers = List(3) { put(it, 600, 400) }
        val sizes = suspend { c: List<String> ->
            var bytes = ByteArray(0)
            runDesktopComposeUiTest(width = 10, height = 10) {
                setContent { }
                val fonts = androidx.compose.ui.text.font.createFontFamilyResolver()
                bytes = runBlocking { exportNote("Trip", emptyList(), null, s, ExportFormat.Image, fonts, Paper.A4, notes::attachmentPath, covers = c).bytes }
            }
            org.jetbrains.skia.Image.makeFromEncoded(bytes)
        }
        val plain = sizes(emptyList())
        val covered = sizes(covers)
        assertEquals(plain.width, covered.width)
        assertTrue(covered.height - plain.height > covered.width * .8f, "${plain.height} ${covered.height}")
        assertTrue(abs(plain.width - covered.width) < 1)
    }
}
