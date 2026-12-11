// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.Composable

/** The system Back gesture or button, where the platform has one. */
@Composable
internal expect fun BackHandler(enabled: Boolean, onBack: () -> Unit)
