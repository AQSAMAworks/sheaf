// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import app.sheaf.core.data.AutoBackups
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.service.Updater

/** This copy is updated by whatever it came from: F-Droid, or the person who built it. It asks for no right to install. */
@Suppress("UNUSED_PARAMETER")
internal object SelfUpdate {
    fun updater(app: Context, notes: NoteRepository, settings: SettingsRepository, backups: AutoBackups): Updater? = null

    fun coming(app: Context) = Unit

    fun leaving(app: Context) = Unit
}
