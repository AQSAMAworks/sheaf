// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.BackupRhythm
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * When the clock asks for the next backup, given when the [last] was: so many days on, at the plan's time of day. With
 * no backup yet that is [now], and without a rhythm it is null. It may lie in the past, after a phone was off.
 */
fun BackupPlan.dueAt(last: Long?, now: Long, zone: TimeZone): Long? {
    val period = when (every) {
        BackupRhythm.Off -> return null
        BackupRhythm.Daily -> DatePeriod(days = 1)
        BackupRhythm.Weekly -> DatePeriod(days = 7)
        BackupRhythm.Monthly -> DatePeriod(months = 1)
    }
    // A clock that was once set to a later year must not put the next one off until then.
    val from = last?.coerceAtMost(now) ?: return now
    val day = Instant.fromEpochMilliseconds(from).toLocalDateTime(zone).date + period
    return LocalDateTime(day, LocalTime(at / 60, at % 60)).toInstant(zone).toEpochMilliseconds()
}

/**
 * When to make the next backup, with [changed] notes to put in it that the last one lacks: [now] once enough of them
 * have changed or the clock has asked, later when it has yet to, and null when there is nothing to wait for. One that
 * would only repeat the last is never made, however late it is.
 */
fun BackupPlan.nextAt(last: Long?, changed: Int, now: Long, zone: TimeZone): Long? {
    if (changed > 0 && afterChanges in 1..changed) return now
    val due = dueAt(last, now, zone) ?: return null
    return if (due > now) due else if (changed > 0) now else null
}

/** Where Sheaf's own backups can go when nobody chose a folder. */
enum class AutoBackupPlace {
    /** Downloads, in a folder of Sheaf's. */
    Downloads,

    /** Nowhere: this system lets an app write only where it was shown to. */
    ChosenOnly,
}
