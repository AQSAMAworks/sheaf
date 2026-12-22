// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.Composable

/** The parts of the settings that come from the platform or from another module. */
class SettingsSlots(
    /** Asks for a folder to save files into; its path or address, or null when the person backs out. */
    val pickSaveFolder: (suspend () -> String?)? = null,
    /** A folder's own name, out of what [pickSaveFolder] gave. */
    val folderName: (String) -> String = { it.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\') },
    /** The page for syncing; without it settings show no Sync. */
    val syncPage: (@Composable (onBack: (() -> Unit)?) -> Unit)? = null,
    /** The state of syncing in a few words, for its row. */
    val syncSummary: @Composable () -> String? = { null },
)
