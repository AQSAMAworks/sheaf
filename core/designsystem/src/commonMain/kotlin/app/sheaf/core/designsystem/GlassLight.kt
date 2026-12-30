// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Where the light on the glass comes from when nothing moves it, in degrees: from above, a little to the left. */
internal const val RestingLight = 66f

/** The direction of the light on every pane of glass, in degrees. One light for the whole app, so all of it glints together. */
internal val LocalGlassLight = compositionLocalOf<State<Float>> { mutableFloatStateOf(RestingLight) }

/**
 * The light's direction as the device is held: a phone turned in the hand moves the glint along the edges of the
 * glass. Constant where there is nothing to feel it with, and while [active] is false, when no sensor is listened to.
 */
@Composable
internal expect fun rememberGlassLight(active: Boolean): State<Float>

/**
 * Turns gravity along the screen ([x] to its right, [y] to its top, in m/s²) into the light's direction, following it
 * slowly and in steps big enough to see, so a hand at rest doesn't redraw anything.
 */
internal class TiltLight {
    private var held = RestingLight
    var angle = RestingLight
        private set

    /** True when [angle] has moved. */
    fun feel(x: Float, y: Float): Boolean {
        // Flat on a table, gravity says nothing about a direction: the nearer to flat, the more the light rests.
        val pull = ((hypot(x, y) - Flat) / (Upright - Flat)).coerceIn(0f, 1f)
        val lean = if (pull == 0f) 0f else atan2(x, y) * 180f / PI.toFloat()
        // The light stays put in the room, so turning the phone one way turns it the other way on the screen.
        val aim = RestingLight + (lean * pull).coerceIn(-MostTurn, MostTurn)
        held += (aim - held) * Follow
        if (abs(held - angle) < SmallestStep) return false
        angle = held
        return true
    }

    private companion object {
        const val Flat = 1.5f
        const val Upright = 5f
        const val MostTurn = 80f
        const val Follow = 0.14f
        const val SmallestStep = 1.5f
    }
}
