// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DockLayoutTest {
    @Test
    fun defaultShowsNotesTodosAndSearch() {
        assertEquals(listOf(DockItem.Notes, DockItem.Todos, DockItem.Search), DockLayout.Default.shown)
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
        var layout = DockLayout.Default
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

    @Test
    fun roundTripsThroughString() {
        val custom = DockLayout.Default
            .show(DockItem.Calendar, true)
            .show(DockItem.Pinned, true)
            .inOrder(listOf(DockItem.Pinned, DockItem.Notes, DockItem.Calendar, DockItem.Todos))
        assertEquals(custom, DockLayout.parse(custom.toString()))
    }
}
