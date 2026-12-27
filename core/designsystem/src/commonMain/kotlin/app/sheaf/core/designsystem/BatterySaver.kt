// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable
import app.sheaf.core.model.AppSettings

/** Whether the device is saving its battery now. What costs the most to draw rests meanwhile. */
@Composable
expect fun batterySaverOn(): Boolean

/** Whether glass and the opening animation rest now: someone asked for lighter effects, or the battery is being saved. */
@Composable
fun glassRests(settings: AppSettings): Boolean = settings.lighterEffects || batterySaverOn()
