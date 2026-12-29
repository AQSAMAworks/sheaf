// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeLeft
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration

/** The phone's dock by touch: a tap goes, a hold opens a card, and the same finger lets go on a row to do it. */
@OptIn(ExperimentalTestApi::class)
class PhoneDockTest {
    /** The dock without the map, which is off here unless a test tries it. */
    private val bare = DockLayout.Default.show(DockItem.Map, false)

    private class App(val notes: NoteRepository, val settings: SettingsRepository, val list: NoteId)

    private fun app(layout: LibraryLayout = LibraryLayout.List, language: AppLanguage = AppLanguage.English, trying: Set<Experiment> = emptySet(), dock: DockLayout = bare): App {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-dock").toString())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val notes = NoteRepository(store, scope = scope, io = Dispatchers.IO, saveDelay = Duration.ZERO)
        val settings = SettingsRepository(store, scope, Dispatchers.IO)
        return runBlocking {
            settings.update { it.copy(language = language, defaultView = layout, experiments = trying, dock = dock) }
            notes.importMarkdown("# Plain\n\nWords\n")
            App(notes, settings, notes.importMarkdown("# Shopping\n\n- [ ] Milk\n- [ ] Bread\n"))
        }
    }

    private fun run(app: App, block: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 400, height = 800) {
        setContent { SheafRoot(notes = app.notes, settings = app.settings) }
        settle()
        block()
    }

