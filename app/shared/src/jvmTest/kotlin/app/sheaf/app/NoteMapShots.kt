// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.ThemeMode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/**
 * Pictures of the map of the notes, in `build/hillclimb`; skipped unless asked for by name:
 *
 * `./gradlew :app:shared:jvmTest --tests '*NoteMapShots*' -Dsheaf.shots=map-`
 *
 * One class for each look, so that they are drawn at the same time.
 */
@OptIn(ExperimentalTestApi::class)
internal abstract class NoteMapShots {
    internal fun asked(name: String) = System.getProperty("sheaf.shots").orEmpty().trim().let { it.isNotEmpty() && (it in name || name in it) }

    internal fun ComposeUiTest.openMap() {
        onNodeWithTag("dock:map").performClick()
        rest()
    }

    internal fun ComposeUiTest.rest() {
        settleUi()
        mainClock.advanceTimeBy(600)
        settleUi()
    }

    internal fun ComposeUiTest.choose(library: MapLibrary, note: Int) {
        onNodeWithTag("map-sheet:${library.ids[note].value}").performSemanticsAction(SemanticsActions.OnClick)
        rest()
    }

    internal fun ComposeUiTest.swipeCard(rtl: Boolean) {
        onNodeWithTag("map-cards").performTouchInput { if (rtl) swipeRight(left + 40f, right - 40f, 180) else swipeLeft(right - 40f, left + 40f, 180) }
        rest()
    }

    internal fun walk(name: String, rtl: Boolean, width: Int = 390, height: Int = 844, fontScale: Float = 1f, seed: () -> MapLibrary) {
        if (!asked(name)) return
        val library = seed()
        library.app.run(width, height, density = 2f, fontScale = fontScale) {
            keepShot("$name-0-list")
            openMap()
            keepShot("$name-1-home")
            choose(library, 7)
            keepShot("$name-2-chosen")
            swipeCard(rtl)
            keepShot("$name-3-neighbour")
            repeat(5) { swipeCard(rtl) }
            keepShot("$name-4-offered")
            onNodeWithTag("map-home").performClick()
            rest()
            onNodeWithTag("map-options").performClick()
            rest()
            keepShot("$name-5-options")
            onNodeWithTag("map-options").performClick()
            rest()
            onNodeWithTag("dock:search").performClick()
            rest()
            onNodeWithTag("map-search").performTextInput(if (rtl) "إسطنبول" else "Istanbul")
            rest()
            keepShot("$name-6-search")
            onAllNodes(hasContentDescription((if (rtl) ArabicStrings else EnglishStrings).closeSearch)).onFirst().performClick()
            rest()
            // Close enough to read, by two fingers.
            choose(library, 7)
            onNodeWithTag("note-map").performTouchInput { pinch(center + Offset(-60f, -240f), center + Offset(-120f, -300f), center + Offset(60f, -120f), center + Offset(120f, -60f), 300) }
            rest()
            keepShot("$name-7-near")
            onNodeWithTag("map-cards").performTouchInput { click(percentOffset(0.5f, 0.4f)) }
            rest()
            keepShot("$name-8-note")
            onAllNodes(hasScrollToIndexAction()).onLast().performScrollToNode(hasTestTag("note-surroundings"))
            rest()
            keepShot("$name-9-around")
        }
    }
}

internal class NoteMapShotsArabic : NoteMapShots() {
    @Test
    fun shots() = walk("map-ar", rtl = true) { MapLibrary.of(months = 14, arabic = true) { arabic() } }
}

internal class NoteMapShotsDark : NoteMapShots() {
    @Test
    fun shots() = walk("map-en-dark", rtl = false) { MapLibrary.of(months = 14) { copy(theme = ThemeMode.Dark) } }
}

internal class NoteMapShotsSmall : NoteMapShots() {
    @Test
    fun shots() = walk("map-small", rtl = false, width = 320, height = 640) { MapLibrary.of(months = 14) { copy(theme = ThemeMode.Light) } }
}

/** With the system's letters a third larger. */
internal class NoteMapShotsLarge : NoteMapShots() {
    @Test
    fun shots() = walk("map-font130", rtl = true, fontScale = 1.3f) { MapLibrary.of(months = 14, arabic = true) { arabic() } }
}

