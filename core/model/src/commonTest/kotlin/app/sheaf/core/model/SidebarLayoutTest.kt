// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SidebarLayoutTest {
    @Test
    fun whatIsStoredComesBack() {
        val mine = SidebarLayout.Default
            .show(SidebarItem.Week, false)
            .show(SidebarItem.Tags, false)
            .inOrder(SidebarItem.entries.reversed())
        assertEquals(mine, SidebarLayout.parse(mine.toString()))
        assertEquals(SidebarItem.Folders, mine.shown.first())
        assertTrue(SidebarItem.Week !in mine.shown && SidebarItem.Tags !in mine.shown)
    }

    @Test
    fun aPartThatIsMissingGoesWhereItUsuallyIs() {
        val old = SidebarLayout.parse("Folders All -Week Gone Folders")
        assertEquals(SidebarItem.entries.size, old.entries.size)
        // Tags has always followed the folders, and the tiles follow All.
        assertEquals(listOf(SidebarItem.Folders, SidebarItem.Tags, SidebarItem.All, SidebarItem.Todos), old.shown.take(4))
        assertEquals(SidebarLayout.Default, SidebarLayout.parse(""))
    }

    @Test
    fun allNotesCanMoveButNotGoAway() {
        assertTrue(SidebarItem.All in SidebarLayout.Default.show(SidebarItem.All, false).shown)
        assertTrue(SidebarItem.All in SidebarLayout.parse("-All").shown)
    }
}
