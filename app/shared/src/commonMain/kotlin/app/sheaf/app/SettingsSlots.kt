// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.data.BackupFiles
import app.sheaf.core.designsystem.frames.AppFigures

/** The parts of the settings that come from the platform. */
class SettingsSlots(
    /** Asks for a folder to save files into; its path or address, or null when the person backs out. */
    val pickSaveFolder: (suspend () -> String?)? = null,
    /** A folder's own name, out of what [pickSaveFolder] gave. */
    val folderName: (String) -> String = { it.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\') },
    /** Where backups go and come from; without it the app offers none. */
    val backups: BackupFiles? = null,
    /** Where the backups Sheaf makes by itself go when nobody chose a folder; null where it makes none. */
    val autoBackups: AutoBackupPlace? = null,
    /** Makes one of those now, for when the last didn't work. How it went is in the settings. */
    val backUpNow: (suspend () -> Unit)? = null,
    /** What the platform can say of the app itself, for the Developer page. */
    val figures: AppFigures = AppFigures(),
)
