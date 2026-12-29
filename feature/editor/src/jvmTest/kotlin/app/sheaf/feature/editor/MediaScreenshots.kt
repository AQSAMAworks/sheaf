// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.input.ImeAction
import app.sheaf.core.data.FoundPlace
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.WhereAmI
import app.sheaf.core.data.Whereabouts
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.GlassLook
import app.sheaf.core.model.CoverLook
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import java.nio.file.Files
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** Pictures, places and recordings in a note, and the screens that bring them in. */
@OptIn(ExperimentalTestApi::class)
class MediaScreenshots : EditorHarness() {
    private val river = GeoPoint(33_337_900, 44_393_300)

    private fun media(strings: SheafStrings, recorder: VoiceRecorder = FakeRecorder(), player: SoundPlayer = FakePlayer()) = NoteMedia(
        choosePictures = { _, _ -> }, photograph = { _, _ -> }, recorder = recorder, player = player,
        maps = SampleMap(
            if (strings.rightToLeft) {
                listOf(FoundPlace("شارع المتنبي", "الرصافة، بغداد، العراق", river), FoundPlace("مقهى الشابندر", "شارع المتنبي، بغداد، العراق", river), FoundPlace("المتنبي", "المنصور، بغداد، العراق", river))
            } else {
                listOf(FoundPlace("Al-Mutanabbi Street", "Al-Rusafa, Baghdad, Iraq", river), FoundPlace("Shabandar Café", "Al-Mutanabbi Street, Baghdad, Iraq", river), FoundPlace("Al-Mutanabbi", "Al-Mansour, Baghdad, Iraq", river))
            },
        ),
        whereAmI = WhereAmI { Whereabouts.Here(river) },
    )

    private fun note(strings: SheafStrings): Seeded = runBlocking {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-media-shots").toString())
        val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val ar = strings.rightToLeft
        val id: NoteId = notes.importMarkdown(if (ar) "# يوم في المدينة\n\nمشينا على ضفة النهر حتى الغروب." else "# A day in town\n\nWe walked along the river until sunset.")
        suspend fun picture(kind: Int, w: Int, h: Int) = BlockKind.Image(notes.putAttachment(landscape(kind, w, h), "image/jpeg"))
        val group = listOf(picture(1, 900, 1200), picture(0, 1500, 1000), picture(2, 1200, 900), picture(3, 1000, 1000), picture(4, 1600, 900))
        val alone = picture(2, 1600, 1000)
        val map = notes.putAttachment(riverMap, "image/png")
        val said = notes.putAttachment(muLawWav(ByteArray(16_000) { muLaw(4_000) }, 16_000), "audio/wav")
        val session = notes.open(id)
        session.edit {
            var at = blocks().size
            group.forEachIndexed { i, kind -> insertBlock(null, at++, kind, if (i == 1) (if (ar) "الغروب من الجسر" else "Sunset from the bridge") else "") }
            insertBlock(null, at++, BlockKind.Paragraph, if (ar) "ثم جلسنا هنا:" else "Then we sat here:")
            insertBlock(null, at++, BlockKind.Place(river.latitude, river.longitude, 16, if (ar) "شارع المتنبي، الرصافة، بغداد" else "Al-Mutanabbi Street, Al-Rusafa, Baghdad", map), if (ar) "مقهى الشابندر" else "Shabandar Café")
            insertBlock(null, at++, BlockKind.Audio(said, 194_000, SpokenLevels), if (ar) "حكاية صاحب المقهى" else "The owner’s story")
            insertBlock(null, at++, BlockKind.Audio(said, 12_000, SpokenLevels.reversed()))
            insertBlock(null, at++, alone, if (ar) "آخر ضوء" else "Last light")
            insertBlock(null, at, BlockKind.Paragraph, "")
        }
        session.close()
        Seeded(notes, id)
    }

    private val riverMap: ByteArray by lazy {
        var made: ByteArray? = null
        // Compose can draw outside a window only once it has made one.
        runDesktopComposeUiTest(width = 10, height = 10) {
            setContent { }
            made = runBlocking { mapPicture(SampleMap(), river, 16) }
        }
        made!!
    }

