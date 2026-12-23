// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class GatedHapticsTest {
    private class Felt : HapticFeedback {
        val all = ArrayList<HapticFeedbackType>()
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            all += hapticFeedbackType
        }
    }

    @Test
    fun aFastSlideTicksAtMostOnceInAGap() {
        val felt = Felt()
        val clock = TestTimeSource()
        val haptics = GatedHaptics(felt, on = true, clock)
        repeat(10) {
            haptics.tick()
            clock += 10.milliseconds
        }
        assertEquals(3, felt.all.size)
        // What happens once is never held back.
        haptics.confirm()
        assertEquals(HapticFeedbackType.Confirm, felt.all.last())
    }

    /** Two effects a frame apart run into each other, and the hand feels a buzz. */
    @Test
    fun aTickRightAfterSomethingElseIsLeftOut() {
        val felt = Felt()
        val clock = TestTimeSource()
        val haptics = GatedHaptics(felt, on = true, clock)
        haptics.threshold()
        clock += 16.milliseconds
        haptics.step()
        haptics.tick()
        assertEquals(listOf(HapticFeedbackType.GestureThresholdActivate), felt.all)
        clock += 30.milliseconds
        haptics.tick()
        assertEquals(2, felt.all.size)
    }

    @Test
    fun offIsSilent() {
        val felt = Felt()
        GatedHaptics(felt, on = false).run { tick(); hold(); threshold(); confirm() }
        assertEquals(emptyList(), felt.all)
    }
}
