// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.CaptionLook
import app.sheaf.core.model.CaptionPlace
import app.sheaf.core.model.CaptionStyle
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.PictureLayout
import app.sheaf.core.model.PictureSide
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** Where pictures lie, what is written beside and on them, and that the ways to it show themselves. */
@OptIn(ExperimentalTestApi::class)
class PicturePlacesTest {
    private val s = EnglishStrings
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-picture-places").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )

    private fun put(n: Int, width: Int, height: Int): String = runBlocking { notes.putAttachment(landscape(n, width, height), "image/jpeg") }

    private fun note(vararg shapes: Pair<Int, Int>, before: String = "Here", after: String = "There"): NoteId = runBlocking {
        val shown = shapes.mapIndexed { i, (w, h) -> "![](sheaf:${put(i + 1, w, h)})" }.joinToString("\n\n")
        notes.importMarkdown("# Trip\n\n$before\n\n$shown\n\n$after\n")
    }

    /** Changes the pictures of [id] before it is opened. */
    private fun change(id: NoteId, to: (Int, BlockKind.Image) -> BlockKind.Image) = runBlocking {
        val session = notes.open(id)
        session.edit { blocks().filter { it.kind is BlockKind.Image }.forEachIndexed { i, block -> setKind(block.id, to(i, block.kind as BlockKind.Image)) } }
        session.close()
    }

    private fun screen(id: NoteId, strings: SheafStrings = s, dark: Boolean = false, act: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 780, height = 1688) {
        setContent { CompositionLocalProvider(LocalDensity provides Density(2f)) { SheafTheme(darkTheme = dark, strings = strings) { NoteEditorScreen(notes, id, onBack = {}, settings = AppSettings()) } } }
        settleUi()
        act()
    }

    private fun ComposeUiTest.shot(name: String) {
        val only = System.getProperty("sheaf.shots") ?: return
        if (only !in name) return
        val file = File("build/hillclimb/$name.png").also { it.parentFile.mkdirs() }
        ImageIO.write((this as DesktopComposeUiTest).captureToImage().toAwtImage(), "png", file)
    }

    private fun blocks(id: NoteId): List<Block> = runBlocking { notes.open(id).let { session -> session.content.value.blocks.also { session.close() } } }
    private fun pictures(id: NoteId) = blocks(id).filter { it.kind is BlockKind.Image }
    private fun kind(id: NoteId) = pictures(id).first().kind as BlockKind.Image
    private fun ComposeUiTest.place(n: Int = 0) = onAllNodesWithContentDescription(s.picture).fetchSemanticsNodes()[n].boundsInRoot

    @Test
    fun wordsAreWrittenNextToAPicture() {
        val id = note(300 to 520)
        screen(id) {
            onNodeWithContentDescription(s.pictureOptions).performClick()
            settleUi()
            shot("pictures-menu")
            onNodeWithText(s.writeBeside).performClick()
            settleUi()
            onNode(isFocused()).performTextInput("What it shows")
            settleUi()
            val picture = place()
            val words = onNodeWithText("What it shows").fetchSemanticsNode().boundsInRoot
            assertTrue(words.left >= picture.right, "$words beside $picture")
            assertTrue(words.top < picture.center.y)
            onNode(isFocused()).performTextInput("\nAnd a second line that is long enough to need two lines")
            settleUi()
            assertEquals(listOf(null, null, "beside", "beside", null), blocks(id).map { b -> b.parent?.let { "beside" } })
            shot("pictures-beside")
            // An empty line at the end is the way out.
            onNode(isFocused()).performTextInput("\n")
            settleUi()
            onNode(isFocused()).performTextInput("\n")
            settleUi()
            onNode(isFocused()).performTextInput("Under it")
            settleUi()
            val under = blocks(id).single { it.text == "Under it" }
            assertEquals(null, under.parent)
            assertTrue(onNodeWithText("Under it").fetchSemanticsNode().boundsInRoot.top >= place().bottom)
        }
    }

    @Test
    fun theRoomNextToASmallPictureAsksToBeWrittenIn() {
        val id = note(300 to 520)
        change(id) { _, kind -> kind.copy(width = 40) }
        screen(id) {
            shot("pictures-room")
            // On its left: the picture goes to the right.
            onAllNodesWithContentDescription(s.writeBeside).onFirst().performClick()
            settleUi()
            assertEquals(PictureSide.Right, kind(id).side)
            onNode(isFocused()).performTextInput("On the left")
            settleUi()
            assertTrue(onNodeWithText("On the left").fetchSemanticsNode().boundsInRoot.right <= place().left)
        }
    }

    private fun ComposeUiTest.hold(from: Offset, to: Offset, lift: Boolean = true) {
        onRoot().performTouchInput {
            down(from)
            moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
            for (i in 1..12) moveTo(from + (to - from) * (i / 12f), delayMillis = 25)
            if (lift) up()
        }
        settleUi()
    }

