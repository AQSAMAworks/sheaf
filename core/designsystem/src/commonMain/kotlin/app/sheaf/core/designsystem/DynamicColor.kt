// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** Whether this platform can take its colours from the wallpaper (Android 12 and later). */
expect val dynamicColorAvailable: Boolean

/** The wallpaper's colour scheme, or null where the platform has none. */
@Composable
internal expect fun platformDynamicColorScheme(dark: Boolean): ColorScheme?
