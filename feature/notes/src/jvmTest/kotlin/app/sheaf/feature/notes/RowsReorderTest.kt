// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.moved
import app.sheaf.core.designsystem.RowsReorder
import app.sheaf.core.model.SidebarItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RowsReorderTest {
    @Test
    fun theOthersMakeRoomAsARowIsCarried() {
        val rows = RowsReorder(listOf("a", "b", "c", "d"))
        rows.lift("a")
        assertFalse(rows.carry(0.4f))
        assertTrue(rows.carry(0.2f))
        assertEquals(listOf("b", "a", "c", "d"), rows.order)
        // Past the end it stays on the last place.
        rows.carry(9f)
        assertEquals(3f, rows.at)
        assertEquals(listOf("b", "c", "d", "a"), rows.putDown())
    }

    @Test
    fun backWhereItWasIsNoChange() {
        val rows = RowsReorder(listOf("a", "b", "c"))
        rows.lift("b")
        rows.carry(1f)
        rows.carry(-1f)
        assertNull(rows.putDown())
        rows.lift("b")
        rows.carry(1f)
        rows.cancel()
        assertEquals(listOf("a", "b", "c"), rows.order)
    }

    @Test
    fun aStepNeedsNoDrag() {
        val rows = RowsReorder(listOf("a", "b"))
        assertNull(rows.step("a", up = true))
        assertEquals(listOf("b", "a"), rows.step("a", up = false))
    }

    @Test
    fun tilesNextToEachOtherShareTheirLines() {
        assertEquals(
            listOf(listOf(SidebarItem.All, SidebarItem.Todos), listOf(SidebarItem.Week), listOf(SidebarItem.Pinned), listOf(SidebarItem.Folders)),
            sidebarParts(listOf(SidebarItem.All, SidebarItem.Todos, SidebarItem.Week, SidebarItem.Pinned, SidebarItem.Folders)),
        )
    }
}
