// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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

    /** The page is there: what is first shown from now on isn't part of its coming, even if nothing else was. */
    fun end() {
        awaited = false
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

/**
 * What lies over the app while it opens: the system's splash screen or Sheaf's own. A page under it is there already, and
 * what is on it only starts to rise as the curtain does, so that both are one movement.
 */
@Stable
class Curtain(lowered: Boolean) {
    var lowered by mutableStateOf(lowered)
        private set

    fun lift() {
        lowered = false
    }

    /** Never for long: whatever became of the curtain, the page is there. */
    suspend fun awaitLift() {
        if (lowered) withTimeoutOrNull(CURTAIN_MS) { snapshotFlow { lowered }.first { !it } }
    }
}

val LocalCurtain = staticCompositionLocalOf<Curtain?> { null }

private const val CURTAIN_MS = 1_000L

/** The [order]th thing on the page, which rises into place if the page is just arriving. */
@Composable
fun Modifier.arriving(arrival: Arrival, order: Int): Modifier {
    val rises = remember(arrival) { arrival.takes() && order < MOST_IN_TURN }
    if (!rises) return this
    val place = remember { Animatable(0f) }
    val ink = remember { Animatable(0f) }
    val curtain = LocalCurtain.current
    LaunchedEffect(Unit) {
        // While the app itself opens, a page that waits for its last row would look like one that is still loading.
        val each = if (curtain?.lowered == true) EACH_MS / 2 else EACH_MS
        curtain?.awaitLift()
        delay(order * each)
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
