package app.sheaf.feature.editor

import app.sheaf.core.designsystem.Elapsed
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The time from [then] to [now] in milliseconds, with days counted by the calendar, as the note lists count them. */
internal fun elapsedSince(then: Long, now: Long, zone: TimeZone = TimeZone.currentSystemDefault()): Elapsed {
    fun day(time: Long) = Instant.fromEpochMilliseconds(time).toLocalDateTime(zone).date
    return Elapsed.between(then, now, calendarDays = day(then).daysUntil(day(now)))
}
