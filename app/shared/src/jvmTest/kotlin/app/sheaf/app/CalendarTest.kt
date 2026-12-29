// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.longClick
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.NoDeviceLock
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The calendar in the app, what a locked note keeps to itself in a list, and boxes ticked by sliding. */
@OptIn(ExperimentalTestApi::class)
class CalendarTest {
    private class App(val notes: NoteRepository, val settings: SettingsRepository)

    private fun app(change: AppSettings.() -> AppSettings = { copy(language = AppLanguage.English) }): App {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-calendar").toString())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        return App(NoteRepository(store, scope = scope, io = Dispatchers.IO), SettingsRepository(store, scope, Dispatchers.IO)).also {
            runBlocking { it.settings.update { settings -> settings.change() } }
        }
    }

    private fun App.note(markdown: String, details: NoteDetails.() -> NoteDetails = { this }): NoteId = runBlocking {
        notes.importMarkdown(markdown).also { id -> notes.changeDetails(id, details) }
    }

    private fun App.all() = runBlocking { notes.notes.first() }

    /** A day of this month other than today, and its moment. */
    private val today = LocalDate.now()
    private val other: LocalDate = if (today.dayOfMonth > 15) today.withDayOfMonth(9) else today.withDayOfMonth(20)
    private fun LocalDate.noon() = atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun run(app: App, width: Int = 400, start: ShellStart = ShellStart(ShellRoute(ViewKey.Calendar)), block: ComposeUiTest.() -> Unit) =
        runDesktopComposeUiTest(width = width, height = 800) {
            setContent { SheafRoot(notes = app.notes, settings = app.settings, start = start) }
            settle()
            block()
        }

    @Test
    fun aPickedDayListsItsNotesAndANewOneLandsOnIt() {
        val app = app()
        app.note("# Dentist\n\nWords") { copy(date = other.noon()) }
        app.note("# Shopping\n\nWords")
        run(app) {
            onNodeWithTag("day:$other").performClick()
            settle()
            onNodeWithTag("day:$other").assertIsSelected()
            onNodeWithText("Dentist").assertIsDisplayed()
            onNodeWithText("Shopping").assertDoesNotExist()
            onNodeWithTag("calendar:new").performClick()
            settle()
            onNode(isFocused() and hasSetTextAction()).performTextInput("Toothpaste")
            settle()
            val made = app.all().single { it.title != "Dentist" && it.title != "Shopping" }
            assertEquals(other, Instant.ofEpochMilli(made.date).atZone(ZoneId.systemDefault()).toLocalDate())
        }
    }

    @Test
    fun aNoteForTodayIsPlainlyNew() {
        val app = app()
        run(app) {
            onNodeWithTag("day:$today").performClick()
            settle()
            onNodeWithTag("calendar:new").performClick()
            settle()
            onNode(isFocused() and hasSetTextAction()).performTextInput("Now")
            settle()
            assertNull(app.all().single().details.date)
        }
    }

    @Test
    fun theMonthTurnsByButtonSwipeAndKeyAndTodayComesBack() {
        val month = YearMonth.now()
        fun name(m: YearMonth) = EnglishStrings.calendarMonth(m.monthValue, m.year)
        run(app(), width = 1000) {
            onNodeWithTag("calendar:today").assertDoesNotExist()
            onNodeWithContentDescription(EnglishStrings.nextMonth).performClick()
            settle()
            onNodeWithText(name(month.plusMonths(1))).assertIsDisplayed()
            onNodeWithTag("day:${month.plusMonths(1).atDay(1)}").assertIsDisplayed()
            onNodeWithTag("calendar:days").performTouchInput { swipeLeft(startX = right - 40f, endX = left + 40f) }
            settle()
            onNodeWithText(name(month.plusMonths(2))).assertIsDisplayed()
            onNodeWithTag("calendar:today").performClick()
            settle()
            onNodeWithTag("day:$today").assertIsSelected()
            // The days have the keyboard: the arrows walk them, and a page is a month.
            onNodeWithTag("calendar:days").performKeyInput { pressKey(Key.DirectionRight) }
            settle()
            onNodeWithTag("day:${today.plusDays(1)}").assertIsSelected()
            onNodeWithTag("calendar:days").performKeyInput { pressKey(Key.PageUp) }
            settle()
            onNodeWithTag("day:${today.plusDays(1).minusMonths(1)}").assertIsSelected()
            onNodeWithTag("calendar:days").performMouseInput {
                moveTo(center)
                scroll(1f)
            }
            settle()
            onNodeWithText(name(YearMonth.from(today.plusDays(1)))).assertIsDisplayed()
        }
    }

    @Test
    fun aMonthIsChosenFromItsYear() {
        val app = app()
        run(app) {
            onNodeWithTag("calendar:month").performClick()
            settle()
            onNodeWithText("2027").performClick()
            settle()
            onNodeWithContentDescription("February 2027, " + EnglishStrings.noteCount(0)).performClick()
            settle()
            onNodeWithTag("day:2027-02-28").assertIsDisplayed()
            onNodeWithTag("day:2027-02-29").assertDoesNotExist()
        }
    }

    @Test
    fun inArabicTheDaysRunFromTheRightAndTheLeftArrowGoesOn() = run(app { copy(language = AppLanguage.Arabic) }, width = 1000) {
        // Two days of one week in the middle of the month.
        val week = (8..21).map { today.withDayOfMonth(it) }.map { it to onNodeWithTag("day:$it").fetchSemanticsNode().boundsInRoot }
        val (first, second) = week.zipWithNext().first { (a, b) -> a.second.top == b.second.top }
        assertTrue(first.second.left > second.second.left)
        onNodeWithTag("day:${first.first}").performClick()
        settle()
        onNodeWithTag("calendar:days").performKeyInput { pressKey(Key.DirectionLeft) }
        settle()
        onNodeWithTag("day:${second.first}").assertIsSelected()
        onNodeWithContentDescription(ArabicStrings.nextMonth).assertIsDisplayed()
    }

    @Test
    fun theDrawersWeekOpensTheCalendar() = run(app().also { it.note("# One\n\nWords") }, start = ShellStart(drawerOpen = true)) {
        onNodeWithTag("week:calendar").performClick()
        settle()
        onNodeWithTag("calendar:days").assertIsDisplayed()
    }

    @Test
    fun aLockedNoteKeepsItsWordsAndIsNotCopied() {
        val app = app()
        app.note("# Diary\n\nSecret words") { copy(locked = true) }
        app.note("# Open\n\nPlain words")
        run(app, start = ShellStart()) {
            onNodeWithText("Secret", substring = true).assertDoesNotExist()
            onNodeWithText(EnglishStrings.lockedPreview).assertIsDisplayed()
            onNodeWithText("Open").performTouchInput { longClick() }
            settle()
            onNodeWithText(EnglishStrings.duplicateNotes).assertIsDisplayed()
            onNodeWithText("Diary").performClick()
            settle()
            onNodeWithText(EnglishStrings.duplicateNotes).assertDoesNotExist()
            onNodeWithText(EnglishStrings.move).assertIsDisplayed()
        }
    }

    @Test
    fun theRailReachesItsLastItemInAShortWindow() = runDesktopComposeUiTest(width = 1000, height = 560) {
        val app = app()
        setContent { SheafRoot(notes = app.notes, settings = app.settings) }
        settle()
        onNodeWithText(EnglishStrings.settings).performScrollTo().assertIsDisplayed()
    }

    private class Lock(override val available: Boolean, val passes: Boolean) : DeviceLock {
        var asked = 0
        override suspend fun unlock(reason: String): Boolean = passes.also { asked++ }
    }

    /** What an export of a locked note and an open one writes past [lock]; null when nothing is saved. */
    private fun export(lock: DeviceLock): List<String>? {
        val app = app()
        app.note("# Diary\n\nSecret words") { copy(locked = true) }
        app.note("# Open\n\nPlain words")
        var saved: List<String>? = null
        val commands = MutableSharedFlow<AppCommand>(extraBufferCapacity = 1)
        runDesktopComposeUiTest(width = 400, height = 800) {
            setContent {
                CompositionLocalProvider(LocalDeviceLock provides lock) {
                    SheafRoot(notes = app.notes, settings = app.settings, commands = commands, saveExport = { all -> saved = all.map { it.first }.sorted(); true })
                }
            }
            settle()
            commands.tryEmit(AppCommand.ExportAll)
            settle()
            if (lock === NoDeviceLock) onNodeWithText(EnglishStrings.exportedWithoutLocked(1, 1)).assertIsDisplayed()
        }
        return saved
    }

    @Test
    fun lockedNotesAreExportedOnlyPastTheUnlock() {
        assertEquals(listOf("Diary", "Open"), export(Lock(available = true, passes = true)))
        assertNull(export(Lock(available = true, passes = false)))
        assertEquals(listOf("Open"), export(NoDeviceLock))
    }

    private fun todoApp(trying: Boolean) = app { copy(language = AppLanguage.English, experiments = if (trying) setOf(Experiment.PaintTicks) else emptySet()) }
        .also { it.note("# List\n\n- [ ] One\n- [ ] Two\n- [ ] Three\n- [ ] Four\n") }

    /** Slides from the first box to the third, after resting there [restMillis]. */
    private fun ComposeUiTest.slideDown(restMillis: Long) {
        val boxes = onAllNodes(isToggleable()).fetchSemanticsNodes().map { it.boundsInRoot }
        val from = Offset(boxes[0].left + 12f, boxes[0].center.y)
        onNodeWithTag("dock:todos").performTouchInput {
            val at = from - Offset(boundsOf(this@slideDown).left, boundsOf(this@slideDown).top)
            down(at)
            advanceEventTime(restMillis)
            repeat(10) { step -> moveTo(at + Offset(0f, (boxes[2].center.y - boxes[0].center.y) * (step + 1) / 10f), delayMillis = 16) }
            up()
        }
        settle()
    }

    private fun boundsOf(test: ComposeUiTest) = test.onNodeWithTag("dock:todos").fetchSemanticsNode().boundsInRoot

    @Test
    fun aSlideDownTheBoxesTicksThemAndOneUndoBringsThemBack() {
        val app = todoApp(trying = true)
        run(app, start = ShellStart(ShellRoute(ViewKey.Todos))) {
            slideDown(restMillis = 150)
            assertEquals(1, app.all().single().openTodos)
            onNodeWithText(EnglishStrings.tickedCount(3)).assertIsDisplayed()
            onNodeWithText(EnglishStrings.undoAction).performClick()
            settle()
            assertEquals(4, app.all().single().openTodos)
            // A flick over the same boxes is a scroll, and a tap is still a tap.
            slideDown(restMillis = 0)
            assertEquals(4, app.all().single().openTodos)
            onNodeWithText("Two").performClick()
            settle()
            assertEquals(3, app.all().single().openTodos)
        }
    }

    @Test
    fun withoutTheExperimentASlideTicksNothing() {
        val app = todoApp(trying = false)
        run(app, start = ShellStart(ShellRoute(ViewKey.Todos))) {
            slideDown(restMillis = 150)
            assertEquals(4, app.all().single().openTodos)
        }
    }

    private fun ComposeUiTest.settle() = repeat(4) {
        awaitQuietBackground(checks = 3, everyMillis = 15, atMostMillis = 2000)
        waitForIdle()
    }
}