    /** Holds [item], slides onto the card's row saying [row], and lets go there. */
    private fun ComposeUiTest.holdAndSlideTo(item: String, row: String) {
        val from = onNodeWithTag(item).fetchSemanticsNode().boundsInRoot.center
        val root = onAllNodes(isRoot()).onFirst()
        root.performTouchInput { down(from) }
        mainClock.advanceTimeBy(600)
        settle()
        onNodeWithTag("peek-card").assertIsDisplayed()
        val to: Offset = onAllNodes(hasText(row) and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("peek-card"))).onFirst().fetchSemanticsNode().boundsInRoot.center
        root.performTouchInput {
            moveTo(from + (to - from) / 2f)
            moveTo(to)
            up()
        }
        settle()
    }

    private fun open(app: App) = runBlocking { app.notes.notes.first().first { it.id == app.list }.openTodos }

    @Test
    fun aTapGoesToTheTodosAndBack() = run(app()) {
        onNodeWithTag("dock:todos").performClick()
        settle()
        onNodeWithText(EnglishStrings.todosLeft(2, 1).replace(' ', '\u00A0')).assertIsDisplayed()
        onNodeWithTag("dock:notes").performClick()
        settle()
        onNodeWithText("Plain").assertIsDisplayed()
    }

    @Test
    fun aTodoIsTickedFromTheListWithoutOpeningItsNoteAndUndone() {
        val app = app()
        run(app) {
            holdAndSlideTo("dock:todos", "Milk")
            assertEquals(1, open(app))
            onNodeWithTag("dock:todos").assertIsDisplayed()
            onNodeWithText(EnglishStrings.ticked("Milk")).assertIsDisplayed()
            onNodeWithText(EnglishStrings.undoAction).performClick()
            settle()
            assertEquals(2, open(app))
        }
    }

    @Test
    fun aHeldCreateButtonSlidesToAChecklist() {
        val app = app()
        run(app) {
            holdAndSlideTo("dock:create", EnglishStrings.checklist)
            onNodeWithTag("dock:create").assertDoesNotExist()
            onNode(isFocused() and hasSetTextAction()).performTextInput("Olives")
            settle()
            val made = runBlocking { app.notes.notes.first() }.first { it.id != app.list && it.title != "Plain" }
            assertEquals(1, runBlocking { app.notes.open(made.id) }.content.value.blocks.count { it.kind is BlockKind.Todo && it.text == "Olives" })
        }
    }

    @Test
    fun aCardOpensOverTheFingerInEitherDirection() {
        for (language in listOf(AppLanguage.English, AppLanguage.Arabic)) run(app(language = language)) {
            val button = onNodeWithTag("dock:create").fetchSemanticsNode().boundsInRoot
            onAllNodes(isRoot()).onFirst().performTouchInput { down(button.center) }
            mainClock.advanceTimeBy(600)
            settle()
            val card = onNodeWithTag("peek-card").fetchSemanticsNode().boundsInRoot
            assertEquals(language == AppLanguage.Arabic, button.center.x < 200f, "the button is mirrored")
            assertEquals(button.center.x < 200f, card.center.x < 200f, "the card is at $card in $language")
            onAllNodes(isRoot()).onFirst().performTouchInput { up() }
        }
    }

    @Test
    fun searchOpensUnderTheThumb() = run(app()) {
        onNodeWithTag("dock:search").performClick()
        settle()
        val field = onNode(hasSetTextAction()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(true, field.top > 600f, "the field is at ${field.top}")
    }

    @Test
    fun aGalleryCardSwipesToTheTrash() {
        val app = app(LibraryLayout.Gallery)
        run(app) {
            onNodeWithText("Plain").performTouchInput { swipeLeft(startX = centerX + 60f, endX = centerX - 200f) }
            settle()
            assertEquals(listOf("Shopping"), runBlocking { app.notes.notes.first().map { it.title } })
            onNodeWithText(EnglishStrings.movedToTrash(1)).assertIsDisplayed()
        }
    }

    @Test
    fun theCalendarHasAPlaceOnlyOnceItIsAdded() {
        run(app()) { onNodeWithTag("dock:calendar").assertDoesNotExist() }
        val app = app(dock = withCalendar)
        run(app) {
            onNodeWithTag("dock:calendar").performClick()
            settle()
            onNodeWithTag("calendar:days").assertIsDisplayed()
            onNodeWithTag("dock:calendar").assertIsSelected()
            // Its card has today's notes, and every other item still does what it did.
            onNodeWithTag("dock:todos").performClick()
            settle()
            onNodeWithTag("dock:todos").assertIsSelected()
            onNodeWithTag("calendar:days").assertDoesNotExist()
            holdAndSlideTo("dock:create", EnglishStrings.checklist)
            onNodeWithTag("dock:create").assertDoesNotExist()
            assertEquals(3, runBlocking { app.notes.notes.first() }.size)
        }
        run(app(dock = withCalendar)) {
            holdAndSlideTo("dock:calendar", "Plain")
            onNodeWithTag("dock:calendar").assertDoesNotExist()
        }
    }

    /** Glass only changes what the dock is made of. One long gesture stands for the rest: glass is slow to draw here. */
    @Test
    fun underGlassAHeldDockDoesWhatItDid() {
        val app = app(language = AppLanguage.Arabic, trying = setOf(Experiment.LiquidGlass))
        run(app) {
            holdAndSlideTo("dock:todos", "Milk")
            assertEquals(1, open(app))
            onNodeWithText(ArabicStrings.ticked("Milk")).assertIsDisplayed()
        }
    }

    private val withCalendar = bare.show(DockItem.Calendar, true)
    private val full = withCalendar.show(DockItem.Unfiled, true)

    /** The bar follows the settings while it is on the screen, and lights the place whose list is showing. */
    @Test
    fun theDockHoldsWhatSomeoneChoseInTheirOrder() {
        val app = app(dock = bare.show(DockItem.Search, false).show(DockItem.Pinned, true).inOrder(listOf(DockItem.Pinned, DockItem.Todos, DockItem.Notes)))
        run(app) {
            onNodeWithTag("dock:search").assertDoesNotExist()
            val places = listOf("dock:pinned", "dock:todos", "dock:notes", "dock:create").map { onNodeWithTag(it).fetchSemanticsNode().boundsInRoot.left }
            assertEquals(places.sorted(), places)
            onNodeWithTag("dock:notes").assertIsSelected()
            onNodeWithTag("dock:pinned").performClick()
            settle()
            onNodeWithTag("dock:pinned").assertIsSelected()
            holdAndSlideTo("dock:create", EnglishStrings.checklist)
            assertEquals(3, runBlocking { app.notes.notes.first() }.size)
        }
        run(app) {
            runBlocking { app.settings.update { it.copy(dock = full) } }
            settle()
            onNodeWithTag("dock:pinned").assertDoesNotExist()
            // What has no folder, behind a hold.
            holdAndSlideTo("dock:unfiled", "Plain")
            onNodeWithTag("dock:unfiled").assertDoesNotExist()
        }
    }

    @Test
    fun fivePlacesFitTheNarrowestPhone() = narrowest(emptySet())

    @Test
    fun fivePlacesOfGlassFitTheNarrowestPhone() = narrowest(setOf(Experiment.LiquidGlass))

    private fun narrowest(trying: Set<Experiment>) = runDesktopComposeUiTest(width = 320, height = 640) {
        val app = app(trying = trying, dock = full)
        setContent { SheafRoot(notes = app.notes, settings = app.settings) }
        settle()
        val places = listOf("dock:notes", "dock:todos", "dock:calendar", "dock:unfiled", "dock:search", "dock:create").map { onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
        assertEquals(true, places.zipWithNext().all { (a, b) -> a.right <= b.left }, "$places")
        assertEquals(true, places.all { it.width >= 36f && it.left >= 0f && it.right <= 320f }, "$places")
    }

    private fun ComposeUiTest.settle() = settleUi()
}
