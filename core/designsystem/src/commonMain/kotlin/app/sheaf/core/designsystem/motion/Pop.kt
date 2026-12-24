// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Jumps up a little as [on] comes on, the answer to a box ticked or a choice made. What is on when it first shows stays
 * still, and so does what goes off: undoing a thing isn't an occasion.
 */
@Composable
fun Modifier.pop(on: Boolean, most: Float = 1.24f): Modifier {
    val scale = remember { Animatable(1f) }
    val was = remember { booleanArrayOf(on) }
    LaunchedEffect(on) {
        if (on && !was[0]) {
            was[0] = true
            scale.animateTo(most, tween(90))
            scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 520f))
        } else {
            was[0] = on
            scale.snapTo(1f)
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Gives a small bounce each time [what] becomes something else, for a picture that shows a choice made next to it. */
@Composable
fun Modifier.bounceOn(what: Any?, least: Float = 0.9f): Modifier {
    val scale = remember { Animatable(1f) }
    val was = remember { arrayOf(what) }
    LaunchedEffect(what) {
        if (was[0] == what) return@LaunchedEffect
        was[0] = what
        scale.animateTo(least, tween(70))
        scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 480f))
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
