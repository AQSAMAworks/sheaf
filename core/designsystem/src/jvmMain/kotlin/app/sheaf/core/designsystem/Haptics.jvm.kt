// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedback

@Composable
internal actual fun crispHaptics(device: HapticFeedback): HapticFeedback = device
