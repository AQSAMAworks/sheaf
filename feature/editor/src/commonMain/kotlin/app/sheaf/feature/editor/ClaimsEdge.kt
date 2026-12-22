// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.Modifier

/** Keeps the system's own edge gesture (Android's Back) from starting on this, where a drag here should win. */
internal expect fun Modifier.claimsEdge(): Modifier