/** What the options do, and where the map is switched on. */
internal class NoteMapShotsLens : NoteMapShots() {
    @Test
    fun shots() {
        if (!asked("map-lens")) return
        MapLibrary.of(months = 14) { copy(theme = ThemeMode.Light) }.app.run(density = 2f) {
            val s = EnglishStrings
            openMap()
            onNodeWithTag("map-options").performClick()
            rest()
            onNode(hasText(s.colourRecent) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).performClick()
            rest()
            keepShot("map-lens-1-recent")
            onNode(hasText(s.colourTodos) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).performClick()
            rest()
            keepShot("map-lens-2-todos")
            onNode(hasText(s.colourFolder) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).performClick()
            onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { it(5f) }
            rest()
            keepShot("map-lens-3-past")
            onNodeWithTag("map-options").performClick()
            rest()
            keepShot("map-lens-4-past-closed")
        }
    }
}

/** Beside a rail and beside a drawer, with a note opened from the map lying over its end. */
internal class NoteMapShotsWide : NoteMapShots() {
    private fun wide(name: String, width: Int, height: Int, rtl: Boolean, seed: () -> MapLibrary) {
        if (!asked(name)) return
        val library = seed()
        library.app.run(width, height, density = 1.5f) {
            // Under 1200dp the drawer's entry waits in a closed drawer, and the rail has its own.
            if (width >= 1200) onNodeWithTag("drawer-map").performClick()
            else onNode(hasText((if (rtl) ArabicStrings else EnglishStrings).noteMap) and hasTestTag("drawer-map").not()).performClick()
            rest()
            keepShot("$name-1-home")
            choose(library, 7)
            keepShot("$name-2-chosen")
            onNodeWithTag("map-cards").performTouchInput { click(percentOffset(if (rtl) 0.7f else 0.3f, 0.4f)) }
            rest()
            keepShot("$name-3-note")
        }
    }

    @Test
    fun tablet() = wide("map-tablet", 840, 1100, rtl = true) { MapLibrary.of(months = 14, arabic = true) { arabic() } }

    @Test
    fun desktop() = wide("map-desktop", 1280, 800, rtl = false) { MapLibrary.of(months = 14) { copy(theme = ThemeMode.Light) } }
}

/** Libraries a map could be made for badly: none, a handful, one island, locked notes, thousands. */
internal class NoteMapShotsOdd : NoteMapShots() {
    private fun home(name: String, app: AppHarness, choose: NoteId? = null, height: Int = 844) {
        if (!asked(name)) return
        app.run(height = height, density = 2f) {
            openMap()
            keepShot(name)
            if (choose != null) {
                onNodeWithTag("map-sheet:${choose.value}").performSemanticsAction(SemanticsActions.OnClick)
                rest()
                keepShot("$name-chosen")
            }
        }
    }

    private fun trying(change: AppSettings.() -> AppSettings = { this }) = AppHarness { copy(theme = ThemeMode.Light).trying(Experiment.NoteMap, true).change() }

    @Test
    fun none() = home("map-odd-none", trying())

    @Test
    fun three() = trying { arabic() }.let { app ->
        val a = app.note("# المشتريات\n\nخبز وزيتون وعسل من السوق.")
        val b = app.note("# وصفة الأحد\n\nنحتاج ما في [المشتريات](sheaf://note/${a.value}) ثم ساعة على نار هادئة.")
        app.note("# رقم الطبيب\n\nيفتح من التاسعة إلى الواحدة.")
        home("map-odd-three", app, b)
    }

    /** Someone who has never made a folder. */
    @Test
    fun unfiled() = MapLibrary.of(months = 14, folders = false) { copy(theme = ThemeMode.Dark, pureBlack = true) }.let { home("map-odd-unfiled", it.app, it.ids[7]) }

    @Test
    fun large() = MapLibrary.of(months = 14, fill = 1200) { copy(theme = ThemeMode.Light) }.let { home("map-odd-large", it.app, it.ids[7]) }

    @Test
    fun locked() = MapLibrary.of(months = 14) { copy(theme = ThemeMode.Light) }.let { library ->
        runBlocking {
            for (note in listOf(7, 24)) library.app.notes.changeDetails(library.ids[note]) { it.copy(locked = true) }
        }
        home("map-odd-locked", library.app, library.ids[7])
    }
}
