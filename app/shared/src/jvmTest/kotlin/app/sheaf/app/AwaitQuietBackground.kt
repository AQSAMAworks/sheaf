// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi

/**
 * Waits until nothing runs in the background: no coroutine worker (repository flows, pictures being decoded) is
 * busy at [checks] looks in a row, [everyMillis] apart, or [atMostMillis] have passed. Returns whether any worker
 * was observed busy while waiting. Quicker than a fixed sleep on a fast machine and surer on a slow one, where the
 * work takes longer than any sleep that seemed enough.
 */
internal fun awaitQuietBackground(checks: Int, everyMillis: Long, atMostMillis: Long): Boolean {
    val workers = arrayOfNulls<Thread>(1024)
    val end = System.nanoTime() + atMostMillis * 1_000_000
    var quiet = 0
    var sawBusy = false
    while (quiet < checks && System.nanoTime() < end) {
        Thread.sleep(everyMillis)
        val count = Thread.enumerate(workers)
        var busy = false
        for (i in 0 until count) {
            val thread = workers[i] ?: continue
            val state = thread.state
            if (
                (state == Thread.State.RUNNABLE || state == Thread.State.BLOCKED) &&
                thread.name.startsWith("DefaultDispatcher-worker")
            ) {
                busy = true
                break
            }
        }
        if (busy) {
            sawBusy = true
            quiet = 0
        } else {
            quiet++
        }
    }
    return sawBusy
}

/** Drains Compose and background IO work without burning fixed sleeps once both are quiet. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.settleUi() {
    waitForIdle()
    for (pass in 0 until 5) {
        val hadBg = awaitQuietBackground(checks = 2, everyMillis = 5, atMostMillis = 2000)
        waitForIdle()
        if (pass >= 1 && !hadBg) break
    }
}
