// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * Someone's own order of their notes, for [NoteSort.Manual]: one order for the whole library, which every list shows
 * its part of. It says only where a note stands on this device, so it is kept apart from the notes and never synced.
 */
class NoteOrder(val ids: List<NoteId> = emptyList()) {
    /**
     * [notes], given with the most recently changed first, in this order. Notes it doesn't know came after it was made,
     * and lead, newest first. Until something has been moved there is no order yet, and they stay as given.
     */
    fun sort(notes: List<NoteSummary>): List<NoteSummary> {
        if (ids.isEmpty()) return notes
        val place = HashMap<NoteId, Int>(ids.size * 2)
        ids.forEachIndexed { i, id -> place[id] = i }
        val (known, new) = notes.partition { it.id in place }
        return new.sortedByDescending { it.createdAt } + known.sortedBy { place.getValue(it.id) }
    }

    /**
     * The order once [note] stands right after [after] or, where that is null, right before [before]: the notes beside it
     * in the list it was moved in, whatever lies between them elsewhere. [notes] is the library as it is now, the most
     * recently changed first, and [resting] the notes in the trash, which keep their place for when they come back.
     */
    fun place(note: NoteId, after: NoteId?, before: NoteId?, notes: List<NoteSummary>, resting: Set<NoteId> = emptySet()): NoteOrder {
        val all = whole(notes, resting)
        if (!all.remove(note)) return this
        val at = when {
            after != null -> all.indexOf(after) + 1
            before != null -> all.indexOf(before).coerceAtLeast(0)
            else -> 0
        }
        all.add(at, note)
        return NoteOrder(all)
    }

    /**
     * The order once [listed], the notes of one list, stand as they are given: they share out among themselves the places
     * they hold now, so every other note keeps its own. For a note moved in a list that was in another order until then.
     */
    fun follow(listed: List<NoteId>, notes: List<NoteSummary>, resting: Set<NoteId> = emptySet()): NoteOrder {
        val all = whole(notes, resting)
        val here = all.toHashSet()
        val next = listed.filter { it in here }.distinct()
        val turn = next.iterator()
        val moving = next.toHashSet()
        return NoteOrder(all.map { if (it in moving) turn.next() else it })
    }

    /** Every note there is, in this order. */
    private fun whole(notes: List<NoteSummary>, resting: Set<NoteId>): ArrayList<NoteId> {
        val all = ArrayList<NoteId>(notes.size + resting.size)
        val live = sort(notes).map { it.id }
        val alive = live.toHashSet()
        if (resting.isEmpty()) {
            all += live
            return all
        }
        // Those in the trash stay behind the note they came after.
        val behind = HashMap<NoteId?, MutableList<NoteId>>()
        var last: NoteId? = null
        for (id in ids) if (id in alive) last = id else if (id in resting) behind.getOrPut(last) { ArrayList() } += id
        all += behind[null].orEmpty()
        for (id in live) {
            all += id
            all += behind[id].orEmpty()
        }
        return all
    }

    fun encode(): String = ids.joinToString(",") { it.value }

    companion object {
        fun decode(text: String?): NoteOrder = NoteOrder(text.orEmpty().split(',').filter { it.isNotBlank() }.distinct().map(::NoteId))
    }
}
