// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.noteColor
import app.sheaf.core.designsystem.systemWeekStart
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.WeekStart
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth
import kotlin.time.Clock
import kotlin.time.Instant

// The calendar's reckoning: months as pages, days in weeks, notes on days. Nothing here draws.

/** The calendar's months as pages, from January of [FIRST_YEAR] to December of [LAST_YEAR]. */
internal const val FIRST_YEAR = 1900
internal const val LAST_YEAR = 2199
internal const val MONTH_PAGES = (LAST_YEAR - FIRST_YEAR + 1) * 12

internal fun monthPage(month: YearMonth): Int = ((month.year - FIRST_YEAR) * 12 + month.month.number - 1).coerceIn(0, MONTH_PAGES - 1)

internal fun pageMonth(page: Int): YearMonth = page.coerceIn(0, MONTH_PAGES - 1).let { YearMonth(FIRST_YEAR + it / 12, it % 12 + 1) }

/** The days of [month] in weeks that start on [weekStart] (1 Monday to 7), with null for the places before and after it. */
internal fun monthWeeks(month: YearMonth, weekStart: Int): List<List<LocalDate?>> {
    val before = (month.firstDay.dayOfWeek.isoDayNumber - weekStart + 7) % 7
    val places = List<LocalDate?>(before) { null } + List(month.numberOfDays) { LocalDate(month.year, month.month.number, it + 1) }
    return places.chunked(7).map { week -> week + List(7 - week.size) { null } }
}

/** The seven weekdays in the order a week that starts on [weekStart] has them. */
internal fun weekdays(weekStart: Int): List<Int> = List(7) { (weekStart - 1 + it) % 7 + 1 }

/** The first day of the week [day] is in. */
internal fun weekOf(day: LocalDate, weekStart: Int): LocalDate = day.minus(DatePeriod(days = (day.dayOfWeek.isoDayNumber - weekStart + 7) % 7))

/** The first day of a week, 1 (Monday) to 7: the setting's, or the one where the person lives. */
@Composable
internal fun firstWeekday(setting: WeekStart): Int = when (setting) {
    WeekStart.System -> systemWeekStart()
    WeekStart.Saturday -> 6
    WeekStart.Sunday -> 7
    WeekStart.Monday -> 1
}

internal fun dayOf(time: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone).date

/** What a day of the calendar shows: how many notes, their colours (few, each once, newest first) and an emoji of one. */
internal data class DayMarks(val count: Int, val colors: List<String> = emptyList(), val emoji: String? = null)

/** The most colours one day wears: any more and none of them can be told apart. */
private const val DAY_COLORS = 3

/** [library] by the day each note is about, newest first in a day. */
internal fun notesByDay(library: List<NoteSummary>, zone: TimeZone): Map<LocalDate, List<NoteSummary>> =
    library.sortedByDescending { it.date }.groupBy { dayOf(it.date, zone) }

/** How [notes], all of one day, mark it. A note without a colour of its own wears its folder's, as its page does. */
internal fun dayMarks(notes: List<NoteSummary>, folders: Map<FolderId, Folder>): DayMarks = DayMarks(
    count = notes.size,
    colors = notes.mapNotNull { noteColor(it.details.color, it.folder?.let(folders::get)?.color) }.distinct().take(DAY_COLORS),
    emoji = notes.firstNotNullOfOrNull { it.details.emoji?.takeIf(String::isNotBlank) },
)

/** How strongly a day or a month is filled, 0 to 1, for [count] notes: one already shows, and four are as full as it gets. */
internal fun fillStrength(count: Int): Float = when {
    count <= 0 -> 0f
    count == 1 -> 0.45f
    count == 2 -> 0.65f
    count == 3 -> 0.82f
    else -> 1f
}

/** The moment for a note started now but about [day]: this time of day there. Null for today, which needs no date. */
internal fun momentOn(day: LocalDate, now: Long, zone: TimeZone): Long? {
    val here = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone)
    if (day == here.date) return null
    return LocalDateTime(day, here.time).toInstant(zone).toEpochMilliseconds()
}

