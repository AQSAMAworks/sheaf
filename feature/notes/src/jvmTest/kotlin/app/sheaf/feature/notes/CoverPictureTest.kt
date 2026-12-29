// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.sheaf.core.service.CoveredPart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The black boxes over a picture: whichever way the finger went, and never past its edges. */
class CoverPictureTest {
    private val size = Size(200f, 400f)

    @Test
    fun aBoxIsTheSameDrawnFromAnyCorner() {
        val part = CoveredPart(0.25f, 0.25f, 0.75f, 0.5f)
        assertEquals(part, box(Offset(50f, 100f), Offset(150f, 200f), size))
        assertEquals(part, box(Offset(150f, 200f), Offset(50f, 100f), size))
        assertEquals(part, box(Offset(50f, 200f), Offset(150f, 100f), size))
    }

    @Test
    fun aFingerThatLeavesThePictureStaysAtItsEdge() =
        assertEquals(CoveredPart(0f, 0f, 1f, 1f), box(Offset(-30f, -5f), Offset(900f, 900f), size))

    @Test
    fun aTapCoversNothing() {
        assertNull(box(Offset(50f, 50f), Offset(50f, 50f), size))
        assertNull(box(Offset(0f, 0f), Offset(50f, 50f), Size.Zero))
    }
}
