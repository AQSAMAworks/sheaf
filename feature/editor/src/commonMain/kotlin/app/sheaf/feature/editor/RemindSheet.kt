// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import app.sheaf.core.designsystem.motion.squish

/** When to remind of the note: a few likely times, each with the moment it means, or a day and a time picked by hand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RemindSheet(current: Long?, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val zone = TimeZone.currentSystemDefault()
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    var picking by remember { mutableStateOf(false) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    if (!picking) {
        SheafSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).navigationBarsPadding()) {
                Text(
                    current?.let { strings.reminderAt(strings.noteDayLabel(it, now)) } ?: strings.remindMe,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                for (choice in RemindAt.entries) {
                    val at = choice.from(localTime(now), zone) ?: continue
                    val (icon, label) = when (choice) {
                        RemindAt.InAnHour -> Icons.Rounded.HourglassEmpty to strings.remindInAnHour
                        RemindAt.Tonight -> Icons.Rounded.Bedtime to strings.remindTonight
                        RemindAt.Tomorrow -> Icons.Rounded.WbSunny to strings.remindTomorrow
                        RemindAt.NextWeek -> Icons.Rounded.DateRange to strings.remindNextWeek
                    }
                    Choice(icon, label, strings.noteDayLabel(at, now)) { onPick(at) }
                }
                Choice(Icons.Rounded.EditCalendar, strings.remindPick, null) { picking = true }
                if (current != null) Choice(Icons.Rounded.NotificationsOff, strings.removeReminder, null) { onPick(null) }
            }
        }
        return
    }
    val start = localTime(current?.takeIf { it > now } ?: (now + 60 * 60 * 1000))
    when (val picked = day) {
        null -> DayDialog(start.date, onPick = { day = it }, onDismiss = onDismiss)
        else -> TimeDialog(start.time, onPick = { onPick(LocalDateTime(picked, it).millis(zone)) }, onDismiss = onDismiss)
    }
}

@Composable
private fun Choice(icon: ImageVector, label: String, value: String?, onClick: () -> Unit) {
    ListItem(
        onClick = onClick,
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = value?.let { { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.padding(horizontal = 8.dp).squish(),
    ) { Text(label) }
}
