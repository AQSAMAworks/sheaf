// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.time.temporal.WeekFields

@Composable
actual fun systemHours24(): Boolean {
    val context = LocalContext.current
    // Changing the system's clock recreates nothing, but it does come with a new configuration on resume.
    return remember(context, LocalConfiguration.current) { DateFormat.is24HourFormat(context) }
}

@Composable
actual fun systemWeekStart(): Int {
    val locales = LocalConfiguration.current.locales
    return remember(locales) { WeekFields.of(locales[0]).firstDayOfWeek.value }
}
