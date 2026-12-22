// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable

/**
 * The system back gesture, while [enabled]: closes what the editor has open over the note (the format panel,
 * find) before back leaves the note. Android only; the desktop closes them with Escape.
 */
@Composable
internal expect fun EditorBackHandler(enabled: Boolean, onBack: () -> Unit)
