// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

actual val dynamicColorAvailable: Boolean = false

@Composable
internal actual fun platformDynamicColorScheme(dark: Boolean): ColorScheme? = null
