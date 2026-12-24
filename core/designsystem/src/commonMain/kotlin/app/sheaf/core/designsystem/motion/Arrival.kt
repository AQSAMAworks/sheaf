// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A page that has just come: what is on it rises into place, each thing a moment after the one over it. What is only
 * scrolled to later is simply there, and so is everything when the page is come back to.
 */
@Stable
class Arrival {
    private var awaited = false
    private var began: TimeSource.Monotonic.ValueTimeMark? = null

    /** The page is about to come: the first thing shown on it, whenever it has been read, starts it. */
    fun begin() {
        awaited = true
    }

    /** Whether something shown for the first time now is part of the arrival. */
    internal fun takes(): Boolean {
        if (awaited) {
            awaited = false
            began = TimeSource.Monotonic.markNow()
        }
        return began?.let { it.elapsedNow().inWholeMilliseconds < WINDOW_MS } == true
    }
}

/** The [order]th thing on the page, which rises into place if the page is just arriving. */
@Composable
fun Modifier.arriving(arrival: Arrival, order: Int): Modifier {
    val rises = remember(arrival) { arrival.takes() && order < MOST_IN_TURN }
    if (!rises) return this
    val place = remember { Animatable(0f) }
    val ink = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(order * EACH_MS)
        launch { ink.animateTo(1f, tween(160, easing = LinearOutSlowInEasing)) }
        place.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 340f))
    }
    return graphicsLayer {
        if (place.value == 1f && ink.value == 1f) return@graphicsLayer
        alpha = ink.value
        translationY = (1f - place.value) * RiseBy.toPx()
        val scale = 0.96f + 0.04f * place.value
        scaleX = scale
        scaleY = scale
    }
}

private val RiseBy = 26.dp
private const val EACH_MS = 24L
private const val MOST_IN_TURN = 12

/** After this what comes is no longer part of the page's arrival. */
private const val WINDOW_MS = 260L