    @Composable
    private fun Screen(seeded: Seeded, media: NoteMedia, wide: Boolean = false, knowsMap: Boolean = true) =
        NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, media = media, wide = wide, settings = AppSettings(knowsMap = knowsMap))

    private fun ComposeUiTest.scrollTo(row: Int) {
        onNode(hasScrollToIndexAction()).performScrollToIndex(row)
        settle()
    }

    @Test
    fun picturesPlacesAndRecordings() {
        for (strings in listOf<SheafStrings>(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val seeded = note(strings)
            val dark = strings.rightToLeft
            shoot("media-$lang-pictures", dark = dark, strings = strings) { Screen(seeded, media(strings)) }
            val player = FakePlayer(at = 71_000)
            shoot("media-$lang-place", dark = !dark, strings = strings, act = {
                scrollTo(5)
                onAllNodesWithContentDescription(strings.play).onFirst().performClick()
            }) { Screen(seeded, media(strings, player = player)) }
        }
    }

    /** A picture half the page wide on one side, another being given its size. */
    @Test
    fun picturesWithASizeAndASide() {
        for (strings in listOf<SheafStrings>(EnglishStrings, ArabicStrings)) {
            val ar = strings.rightToLeft
            val notes = NoteRepository(noteEngine().openStore(Files.createTempDirectory("sheaf-sized").toString()), scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
            val id = runBlocking {
                val upright = notes.putAttachment(landscape(3, 900, 1200), "image/jpeg")
                val wide = notes.putAttachment(landscape(2, 1200, 800), "image/jpeg")
                notes.importMarkdown(
                    if (ar) "# الفجر\n\nطلع الضوء فوق التلال عند السادسة.\n\n![من السطح](sheaf:$upright)<!-- sheaf-picture 50 right -->\n\nلم يتكلم أحد لبعض الوقت.\n\n![](sheaf:$wide)<!-- sheaf-picture 75 left -->\n\nثم نزلنا.\n"
                    else "# Dawn\n\nThe light came over the hills at six.\n\n![From the roof](sheaf:$upright)<!-- sheaf-picture 50 right -->\n\nNobody spoke for a while.\n\n![](sheaf:$wide)<!-- sheaf-picture 75 left -->\n\nThen we went down.\n",
                )
            }
            shoot("media-${if (ar) "ar" else "en"}-sized", dark = ar, strings = strings, act = {
                onAllNodesWithContentDescription(strings.picture).onFirst().performSemanticsAction(SemanticsActions.OnLongClick)
                settle()
                onNodeWithText(strings.pictureSize).performClick()
                settle()
            }) { NoteEditorScreen(notes, id, onBack = {}) }
        }
    }

    /** A note's cover: together, one at a time, and the sheet that chooses. */
    @Test
    fun covers() {
        for (strings in listOf<SheafStrings>(EnglishStrings, ArabicStrings)) {
            val ar = strings.rightToLeft
            val notes = NoteRepository(noteEngine().openStore(Files.createTempDirectory("sheaf-cover").toString()), scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
            fun note(count: Int, look: CoverLook) = runBlocking {
                val shapes = listOf(1500 to 1000, 900 to 1200, 1000 to 1000, 1600 to 900, 1200 to 900, 800 to 800)
                val covers = shapes.take(count).mapIndexed { i, (w, h) -> notes.putAttachment(landscape(i, w, h), "image/jpeg") }
                val id = notes.importMarkdown(if (ar) "# يوم في المدينة\n\nمشينا على ضفة النهر حتى الغروب." else "# A day in town\n\nWe walked along the river until sunset.")
                notes.open(id).let { session ->
                    session.edit { setDetails(NoteDetails(covers = covers, coverLook = look.name)) }
                    session.close()
                }
                id
            }
            val lang = if (ar) "ar" else "en"
            for ((name, id) in listOf("one" to note(1, CoverLook.Collage), "three" to note(3, CoverLook.Collage), "six" to note(6, CoverLook.Collage), "pages" to note(4, CoverLook.Pages))) {
                shoot("cover-$lang-$name", dark = ar, strings = strings) { NoteEditorScreen(notes, id, onBack = {}, media = media(strings)) }
            }
            val id = note(3, CoverLook.Collage)
            shoot("cover-$lang-look", dark = ar, strings = strings, act = {
                onNodeWithContentDescription(strings.noteLook).performClick()
                settle()
            }) { NoteEditorScreen(notes, id, onBack = {}, media = media(strings)) }
        }
    }

    @Test
    fun aPhotoHeldUpright() {
        val notes = NoteRepository(noteEngine().openStore(Files.createTempDirectory("sheaf-upright").toString()), scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val id = runBlocking {
            val hash = notes.putAttachment(landscape(3, 900, 1200), "image/jpeg")
            notes.importMarkdown("# Dawn\n\nThe light came over the hills at six.\n\n![From the roof](sheaf:$hash)\n\nNobody spoke for a while.\n")
        }
        shoot("media-en-upright", dark = false, strings = EnglishStrings) { NoteEditorScreen(notes, id, onBack = {}) }
    }

    @Test
    fun picturesOnALargeScreen() {
        val seeded = note(EnglishStrings)
        shoot("media-en-wide", dark = false, strings = EnglishStrings, widthDp = 1100, heightDp = 900, density = 1.5f) { Screen(seeded, media(EnglishStrings), wide = true) }
    }

    @Test
    fun attachingAndRecording() {
        val seeded = note(EnglishStrings)
        shoot("media-en-attach", dark = false, strings = EnglishStrings, act = {
            onNodeWithContentDescription(EnglishStrings.attach).performClick()
        }) { Screen(seeded, media(EnglishStrings)) }
        for (glass in listOf(null, GlassLook.Clear)) {
            shoot("media-en-recording${if (glass != null) "-glass" else ""}", dark = glass != null, strings = EnglishStrings, glass = glass, act = {
                onNodeWithContentDescription(EnglishStrings.attach).performClick()
                settle()
                onNodeWithText(EnglishStrings.recordVoice).performClick()
            }) { Screen(seeded, media(EnglishStrings)) }
        }
    }

    @Test
    fun theViewer() {
        val seeded = note(EnglishStrings)
        shoot("media-en-viewer", dark = false, strings = EnglishStrings, act = {
            onNodeWithContentDescription("Sunset from the bridge").performClick()
        }) { Screen(seeded, media(EnglishStrings)) }
    }

    @Test
    fun theMapThroughGlass() {
        val seeded = note(EnglishStrings)
        shoot("media-en-map-glass", dark = false, strings = EnglishStrings, still = true, glass = GlassLook.Clear, act = { openMap(EnglishStrings) }) { Screen(seeded, media(EnglishStrings)) }
    }

    @Test
    fun theMapOnALargeScreen() {
        val seeded = note(EnglishStrings)
        shoot("media-en-map-wide", dark = false, strings = EnglishStrings, still = true, widthDp = 1100, heightDp = 850, density = 1.5f, act = { openMap(EnglishStrings) }) { Screen(seeded, media(EnglishStrings), wide = true) }
    }

    private fun ComposeUiTest.openMap(strings: SheafStrings) {
        onNodeWithContentDescription(strings.attach).performClick()
        settle()
        onNodeWithText(strings.addPlace).performClick()
        settle()
        // The name of the place comes once the map has rested.
        mainClock.advanceTimeBy(700, ignoreFrameDuration = true)
    }

    @Test
    fun theMap() {
        for (strings in listOf<SheafStrings>(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val seeded = note(strings)
            shoot("media-$lang-map-words", dark = !strings.rightToLeft, strings = strings, still = true, act = { openMap(strings) }) { Screen(seeded, media(strings), knowsMap = false) }
            shoot("media-$lang-map", dark = strings.rightToLeft, strings = strings, still = true, act = { openMap(strings) }) { Screen(seeded, media(strings)) }
            shoot("media-$lang-map-search", dark = !strings.rightToLeft, strings = strings, still = true, act = {
                openMap(strings)
                onNode(hasImeAction(ImeAction.Search)).performTextInput(if (strings.rightToLeft) "المتنبي" else "mutanabbi")
                onNode(hasImeAction(ImeAction.Search)).performImeAction()
            }) { Screen(seeded, media(strings)) }
        }
    }
}
