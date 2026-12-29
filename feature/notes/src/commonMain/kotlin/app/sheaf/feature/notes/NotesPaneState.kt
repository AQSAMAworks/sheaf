// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.motion.Arrival
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.sheaf.core.designsystem.PeekNavState
import app.sheaf.core.model.NoteId

/**
 * What the notes pane is doing beyond the notes themselves: the search (open or not, and its words), the notes
 * picked for a bulk action, the scroll positions, the phone's dock (starting with its create card open when
 * [creating]) and whether it is asking to empty the trash. The app shell holds it, so the pane keeps its place while
 * the editor covers it on a phone, and so Back and Esc can close search and selection first.
 */
@Stable
class NotesPaneState(
    query: String = "",
    searching: Boolean = false,
    selection: Set<NoteId> = emptySet(),
    listIndex: Int = 0,
    listOffset: Int = 0,
    gridIndex: Int = 0,
    gridOffset: Int = 0,
    creating: Boolean = false,
    confirmingEmptyTrash: Boolean = false,
    choosingTemplate: Boolean = false,
    pinnedCollapsed: Boolean = false,
    swipePreview: Pair<NoteId, Float>? = null,
    /** Where the calendar is, while the list is one. */
    val calendar: CalendarState = CalendarState(),
) {
    /** A row held part-way through its swipe, for the capture harness only. */
    var swipePreview by mutableStateOf(swipePreview)

    /** The phone's dock: which of its cards is open, and where the finger is on it. Back and Esc close it first. */
    val dock = PeekNavState().apply { if (creating) open(DOCK_CREATE) }

    /** Something is going on over the list, which Back ends first: a card of the dock, the calendar's months, or arranging. */
    val menuOpen: Boolean get() = dock.isOpen || calendar.choosing || arranging

    /** The notes are being put in someone's own order: nothing opens, and every row has a handle. */
    var arranging by mutableStateOf(false)

    /** What is carried about meanwhile, and the order it is leaving behind. */
    internal val arrangement = NotesArranging()

    /** The list rising into place as it comes on screen; another view begins it again. */
    internal val arrival = Arrival().apply { begin() }

    /** The sheet of templates is open, from any of the ways to start a note. */
    var choosingTemplate by mutableStateOf(choosingTemplate)

    /** The Pinned section is folded to its heading, so the rest of the list comes up first. Kept across restarts of the screen. */
    var pinnedCollapsed by mutableStateOf(pinnedCollapsed)

    /** The pane is asking whether to empty the trash. */
    var confirmingEmptyTrash by mutableStateOf(confirmingEmptyTrash)

    /** The list has loaded and has no notes in its view; the pane beside it then stays quiet. */
    var listEmpty by mutableStateOf(false)
        internal set

    var query by mutableStateOf(query)
    var searching by mutableStateOf(searching)
    var selection by mutableStateOf(selection)
        private set

    val listState = LazyListState(listIndex, listOffset)
    val gridState = LazyStaggeredGridState(gridIndex, gridOffset)

    val selecting: Boolean get() = selection.isNotEmpty()

    fun toggle(id: NoteId) {
        selection = if (id in selection) selection - id else selection + id
    }

    /** How many holds there have been, so that a press can tell that it has become one. */
    internal var holds = 0
        private set

    /** A hold on a note picks it. One that is picked stays so: the hold may be about to carry all that are. */
    fun hold(id: NoteId) {
        holds++
        if (id !in selection) toggle(id)
    }

    /** The note a finger is on that would pick others too as it is moved, so it doesn't carry anything away. */
    internal var sweptFrom: NoteId? = null

    fun select(ids: Collection<NoteId>) {
        selection = ids.toSet()
    }

    fun clearSelection() {
        selection = emptySet()
    }

    fun closeMenu() {
        when {
            dock.isOpen -> dock.dismiss()
            calendar.choosing -> calendar.choosing = false
            else -> arranging = false
        }
    }

    /** Opens search on [words]; with none, on an empty field. */
    fun search(words: String) {
        query = words
        searching = true
    }

    fun closeSearch() {
        searching = false
        query = ""
    }

    /**
     * Forgets the selection, the calendar's place and the scroll position, for a different list, which [arrives]; the same one
     * only goes back to its start. It asks for the scroll and doesn't wait:
     * only one of the list and the gallery is on screen, and waiting for the other's first layout would never end.
     */
    fun reset(arrives: Boolean = true) {
        if (arrives) arrival.begin()
        clearSelection()
        arranging = false
        calendar.reset()
        listState.requestScrollToItem(0)
        gridState.requestScrollToItem(0)
    }

    companion object {
        val Saver: Saver<NotesPaneState, Any> = listSaver(
            save = {
                listOf(
                    it.query,
                    it.searching,
                    it.selection.map(NoteId::value),
                    it.listState.firstVisibleItemIndex,
                    it.listState.firstVisibleItemScrollOffset,
                    it.gridState.firstVisibleItemIndex,
                    it.gridState.firstVisibleItemScrollOffset,
                    it.pinnedCollapsed,
                    it.calendar.save(),
                )
            },
            restore = {
                @Suppress("UNCHECKED_CAST")
                NotesPaneState(
                    query = it[0] as String,
                    searching = it[1] as Boolean,
                    selection = (it[2] as List<String>).map(::NoteId).toSet(),
                    listIndex = it[3] as Int,
                    listOffset = it[4] as Int,
                    gridIndex = it[5] as Int,
                    gridOffset = it[6] as Int,
                    pinnedCollapsed = it[7] as Boolean,
                    calendar = CalendarState.restore(it[8] as List<Int?>),
                )
            },
        )
    }
}

@Composable
fun rememberNotesPaneState(initial: () -> NotesPaneState = { NotesPaneState() }): NotesPaneState =
    rememberSaveable(saver = NotesPaneState.Saver, init = initial)