/** Today's notes and the ones dated after it, soonest first. */
internal fun todayAndNext(library: List<NoteSummary>, now: Long, zone: TimeZone, count: Int): List<NoteSummary> {
    val today = dayOf(now, zone)
    return library.filter { dayOf(it.date, zone) >= today }.sortedBy { it.date }.take(count)
}

/** A day by its name, with the year when it isn't this one: "Monday, December 21". */
internal fun dayName(day: LocalDate, today: LocalDate, strings: SheafStrings): String =
    strings.calendarDay(day.dayOfWeek.isoDayNumber, day.day, day.month.number, day.year.takeIf { it != today.year })

internal fun monthTitle(month: YearMonth, strings: SheafStrings): String = strings.calendarMonth(month.month.number, month.year)

/**
 * Where the calendar is: the month on show, the day picked in it (none shows the whole month), and whether the year's
 * months are open instead. It starts at today and follows it until it is turned.
 */
@Stable
class CalendarState internal constructor(shown: Int? = null, picked: Int? = null, choosing: Boolean = false) {
    private var page by mutableStateOf(shown)

    internal var day by mutableStateOf(picked?.let { LocalDate.fromEpochDays(it) })
        private set

    /** The months of a year are open over the days. Back and Esc close them first. */
    internal var choosing by mutableStateOf(choosing)

    /** The days hold the keyboard's focus, so the arrows are theirs and not the list's. */
    internal var focused by mutableStateOf(false)

    internal val keys = FocusRequester()

    /** Gives the days the keyboard, so the arrows go on from a day just picked with a click. */
    internal fun takeKeys() {
        runCatching { keys.requestFocus() }
    }

    /** The days have had the keyboard once since the calendar was opened. */
    internal var greeted = false

    internal fun page(today: LocalDate): Int = page ?: monthPage(today.yearMonth)

    internal fun month(today: LocalDate): YearMonth = pageMonth(page(today))

    /** Turns to a month; a day picked in another is let go. */
    internal fun turnTo(to: Int) {
        page = to.coerceIn(0, MONTH_PAGES - 1)
        if (day?.let { monthPage(it.yearMonth) } != page) day = null
    }

    /** Picks [date] and turns to its month; null picks the whole month again. */
    internal fun pick(date: LocalDate?) {
        if (date != null) {
            if (date.year !in FIRST_YEAR..LAST_YEAR) return
            page = monthPage(date.yearMonth)
        }
        day = date
    }

    /** Moves the picked day, or picks where to start from: today when its month is on show, else the month's first day. */
    internal fun step(days: Int, today: LocalDate) = pick(day?.plus(DatePeriod(days = days)) ?: cursor(today))

    /** The day the keyboard is at. */
    internal fun cursor(today: LocalDate): LocalDate = day ?: today.takeIf { it.yearMonth == month(today) } ?: month(today).firstDay

    /** Turns [months] on or back; a picked day goes with it, to the same day there or the month's last. */
    internal fun stepMonths(months: Int, today: LocalDate) {
        val from = day
        if (from == null) turnTo(page(today) + months) else pick(from.plus(DatePeriod(months = months)))
    }

    /** Turns [months] on or back, for a caller that doesn't reckon in dates. */
    fun turn(months: Int) = stepMonths(months, Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date)

    /** Picks the day [epochDay] counts from 1970, for a caller that doesn't reckon in dates. */
    fun open(epochDay: Long) = pick(LocalDate.fromEpochDays(epochDay))

    /** Opens at [epochDay], or with the months open, for the capture harness and tests. */
    fun start(epochDay: Long?, choosing: Boolean) {
        epochDay?.let(::open)
        this.choosing = choosing
    }

    /** When a note started from here is about, or null for simply now. */
    fun noteDate(): Long? = day?.let { momentOn(it, Clock.System.now().toEpochMilliseconds(), TimeZone.currentSystemDefault()) }

    internal fun reset() {
        page = null
        day = null
        choosing = false
        greeted = false
    }

    internal fun save(): List<Int?> = listOf(page, day?.toEpochDays()?.toInt(), if (choosing) 1 else 0)

    internal companion object {
        fun restore(saved: List<Int?>) = CalendarState(saved[0], saved[1], saved[2] == 1)
    }
}
