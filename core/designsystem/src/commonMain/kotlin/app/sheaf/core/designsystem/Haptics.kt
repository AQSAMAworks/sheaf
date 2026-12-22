// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.time.TimeMark
import kotlin.time.TimeSource

// What the hand feels, by meaning: screens say what happened, and the device picks the effect.

/** The finger moved onto another choice. The lightest effect, because it repeats. */
fun HapticFeedback.tick() = performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)

/** A hold turned into something: a card opened, a line lifted. */
fun HapticFeedback.hold() = performHapticFeedback(HapticFeedbackType.LongPress)

/** Let go now and it happens, for swipes and pulls. */
fun HapticFeedback.threshold() = performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)

/** The choice was made. */
fun HapticFeedback.confirm() = performHapticFeedback(HapticFeedbackType.Confirm)

/**
 * The one place vibrations pass through: silent while the setting is off, and never more than one tick in
 * [TICK_GAP_MS], so a fast slide purrs instead of buzzing.
 */
internal class GatedHaptics(
    private val device: HapticFeedback,
    private val on: Boolean,
    private val clock: TimeSource = TimeSource.Monotonic,
) : HapticFeedback {
    private var lastTick: TimeMark? = null

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (!on) return
        if (hapticFeedbackType == HapticFeedbackType.SegmentFrequentTick) {
            if (lastTick?.let { it.elapsedNow().inWholeMilliseconds < TICK_GAP_MS } == true) return
            lastTick = clock.markNow()
        }
        device.performHapticFeedback(hapticFeedbackType)
    }

    companion object {
        const val TICK_GAP_MS = 35L
    }
}
