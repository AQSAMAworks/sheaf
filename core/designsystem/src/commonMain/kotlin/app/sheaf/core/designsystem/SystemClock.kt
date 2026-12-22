// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable

/** Whether the system shows times on the 24-hour clock. */
@Composable
expect fun systemHours24(): Boolean

/** The first day of the week where the person lives, by the system's region: 1 (Monday) to 7. */
@Composable
expect fun systemWeekStart(): Int
