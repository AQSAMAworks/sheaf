// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarDaysTest {
    private val baghdad = TimeZone.of("Asia/Baghdad")
    private val losAngeles = TimeZone.of("America/Los_Angeles")

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0, zone: TimeZone = baghdad) =
        LocalDateTime(year, month, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun note(id: String, made: Long, details: NoteDetails = NoteDetails(), folder: FolderId? = null, pinned: Boolean = false) =
        NoteSummary(NoteId(id), id, "", createdAt = made, updatedAt = made, trashed = false, details = details, folder = folder, pinned = pinned)

    @Test
    fun aMonthHoldsEachOfItsDaysOnceUnderItsWeekdayWhereverTheWeekStarts() {
        for (start in 1..7) for (year in 2023..2029) for (number in 1..12) {
            val month = YearMonth(year, number)
            val weeks = monthWeeks(month, start)
            val where = "$month, week from $start"
            assertTrue(weeks.all { it.size == 7 }, where)
            assertEquals(List(month.numberOfDays) { LocalDate(year, number, it + 1) }, weeks.flatten().filterNotNull(), where)
            for (week in weeks) week.forEachIndexed { place, day -> if (day != null) assertEquals(weekdays(start)[place], day.dayOfWeek.isoDayNumber, where) }
            // No week is empty, and only the ends have gaps.
            assertTrue(weeks.all { week -> week.any { it != null } }, where)
            assertTrue(weeks.drop(1).dropLast(1).all { week -> week.none { it == null } }, where)
        }
    }

    @Test
    fun leapDaysComeWhenTheyShould() {
        fun last(year: Int) = monthWeeks(YearMonth(year, 2), 1).flatten().filterNotNull().last().day
        assertEquals(listOf(29, 28, 29, 28), listOf(2028, 2027, 2000, 2100).map(::last))
        // Four weeks to the day: February 2027 begins on a Monday.
        assertEquals(4, monthWeeks(YearMonth(2027, 2), 1).size)
        assertEquals(5, monthWeeks(YearMonth(2027, 2), 7).size)
        assertEquals(6, monthWeeks(YearMonth(2026, 8), 1).size)
    }

    @Test
    fun monthsTurnAcrossYearsAsPages() {
        for (page in 0 until MONTH_PAGES) assertEquals(page, monthPage(pageMonth(page)))
        assertEquals(YearMonth(2027, 1), pageMonth(monthPage(YearMonth(2026, 12)) + 1))
        assertEquals(YearMonth(FIRST_YEAR, 1), pageMonth(-5))
        assertEquals(YearMonth(LAST_YEAR, 12), pageMonth(MONTH_PAGES + 5))
    }

    @Test
    fun aWeekBeginsOnItsFirstDayAcrossTheYear() {
        val friday = LocalDate(2027, 1, 1)
        assertEquals(LocalDate(2026, 12, 28), weekOf(friday, 1))
        assertEquals(LocalDate(2026, 12, 26), weekOf(friday, 6))
        assertEquals(LocalDate(2026, 12, 27), weekOf(friday, 7))
        assertEquals(friday, weekOf(friday, 5))
        assertEquals(listOf(6, 7, 1, 2, 3, 4, 5), weekdays(6))
    }

    @Test
    fun aNoteIsOnItsOwnDateOrElseTheDayItWasMadeWhereThePersonIs() {
        val late = note("late", at(2026, 12, 21, 23, 30))
        val dated = note("dated", at(2026, 12, 1), NoteDetails(date = at(2026, 12, 25, 9)))
        assertEquals(mapOf(LocalDate(2026, 12, 25) to listOf("dated"), LocalDate(2026, 12, 21) to listOf("late")), notesByDay(listOf(late, dated), baghdad).mapValues { (_, l) -> l.map { it.title } })
        // The same moment is still the afternoon of the 21st there; a note just past midnight in Baghdad is a day earlier.
        val early = note("early", at(2026, 12, 21, 0, 30))
        assertEquals(LocalDate(2026, 12, 21), notesByDay(listOf(early), baghdad).keys.single())
        assertEquals(LocalDate(2026, 12, 20), notesByDay(listOf(early), losAngeles).keys.single())
    }

    @Test
    fun aDayWearsItsNotesColoursAndAnEmoji() {
        val work = FolderId("work")
        val folders = mapOf(work to Folder(work, "Work", null, 1, color = "indigo"))
        val day = at(2026, 12, 21)
        val marks = dayMarks(
            listOf(
                note("plain", day),
                note("filed", day, folder = work),
                note("own", day, NoteDetails(color = "rose", emoji = "🌊"), folder = work),
                note("rose too", day, NoteDetails(color = "rose", emoji = "🍲")),
                note("none", day, NoteDetails(color = "none"), folder = work),
                note("teal", day, NoteDetails(color = "teal")),
                note("amber", day, NoteDetails(color = "amber")),
            ),
            folders,
        )
        assertEquals(DayMarks(7, listOf("indigo", "rose", "teal"), "🌊"), marks)
        assertEquals(listOf(0f, 1f), listOf(fillStrength(0), fillStrength(9)))
        assertTrue((0..4).zipWithNext().all { (a, b) -> fillStrength(a) < fillStrength(b) })
    }

    @Test
    fun aNoteForAnotherDayTakesTheTimeItIsNow() {
        val now = at(2026, 12, 22, 15, 20)
        assertNull(momentOn(LocalDate(2026, 12, 22), now, baghdad))
        assertEquals(at(2026, 12, 3, 15, 20), momentOn(LocalDate(2026, 12, 3), now, baghdad))
        // 02:30 doesn't exist on the day the clocks go forward; the note still lands on that day.
        val night = at(2026, 12, 22, 2, 30, losAngeles)
        val spring = LocalDate(2027, 3, 14)
        assertEquals(spring, dayOf(momentOn(spring, night, losAngeles)!!, losAngeles))
    }

    @Test
    fun aMonthIsListedByDayNewestFirstAndADayAsOneRun() {
        val list = listOf(note("a", at(2026, 12, 3)), note("pinned", at(2026, 12, 21, 8), pinned = true), note("b", at(2026, 12, 21, 20)))
        assertEquals(
            listOf(SectionTitle.Day(LocalDate(2026, 12, 21)) to listOf("b", "pinned"), SectionTitle.Day(LocalDate(2026, 12, 3)) to listOf("a")),
            daySections(list, baghdad, headings = true).map { s -> s.title to s.notes.map { it.title } },
        )
        assertEquals(listOf(null), daySections(list, baghdad, headings = false).map { it.title })
        assertEquals(emptyList(), daySections(emptyList(), baghdad, headings = false))
    }

    @Test
    fun theDocksCardBeginsWithTodayAndGoesOn() {
        val now = at(2026, 12, 22, 15)
        val list = listOf(
            note("yesterday", at(2026, 12, 21)),
            note("this morning", at(2026, 12, 22, 7)),
            note("party", at(2026, 12, 1), NoteDetails(date = at(2026, 12, 31))),
            note("dentist", at(2026, 12, 2), NoteDetails(date = at(2026, 12, 23))),
        )
        assertEquals(listOf("this morning", "dentist", "party"), todayAndNext(list, now, baghdad, 4).map { it.title })
        assertEquals(1, todayAndNext(list, now, baghdad, 1).size)
    }

    @Test
    fun theCalendarFollowsTodayUntilItIsTurnedAndLetsADayGoWithItsMonth() {
        val today = LocalDate(2026, 12, 22)
        val state = CalendarState()
        assertEquals(YearMonth(2026, 12), state.month(today))
        assertEquals(YearMonth(2027, 1), state.month(LocalDate(2027, 1, 1)))
        state.step(1, today)
        assertEquals(today, state.day, "the first key picks where it starts")
        state.step(14, today)
        assertEquals(LocalDate(2027, 1, 5), state.day)
        assertEquals(YearMonth(2027, 1), state.month(today))
        state.turnTo(state.page(today) - 1)
        assertNull(state.day)
        assertEquals(today, state.cursor(today))
        state.pick(LocalDate(2027, 1, 31))
        state.stepMonths(1, today)
        assertEquals(LocalDate(2027, 2, 28), state.day)
        assertEquals(state.day, CalendarState.restore(state.save()).day)
        state.reset()
        assertEquals(YearMonth(2026, 12), state.month(today))
    }

    @Test
    fun theDockHasTheCalendarOnlyWhileItIsTried() {
        assertEquals(listOf(DockPlace.Notes, DockPlace.Todos, DockPlace.Search, DockPlace.Create), dockPlaces(calendar = false))
        assertEquals(DOCK_CREATE, dockPlaces(calendar = false).indexOf(DockPlace.Create))
        assertEquals(DockPlace.Calendar, dockPlaces(calendar = true)[2])
    }
}
