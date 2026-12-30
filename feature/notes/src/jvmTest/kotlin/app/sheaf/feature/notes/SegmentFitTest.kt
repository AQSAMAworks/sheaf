// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SegmentFitTest {
    /** Three labels, the widest 60dp: about "System" at the default font size. */
    private val labels = listOf(60.dp, 40.dp, 36.dp)

    @Test
    fun aRowThatFitsOnASmallPhoneFitsOnEveryWiderScreen() {
        // From a 200dp row up to a desktop's 700dp, in 1dp steps: once segmented, never stacked again.
        val fits = (200..700).map { segmentsFitWidths(it.dp, labels) }
        assertFalse(fits.first())
        assertTrue(fits.dropWhile { !it }.all { it })
        // A 390dp phone's row, about 326dp.
        assertTrue(segmentsFitWidths(326.dp, labels))
    }

    @Test
    fun aLabelThatWouldBeCutStacksTheRow() {
        assertTrue(segmentsFitWidths(300.dp, listOf(70.dp, 50.dp, 50.dp)))
        assertFalse(segmentsFitWidths(300.dp, listOf(90.dp, 20.dp, 20.dp)))
    }
}
