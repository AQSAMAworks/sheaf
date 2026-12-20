// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.unit.dp
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShellStateTest {
    private val views = listOf(
        NoteView.All, NoteView.Pinned, NoteView.Todos, NoteView.Unfiled, NoteView.Trash,
        NoteView.InFolder(FolderId("f-1")), NoteView.Tagged("عمل"),
    )

    @Test
    fun routesSurviveEncoding() {
        for (view in views) {
            for (detail in listOf(null, DetailKey.Note("n:1"), DetailKey.Settings)) {
                val route = ShellRoute(ViewKey.of(view), detail)
                assertEquals(route, ShellRoute.decode(route.encode()))
                assertEquals(view, route.view.toView())
            }
        }
    }

    @Test
    fun anUnreadableRouteIsTheStart() {
        assertEquals(ShellRoute(), ShellRoute.decode("{not json"))
        assertEquals(ShellRoute(), ShellRoute.decode(""))
    }

    @Test
    fun backClosesTheNoteThenReturnsToAllNotesThenLeaves() {
        val folder = ShellRoute(ViewKey.Folder("f")).open(NoteId("n"))
        val listed = folder.back()!!
        assertEquals(ShellRoute(ViewKey.Folder("f")), listed)
        assertEquals(ShellRoute(), listed.back())
        assertNull(ShellRoute().back())
    }

    @Test
    fun onlyOneNoteIsEverOpen() {
        val route = ShellRoute().open(NoteId("a")).open(NoteId("b"))
        assertEquals(NoteId("b"), route.openNote)
        assertEquals(ShellRoute(), route.back())
    }

    @Test
    fun changingTheListKeepsTheNoteOnlyBesideIt() {
        val open = ShellRoute().open(NoteId("a"))
        assertEquals(NoteId("a"), open.show(NoteView.Pinned, twoPane = true).openNote)
        assertNull(open.show(NoteView.Pinned, twoPane = false).detail)
        assertNull(ShellRoute(detail = DetailKey.Settings).show(NoteView.Pinned, twoPane = true).detail)
    }

    @Test
    fun layoutFollowsTheWindowWidth() {
        assertEquals(ShellLayout.Compact, ShellLayout.of(320.dp))
        assertEquals(ShellLayout.Compact, ShellLayout.of(599.dp))
        assertEquals(ShellLayout.TwoPane, ShellLayout.of(600.dp))
        assertEquals(ShellLayout.TwoPane, ShellLayout.of(840.dp))
        assertEquals(ShellLayout.ThreePane, ShellLayout.of(1000.dp))
        assertEquals(ShellLayout.ThreePane, ShellLayout.of(1280.dp))
    }

    @Test
    fun backClosesOverlaysBeforeNavigating() {
        val open = ShellRoute().open(NoteId("a"))
        assertEquals(BackStep.CloseDrawer, backStep(drawerOpen = true, selecting = true, searching = true, route = open))
        assertEquals(BackStep.ClearSelection, backStep(drawerOpen = false, selecting = true, searching = false, route = open))
        assertEquals(BackStep.CloseSearch, backStep(drawerOpen = false, selecting = false, searching = true, route = ShellRoute()))
        // A note opened from search goes back to the results.
        assertEquals(BackStep.Navigate, backStep(drawerOpen = false, selecting = false, searching = true, route = open))
        assertEquals(BackStep.None, backStep(drawerOpen = false, selecting = false, searching = false, route = ShellRoute()))
    }

    @Test
    fun escapeNeverClosesTheNoteBesideTheList() {
        val open = ShellRoute().open(NoteId("a"))
        fun esc(drawer: Boolean = false, field: Boolean = false, search: Boolean = false, select: Boolean = false, layout: ShellLayout) =
            escapeStep(drawer, field, search, select, open, layout)
        assertEquals(EscapeStep.CloseDrawer, esc(drawer = true, field = true, search = true, layout = ShellLayout.TwoPane))
        assertEquals(EscapeStep.LeaveField, esc(field = true, search = true, layout = ShellLayout.ThreePane))
        assertEquals(EscapeStep.CloseSearch, esc(search = true, select = true, layout = ShellLayout.ThreePane))
        assertEquals(EscapeStep.ClearSelection, esc(select = true, layout = ShellLayout.ThreePane))
        assertEquals(EscapeStep.None, esc(layout = ShellLayout.ThreePane))
        assertEquals(EscapeStep.None, esc(layout = ShellLayout.TwoPane))
        assertEquals(EscapeStep.CloseDetail, esc(layout = ShellLayout.Compact))
    }
}
