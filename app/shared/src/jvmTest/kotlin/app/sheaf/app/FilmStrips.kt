// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.PictureSide
import app.sheaf.core.model.ThemeMode
import kotlinx.coroutines.runBlocking
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * Movements, frame by frame, as strips to look at in `build/hillclimb`; skipped unless asked for by name:
 *
 * `./gradlew :app:shared:jvmTest --tests '*FilmStrips' -Dsheaf.shots=film-open`
 */
@OptIn(ExperimentalTestApi::class)
class FilmStrips {
    private val s = EnglishStrings

    private fun asked(name: String) = System.getProperty("sheaf.shots").orEmpty().trim().let { it.isNotEmpty() && it in name }

    private fun AppSettings.look() = copy(theme = ThemeMode.Dark, pureBlack = true, defaultView = LibraryLayout.Gallery)

    private fun library(change: AppSettings.() -> AppSettings = { look() }) = AppHarness(change = change).apply {
        note("# Books to read\n\n- [ ] The Left Hand of Darkness\n- [ ] A Wizard of Earthsea\n- [x] The Dispossessed")
        note("# Weekend\n\nThe market opens at nine. Bread, olives and something green for the balcony, then the long way home by the river.")
        note("# Bike\n\nNew brake pads, and the chain wants oil.")
        note("# Letter to Mona\n\nI have been meaning to write since the spring, and here it is nearly winter again.")
        runBlocking {
            notes.createFolder("Home", null).let { notes.setFolderLook(it, "teal", "home") }
            notes.createFolder("Work", null).let { notes.setFolderLook(it, "indigo", "work") }
            notes.createFolder("Recipes", null)
        }
    }

    /** Runs [act], then keeps [frames] pictures, one every [every] frames of 16 ms. */
    private fun ComposeUiTest.film(name: String, frames: Int = 12, every: Int = 2, during: ComposeUiTest.(Int) -> Unit = {}, act: ComposeUiTest.() -> Unit) {
        val shots = ArrayList<BufferedImage>()
        mainClock.autoAdvance = false
        act()
        repeat(frames) { i ->
            during(i)
            repeat(every) { mainClock.advanceTimeByFrame() }
            shots += (this as SkikoComposeUiTest).captureToImage().toAwtImage()
        }
        mainClock.autoAdvance = true
        val across = minOf(frames, 6)
        val gap = 6
        val w = shots[0].width
        val h = shots[0].height
        val strip = BufferedImage(across * (w + gap), (frames + across - 1) / across * (h + gap), BufferedImage.TYPE_INT_RGB)
        val g = strip.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color(0xE0407B)
        g.fillRect(0, 0, strip.width, strip.height)
        shots.forEachIndexed { i, shot ->
            g.drawImage(shot, i % across * (w + gap), i / across * (h + gap), null)
            g.drawString("${(i + 1) * every * 16} ms", i % across * (w + gap) + 8, i / across * (h + gap) + 14)
        }
        g.dispose()
        ImageIO.write(strip, "png", File("build/hillclimb").apply { mkdirs() }.resolve("$name.png"))
    }

    private fun ComposeUiTest.root() = onAllNodes(isRoot()).onFirst()

    private fun ComposeUiTest.click(text: String) = onAllNodes(hasText(text)).onFirst().performClick()

    @Test
    fun open() {
        if (!asked("film-open")) return
        library().run {
            film("film-open") { click("Weekend") }
            settleUi()
            film("film-open-back") { onAllNodes(hasContentDescription(s.backToNotes)).onFirst().performClick() }
        }
    }

    /** What has no card to come from (a new note), and what comes from the side (settings); a pinned card; the drawer. */
    @Test
    fun arrivals() {
        if (!asked("film-arrive")) return
        library { look().copy(theme = ThemeMode.Light) }.run {
            film("film-arrive-new") { onAllNodes(hasContentDescription(s.newNote)).onFirst().performClick() }
            settleUi()
            film("film-arrive-new-back") { onAllNodes(hasContentDescription(s.backToNotes)).onFirst().performClick() }
            settleUi()
            film("film-arrive-drawer") { onAllNodes(hasContentDescription(s.openMenu)).onFirst().performClick() }
            settleUi()
            film("film-arrive-settings") { onAllNodes(hasText(s.settings) or hasContentDescription(s.settings)).onFirst().performClick() }
        }
        val app = library { copy(theme = ThemeMode.Light, defaultView = LibraryLayout.List) }
        runBlocking { app.notes.setPinned(listOf(app.note("# Shopping\n\n- [ ] Milk\n- [ ] Honey")), true) }
        app.run {
            // By its title: its to-dos are ticked where they are touched.
            film("film-arrive-pinned") { onAllNodes(hasText("Shopping")).onFirst().performTouchInput { click(Offset(60f, 40f)) } }
            settleUi()
            film("film-arrive-pinned-back") { onAllNodes(hasContentDescription(s.backToNotes)).onFirst().performClick() }
            settleUi()
            film("film-arrive-row") { click("Bike") }
        }
    }

