// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.Application
import kotlinx.coroutines.launch

/**
 * The first of Sheaf's own code that runs. Whatever started the process needs the notes, so they open from here, on
 * another thread, while Android is still making the screen (or the job) that will ask for them.
 */
class SheafApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ReceiverScope.launch { runCatching { Notes.open(this@SheafApplication) } }
    }
}
