// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.test.performScrollTo
import app.sheaf.core.model.BlockId
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.Stroke
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** Cutting, turning, brightening and drawing on a picture. */
@OptIn(ExperimentalTestApi::class)
class PictureEditTest {
    private val size = IntSize(400, 200)

    /** Four colours, one in each quarter, so a turn shows. */
    private fun quarters(type: String = "png", w: Int = 400, h: Int = 200): ByteArray {
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) for (x in 0 until w) image.setRGB(x, y, if (y < h / 2) (if (x < w / 2) 0xCC2222 else 0x22AA44) else if (x < w / 2) 0x2244CC else 0xDDBB22)
        return ByteArrayOutputStream().also { ImageIO.write(image, type, it) }.toByteArray()
    }

    private fun made(edit: PictureEdit, type: String = "png"): Pair<ImageBitmap, String> {
        TestLetters // Compose draws only once a screen was shown.
        val file = File.createTempFile("sheaf", ".$type").also { it.writeBytes(quarters(type)) }
        val (bytes, kind) = editedPicture(file.path, edit)!!
        return decodePicture(bytes)!! to kind
    }

    /** The colours of the four quarters, from the top left on. */
    private fun ImageBitmap.corners(): List<String> {
        val map = toPixelMap()
        return listOf(.25f to .25f, .75f to .25f, .25f to .75f, .75f to .75f).map { (x, y) ->
            val c = map[(width * x).toInt(), (height * y).toInt()]
            mapOf("red" to Color(0xFFCC2222), "green" to Color(0xFF22AA44), "blue" to Color(0xFF2244CC), "yellow" to Color(0xFFDDBB22)).minBy { (_, o) -> abs(c.red - o.red) + abs(c.green - o.green) + abs(c.blue - o.blue) }.key
        }
    }

    @Test
    fun aPictureIsTurnedMirroredAndCut() {
        val (turned, png) = made(PictureEdit(PictureShape().turned()))
        assertEquals("image/png", png, "a drawing keeps its edges")
        assertEquals(200 to 400, turned.width to turned.height)
        assertEquals(listOf("blue", "red", "yellow", "green"), turned.corners())
        assertEquals(listOf("green", "red", "yellow", "blue"), made(PictureEdit(PictureShape().flipped())).first.corners())
        // Mirrored after a turn, it is what is seen that is mirrored.
        assertEquals(listOf("red", "blue", "green", "yellow"), made(PictureEdit(PictureShape().turned().flipped())).first.corners())
        assertEquals(PictureShape(), PictureShape(crop = Rect(0f, 0f, 1f, 1f)).turned().turned().turned().turned())
        val (cut, jpeg) = made(PictureEdit(PictureShape(crop = Rect(.5f, 0f, 1f, .5f))), "jpg")
        assertEquals("image/jpeg", jpeg)
        assertEquals(200 to 100, cut.width to cut.height)
        assertEquals(List(4) { "green" }, cut.corners())
        // Tilted, no corner is left bare.
        val tilted = made(PictureEdit(PictureShape(tilt = 20f))).first.toPixelMap()
        for ((x, y) in listOf(0 to 0, 399 to 0, 0 to 199, 399 to 199)) assertEquals(1f, tilted[x, y].alpha, "$x $y")
    }

    @Test
    fun itsLightAndColoursChange() {
        fun at(look: PictureLook) = made(PictureEdit(look = look)).first.toPixelMap()[100, 50]
        val was = at(PictureLook.Plain)
        assertTrue(at(PictureLook(brightness = .5f)).let { it.red > was.red && it.green > was.green })
        val grey = at(PictureLook(saturation = -1f))
        assertEquals(grey.red, grey.blue, .02f)
        assertTrue(at(PictureLook(warmth = 1f)).let { it.red > was.red && it.blue < was.blue })
        assertTrue(at(PictureLook(contrast = 1f)).let { it.red - it.green > was.red - was.green })
    }

    @Test
    fun whatIsDrawnStaysOnItsPlace() {
        // On the middle of the green quarter: 300, 50 of 400 by 200, so 1500, 250 in units of ink.
        val dot = Stroke("dot", InkTool.Rectangle, InkColor.Ink, 10, intArrayOf(1400, 200, 1600, 300))
        val whole = PictureShape()
        val cut = PictureShape(crop = Rect(.5f, 0f, 1f, .5f))
        assertEquals(listOf(800, 400, 1200, 600), carried(listOf(dot), size, whole, cut).single().points.toList())
        assertEquals(20, carried(listOf(dot), size, whole, cut).single().width)
        val turned = carried(listOf(dot), size, whole, whole.turned()).single()
        assertEquals(listOf(1400, 2800, 1600, 3200), turned.points.toList())
        assertEquals(dot.points.toList(), carried(listOf(turned), size, whole.turned(), whole).single().points.toList())
        // A line leans with the picture.
        val line = Stroke("line", InkTool.Line, InkColor.Ink, 10, intArrayOf(500, 500, 1500, 500))
        val leaning = carried(listOf(line), size, whole, PictureShape(tilt = 10f)).single()
        assertTrue(leaning.y(1) > leaning.y(0) + 100)
        // Cut away with the picture, a mark goes; half of one stays.
        assertEquals(emptyList(), trimmed(carried(listOf(dot), size, whole, PictureShape(crop = Rect(0f, 0f, .5f, 1f))), 2000f))
        val pen = Stroke("pen", InkTool.Pen, InkColor.Ink, 10, intArrayOf(-200, 100, 100, 100, 300, 100, 2100, 100, 1900, 100, 1800, 100))
        val left = trimmed(listOf(pen), 1000f)
        assertEquals(listOf(listOf(100, 100, 300, 100), listOf(1900, 100, 1800, 100)), left.map { it.points.toList() })
        assertEquals(listOf("pen", ""), left.map { it.id })
    }

    @Test
    fun theFrameIsPulledInsideThePicture() {
        val all = Rect(0f, 0f, 400f, 200f)
        assertEquals(Rect(100f, 50f, 400f, 200f), all.pulled(CropHandle.TopLeft, Offset(100f, 50f), all, null, 20f))
        assertEquals(Rect(380f, 0f, 400f, 200f), all.pulled(CropHandle.Left, Offset(900f, 50f), all, null, 20f))
        val square = all.shaped(1f, all)
        assertEquals(Rect(100f, 0f, 300f, 200f), square)
        assertEquals(Rect(200f, 100f, 300f, 200f), square.pulled(CropHandle.TopLeft, Offset(210f, 100f), all, 1f, 20f))
        // Never past the edge, whatever its shape.
        assertEquals(Rect(100f, 0f, 300f, 200f), Rect(200f, 100f, 300f, 200f).pulled(CropHandle.TopLeft, Offset(-500f, -500f), all, 1f, 20f))
        assertEquals(Rect(300f, 100f, 400f, 200f), Rect(100f, 50f, 200f, 150f).moved(Offset(900f, 900f), 1f, all, 20f))
        assertEquals(Rect(150f, 75f, 250f, 125f), Rect(100f, 50f, 300f, 150f).moved(Offset.Zero, 2f, all, 20f))
    }

    /** A float comes out a hair over what it was taken from now and then, and a picture must open all the same. */
    @Test
    fun noSizeIsTooExactForAFrameOrARow() {
        for (h in 100..3000 step 7) for (w in listOf(h, h * 8 / 5, h * 16 / 9 + 1, 4000)) for (ratio in listOf(1f, 4f / 3, 3f / 4, 16f / 9, 9f / 16, w.toFloat() / h)) {
            val all = Rect(0f, 0f, w.toFloat(), h.toFloat())
            val kept = all.shaped(ratio, all)
            assertTrue(kept.left >= 0f && kept.top >= 0f && kept.right <= w + .01f && kept.bottom <= h + .01f, "$w $h $ratio: $kept")
        }
        for (px in 300..3000) for (density in listOf(1.5f, 2.25f, 2.625f, 3f, 3.375f)) {
            val room = px / density
            assertTrue(loneSize(BlockKind.Image("a", width = 100), 1.5f, room).first <= room, "$px at $density")
        }
    }

    @Test
    fun whatIsDrawnOnAMirroredPictureIsMirroredBackWithIt() {
        val old = Stroke("old", InkTool.Line, InkColor.Ink, 10, intArrayOf(100, 100, 300, 100))
        val editing = PictureEditing(BlockId("b"), "hash", cover = false, size, listOf(old))
        val flip = { editing.keep(editing.now.copy(shape = editing.now.shape.flipped())) }
        flip()
        editing.ink.add(Stroke("", InkTool.Line, InkColor.Ink, 10, intArrayOf(200, 500, 400, 500)))
        flip()
        assertEquals(editing.begun.shape, editing.now.shape)
        assertEquals(listOf(listOf(100, 100, 300, 100), listOf(1800, 500, 1600, 500)), editing.inkLeft().map { it.points.toList() })
    }

    @Test
    fun howAPictureWasCutIsKeptThroughSeveralCuts() {
        val right = PictureShape(crop = Rect(.5f, 0f, 1f, 1f))
        val first = PictureCut(InkWay.between(size, right, PictureShape()), 2000f)
        val then = PictureCut(InkWay.between(IntSize(200, 200), PictureShape().turned(), PictureShape()), 2000f)
        val kept = PictureCut.decode(then.copy(way = then.way.then(PictureCut.decode(first.encode())!!.way)).encode())!!
        // The middle of the right half, whichever way it was turned.
        val at = kept.way.carry(Offset(1000f, 1000f))
        assertEquals(1500f, at.x, 1f)
        assertEquals(500f, at.y, 1f)
        for (broken in listOf("", "1,2", "a,b,c,d,e,f,g", "0,0,0,0,0,0,100000", "0,0,100000,0,0,100000,-5", "9999999999999999,0,100000,0,0,100000,100000")) assertEquals(null, PictureCut.decode(broken), broken)
    }

    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-picture-edit").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )

    @BeforeTest
    @AfterTest
    fun theToolsAsTheyBegin() {
        InkChoice.tool = DrawTool.Pen
        InkChoice.color = InkColor.Ink
        InkChoice.styles = true
    }

    private fun shot(test: ComposeUiTest, name: String) {
        val only = System.getProperty("sheaf.shots") ?: return
        if (only !in name) return
        val file = File("build/hillclimb/$name.png").also { it.parentFile.mkdirs() }
        ImageIO.write((test as DesktopComposeUiTest).captureToImage().toAwtImage(), "png", file)
    }

    private fun picture(id: NoteId): Block = runBlocking { notes.open(id).let { s -> s.content.value.blocks.first { it.kind is BlockKind.Image }.also { s.close() } } }

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performClick()
        settleUi()
    }

    private fun editing(strings: SheafStrings, dark: Boolean, act: ComposeUiTest.(NoteId, String) -> Unit) = runDesktopComposeUiTest(width = 780, height = 1688) {
        val (id, hash) = runBlocking {
            val id = notes.createNote()
            val hash = notes.putAttachment(landscape(2, 1200, 800), "image/jpeg")
            notes.open(id).let { s ->
                s.edit { insertBlock(null, 0, BlockKind.Image(hash)) }
                s.close()
            }
            id to hash
        }
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f)) {
                SheafTheme(darkTheme = dark, strings = strings) { NoteEditorScreen(notes, id, onBack = {}, settings = app.sheaf.core.model.AppSettings()) }
            }
        }
        settleUi()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription(strings.pictureOptions)).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasContentDescription(strings.pictureOptions)).onFirst().performClick()
        settleUi()
        onNodeWithText(strings.editPicture).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription(strings.cropFrame)).fetchSemanticsNodes().isNotEmpty() }
        settleUi()
        act(id, hash)
    }

    @Test
    fun aPictureInANoteIsCutTurnedAndDrawnOn() {
        for ((strings, dark) in listOf(EnglishStrings to false, ArabicStrings to true)) editing(strings, dark) { id, hash ->
            val lang = strings.language
            shot(this, "picture-edit-crop-$lang")
            press(strings.turnPicture)
            onNodeWithText("1:1").performClick()
            settleUi()
            val part = onNodeWithContentDescription(strings.cropFrame).fetchSemanticsNode().config[SemanticsProperties.StateDescription]
            assertEquals(strings.keptPart(100, 67), part)
            shot(this, "picture-edit-square-$lang")
            onNodeWithText(strings.pictureTab(1)).performClick()
            settleUi()
            onNode(hasContentDescription(strings.pictureLight(0)) and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { it(.4f) }
            settleUi()
            shot(this, "picture-edit-light-$lang")
            onNodeWithText(strings.pictureTab(2)).performClick()
            settleUi()
            onNodeWithContentDescription(strings.drawingCanvas, substring = true).performTouchInput {
                down(center - Offset(150f, 0f))
                for (i in 1..10) moveBy(Offset(30f, if (i % 2 == 0) 40f else -40f), delayMillis = 16)
                up()
            }
            settleUi()
            shot(this, "picture-edit-draw-$lang")
            assertEquals(hash, (picture(id).kind as BlockKind.Image).attachment, "nothing changes before it is done")
            onNodeWithText(strings.doneDrawing).performClick()
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasContentDescription(strings.drawingCanvas, substring = true)).fetchSemanticsNodes().isEmpty() }
            settleUi()
            val now = picture(id)
            val kind = now.kind as BlockKind.Image
            assertNotEquals(hash, kind.attachment)
            assertEquals(hash, kind.original)
            assertEquals(IntSize(800, 800), pictureSize(runBlocking { notes.attachmentPath(kind.attachment)!! }))
            val mark = now.ink.single()
            assertTrue(mark.box.center.x in 700f..1300f && mark.box.center.y in 700f..1300f, "${mark.box}")
            shot(this, "picture-edit-done-$lang")
            // All of it was one step.
            press(strings.undo)
            assertEquals(hash, (picture(id).kind as BlockKind.Image).attachment)
            assertEquals(emptyList(), picture(id).ink)
            // The picture as it came, with the mark where it was made: on the middle of it.
            press(strings.redo)
            onAllNodes(hasContentDescription(strings.pictureOptions)).onFirst().performClick()
            settleUi()
            onNodeWithText(strings.originalPictureBack).performScrollTo().performClick()
            settleUi()
            val back = picture(id)
            assertEquals(BlockKind.Image(hash), back.kind)
            assertEquals(1000f, back.ink.single().box.center.x, 60f)
            assertEquals(667f + INK_ABOVE_PICTURE, back.ink.single().box.center.y, 60f)
        }
    }

    @Test
    fun drawingAloneKeepsThePictureAsItIs() = editing(EnglishStrings, dark = false) { id, hash ->
        onNodeWithText(EnglishStrings.pictureTab(2)).performClick()
        settleUi()
        onNodeWithContentDescription(EnglishStrings.drawingCanvas, substring = true).performTouchInput {
            down(center)
            for (i in 1..6) moveBy(Offset(20f, 10f), delayMillis = 16)
            up()
        }
        settleUi()
        onNodeWithText(EnglishStrings.doneDrawing).performClick()
        settleUi()
        val kind = picture(id).kind as BlockKind.Image
        assertEquals(hash to "", kind.attachment to kind.original)
        assertEquals(1, picture(id).ink.size)
    }
}
