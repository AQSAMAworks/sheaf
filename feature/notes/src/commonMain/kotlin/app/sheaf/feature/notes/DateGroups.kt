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

/** What a list shows beside a note edited at [time]. */
internal fun stamp(time: Long, now: Long, zone: TimeZone): Stamp {
    val at = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone)
    val days = at.date.daysUntil(localDate(now, zone))
    return when {
        days <= 0 -> Stamp.Time(at.hour, at.minute)
        days == 1 -> Stamp.Yesterday
        days < 7 -> Stamp.Weekday(at.date.dayOfWeek.isoDayNumber)
        else -> Stamp.Date(at.date.day, at.date.month.number, at.date.year)
    }
}

private fun localDate(time: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone).date
