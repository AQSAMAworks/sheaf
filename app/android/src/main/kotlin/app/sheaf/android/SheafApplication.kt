// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.Application
import kotlinx.coroutines.launch

/**
 * The first of Sheaf's own code that runs. Whatever started the process needs the notes, so they open from here, on
 * another thread, while Android is still making the screen (or the job) that will ask for them. Before that comes what
 * notes a failure, and not at all if it was the start that kept failing ([Starts]).
 */
class SheafApplication : Application() {
    internal lateinit var reports: DeviceReports
        private set

    override fun onCreate() {
        super.onCreate()
        reports = DeviceReports(this)
        reports.crashes.watch(System.currentTimeMillis())
        if (Starts.broken(this)) return
        ReceiverScope.launch { runCatching { Notes.open(this@SheafApplication) }.onFailure(reports.crashes::handled) }
    }
}
