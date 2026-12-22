// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.model.NoteId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemindingTest {
    private val a = NoteId("a")
    private val b = NoteId("b")
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val now = 1_000 * day

    private fun plan(wanted: Map<NoteId, Long>, records: Map<NoteId, ReminderRecord> = emptyMap(), at: Long = now, canShow: Boolean = true) =
        planReminders(wanted, records, at, canShow)

    @Test
    fun theNextOneIsWaitedForAndShownOnce() {
        val set = plan(mapOf(a to now + hour, b to now + 2 * hour))
        assertTrue(set.show.isEmpty())
        assertEquals(now + hour, set.next)

        val due = plan(mapOf(a to now + hour, b to now + 2 * hour), set.records, at = now + hour)
        assertEquals(listOf(a), due.show)
        assertEquals(now + 2 * hour, due.next)

        val again = plan(mapOf(a to now + hour, b to now + 2 * hour), due.records, at = now + hour + 1)
        assertTrue(again.show.isEmpty())
        assertTrue(again.withdraw.isEmpty())
    }

    @Test
    fun oneThatPassedWhileTheDeviceWasOffShowsHoweverLate() {
        val set = plan(mapOf(a to now + hour))
        val late = plan(mapOf(a to now + hour), set.records, at = now + 9 * day)
        assertEquals(listOf(a), late.show)
        assertNull(late.next)
        assertTrue(plan(mapOf(a to now + hour), late.records, at = now + 10 * day).show.isEmpty())
    }

    @Test
    fun aMovedReminderRingsAtItsNewTimeAndTheOldNotificationGoes() {
        val shown = mapOf(a to ReminderRecord(now - hour, shown = true))
        val moved = plan(mapOf(a to now + hour), shown)
        assertEquals(listOf(a), moved.withdraw)
        assertTrue(moved.show.isEmpty())
        assertEquals(listOf(a), plan(mapOf(a to now + hour), moved.records, at = now + hour).show)
    }

    @Test
    fun aReminderTakenOffOrANoteThatWentIsForgotten() {
        val waiting = plan(mapOf(a to now + hour)).records
        val gone = plan(emptyMap(), waiting, at = now + 2 * hour)
        assertTrue(gone.show.isEmpty())
        assertNull(gone.next)
        assertTrue(gone.records.isEmpty())
    }

    @Test
    fun aNotePutBackFromTheTrashDoesntRingAgain() {
        val at = now - hour
        val trashed = plan(emptyMap(), mapOf(a to ReminderRecord(at, shown = true)))
        assertEquals(listOf(a), trashed.withdraw)
        assertTrue(plan(mapOf(a to at), trashed.records).show.isEmpty())
        // The record goes once it would be stale news anyway.
        val later = plan(emptyMap(), trashed.records, at = at + day)
        assertTrue(later.records.isEmpty())
        assertTrue(plan(mapOf(a to at), later.records, at = at + day).show.isEmpty())
    }

    @Test
    fun aFirstSyncRingsOnlyWhatIsFresh() {
        val synced = plan(mapOf(a to now - 300 * day, b to now - hour))
        assertEquals(listOf(b), synced.show)
        assertTrue(synced.records.getValue(a).shown)
    }

    @Test
    fun withoutPermissionOneWaitsForADay() {
        val set = plan(mapOf(a to now + hour)).records
        val held = plan(mapOf(a to now + hour), set, at = now + 2 * hour, canShow = false)
        assertTrue(held.show.isEmpty())
        assertEquals(listOf(a), plan(mapOf(a to now + hour), held.records, at = now + 3 * hour).show)
        val stale = plan(mapOf(a to now + hour), held.records, at = now + 2 * day, canShow = false)
        assertTrue(plan(mapOf(a to now + hour), stale.records, at = now + 2 * day).show.isEmpty())
    }

    @Test
    fun aClockSetBackDoesntRingTwice() {
        val shown = plan(mapOf(a to now)).records
        val back = plan(mapOf(a to now), shown, at = now - hour)
        assertTrue(back.withdraw.isEmpty())
        assertTrue(plan(mapOf(a to now), back.records, at = now).show.isEmpty())
    }

    @Test
    fun recordsSurviveWritingDown() {
        val records = mapOf(a to ReminderRecord(5, shown = true), NoteId("with space") to ReminderRecord(6, shown = false))
        assertEquals(records, decodeReminders(encodeReminders(records)))
        assertEquals(emptyMap(), decodeReminders(""))
        assertEquals(mapOf(a to ReminderRecord(5, shown = true)), decodeReminders("junk\n5 1 a\nx 1 b\n7 1"))
    }
}
