// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLockTest {
    private var clock = 1_000_000L
    private val lock = AppLock({ clock }, grace = 60_000)

    private fun open(on: Boolean = true) {
        lock.appeared(on, asking = false)
        lock.pass()
    }

    private fun away(ms: Long, on: Boolean = true, asking: Boolean = false): Boolean {
        lock.disappeared()
        clock += ms
        return lock.appeared(on, asking)
    }

    @Test
    fun aNewProcessIsLocked() = assertFalse(lock.passed)

    @Test
    fun aShortAbsenceAsksNothingAndAMinuteDoes() {
        open()
        assertFalse(away(59_999))
        assertTrue(lock.passed)
        assertTrue(away(60_000))
        assertFalse(lock.passed)
    }

    @Test
    fun shortAbsencesDontAddUp() {
        open()
        repeat(10) { away(40_000) }
        assertTrue(lock.passed)
    }

    @Test
    fun rotationAsksNothing() {
        open()
        val asks = lock.asks
        assertFalse(away(120))
        assertTrue(lock.passed)
        assertEquals(asks, lock.asks)
    }

    @Test
    fun aSecondWindowKeepsTheAppInSight() {
        open()
        // The next window starts before the one it covers has stopped.
        lock.appeared(true, asking = false)
        lock.disappeared()
        clock += 600_000
        lock.appeared(true, asking = false)
        lock.disappeared()
        assertTrue(lock.passed)
        // And the clock starts from the last one leaving, not from before.
        assertFalse(away(30_000))
        assertTrue(away(61_000))
    }

    @Test
    fun comingBackStillLockedAsksAgainUnlessTheSystemIsAsking() {
        lock.appeared(true, asking = false)
        val asks = lock.asks
        // Back from the system's own PIN screen: its answer is on the way.
        away(5_000, asking = true)
        assertEquals(asks, lock.asks)
        // Back after walking away from the question.
        away(5_000)
        assertEquals(asks + 1, lock.asks)
    }

    @Test
    fun aLongTimeOnTheSystemsPinScreenDoesntUndoThePass() {
        lock.appeared(true, asking = false)
        away(90_000, asking = true)
        lock.pass()
        assertTrue(lock.passed)
        assertFalse(away(1_000))
    }

    @Test
    fun withTheSettingOffNothingLocks() {
        open(on = false)
        assertFalse(away(600_000, on = false))
        assertTrue(lock.passed)
    }
}
