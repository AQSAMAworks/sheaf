// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DockLayoutTest {
    private val withoutMap = DockLayout.Default.show(DockItem.Map, false)

    @Test
    fun defaultShowsNotesTodosSearchAndTheMap() {
        assertEquals(listOf(DockItem.Notes, DockItem.Todos, DockItem.Search, DockItem.Map), DockLayout.Default.shown)
        assertTrue(DockItem.Calendar in DockLayout.Default.hidden)
        assertTrue(DockLayout.Default.canAddMore)
    }

    @Test
    fun notesCannotBeHidden() {
        val after = DockLayout.Default.show(DockItem.Notes, false)
        assertTrue(DockItem.Notes in after.shown)
    }

    @Test
    fun addRemoveAndReorderWorkWithinMaxCap() {
        var layout = withoutMap
        layout = layout.show(DockItem.Calendar, true)
        layout = layout.show(DockItem.Pinned, true)
        assertEquals(DockLayout.MAX_SHOWN, layout.shown.size)
        assertFalse(layout.canAddMore)

        // Adding beyond MAX_SHOWN is ignored.
        val over = layout.show(DockItem.Pictures, true)
        assertEquals(layout.shown, over.shown)

        // Reorder moves shown items while preserving hidden items.
        val reordered = layout.inOrder(listOf(DockItem.Search, DockItem.Notes, DockItem.Calendar, DockItem.Pinned, DockItem.Todos))
        assertEquals(listOf(DockItem.Search, DockItem.Notes, DockItem.Calendar, DockItem.Pinned, DockItem.Todos), reordered.shown)

        // Removing an item frees a slot.
        val removed = reordered.show(DockItem.Pinned, false)
        assertTrue(removed.canAddMore)
        assertFalse(DockItem.Pinned in removed.shown)
    }

    /** What was taken out stays out when the rest is put in order, and comes back in the place it had. */
    @Test
    fun reorderingBringsNothingBack() {
        val without = withoutMap.show(DockItem.Search, false)
        val turned = without.inOrder(listOf(DockItem.Todos, DockItem.Notes))
        assertEquals(listOf(DockItem.Todos, DockItem.Notes), turned.shown)
        assertEquals(listOf(DockItem.Todos, DockItem.Notes, DockItem.Search), turned.show(DockItem.Search, true).shown)
    }

    @Test
    fun theNotesKeepTheirPlaceInAFullBar() {
        val crowded = DockLayout.of(DockItem.entries.reversed().map { DockEntry(it, shown = true) })
        assertEquals(DockLayout.MAX_SHOWN, crowded.shown.size)
        assertTrue(DockItem.Notes in crowded.shown)
    }

    /** A bar stored before a place existed gets it if there is room, and loses nothing to it. */
    @Test
    fun aNewPlacePushesNothingOutOfAStoredBar() {
        assertEquals(listOf(DockItem.Notes, DockItem.Search, DockItem.Map), DockLayout.parse("Notes -Todos -Calendar -Pinned -Pictures -Unfiled Search").shown)
        val full = "Search Notes Todos Calendar Pinned"
        assertEquals(full, DockLayout.parse(full).shown.joinToString(" "))
    }

    @Test
    fun roundTripsThroughString() {
        val custom = withoutMap
            .show(DockItem.Calendar, true)
            .show(DockItem.Pinned, true)
            .inOrder(listOf(DockItem.Pinned, DockItem.Notes, DockItem.Calendar, DockItem.Todos))
        assertEquals(custom, DockLayout.parse(custom.toString()))
    }
}