    @Test
    fun aHeldPictureSlidesAcrossThePage() {
        val id = note(400 to 400)
        change(id) { _, kind -> kind.copy(width = 40) }
        screen(id) {
            val from = place().center
            hold(from, from + Offset(90f, 6f), lift = false)
            shot("pictures-slide")
            val between = place()
            assertEquals(from.x + 90, between.center.x, 12f, "it is under the finger")
            onRoot().performTouchInput { up() }
            settleUi()
            assertTrue(kind(id).side.at in 60..90, "${kind(id).side}")
            hold(place().center, Offset(760f, place().center.y))
            assertEquals(PictureSide.Right, kind(id).side)
        }
    }

    @Test
    fun onePictureThatFillsThePageMakesRoomAsItIsDrawnAside() {
        val id = note(600 to 400)
        screen(id) {
            val from = place()
            hold(from.center, from.center + Offset(-200f, 0f))
            assertEquals(BlockKind.Image(kind(id).attachment, 60, PictureSide.Left), kind(id))
            // Its options show it can go back.
            onNodeWithContentDescription(s.pictureOptions).performClick()
            settleUi()
            onNodeWithText(s.pictureSizeAuto).performClick()
            settleUi()
            assertEquals(from.width, place().width, 1f)
        }
    }

    @Test
    fun aLineIsPutNextToAPictureByHand() {
        val id = note(400 to 500, before = "Read me")
        screen(id) {
            onNodeWithText("Read me").performClick()
            settleUi()
            val grip = onNodeWithContentDescription(s.dragToMove).fetchSemanticsNode().boundsInRoot.center
            val picture = place()
            onRoot().performTouchInput {
                down(grip)
                for (i in 1..12) moveTo(grip + (Offset(grip.x, picture.center.y) - grip) * (i / 12f), delayMillis = 25)
                up()
            }
            settleUi()
            val line = blocks(id).single { it.text == "Read me" }
            assertEquals(pictures(id).single().id, line.parent)
            assertTrue(onNodeWithText("Read me").fetchSemanticsNode().boundsInRoot.left >= place().right)
        }
    }

    @Test
    fun aLineGoesUnderAPictureInTheMiddleWhereItHasRoom() {
        val id = note(400 to 500, before = "Read me")
        change(id) { _, kind -> kind.copy(width = 45) }
        screen(id) {
            onNodeWithText("Read me").performClick()
            settleUi()
            val grip = onNodeWithContentDescription(s.dragToMove).fetchSemanticsNode().boundsInRoot.center
            val picture = place()
            onRoot().performTouchInput {
                down(grip)
                for (i in 1..12) moveTo(grip + (Offset(grip.x, picture.center.y) - grip) * (i / 12f), delayMillis = 25)
            }
            settleUi()
            shot("pictures-under-line")
            onRoot().performTouchInput { up() }
            settleUi()
            assertEquals(pictures(id).single().id, blocks(id).single { it.text == "Read me" }.parent)
            assertEquals(picture.center.x, place().center.x, 1f)
            assertTrue(onNodeWithText("Read me").fetchSemanticsNode().boundsInRoot.top >= place().bottom)
            shot("pictures-under")
        }
    }

    private fun ComposeUiTest.lay(layout: PictureLayout) {
        onNodeWithContentDescription(s.pictureOptions).performClick()
        settleUi()
        onNodeWithContentDescription(s.pictureLayout(layout)).performClick()
        settleUi()
    }

    @Test
    fun picturesLieAsTheyAreAskedTo() {
        val id = note(600 to 400, 300 to 500, 400 to 400, 500 to 400)
        screen(id) {
            shot("pictures-grid")
            lay(PictureLayout.Column)
            shot("pictures-column")
            assertTrue(place(1).top >= place(0).bottom)
            assertEquals(4, pictures(id).count { (it.kind as BlockKind.Image).layout == PictureLayout.Column })
            lay(PictureLayout.Row)
            shot("pictures-row")
            assertEquals(place(0).top, place(1).top)
            assertEquals(place(0).height, place(1).height, 1f)
            lay(PictureLayout.Stack)
            shot("pictures-stack")
            onNodeWithText(s.cardOf(1, 4)).assertExists()
            onNodeWithContentDescription(s.nextCard).performClick()
            settleUi()
            onNodeWithText(s.cardOf(2, 4)).assertExists()
            // The one on top is drawn away with a finger, and comes back drawn the other way.
            val stack = onNodeWithContentDescription(s.pictureOptions).fetchSemanticsNode().boundsInRoot.bottomLeft + Offset(-80f, 100f)
            fun ComposeUiTest.draw(by: Float) {
                onRoot().performTouchInput {
                    down(stack)
                    repeat(10) { moveBy(Offset(by / 10, 0f), delayMillis = 16) }
                    up()
                }
                settleUi()
            }
            draw(-300f)
            onNodeWithText(s.cardOf(3, 4)).assertExists()
            draw(300f)
            onNodeWithText(s.cardOf(2, 4)).assertExists()
            shot("pictures-stack-second")
        }
    }

