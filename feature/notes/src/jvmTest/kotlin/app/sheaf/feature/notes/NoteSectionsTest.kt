// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoteSectionsTest {
    private val zone = TimeZone.of("Asia/Baghdad")

    private fun at(day: Int, hour: Int = 12): Long = LocalDateTime(2026, 12, day, hour, 0).toInstant(zone).toEpochMilliseconds()

    private val now = at(11, 18)

    private fun note(id: String, updated: Long, pinned: Boolean = false, trashedAt: Long? = null) =
        NoteSummary(NoteId(id), id, "", createdAt = updated, updatedAt = updated, trashed = trashedAt != null, pinned = pinned, trashedAt = trashedAt)

    private val list = listOf(
        note("pinned-today", at(11), pinned = true),
        note("today", at(11, 9)),
        note("yesterday", at(10)),
        note("pinned-old", at(1), pinned = true),
    )

    private fun List<NoteSection>.ids() = map { section -> section.key to section.notes.map { it.id.value } }

    @Test
    fun everyNoteShowsExactlyOnce() {
        for (view in listOf(NoteView.All, NoteView.Pinned, NoteView.Trash)) {
            for (sort in NoteSort.entries) {
                for (grouped in listOf(true, false)) {
                    val shown = noteSections(list, view, sort, grouped, now, zone).flatMap { it.notes }
                    assertEquals(list.map { it.id.value }.sorted(), shown.map { it.id.value }.sorted(), "$view $sort $grouped")
                }
            }
        }
    }

    @Test
    fun pinsLiftAboveDateGroupsKeepingTheirOrder() {
        assertEquals(
            listOf("pinned" to listOf("pinned-today", "pinned-old"), "date:Today" to listOf("today"), "date:Yesterday" to listOf("yesterday")),
            noteSections(list, NoteView.All, NoteSort.Edited, groupByDate = true, now, zone).ids(),
        )
    }

    @Test
    fun theTitleOrderAndAnUngroupedListAreOneRun() {
        assertEquals(
            listOf("pinned" to listOf("pinned-today", "pinned-old"), "rest" to listOf("today", "yesterday")),
            noteSections(list, NoteView.All, NoteSort.Title, groupByDate = true, now, zone).ids(),
        )
        val unpinned = list.filterNot { it.pinned }
        val single = noteSections(unpinned, NoteView.All, NoteSort.Edited, groupByDate = false, now, zone)
        assertEquals(1, single.size)
        assertNull(single.single().title, "one run with nothing above it needs no heading")
    }

    @Test
    fun thePinnedViewAndTheTrashDoNotLiftPins() {
        val pinnedView = noteSections(list, NoteView.Pinned, NoteSort.Edited, groupByDate = false, now, zone)
        assertEquals(listOf("rest"), pinnedView.map { it.key })
        val trash = listOf(note("old-edit", at(1), pinned = true, trashedAt = at(11, 8)), note("new-edit", at(11), trashedAt = at(9)))
        // The trash groups by when a note was deleted, not when it was last changed.
        assertEquals(
            listOf("date:Today" to listOf("old-edit"), "date:Previous7Days" to listOf("new-edit")),
            noteSections(trash, NoteView.Trash, NoteSort.Edited, groupByDate = true, now, zone).ids(),
        )
    }

    @Test
    fun daysLeftCountsDownAndNeverGoesNegative() {
        val day = 24L * 60 * 60 * 1000
        assertEquals(30, daysLeft(trashedAt = now, trashDays = 30, now = now))
        assertEquals(29, daysLeft(trashedAt = now - 1, trashDays = 30, now = now))
        assertEquals(0, daysLeft(trashedAt = now - 31 * day, trashDays = 30, now = now))
        assertNull(daysLeft(trashedAt = now, trashDays = 0, now = now), "a trash kept forever has no countdown")
        assertNull(daysLeft(trashedAt = null, trashDays = 30, now = now))
    }

    @Test
    fun jumpBackInOffersUnfinishedChecklistsAndPassesOverTheListsHead() {
        val notes = (1..10).map { note("n$it", updated = it * 1000L) } +
            note("pinned", updated = 99_000, pinned = true) +
            note("list", updated = 500).copy(openTodos = 2)
        // In edit order n10, n9 and n8 already head the list; the unfinished checklist leads, then the next edited.
        assertEquals(listOf("list", "n7", "n6"), jumpBackIn(notes, byEdit = true).map { it.id.value })
        // In another order nothing is passed over, and a pinned note is never offered.
        assertEquals(listOf("list", "n10", "n9"), jumpBackIn(notes, byEdit = false).map { it.id.value })
    }
}
