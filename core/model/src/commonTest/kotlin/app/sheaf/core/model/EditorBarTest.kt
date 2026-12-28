// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class EditorBarTest {
    private val bar = EditorBarLayout.Default

    @Test
    fun whatIsAddedComesLastAndFormatAlwaysStays() {
        val changed = bar.show(EditorTool.Undo, true).show(EditorTool.Numbers, false).show(EditorTool.Format, false)
        assertEquals(listOf(EditorTool.Format, EditorTool.Checklist, EditorTool.Bullets, EditorTool.Attach, EditorTool.MoveLine, EditorTool.Undo), changed.shown)
        assertEquals(changed, EditorBarLayout.parse(changed.toString()))
    }

    @Test
    fun itsOrderIsKeptAndNamesNoLongerKnownArePassedOver() {
        val turned = bar.inOrder(bar.shown.reversed())
        assertEquals(bar.shown.reversed(), turned.shown)
        assertEquals(turned, EditorBarLayout.parse("Teleport $turned -Fax"))
        assertEquals(EditorTool.entries.toSet(), EditorBarLayout.parse("Undo").entries.map { it.tool }.toSet())
        assertEquals(bar, EditorBarLayout.parse(""))
    }
}
