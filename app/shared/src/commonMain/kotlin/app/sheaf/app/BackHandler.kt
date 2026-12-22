// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.Composable

/** The system Back gesture or button, where the platform has one. */
@Composable
internal expect fun BackHandler(enabled: Boolean, onBack: () -> Unit)

/** A Back gesture that can be watched: [onProgress] goes from 0 to 1 with the finger and back to 0 at the end. */
@Composable
internal expect fun PredictiveBackHandler(enabled: Boolean, onProgress: (Float) -> Unit, onBack: () -> Unit)
