// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** When a to-do was done, in words: "Done today, 3:12 PM", or the day and the year where it isn't this one. */
fun SheafStrings.doneLine(at: Long, now: Long = Clock.System.now().toEpochMilliseconds(), zone: TimeZone = TimeZone.currentSystemDefault()): String {
    val then = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
    val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
    val ago = then.date.daysUntil(today)
    val day = if (ago == 0 || ago == 1) null else stamp(Stamp.Date(then.date.day, then.date.month.number, then.date.year, thisYear = then.date.year == today.year))
    return doneOn(day, yesterday = ago == 1, stamp(Stamp.Time(then.hour, then.minute)))
}
