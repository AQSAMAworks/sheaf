// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlin.test.Test
import kotlin.test.assertEquals

class ScrollAwayBarTest {
    private fun scroll(bar: ScrollAwayBar, y: Float) = bar.connection.onPreScroll(Offset(0f, y), NestedScrollSource.UserInput).y

    @Test
    fun theBarLeavesWithTheListAndComesBackOnTheWayUp() {
        var canScroll = true
        val bar = ScrollAwayBar { canScroll }
        bar.measured(200)
        bar.enabled = true
        assertEquals(-50f, scroll(bar, -50f))
        assertEquals(true, bar.showing)
        assertEquals(-100f, scroll(bar, -100f))
        assertEquals(false, bar.showing, "past half way the new-note button goes too")
        // Only its own height: the rest of the fling scrolls the list.
        assertEquals(-50f, scroll(bar, -100f))
        assertEquals(-200f, bar.offset)
        // Any move back up brings it back, wherever the list is.
        assertEquals(120f, scroll(bar, 120f))
        assertEquals(true, bar.showing)
        // A list that fits keeps its bar, and a bar in use (search, picking) takes no scroll.
        canScroll = false
        assertEquals(0f, scroll(bar, -40f))
        canScroll = true
        bar.enabled = false
        assertEquals(0f, scroll(bar, -40f))
        bar.reset()
        assertEquals(0f, bar.offset)
    }
}
