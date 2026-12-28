// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import app.sheaf.core.model.Usage

/** Where a screen says that something was done, for what the repository can't see by itself. */
val LocalUsage = staticCompositionLocalOf { Usage.None }
