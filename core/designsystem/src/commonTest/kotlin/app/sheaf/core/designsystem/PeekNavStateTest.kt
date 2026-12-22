// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Four items 100 wide along y 900..964; the open card's rows are 50 tall from y 600. The last item has no card. */
private object Plan : PeekGeometry {
    override fun itemAt(point: Offset, strict: Boolean): Int? {
        if (point.y !in 880f..990f) return null
        val item = (point.x / 100).toInt().takeIf { it in 0..3 } ?: return null
        return item.takeIf { !strict || point.x % 100 in 15f..85f }
    }

    override fun rowAt(point: Offset): Int? = ((point.y - 600) / 50).takeIf { it >= 0 }?.toInt()?.takeIf { it < 5 }

    override fun onCard(point: Offset): Boolean = point.y in 580f..870f

    override fun canPeek(item: Int): Boolean = item != 3
}

class PeekNavStateTest {
    private val state = PeekNavState()

    private fun item(index: Int) = Offset(index * 100f + 50, 930f)

    private fun row(index: Int) = Offset(150f, 625f + index * 50)

    private fun down(at: Offset) = state.down(at, Plan)

    private fun move(at: Offset) = state.move(at, Plan)

    private fun up(at: Offset) = state.up(at, Plan)

    @Test
    fun `a tap goes to the item`() {
        assertTrue(down(item(1)))
        assertFalse(state.scrubbing)
        assertEquals(PeekResult.Select(1), up(item(1)))
        assertNull(state.target)
    }

    @Test
    fun `a touch off the bar is not taken`() {
        assertFalse(down(Offset(50f, 300f)))
        assertEquals(PeekResult.None, up(Offset(50f, 300f)))
    }

    @Test
    fun `sliding ticks once per item and goes to the last`() {
        down(item(0))
        assertEquals(PeekFeel.None, move(item(0) + Offset(10f, 0f)))
        assertEquals(PeekFeel.Tick, move(item(1)))
        assertEquals(PeekFeel.None, move(item(1) + Offset(5f, 0f)))
        assertEquals(PeekFeel.Tick, move(item(2)))
        assertTrue(state.scrubbing)
        assertEquals(PeekResult.Select(2), up(item(2)))
    }

    @Test
    fun `sliding off the bar and letting go does nothing`() {
        down(item(0))
        move(item(1))
        assertEquals(PeekFeel.None, move(Offset(150f, 500f)))
        assertNull(state.target)
        assertEquals(PeekResult.None, up(Offset(150f, 500f)))
        assertFalse(state.held)
    }

    @Test
    fun `resting opens the card and letting go on the item keeps it`() {
        down(item(1))
        assertEquals(PeekFeel.Hold, state.rest(Plan))
        assertEquals(1, state.peeked)
        assertEquals(PeekResult.None, up(item(1)))
        assertTrue(state.isOpen)
        assertFalse(state.held)
        state.dismiss()
        assertFalse(state.isOpen)
    }

    @Test
    fun `sliding up into the card opens the row let go on`() {
        down(item(1))
        state.rest(Plan)
        assertEquals(PeekFeel.Tick, move(row(4)))
        assertEquals(PeekFeel.None, move(row(4)))
        assertEquals(PeekFeel.Tick, move(row(3)))
        assertEquals(3, state.row)
        assertEquals(PeekResult.OpenRow(1, 3), up(row(3)))
        assertFalse(state.isOpen)
    }

    @Test
    fun `letting go away from the card and the bar changes nothing`() {
        down(item(1))
        state.rest(Plan)
        move(Offset(150f, 200f))
        assertNull(state.row)
        assertEquals(PeekResult.None, up(Offset(150f, 200f)))
        assertFalse(state.isOpen)
    }

    @Test
    fun `with a card open the cards follow the finger along the bar`() {
        down(item(0))
        state.rest(Plan)
        assertEquals(PeekFeel.Tick, move(item(2)))
        assertEquals(2, state.peeked)
        // An item without a card shows its label instead, and letting go goes there.
        assertEquals(PeekFeel.Tick, move(item(3)))
        assertNull(state.peeked)
        assertEquals(PeekResult.Select(3), up(item(3)))
    }

    @Test
    fun `a slanted slide up to the card does not change item`() {
        down(item(1))
        state.rest(Plan)
        assertEquals(PeekFeel.None, move(Offset(205f, 890f)))
        assertEquals(1, state.peeked)
    }

    @Test
    fun `an item without a card never opens one`() {
        down(item(3))
        assertEquals(PeekFeel.None, state.rest(Plan))
        assertEquals(PeekResult.Select(3), up(item(3)))
    }

    @Test
    fun `a gesture the system takes away is undone, a card left open is not`() {
        down(item(0))
        move(item(1))
        state.cancel()
        assertNull(state.target)
        state.open(1)
        state.cancel()
        assertTrue(state.isOpen)
    }
}
