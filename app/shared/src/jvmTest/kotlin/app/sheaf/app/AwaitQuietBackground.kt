// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

/**
 * Waits until nothing runs in the background: no coroutine worker (repository flows, pictures being decoded) is
 * busy at [checks] looks in a row, [everyMillis] apart, or [atMostMillis] have passed. Quicker than a fixed sleep on
 * a fast machine and surer on a slow one, where the work takes longer than any sleep that seemed enough.
 */
internal fun awaitQuietBackground(checks: Int, everyMillis: Long, atMostMillis: Long) {
    val workers = arrayOfNulls<Thread>(1024)
    val end = System.nanoTime() + atMostMillis * 1_000_000
    var quiet = 0
    while (quiet < checks && System.nanoTime() < end) {
        Thread.sleep(everyMillis)
        val busy = workers.take(Thread.enumerate(workers)).any {
            it != null && it.name.startsWith("DefaultDispatcher-worker") && it.state in setOf(Thread.State.RUNNABLE, Thread.State.BLOCKED)
        }
        quiet = if (busy) 0 else quiet + 1
    }
}
