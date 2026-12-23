// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A page being written on by hand, which takes every stroke up to its edges: Android's Back gesture waits until the
 * writing is over, and its navigation bar steps aside meanwhile.
 */
@Composable
internal expect fun Modifier.claimsPage(): Modifier
