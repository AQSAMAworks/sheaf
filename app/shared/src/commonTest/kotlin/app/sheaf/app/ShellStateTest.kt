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
        NoteView.All, NoteView.Pinned, NoteView.Todos, NoteView.Unfiled, NoteView.Pictures, NoteView.Calendar, NoteView.Trash,
        NoteView.InFolder(FolderId("f-1")), NoteView.Tagged("عمل"),
    )

    @Test
    fun routesSurviveEncoding() {
        for (view in views) {
            for (detail in listOf(null, DetailKey.Note("n:1"), DetailKey.Note("n:2", listOf("n:1")), DetailKey.Settings, DetailKey.Folders)) {
                val route = ShellRoute(ViewKey.of(view), detail)
                assertEquals(route, ShellRoute.decode(route.encode()))
                assertEquals(view, route.view.toView())
            }
        }
    }

    @Test
    fun theListGrowsWithAWideWindowAndTheDrawerLeavesRoomToTapAway() {
        assertNull(listPaneWidth(ShellLayout.Compact, 400.dp))
        assertEquals(320.dp, listPaneWidth(ShellLayout.Medium, 700.dp))
        // A 1280dp desktop window: the list gets 420dp beside the 280dp drawer, not a narrow 360dp column.
        assertEquals(420.dp, listPaneWidth(ShellLayout.Expanded, 1280.dp))
        assertEquals(480.dp, listPaneWidth(ShellLayout.Expanded, 2560.dp))
        // A 320dp phone keeps a 56dp strip of scrim beside the drawer; a big one stops at 360dp.
        assertEquals(264.dp, modalDrawerWidth(320.dp))
        assertEquals(360.dp, modalDrawerWidth(800.dp))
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
    fun aSettingsPageStepsBackToTheHubThenOut() {
        val page = ShellRoute().openSettings().copy(settingsPage = "Privacy")
        assertEquals(page, ShellRoute.decode(page.encode()))
        val hub = page.back()!!
        assertEquals(ShellRoute(detail = DetailKey.Settings), hub)
        assertEquals(ShellRoute(), hub.back())
        // Esc takes the same step in a wide window, where it otherwise leaves what is beside the list alone.
        assertEquals(EscapeStep.CloseDetail, escapeStep(false, false, false, false, page, ShellLayout.Expanded))
        assertEquals(EscapeStep.None, escapeStep(false, false, false, false, hub, ShellLayout.Expanded))
        // A note opened over a page, and settings opened again, both start clean.
        assertNull(page.open(NoteId("n")).settingsPage)
        assertNull(page.openSettings().settingsPage)
    }

    @Test
    fun onlyOneNoteIsEverOpen() {
        val route = ShellRoute().open(NoteId("a")).open(NoteId("b"))
        assertEquals(NoteId("b"), route.openNote)
        assertEquals(ShellRoute(), route.back())
    }

    @Test
    fun backReturnsThroughTheNotesWhoseLinksWereFollowed() {
        val first = ShellRoute(ViewKey.Pinned).open(NoteId("a"))
        val there = first.follow(NoteId("b")).follow(NoteId("c"))
        assertEquals(NoteId("c"), there.openNote)
        // Two links to the same place, or one back to an earlier note, are steps like any other.
        assertEquals(there, there.follow(NoteId("c")))
        assertEquals(NoteId("a"), there.follow(NoteId("a")).openNote)
        assertEquals(first.follow(NoteId("b")), there.back())
        assertEquals(first, there.back()?.back())
        assertEquals(ShellRoute(ViewKey.Pinned), there.back()?.back()?.back())
        // Opening a note from the list starts afresh.
        assertEquals(ShellRoute(ViewKey.Pinned), there.open(NoteId("d")).back())
        // Esc follows Back to a note, but with two panes never closes the note beside the list.
        assertEquals(EscapeStep.CloseDetail, escapeStep(false, false, false, false, there, ShellLayout.Expanded))
        assertEquals(EscapeStep.None, escapeStep(false, false, false, false, first, ShellLayout.Expanded))
        // However long the walk, what Back remembers stays short.
        val long = (1..200).fold(first) { route, i -> route.follow(NoteId("n$i")) }
        assertEquals(20, (long.detail as DetailKey.Note).trail.size)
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
        assertEquals(ShellLayout.Medium, ShellLayout.of(600.dp))
        assertEquals(ShellLayout.Medium, ShellLayout.of(840.dp))
        assertEquals(ShellLayout.Medium, ShellLayout.of(1100.dp))
        assertEquals(ShellLayout.Medium, ShellLayout.of(1199.dp))
        assertEquals(ShellLayout.Expanded, ShellLayout.of(1200.dp))
        assertEquals(ShellLayout.Expanded, ShellLayout.of(1280.dp))
        assertEquals(false, ShellLayout.Compact.twoPane)
        assertEquals(true, ShellLayout.Medium.twoPane)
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
        // The new-note menu closes before anything under it.
        assertEquals(BackStep.CloseMenu, backStep(drawerOpen = false, selecting = true, searching = true, route = open, menuOpen = true))
        assertEquals(BackStep.CloseDrawer, backStep(drawerOpen = true, selecting = false, searching = false, route = open, menuOpen = true))
    }

    /** Back puts away what is open over the map, then the card of the chosen note, then the map, and shows the list as it was. */
    @Test
    fun theMapClosesStepByStepToWhereItWasOpened() {
        val map = ShellRoute(ViewKey.Pinned).copy(map = true)
        fun back(route: ShellRoute, overMap: Boolean = false, chosen: Boolean = false) =
            backStep(drawerOpen = false, selecting = false, searching = false, route = route, overMap = overMap, chosenOnMap = chosen)
        fun escape(route: ShellRoute, layout: ShellLayout = ShellLayout.Compact, overMap: Boolean = false, chosen: Boolean = false) =
            escapeStep(drawerOpen = false, editingField = false, searching = false, selecting = false, route = route, layout = layout, overMap = overMap, chosenOnMap = chosen)
        assertEquals(ShellRoute(ViewKey.Pinned), map.back())
        assertEquals(BackStep.CloseOverMap, back(map, overMap = true))
        assertEquals(BackStep.CloseOverMap, back(map, overMap = true, chosen = true))
        assertEquals(BackStep.ForgetOnMap, back(map, chosen = true))
        assertEquals(BackStep.Navigate, back(map))
        assertEquals(BackStep.Navigate, back(map.open(NoteId("a")), chosen = true))
        // A note opened from the map goes back to the map.
        assertEquals(map, map.open(NoteId("a")).back())
        // Esc lets go of the chosen note first, and beside a wide map it closes the note.
        assertEquals(EscapeStep.CloseOverMap, escape(map, overMap = true, chosen = true))
        assertEquals(EscapeStep.ForgetOnMap, escape(map, chosen = true))
        assertEquals(EscapeStep.CloseDetail, escape(map))
        assertEquals(EscapeStep.CloseDetail, escape(map.open(NoteId("a")), ShellLayout.Expanded, chosen = true))
        // It is still open after the system ended the app, and what an older version kept can be read.
        assertEquals(map, ShellRoute.decode(map.encode()))
        assertEquals(ShellRoute(ViewKey.Pinned), ShellRoute.decode(ShellRoute(ViewKey.Pinned).encode().replace(",\"map\":false", "")))
    }

    @Test
    fun escapeLetsGoOfAFieldOnceItsNoteLeaves() {
        val focus = DetailFocus()
        focus.changed("note:a", focused = true)
        assertEquals(true, focus.editing("note:a"))
        // Another note shows: the old one's focus no longer counts, and leaving lets it go for good.
        assertEquals(false, focus.editing("note:b"))
        focus.left("note:a")
        assertEquals(false, focus.editing("note:a"))
        // A late blur from a leaving entry never clears the entry that holds the focus now.
        focus.changed("note:b", focused = true)
        focus.changed("note:a", focused = false)
        focus.left("note:a")
        assertEquals(true, focus.editing("note:b"))
        val open = ShellRoute().open(NoteId("b"))
        assertEquals(EscapeStep.LeaveField, escapeStep(false, focus.editing("note:b"), false, false, open, ShellLayout.Expanded))
        focus.left("note:b")
        assertEquals(EscapeStep.None, escapeStep(false, focus.editing("note:b"), false, false, open, ShellLayout.Expanded))
    }

    @Test
    fun escapeNeverClosesTheNoteBesideTheList() {
        val open = ShellRoute().open(NoteId("a"))
        fun esc(drawer: Boolean = false, field: Boolean = false, search: Boolean = false, select: Boolean = false, layout: ShellLayout) =
            escapeStep(drawer, field, search, select, open, layout)
        assertEquals(EscapeStep.CloseDrawer, esc(drawer = true, field = true, search = true, layout = ShellLayout.Medium))
        assertEquals(EscapeStep.LeaveField, esc(field = true, search = true, layout = ShellLayout.Expanded))
        assertEquals(EscapeStep.CloseSearch, esc(search = true, select = true, layout = ShellLayout.Expanded))
        assertEquals(EscapeStep.ClearSelection, esc(select = true, layout = ShellLayout.Expanded))
        assertEquals(EscapeStep.None, esc(layout = ShellLayout.Expanded))
        assertEquals(EscapeStep.None, esc(layout = ShellLayout.Medium))
        assertEquals(EscapeStep.CloseDetail, esc(layout = ShellLayout.Compact))
        assertEquals(EscapeStep.CloseMenu, escapeStep(false, true, true, true, open, ShellLayout.Compact, menuOpen = true))
    }
}
