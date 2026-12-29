// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.model.AppIcon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The icon goes from the system's splash screen into the app without a step anyone could see. */
class LeavingIconTest {
    @Test
    fun itStartsAsItLayAndEndsGone() {
        for (icon in AppIcon.entries) {
            val first = icon.leaving(0f)
            assertEquals(listOf(1f, 1f, 1f, 1f), listOf(first.scaleX, first.scaleY, first.alpha, first.groundAlpha).map { (it * 1000).toInt() / 1000f }, icon.name)
            assertTrue(listOf(first.rotationZ, first.rotationY, first.shiftX, first.shiftY).all { abs(it) < 0.01f }, icon.name)
            val last = icon.leaving(LEAVING_MS)
            assertEquals(0f, last.alpha, 0.001f)
            assertEquals(0f, last.groundAlpha, 0.001f)
        }
    }

    @Test
    fun noFrameJumps() {
        for (icon in AppIcon.entries) {
            var before = icon.leaving(0f)
            for (ms in 10..LEAVING_MS.toInt() step 10) {
                val now = icon.leaving(ms.toFloat())
                val at = "${icon.name} at $ms ms"
                assertTrue(abs(now.scaleX - before.scaleX) < 0.08f && abs(now.scaleY - before.scaleY) < 0.08f, at)
                assertTrue(abs(now.rotationZ - before.rotationZ) < 9f && abs(now.rotationY - before.rotationY) < 7f, at)
                assertTrue(abs(now.alpha - before.alpha) < 0.15f && abs(now.groundAlpha - before.groundAlpha) < 0.15f, at)
                before = now
            }
        }
    }
}
