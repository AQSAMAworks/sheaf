// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.DateGroup
import app.sheaf.core.designsystem.Stamp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Splits a newest-first list into Today, Yesterday, the previous 7 and 30 days, the months of this year and then
 * whole years. Groups keep the list's order; an item edited in the future counts as today.
 */
internal fun <T> groupByDate(items: List<T>, now: Long, zone: TimeZone, time: (T) -> Long): List<Pair<DateGroup, List<T>>> {
    val today = localDate(now, zone)
    val groups = LinkedHashMap<DateGroup, MutableList<T>>()
    for (item in items) groups.getOrPut(dateGroup(localDate(time(item), zone), today)) { mutableListOf() }.add(item)
    return groups.map { (group, list) -> group to list }
}

internal fun dateGroup(day: LocalDate, today: LocalDate): DateGroup {
    val days = day.daysUntil(today)
    return when {
        days <= 0 -> DateGroup.Today
        days == 1 -> DateGroup.Yesterday
        days < 7 -> DateGroup.Previous7Days
        days < 30 -> DateGroup.Previous30Days
        day.year == today.year -> DateGroup.Month(day.year, day.month.number)
        else -> DateGroup.Year(day.year)
    }
}

/** When a search looks for a note's last edit: days counted by the calendar, as the list's own groups are. */
internal enum class SearchPeriod { Today, Last7Days, Last30Days, ThisYear, Older }

/** Whether a note edited at [time] falls in [period]; an edit in the future counts as today. */
internal fun inPeriod(time: Long, period: SearchPeriod, now: Long, zone: TimeZone): Boolean {
    val day = localDate(time, zone)
    val today = localDate(now, zone)
    val days = day.daysUntil(today)
    return when (period) {
        SearchPeriod.Today -> days <= 0
        SearchPeriod.Last7Days -> days < 7
        SearchPeriod.Last30Days -> days < 30
        SearchPeriod.ThisYear -> day.year >= today.year
        SearchPeriod.Older -> day.year < today.year
    }
}

/** What a list shows beside a note edited at [time]. */
internal fun stamp(time: Long, now: Long, zone: TimeZone): Stamp {
    val at = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone)
    val today = localDate(now, zone)
    val days = at.date.daysUntil(today)
    return when {
        days <= 0 -> Stamp.Time(at.hour, at.minute)
        days == 1 -> Stamp.Yesterday
        days < 7 -> Stamp.Weekday(at.date.dayOfWeek.isoDayNumber)
        else -> Stamp.Date(at.date.day, at.date.month.number, at.date.year, thisYear = at.date.year == today.year)
    }
}

private fun localDate(time: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone).date
