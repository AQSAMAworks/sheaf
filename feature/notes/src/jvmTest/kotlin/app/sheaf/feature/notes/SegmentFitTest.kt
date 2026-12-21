// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class SegmentFitTest {
    /** Three labels, the widest 60dp: about "System" at the default font size. */
    private val labels = listOf(60.dp, 40.dp, 36.dp)

    @Test
    fun aRowThatFitsOnASmallPhoneFitsOnEveryWiderScreen() {
        // From a 200dp row up to a desktop's 700dp, in 1dp steps: once segmented, never stacked again.
        var segmented = false
        var checked = false
        for (width in 200..700) {
            val fit = segmentFit(width.dp, labels)
            if (segmented) assertEquals(false, fit == SegmentFit.Stack, "stacked again at ${width}dp")
            if (checked) assertEquals(SegmentFit.WithCheck, fit, "lost the check mark at ${width}dp")
            segmented = segmented || fit != SegmentFit.Stack
            checked = checked || fit == SegmentFit.WithCheck
        }
        assertEquals(true, checked)
    }

    @Test
    fun theCheckMarkGoesBeforeTheRowStacks() {
        // 3 x 100dp: room for the label but not the label and its check mark.
        assertEquals(SegmentFit.NoCheck, segmentFit(300.dp, listOf(70.dp, 50.dp, 50.dp)))
        // A 390dp phone's row (about 326dp): segmented without the mark, not a radio list as before.
        assertEquals(SegmentFit.NoCheck, segmentFit(326.dp, labels))
        assertEquals(SegmentFit.NoCheck, segmentFit(260.dp, labels))
        assertEquals(SegmentFit.WithCheck, segmentFit(400.dp, labels))
        assertEquals(SegmentFit.Stack, segmentFit(240.dp, labels))
    }
}