    @Test
    fun aCaptionIsWrittenAndDressed() {
        val id = note(600 to 400)
        screen(id) {
            onNodeWithContentDescription(s.pictureOptions).performClick()
            settleUi()
            onNodeWithText(s.addCaption).performClick()
            settleUi()
            onNode(hasSetTextAction() and isFocused()).performTextInput("The old pier")
            settleUi()
            onNodeWithContentDescription(s.captionPlace(CaptionPlace.Bottom)).performClick()
            settleUi()
            // On a picture words are white with a shadow until something else is asked for.
            assertEquals(CaptionStyle(CaptionPlace.Bottom, CaptionLook.Shadow, InkColor.Paper), kind(id).caption)
            shot("pictures-caption-sheet")
            onNodeWithContentDescription(s.captionLook(CaptionLook.Halo)).performScrollTo().performClick()
            onNodeWithContentDescription(s.captionSize(2)).performScrollTo().performClick()
            onNodeWithText(s.done).performScrollTo().performClick()
            settleUi()
            assertEquals("The old pier", pictures(id).single().text)
            assertEquals(CaptionStyle(CaptionPlace.Bottom, CaptionLook.Halo, InkColor.Paper, 2), kind(id).caption)
            shot("pictures-caption-on")
        }
    }

    @Test
    fun captionsInEveryPlace() {
        val looks = listOf(
            CaptionStyle(CaptionPlace.Above, CaptionLook.Plain, InkColor.Ink, 2),
            CaptionStyle(CaptionPlace.Beside, CaptionLook.Plain, InkColor.Blue, 1),
            CaptionStyle(CaptionPlace.Middle, CaptionLook.Band, InkColor.Yellow, 1),
            CaptionStyle(CaptionPlace.Below, CaptionLook.Band, InkColor.Green, 0),
        )
        for ((strings, dark, text) in listOf(Triple(EnglishStrings, false, "The harbour at noon"), Triple(ArabicStrings, true, "الميناء وقت الظهيرة"))) {
            val id = runBlocking {
                notes.importMarkdown("# T\n\n" + looks.indices.joinToString("\n\n") { "$text $it\n\n![$text](sheaf:${put(it + 1, 500, 300)})" })
            }
            change(id) { i, kind -> kind.copy(caption = looks[i], width = if (i == 1) 50 else 60) }
            screen(id, strings, dark) {
                shot("pictures-captions-${strings.language}")
                assertTrue(onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            }
        }
    }

    @Test
    fun anArabicPageHasItsWordsAndPicturesTheOtherWay() {
        val id = note(300 to 480, before = "صور الرحلة", after = "ثم عدنا")
        val more = runBlocking { notes.importMarkdown("# رحلة\n\nأربع صور\n\n" + (1..4).joinToString("\n\n") { "![](sheaf:${put(it, 400 + it * 40, 400)})" } + "\n\nوبعدها") }
        change(more) { _, kind -> kind.copy(layout = PictureLayout.Stack) }
        screen(id, ArabicStrings, dark = true) {
            onNodeWithContentDescription(ArabicStrings.pictureOptions).performClick()
            settleUi()
            onNodeWithText(ArabicStrings.writeBeside).performClick()
            settleUi()
            onNode(isFocused()).performTextInput("هذه صورة الميناء كما رأيناه من السفينة صباحًا\nوهذا سطر ثان بجانبها")
            settleUi()
            shot("pictures-beside-ar")
            val picture = onAllNodesWithContentDescription(ArabicStrings.picture).onFirst().fetchSemanticsNode().boundsInRoot
            assertTrue(onNodeWithText("وهذا سطر ثان بجانبها").fetchSemanticsNode().boundsInRoot.right <= picture.left)
        }
        screen(more, ArabicStrings, dark = true) { shot("pictures-stack-ar") }
    }

    @Test
    fun theCoverSaysThatItCanTakeAnotherPicture() {
        val id = note(600 to 400)
        runBlocking {
            val session = notes.open(id)
            session.edit { setDetails(details.copy(covers = listOf(put(8, 600, 400)))) }
            session.close()
        }
        screen(id) {
            shot("pictures-cover")
            onNodeWithContentDescription(s.coverOptions).performClick()
            settleUi()
            onNodeWithText(s.removeFromCover).assertExists()
        }
    }
}
