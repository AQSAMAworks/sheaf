// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.Composable

/** Desktop has no system Back; Esc goes back instead (handled at the root). */
@Composable
internal actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

@Composable
internal actual fun PredictiveBackHandler(enabled: Boolean, onProgress: (Float) -> Unit, onBack: () -> Unit) = Unit
