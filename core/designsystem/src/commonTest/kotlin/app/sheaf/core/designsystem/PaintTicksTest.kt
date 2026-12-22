// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PaintTicksTest {
    /** Boxes 24 high, one every 48. */
    private val rows = listOf("a", "b", "c", "d", "e").mapIndexed { i, key -> key to Rect(0f, i * 48f, 24f, i * 48f + 24f) }

    private fun slide(from: String, done: Boolean, vararg to: Float): PaintTicksState<String> = PaintTicksState<String>().apply {
        start(from, done)
        to.forEach { slideTo(it, rows) }
    }

    @Test
    fun theFirstBoxSetsWhatTheSlideDoes() {
        val down = slide("a", done = false, 60f, 110f)
        assertEquals(listOf("a", "b", "c"), down.painted)
        assertTrue(down.shown("b", done = false))
        assertTrue(down.shown("c", done = true))
        assertFalse(down.shown("d", done = false))
        assertFalse(slide("a", done = true, 60f).shown("b", done = true))
    }

    @Test
    fun aFastFingerSkipsNoBox() = assertEquals(listOf("a", "b", "c", "d", "e"), slide("a", false, 1000f).painted)

    @Test
    fun goingBackLetsGoAndPastTheFirstBoxGoesUp() {
        assertEquals(listOf("b"), slide("b", false, 150f, 60f).painted)
        assertEquals(listOf("c", "b", "a"), slide("c", false, 200f, 5f).painted)
        assertEquals(listOf("c", "b", "a"), slide("c", false, -300f).painted)
    }

    @Test
    fun theGapBetweenBoxesChangesNothing() {
        val state = slide("a", false, 60f)
        assertFalse(state.slideTo(80f, rows))
        assertEquals(listOf("a", "b"), state.painted)
        assertTrue(state.slideTo(96f, rows))
        // Going up, the box above joins once the finger is on it.
        assertEquals(listOf("c"), slide("c", false, 80f).painted)
        assertEquals(listOf("c", "b"), slide("c", false, 70f).painted)
    }

    @Test
    fun aBoxThatHasGoneEndsNothing() {
        val state = slide("a", false, 60f)
        assertFalse(state.slideTo(200f, rows.drop(1)))
        assertEquals(listOf("a", "b"), state.end())
        assertEquals(emptyList(), state.painted)
    }

    @Test
    fun aFlickIsAScrollAndARestIsNot() {
        assertFalse(meansToPaint(heldMillis = 30, mouse = false))
        assertTrue(meansToPaint(heldMillis = 160, mouse = false))
        assertTrue(meansToPaint(heldMillis = 5, mouse = true))
    }
}
