// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import kotlin.test.Test
import kotlin.test.assertEquals

class RelativeTimeTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L
    private val day = 24 * 60 * minute

    @Test
    fun saysHowLongAgo() {
        assertEquals("Just now", relativeTime(now - 20_000, now))
        assertEquals("Just now", relativeTime(now + minute, now), "a clock that runs ahead")
        assertEquals("5 min", relativeTime(now - 5 * minute, now))
        assertEquals("3 h", relativeTime(now - 3 * 60 * minute, now))
        assertEquals("Yesterday", relativeTime(now - day - minute, now))
        assertEquals("4 days", relativeTime(now - 4 * day, now))
        assertEquals("2 wk", relativeTime(now - 15 * day, now))
        assertEquals("3 mo", relativeTime(now - 95 * day, now))
        assertEquals("2 yr", relativeTime(now - 800 * day, now))
    }
}
