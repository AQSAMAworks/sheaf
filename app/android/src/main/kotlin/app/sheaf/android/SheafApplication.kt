// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.Application
import android.os.SystemClock
import app.sheaf.core.designsystem.frames.StartupMetrics
import kotlinx.coroutines.launch

/**
 * Starts opening the Rust/SQLite note store and preloading the first screen's notes the moment the process starts,
 * in parallel with Activity creation and Compose runtime initialisation, cutting cold-start time significantly.
 */
class SheafApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        StartupMetrics.processStartNanos = SystemClock.elapsedRealtimeNanos()
        ReceiverScope.launch { runCatching { Notes.open(applicationContext) } }
    }
}
