// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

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
import app.sheaf.core.model.NoteId

/**
 * What the notes pane is doing beyond the notes themselves: the search (open or not, and its words), the notes
 * picked for a bulk action, the scroll positions, whether the new-note menu is open ([creating]) and whether it
 * is asking to empty the trash. The app shell holds it, so the pane keeps its place while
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
    jumpBackInHidden: Boolean = false,
    swipePreview: Pair<NoteId, Float>? = null,
) {
    /** Jump back in was put away; it stays away for the rest of the session. */
    var jumpBackInHidden by mutableStateOf(jumpBackInHidden)

    /** A row held part-way through its swipe, for the capture harness only. */
    var swipePreview by mutableStateOf(swipePreview)

    /** The new-note button's menu (note or checklist) is open. Back and Esc close it first. */
    var creating by mutableStateOf(creating)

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

    fun select(ids: Collection<NoteId>) {
        selection = ids.toSet()
    }

    fun clearSelection() {
        selection = emptySet()
    }

    fun closeMenu() {
        creating = false
    }

    fun closeSearch() {
        searching = false
        query = ""
    }

    /** Forgets the selection and the scroll position, for a different list. */
    suspend fun reset() {
        clearSelection()
        listState.scrollToItem(0)
        gridState.scrollToItem(0)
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
                    it.jumpBackInHidden,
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
                    jumpBackInHidden = it[8] as Boolean,
                )
            },
        )
    }
}

@Composable
fun rememberNotesPaneState(initial: () -> NotesPaneState = { NotesPaneState() }): NotesPaneState =
    rememberSaveable(saver = NotesPaneState.Saver, init = initial)
