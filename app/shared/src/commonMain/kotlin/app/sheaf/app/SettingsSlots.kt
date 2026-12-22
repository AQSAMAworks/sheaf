// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

/** The parts of the settings that come from the platform. */
class SettingsSlots(
    /** Asks for a folder to save files into; its path or address, or null when the person backs out. */
    val pickSaveFolder: (suspend () -> String?)? = null,
    /** A folder's own name, out of what [pickSaveFolder] gave. */
    val folderName: (String) -> String = { it.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\') },
)
