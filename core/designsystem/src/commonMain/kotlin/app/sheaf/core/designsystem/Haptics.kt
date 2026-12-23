// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.time.TimeMark
import kotlin.time.TimeSource

// What the hand feels, by meaning: screens say what happened, and the device picks the effect.

/** The finger moved onto another choice. The lightest effect, because it repeats. */
fun HapticFeedback.tick() = performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)

/** One step among a few places, such as the next stop of a slider: a little firmer than [tick]. */
fun HapticFeedback.step() = performHapticFeedback(HapticFeedbackType.SegmentTick)

/** A hold turned into something: a card opened, a line lifted. */
fun HapticFeedback.hold() = performHapticFeedback(HapticFeedbackType.LongPress)

/** Let go now and it happens, for swipes and pulls. */
fun HapticFeedback.threshold() = performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)

/** The choice was made. */
fun HapticFeedback.confirm() = performHapticFeedback(HapticFeedbackType.Confirm)

/** What was carried has been put down. */
fun HapticFeedback.drop() = performHapticFeedback(HapticFeedbackType.GestureEnd)

/** A box or a switch went [on] or off. */
fun HapticFeedback.toggle(on: Boolean) = performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

/**
 * The device's vibrator, kept to what it plays as a short, crisp tap. A motor without a tap of its own runs for a
 * moment instead, which is felt as a buzz: those effects are left out, and silence takes their place.
 */
@Composable
internal expect fun crispHaptics(device: HapticFeedback): HapticFeedback

/**
 * The one place vibrations pass through: silent while the setting is off, and never a tick within [TICK_GAP_MS] of
 * the last thing felt, so a fast slide purrs instead of buzzing.
 */
internal class GatedHaptics(
    private val device: HapticFeedback,
    private val on: Boolean,
    private val clock: TimeSource = TimeSource.Monotonic,
) : HapticFeedback {
    private var lastFelt: TimeMark? = null

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (!on) return
        val repeats = hapticFeedbackType == HapticFeedbackType.SegmentFrequentTick || hapticFeedbackType == HapticFeedbackType.SegmentTick || hapticFeedbackType == HapticFeedbackType.TextHandleMove
        if (repeats && lastFelt?.let { it.elapsedNow().inWholeMilliseconds < TICK_GAP_MS } == true) return
        lastFelt = clock.markNow()
        device.performHapticFeedback(hapticFeedbackType)
    }

    companion object {
        const val TICK_GAP_MS = 35L
    }
}