    /** A picture drawn sideways and let go, then carried to another line, next to an empty line and next to words. */
    @Test
    fun pictureSideways() {
        if (!asked("film-picture")) return
        for ((name, words, arabic) in listOf(Triple("empty", "", false), Triple("words", "The boat leaves at nine", false), Triple("words-ar", "القارب يغادر في التاسعة", true), Triple("small-ar", "", true))) {
            val app = AppHarness { if (arabic) arabic(dark = true) else copy(theme = ThemeMode.Light) }
            val image = runBlocking { app.notes.putAttachment(Screenshots.SAMPLE_PICTURE, "image/png") }
            val id = app.note("# Trip\n\nOne line over it\n\n![](sheaf:$image)\n\nAnd one under it")
            runBlocking {
                app.notes.open(id).let { session ->
                    session.edit {
                        val picture = blocks().first { it.kind is BlockKind.Image }
                        setKind(picture.id, (picture.kind as BlockKind.Image).copy(width = if (name.startsWith("small")) 15 else 33, side = if (arabic) PictureSide.Right else PictureSide.Left))
                        if (!name.startsWith("small")) insertText(insertBlock(picture.id, 0, BlockKind.Paragraph), 0, words)
                    }
                    session.flush()
                    session.close()
                }
            }
            app.run {
                onAllNodes(hasText("Trip")).onFirst().performClick()
                settleUi()
                val pictured = hasContentDescription(if (arabic) ArabicStrings.picture else s.picture)
                fun at() = onAllNodes(pictured).onFirst().fetchSemanticsNode().boundsInRoot.center
                val from = at()
                fun hold() {
                    root().performTouchInput {
                        down(at())
                        moveBy(Offset(1f, 0f), delayMillis = viewConfiguration.longPressTimeoutMillis + 60)
                    }
                    mainClock.advanceTimeBy(100)
                    settleUi()
                }
                hold()
                val way = if (arabic) -20f else 20f
                film("film-picture-$name-aside", during = { i -> if (i < 9) root().performTouchInput { moveTo(from + Offset(way * (i + 1), 0f), delayMillis = 16) } else if (i == 9) root().performTouchInput { up() } }) {}
                settleUi()
                hold()
                val start = at()
                film("film-picture-$name-carried", during = { i -> if (i < 9) root().performTouchInput { moveTo(start + (Offset(195f, start.y - 100f) - start) * ((i + 1) / 9f), delayMillis = 16) } else if (i == 9) root().performTouchInput { up() } }) {}
                settleUi()
                root().performTouchInput { longClick(at()) }
                settleUi()
                onAllNodes(hasText(if (arabic) ArabicStrings.pictureSize else s.pictureSize)).onFirst().performTouchInput { click() }
                film("film-picture-$name-sized", frames = 1, every = 40) {}
            }
        }
    }

    @Test
    fun openGlass() {
        if (!asked("film-glass")) return
        library { look().copy(experiments = setOf(Experiment.LiquidGlass), dock = DockLayout.Default.show(DockItem.Calendar, true)) }.run {
            film("film-glass") { click("Weekend") }
        }
    }

    @Test
    fun folders() {
        if (!asked("film-folder")) return
        val app = library()
        app.run {
            root().performTouchInput { longClick(Offset(100f, 420f)) }
            settleUi()
            film("film-folder-pick") { onAllNodes(hasText(s.move) or hasContentDescription(s.move)).onFirst().performClick() }
            settleUi()
            film("film-folder-new") { click(s.newFolder) }
            settleUi()
            film("film-folder-look", frames = 6) { onAllNodes(hasContentDescription(s.folderColorName("rose"))).onFirst().performClick() }
        }
    }

    @Test
    fun snackbar() {
        if (!asked("film-snackbar")) return
        val app = library { look().copy(theme = ThemeMode.Light) }
        app.run {
            root().performTouchInput { longClick(Offset(100f, 420f)) }
            settleUi()
            onAllNodes(hasText(s.move) or hasContentDescription(s.move)).onFirst().performClick()
            settleUi()
            film("film-snackbar", frames = 24) { onAllNodes(hasText("Home")).onLast().performClick() }
        }
    }


    /** From the list into the map, a note chosen, into it and back, and the map closed again. */
    @Test
    fun noteMap() {
        if (!asked("film-map")) return
        val library = MapLibrary.of { copy(theme = ThemeMode.Light) }
        fun ComposeUiTest.rest() {
            settleUi()
            mainClock.advanceTimeBy(600)
            settleUi()
        }
        library.app.run {
            film("film-map-open", every = 3) { onAllNodesWithTag("dock:map").onFirst().performClick() }
            rest()
            film("film-map-choose", every = 3) { onNodeWithTag("map-sheet:${library.ids[7].value}").performSemanticsAction(SemanticsActions.OnClick) }
            rest()
            film("film-map-note", every = 3) { onNodeWithTag("map-cards").performTouchInput { click(percentOffset(0.4f, 0.45f)) } }
            rest()
            film("film-map-note-back", every = 3) { onAllNodes(hasContentDescription(s.backToNotes)).onFirst().performClick() }
            rest()
            onNodeWithTag("map-close").performClick()
            rest()
            film("film-map-close", every = 3) { onNodeWithTag("map-close").performClick() }
            rest()
            film("film-map-again", every = 3) { onAllNodesWithTag("dock:map").onFirst().performClick() }
        }
    }
}
