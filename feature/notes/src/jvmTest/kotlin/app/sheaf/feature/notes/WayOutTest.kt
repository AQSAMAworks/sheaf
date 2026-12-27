// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How a finger takes a carried note to the folders behind the edge, on a phone 400 wide with two columns of cards. */
class WayOutTest {
    private val left = Rect(12f, 300f, 196f, 500f)
    private val right = Rect(204f, 300f, 388f, 500f)

    /** Where the finger is, counted from the start edge, when the note goes; null when it never does. */
    private fun out(card: Rect, to: List<Offset>, rtl: Boolean = false): Float? {
        fun side(at: Offset) = if (rtl) Offset(400 - at.x, at.y) else at
        val mine = if (rtl) Rect(400 - card.right, card.top, 400 - card.left, card.bottom) else card
        val way = WayOut(side(to[0]), mine, 400, rtl, density = 1f)
        to.zipWithNext { a, b ->
            for (i in 1..100) {
                val at = a + (b - a) * (i / 100f)
                if (way.to(side(at)) >= 1f) return at.x
            }
        }
        return null
    }

    @Test
    fun aShortWaySidewaysIsEnoughFromTheColumnAtTheEdge() {
        for (rtl in listOf(false, true)) {
            assertTrue(out(left, listOf(Offset(100f, 400f), Offset(0f, 400f)), rtl = rtl)!! >= 55f)
            assertTrue(out(left, listOf(Offset(180f, 400f), Offset(0f, 430f)), rtl = rtl)!! >= 90f)
            // Held at the very edge there is little way to go.
            assertTrue(out(left, listOf(Offset(30f, 400f), Offset(0f, 400f)), rtl = rtl)!! >= 15f)
        }
    }

    @Test
    fun fromTheOtherColumnItIsTheWholeDepthOfTheEdge() {
        assertTrue(out(right, listOf(Offset(300f, 400f), Offset(0f, 100f)))!! >= 90f)
        // Put over the first column by its near corner, the card is still on the page.
        assertEquals(null, out(right, listOf(Offset(210f, 400f), Offset(60f, 400f))))
    }

    @Test
    fun aThumbThatDriftsOnItsWayDownTakesNothingOut() {
        assertEquals(null, out(left, listOf(Offset(110f, 100f), Offset(60f, 700f))))
        // And from there it is as easy as before.
        assertTrue(out(left, listOf(Offset(110f, 100f), Offset(80f, 700f), Offset(0f, 700f)))!! >= 40f)
    }

    @Test
    fun itNearsAllTheWay() {
        val way = WayOut(Offset(300f, 400f), right, 400, rtl = false, density = 1f)
        val near = (300 downTo 96 step 4).map { way.to(Offset(it.toFloat(), 400f)) }
        assertEquals(near.sorted(), near)
        assertTrue(near.last() > 0.9f && near.all { it < 1f })
    }
}
