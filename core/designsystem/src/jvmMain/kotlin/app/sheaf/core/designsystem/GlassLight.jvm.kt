// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember

/** A desktop isn't tilted, so its light stays where it is. */
@Composable
internal actual fun rememberGlassLight(active: Boolean): State<Float> = remember { mutableFloatStateOf(RestingLight) }
