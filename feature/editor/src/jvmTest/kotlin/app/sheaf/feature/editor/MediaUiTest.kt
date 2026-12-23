// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import app.sheaf.core.data.FoundPlace
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.data.MapSource
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.WhereAmI
import app.sheaf.core.data.Whereabouts
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import java.nio.file.Files
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** Pictures, recordings and places come into a note and are handled there, through the screen. */
@OptIn(ExperimentalTestApi::class)
class MediaUiTest {
    private val strings = EnglishStrings
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-media-ui").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
        saveDelay = Duration.ZERO,
    )
    private val opened = mutableListOf<String>()
    private val entry = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    private fun add(markdown: String = "# Trip\n\nHere\n"): NoteId = runBlocking { notes.importMarkdown(markdown) }

    private fun blocks(id: NoteId): List<Block> = runBlocking { notes.open(id).let { session -> session.content.value.blocks.also { session.close() } } }

    private fun screen(id: NoteId, media: NoteMedia, act: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 800, height = 900) {
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        setContent {
            CompositionLocalProvider(LocalUriHandler provides browser, LocalViewModelStoreOwner provides entry) {
                SheafTheme(strings = strings) { NoteEditorScreen(notes, id, onBack = {}, media = media) }
            }
        }
        settleUi()
        act()
        settleUi()
    }

    private fun ComposeUiTest.attach(way: String) {
        // With only one thing to attach, the button is that and there is no menu.
        val clip = onAllNodesWithContentDescription(strings.attach)
        if (clip.fetchSemanticsNodes().isEmpty()) {
            onNodeWithContentDescription(way).performClick()
        } else {
            clip.onFirst().performClick()
            settleUi()
            onNodeWithText(way).performClick()
        }
        settleUi()
    }

    /** Leaves the note for good, as going back does. */
    private fun ComposeUiTest.leave() {
        SwingUtilities.invokeAndWait { entry.viewModelStore.clear() }
        settleUi()
    }

    private fun pictures(vararg shapes: Pair<Int, Int>) = NoteMedia(choosePictures = { take -> shapes.forEachIndexed { i, (w, h) -> take(landscape(i, w, h), "image/jpeg") } })

    @Test
    fun severalPicturesStandSideBySideInTheOrderTheyWereChosen() {
        val id = add()
        screen(id, pictures(300 to 400, 600 to 400, 400 to 400)) {
            attach(strings.choosePictures)
            val cells = onAllNodesWithContentDescription(strings.picture).fetchSemanticsNodes()
            assertEquals(3, cells.size)
            val places = cells.map { it.boundsInRoot }
            assertEquals(1, places.map { it.top }.toSet().size, "one row: $places")
            assertEquals(places.sortedBy { it.left }, places)
            onNodeWithContentDescription(strings.undo).performClick()
            settleUi()
            assertEquals(0, onAllNodesWithContentDescription(strings.picture).fetchSemanticsNodes().size, "one step takes them all back")
        }
    }

    @Test
    fun aPictureIsCarriedToAnotherPlaceAmongTheOthers() {
        val id = add()
        screen(id, pictures(400 to 400, 400 to 400, 400 to 400)) {
            attach(strings.choosePictures)
            settleUi()
            val before = attachments(id)
            val cells = onAllNodesWithContentDescription(strings.picture)
            val last = cells.fetchSemanticsNodes()[2].boundsInRoot
            val first = cells.fetchSemanticsNodes()[0].boundsInRoot
            cells.onFirst().performTouchInput {
                down(center)
                advanceEventTime(800)
                // Past the middle of the last one, in steps as a finger goes.
                val way = last.right - 10 - first.center.x
                for (i in 1..10) moveTo(center + Offset(way * i / 10, 0f), delayMillis = 30)
                up()
            }
            settleUi()
            assertEquals(listOf(before[1], before[2], before[0]), attachments(id))
        }
    }

    private fun ComposeUiTest.attachments(id: NoteId): List<String> {
        settleUi()
        return blocks(id).mapNotNull { (it.kind as? BlockKind.Image)?.attachment }
    }

    @Test
    fun theViewerCaptionsAndDeletesAPicture() {
        val id = add()
        screen(id, pictures(600 to 400, 400 to 400)) {
            attach(strings.choosePictures)
            onAllNodesWithContentDescription(strings.picture).onFirst().performClick()
            settleUi()
            onNodeWithText(strings.pictureNumber(1, 2)).assertExists()
            onNodeWithText(strings.addCaption).performClick()
            settleUi()
            onNode(hasSetTextAction() and hasText("", substring = true) and isFocused()).performTextInput("The pier")
            settleUi()
            onNodeWithContentDescription(strings.close).performClick()
            settleUi()
            onNodeWithContentDescription("The pier").assertExists()
            assertEquals("The pier", blocks(id).first { it.kind is BlockKind.Image }.text)
            onNodeWithContentDescription("The pier").performClick()
            settleUi()
            onNodeWithContentDescription(strings.deletePicture).performClick()
            settleUi()
            // The one after it takes its place.
            onNodeWithText(strings.pictureNumber(1, 1)).assertDoesNotExist()
            onNodeWithContentDescription(strings.close).performClick()
            settleUi()
            assertEquals(1, attachments(id).size)
            assertEquals(0, onAllNodesWithContentDescription("The pier").fetchSemanticsNodes().size)
        }
    }

    @Test
    fun aFinishedRecordingIsInTheNoteAndPlays() {
        val id = add()
        val recorder = FakeRecorder()
        val player = FakePlayer()
        screen(id, NoteMedia(recorder = recorder, player = player)) {
            attach(strings.recordVoice)
            onNodeWithText("0:34").assertExists()
            onNodeWithContentDescription(strings.finishRecording).performClick()
            settleUi()
            assertNull(recorder.now.value)
            onNodeWithContentDescription(strings.play).performClick()
            settleUi()
            assertTrue(player.now.value!!.playing)
            onNodeWithContentDescription(strings.pausePlaying).performClick()
            settleUi()
            assertEquals(false, player.now.value!!.playing)
            // It is the note's that plays, so it stops when the note is left.
            leave()
            assertNull(player.now.value)
        }
        val said = blocks(id).single { it.kind is BlockKind.Audio }.kind as BlockKind.Audio
        assertEquals(34_000, said.durationMs)
        assertEquals(SpokenLevels, said.levels)
        assertNotNull(runBlocking { notes.attachmentPath(said.attachment) })
    }

    @Test
    fun leavingTheNoteKeepsWhatWasSaid() {
        val id = add()
        screen(id, NoteMedia(recorder = FakeRecorder(), player = FakePlayer())) {
            attach(strings.recordVoice)
            leave()
        }
        assertEquals(1, blocks(id).count { it.kind is BlockKind.Audio })
    }

    @Test
    fun aRecordingThatCanGetNoLongerIsKept() {
        val id = add()
        val recorder = FakeRecorder()
        screen(id, NoteMedia(recorder = recorder)) {
            attach(strings.recordVoice)
            recorder.now.value = recorder.now.value!!.copy(full = true)
            settleUi()
            assertNull(recorder.now.value)
            leave()
        }
        assertEquals(1, blocks(id).count { it.kind is BlockKind.Audio })
    }

    @Test
    fun aDiscardedRecordingLeavesNothingAndARefusedOneSaysWhy() {
        val id = add()
        val recorder = FakeRecorder()
        screen(id, NoteMedia(recorder = recorder)) {
            attach(strings.recordVoice)
            onNodeWithContentDescription(strings.discardRecording).performClick()
            settleUi()
            // Half a minute of talk isn't thrown away on one touch.
            onNodeWithText(strings.discardRecordingQuestion).assertExists()
            onNodeWithText(strings.discard).performClick()
            settleUi()
            assertNull(recorder.now.value)
            recorder.answer = RecordingStart.Denied
            attach(strings.recordVoice)
            onNodeWithText(strings.microphoneDenied).assertExists()
            leave()
        }
        assertEquals(0, blocks(id).count { it.kind is BlockKind.Audio })
    }

    @Test
    fun nothingRecordsForANoteThatWasLeftWhileThePersonWasAsked() {
        val id = add()
        val answered = CompletableDeferred<Unit>()
        val microphone = FakeRecorder()
        val asking = object : VoiceRecorder by microphone {
            override suspend fun start(): RecordingStart {
                microphone.start()
                answered.await()
                return RecordingStart.Started
            }
        }
        screen(id, NoteMedia(recorder = asking)) {
            attach(strings.recordVoice)
            leave()
            answered.complete(Unit)
            settleUi()
            assertNull(microphone.now.value)
        }
        assertEquals(0, blocks(id).count { it.kind is BlockKind.Audio })
    }

    @Test
    fun aPhotoTakenSidewaysStandsUpright() {
        // Wide as the camera's rows, with the note that it was held upright (orientation 6), as phones write it.
        val exif = byteArrayOf(-1, 0xE1.toByte(), 0, 34) + "Exif\u0000\u0000MM".encodeToByteArray() +
            byteArrayOf(0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0)
        val photo = landscape(0, 600, 400).let { it.copyOfRange(0, 2) + exif + it.copyOfRange(2, it.size) }
        val file = Files.createTempFile("sheaf-photo", ".jpg").toFile().apply { writeBytes(photo) }
        assertEquals(IntSize(400, 600), pictureSize(file.path))
        assertEquals(400 to 600, loadPicture(file.path, 2_000, 2_000)!!.let { it.width to it.height })
        val id = add()
        screen(id, NoteMedia(choosePictures = { take -> take(photo, "image/jpeg") })) {
            attach(strings.choosePictures)
            val shown = onNodeWithContentDescription(strings.picture).fetchSemanticsNode().boundsInRoot
            assertTrue(shown.height > shown.width, "$shown")
        }
    }

    private val river = GeoPoint(33_337_900, 44_393_300)

    /** The town, once there is a connection. */
    private class Reachable(var online: Boolean, private val town: MapSource) : MapSource by town {
        override suspend fun tile(zoom: Int, x: Int, y: Int): ByteArray? = if (online) town.tile(zoom, x, y) else null
        override suspend fun nameOf(at: GeoPoint, zoom: Int, language: String): FoundPlace? = if (online) town.nameOf(at, zoom, language) else null
    }

    @Test
    fun aPlaceIsAddedWhereThePersonIsAndOpensInMaps() {
        val id = add()
        val map = SampleMap(listOf(FoundPlace("Shabandar Café", "Al-Mutanabbi Street, Baghdad", river)))
        screen(id, NoteMedia(maps = map, whereAmI = WhereAmI { Whereabouts.Here(river) })) {
            attach(strings.addPlace)
            mainClock.advanceTimeBy(1_000)
            settleUi()
            onNodeWithText("Shabandar Café").assertExists()
            onNodeWithText(strings.usePlace).performClick()
            settleUi()
            onNodeWithContentDescription(strings.openInMaps).performClick()
            settleUi()
            leave()
        }
        val block = blocks(id).single { it.kind is BlockKind.Place }
        val kind = block.kind as BlockKind.Place
        assertEquals("Shabandar Café", block.text)
        assertEquals("Al-Mutanabbi Street, Baghdad", kind.address)
        assertTrue(kotlin.math.abs(kind.latitude - river.latitude) < 40 && kotlin.math.abs(kind.longitude - river.longitude) < 40, "$kind")
        assertNotNull(runBlocking { notes.attachmentPath(kind.map) }, "its map is kept with the note")
        assertTrue(opened.single().startsWith("https://www.openstreetmap.org/?mlat=33.33"), opened.single())
    }

    @Test
    fun aPlaceAddedWithoutAConnectionGetsItsMapLater() {
        val id = add()
        val map = Reachable(online = false, SampleMap(listOf(FoundPlace("Shabandar Café", "", river))))
        val media = NoteMedia(maps = map, whereAmI = WhereAmI { Whereabouts.Here(river) })
        screen(id, media) {
            attach(strings.addPlace)
            onNodeWithText(strings.placeKeptAnyway, substring = true).assertExists()
            onNodeWithText(strings.usePlace).performClick()
            settleUi()
            leave()
        }
        assertEquals("", (blocks(id).single { it.kind is BlockKind.Place }.kind as BlockKind.Place).map)
        map.online = true
        screen(id, media) { leave() }
        assertTrue((blocks(id).single { it.kind is BlockKind.Place }.kind as BlockKind.Place).map.isNotEmpty())
    }
}
