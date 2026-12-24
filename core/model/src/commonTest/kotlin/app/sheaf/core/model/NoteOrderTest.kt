// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class NoteOrderTest {
    private fun note(id: String, created: Long = 0) = NoteSummary(NoteId(id), title = id, preview = "", createdAt = created, updatedAt = 0, trashed = false)

    private fun notes(vararg ids: String) = ids.map { note(it) }

    private fun NoteOrder.names(notes: List<NoteSummary>) = sort(notes).joinToString("") { it.id.value }

    private fun NoteOrder.put(id: String, after: String? = null, before: String? = null, notes: List<NoteSummary>, resting: Set<NoteId> = emptySet()) =
        place(NoteId(id), after?.let(::NoteId), before?.let(::NoteId), notes, resting)

    @Test
    fun untilSomethingMovesTheListStaysAsItWas() = assertEquals("cab", NoteOrder().names(notes("c", "a", "b")))

    @Test
    fun aMovedNoteStaysWhereItWasPutWhateverIsEditedNext() {
        val order = NoteOrder().put("a", after = "c", notes = notes("a", "b", "c", "d"))
        assertEquals("bcad", order.names(notes("d", "c", "b", "a")))
        assertEquals("abcd", order.put("a", before = "b", notes = notes("d", "c", "b", "a")).names(notes("d", "b", "c", "a")))
    }

    @Test
    fun aMoveInAFolderKeepsTheRestInPlace() {
        // The folder shows a, c and e; its last goes between the first two.
        val order = NoteOrder().put("e", after = "a", notes = notes("a", "b", "c", "d", "e"))
        assertEquals("aebcd", order.names(notes("a", "b", "c", "d", "e")))
        assertEquals("aec", order.names(notes("a", "c", "e")))
    }

    @Test
    fun aListTakesTheOrderItWasLeftInAndTheRestKeepTheirPlaces() {
        val library = notes("a", "b", "c", "d", "e")
        // A folder with b, d and e, sorted by title until its last was put first.
        val order = NoteOrder().follow(listOf(NoteId("e"), NoteId("b"), NoteId("d")), library)
        assertEquals("aecbd", order.names(library))
        // Whatever order there was before gives way to what was on screen.
        assertEquals("abcde", order.follow(library.map { it.id }, library).names(library))
        // One in the trash, or listed twice, or gone since, upsets nothing.
        val resting = NoteOrder().put("a", after = "c", notes = library).follow(listOf(NoteId("d"), NoteId("x"), NoteId("b"), NoteId("d")), notes("a", "b", "d", "e"), resting = setOf(NoteId("c")))
        assertEquals("dcabe", resting.names(library))
    }

    @Test
    fun newNotesLead() {
        val order = NoteOrder().put("a", after = "b", notes = notes("a", "b"))
        assertEquals("yxba", order.names(listOf(note("x", created = 1), note("a"), note("y", created = 2), note("b"))))
    }

    @Test
    fun aNoteBackFromTheTrashFindsItsPlaceAndOneGoneForGoodIsForgotten() {
        val all = NoteOrder().put("a", after = "d", notes = notes("a", "b", "c", "d")) // bcda
        val moved = all.put("d", before = "b", notes = notes("b", "d", "a"), resting = setOf(NoteId("c")))
        assertEquals("dbca", moved.names(notes("a", "b", "c", "d")))
        assertEquals("dba", all.put("d", before = "b", notes = notes("a", "b", "d")).encode().replace(",", ""))
    }

    @Test
    fun itIsReadBackAsItWasWritten() {
        val order = NoteOrder().put("a", after = "b", notes = notes("a", "b", "c"))
        assertEquals("bac", NoteOrder.decode(order.encode()).names(notes("a", "b", "c")))
        assertEquals("ab", NoteOrder.decode("").names(notes("a", "b")))
        assertEquals("ab", NoteOrder.decode(null).names(notes("a", "b")))
    }
}
