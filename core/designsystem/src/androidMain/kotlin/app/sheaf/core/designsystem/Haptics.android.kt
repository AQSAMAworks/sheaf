// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun crispHaptics(device: HapticFeedback): HapticFeedback {
    val context = LocalContext.current
    return remember(device, context) {
        val buzzes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) buzzingEffects(context) else emptySet()
        if (buzzes.isEmpty()) device else CrispHaptics(device, buzzes)
    }
}

/** The system's taps this phone says it has no effect for, and would play by running the motor for a moment. */
@RequiresApi(Build.VERSION_CODES.R)
private fun buzzingEffects(context: Context): Set<Int> {
    val vibrator = context.getSystemService(Vibrator::class.java) ?: return emptySet()
    val effects = intArrayOf(VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_HEAVY_CLICK)
    val support = vibrator.areEffectsSupported(*effects)
    // A phone that doesn't say is given the benefit of the doubt.
    return effects.filterIndexedTo(HashSet()) { i, _ -> support[i] == Vibrator.VIBRATION_EFFECT_SUPPORT_NO }
}

private class CrispHaptics(private val device: HapticFeedback, private val buzzes: Set<Int>) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        // The effect Android's own table gives each meaning.
        val effect = when (hapticFeedbackType) {
            HapticFeedbackType.LongPress, HapticFeedbackType.Reject -> VibrationEffect.EFFECT_HEAVY_CLICK
            HapticFeedbackType.Confirm, HapticFeedbackType.VirtualKey, HapticFeedbackType.KeyboardTap -> VibrationEffect.EFFECT_CLICK
            else -> VibrationEffect.EFFECT_TICK
        }
        if (effect !in buzzes) device.performHapticFeedback(hapticFeedbackType)
    }
}
