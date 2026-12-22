// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.Stamp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** [millis] as a day and a time where this device is. */
internal fun localTime(millis: Long, zone: TimeZone = TimeZone.currentSystemDefault()): LocalDateTime =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)

internal fun LocalDateTime.millis(zone: TimeZone = TimeZone.currentSystemDefault()): Long = toInstant(zone).toEpochMilliseconds()

/** The day and time under a title: "Tue, Dec 22  8:31 PM", with the year when it isn't this one. */
internal fun SheafStrings.noteDayLabel(millis: Long, now: Long = Clock.System.now().toEpochMilliseconds()): String {
    val at = localTime(millis)
    val year = at.year.takeIf { it != localTime(now).year }
    return dayChip(at.dayOfWeek.isoDayNumber, at.day, at.month.number, year) + "  " + stamp(Stamp.Time(at.hour, at.minute))
}

/** The times a reminder is offered at, those still to come: an hour on, this evening, tomorrow morning and a week on. */
internal enum class RemindAt {
    InAnHour,
    Tonight,
    Tomorrow,
    NextWeek,
    ;

    /** When this is, seen from [now]; null when it has passed (this evening, at night). */
    fun from(now: LocalDateTime, zone: TimeZone): Long? {
        fun on(day: LocalDate, hour: Int) = LocalDateTime(day, LocalTime(hour, 0)).millis(zone)
        return when (this) {
            InAnHour -> now.millis(zone) + 60 * 60 * 1000
            Tonight -> on(now.date, 19).takeIf { now.hour < 18 }
            Tomorrow -> on(now.date.plus(1, DateTimeUnit.DAY), 9)
            NextWeek -> on(now.date.plus(7, DateTimeUnit.DAY), 9)
        }
    }
}

/** Picks a day; the picker speaks of days in UTC, so the day is carried over by its date, not its instant. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDialog(day: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val state = rememberDatePickerState(initialSelectedDateMillis = LocalDateTime(day, LocalTime(0, 0)).millis(TimeZone.UTC))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = state.selectedDateMillis != null, onClick = { state.selectedDateMillis?.let { onPick(localTime(it, TimeZone.UTC).date) } }) { Text(strings.done) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(time: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    // Half past two in the afternoon reads "14:30" only on a 24-hour clock.
    val hours24 = "14" in strings.stamp(Stamp.Time(14, 30))
    val state = rememberTimePickerState(time.hour, time.minute, hours24)
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.changeTime) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime(state.hour, state.minute)) }) { Text(strings.done) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    ) { TimePicker(state) }
}
