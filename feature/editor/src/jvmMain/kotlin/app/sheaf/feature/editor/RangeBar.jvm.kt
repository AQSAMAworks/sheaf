// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun rememberTextActions(): List<TextAction> = emptyList()

// The desktop's right-click menu is a line's own; Ctrl+A and the mouse select the note.
@Composable
internal actual fun Modifier.selectsWholeNote(label: String, quiet: () -> Boolean, onSelectAll: () -> Unit): Modifier = this
