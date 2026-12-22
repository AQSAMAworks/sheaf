// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
actual fun systemHours24(): Boolean = remember {
    val pattern = (DateFormat.getTimeInstance(DateFormat.SHORT) as? SimpleDateFormat)?.toPattern().orEmpty()
    // `a` is AM and PM, `B` a period such as "in the morning".
    pattern.isNotEmpty() && 'a' !in pattern && 'B' !in pattern
}

@Composable
actual fun systemWeekStart(): Int = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek.value }
