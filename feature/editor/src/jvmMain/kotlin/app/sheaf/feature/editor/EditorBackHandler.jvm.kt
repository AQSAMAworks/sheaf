// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable

/** The desktop has no back gesture; Escape closes the editor's panels (see the editor's shortcuts). */
@Composable
internal actual fun EditorBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
