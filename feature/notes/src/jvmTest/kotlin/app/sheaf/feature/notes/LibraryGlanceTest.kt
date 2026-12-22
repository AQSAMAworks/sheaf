// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.BlockId
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.TodoItem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the drawer's week and the dock's to-dos card pick out of a library. */
class LibraryGlanceTest {
    private val zone = TimeZone.of("Asia/Baghdad")

    private fun at(day: Int, hour: Int = 12, minute: Int = 0) = LocalDateTime(2026, 12, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun note(id: String, updated: Long) = NoteSummary(NoteId(id), id, "", createdAt = updated, updatedAt = updated, trashed = false)

    @Test
    fun theWeekRunsFromItsFirstDayByTheCalendar() {
        // Friday the 11th of December 2026.
        val notes = listOf(
            note("midnight", at(11, 0, 1)),
            note("late", at(10, 23, 59)),
            note("early", at(10, 0, 0)),
            note("saturday", at(5, 0, 0)),
            note("before", at(4, 23, 59)),
            note("planned", at(1)).copy(details = NoteDetails(date = at(13))),
        )
        fun week(start: Int) = weekDays(notes, at(11, 18), zone, start)
        assertEquals((5..11).map { LocalDate(2026, 12, it) }, week(6).map { it.date })
        assertEquals((7..13).map { LocalDate(2026, 12, it) }, week(1).map { it.date })
        assertEquals((6..12).map { LocalDate(2026, 12, it) }, week(7).map { it.date })
        assertEquals(listOf("saturday"), week(6).first().notes.map { it.id.value })
        assertEquals(listOf("late", "early"), week(1)[3].notes.map { it.id.value })
        assertEquals(listOf("planned"), week(1).last().notes.map { it.id.value })
    }

    private fun todo(text: String, checked: Boolean = false) = TodoItem(BlockId(text), text, checked)

    @Test
    fun theNextTodosComeFromEveryNoteBeforeASecondFromAny() {
        val long = (1..9).map { todo("long $it") }
        val picked = pickTodos(listOf("a" to long, "b" to listOf(todo("done", checked = true), todo("b1")), "c" to listOf(todo("c1"))), 4)
        assertEquals(listOf("a" to "long 1", "a" to "long 2", "b" to "b1", "c" to "c1"), picked.map { (note, item) -> note to item.text })
    }

    @Test
    fun fewerTodosThanAskedForAreAllThere() {
        assertEquals(listOf("only"), pickTodos(listOf("a" to listOf(todo("only"), todo("  "))), 4).map { it.second.text })
        assertEquals(emptyList(), pickTodos(emptyList<Pair<String, List<TodoItem>>>(), 4))
    }
}
