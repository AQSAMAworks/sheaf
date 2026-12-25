// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.motion

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A page on a rubber band. Whatever a finger drags past the end of what there is to scroll (all of it, on a page with
 * nothing to scroll) stretches the page after the finger, less and less the further it goes, and letting go springs it
 * back. A fling that runs into the end gives the page a small knock.
 *
 * Compose's own stretch stays still on a page whose contents fit, which is just where a finger finds out whether the
 * app is listening, so this one listens to the scrolling itself.
 */
@Stable
class Elastic internal constructor(private val scope: CoroutineScope) : NestedScrollConnection {
    /** The furthest a page can go, however far the finger does; set by [elastic]. */
    internal var limit = 1f

    /** How far the page is out of its place, in pixels: down is positive. */
    var pull by mutableFloatStateOf(0f)
        private set

    /** A finger is on the page. A mouse wheel scrolls too, but never lets go, so it doesn't pull. */
    private var held = false
    private var settling: Job? = null

    internal fun hold(down: Boolean) {
        if (held == down) return
        held = down
        // What the finger did last is told a moment later, by the fling, with its speed; this is for when nobody does.
        if (!down && pull != 0f) settle(0f)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // The way back takes up the slack before the page scrolls again.
        if (!held || pull == 0f || available.y == 0f || sign(available.y) == sign(pull)) return Offset.Zero
        val finger = fingerFor(pull, limit)
        val used = if (abs(available.y) < abs(finger)) available.y else -finger
        move(finger + used)
        return Offset(0f, used)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!held || source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
        move(fingerFor(pull, limit) + available.y)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (pull == 0f) return Velocity.Zero
        settle(available.y * GIVE)
        return available
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (held || abs(available.y) < 1f) return Velocity.Zero
        settle((available.y * KNOCK).coerceIn(-limit * MOST_KNOCK, limit * MOST_KNOCK))
        return Velocity(0f, available.y)
    }

    private fun move(finger: Float) {
        settling?.cancel()
        settling = null
        pull = pullFor(finger, limit)
    }

    private fun settle(velocity: Float) {
        settling?.cancel()
        settling = scope.launch {
            animate(pull, 0f, velocity, spring(dampingRatio = 0.68f, stiffness = 260f, visibilityThreshold = 0.4f)) { value, _ -> pull = value }
        }
    }

    companion object {
        /** How much of the finger's first movement the page follows. */
        internal const val GIVE = 0.5f

        /** How much of a fling's speed is left when it hits the end. */
        private const val KNOCK = 0.22f
        private const val MOST_KNOCK = 14f

        /** Where a finger that has gone [finger] pixels past the end has taken a page that never goes past [limit]. */
        internal fun pullFor(finger: Float, limit: Float): Float = sign(finger) * limit * (1f - 1f / (abs(finger) * GIVE / limit + 1f))

        /** The way back: how far the finger has gone when the page is at [pull]. */
        internal fun fingerFor(pull: Float, limit: Float): Float {
            val share = (abs(pull) / limit).coerceAtMost(0.98f)
            return sign(pull) * limit / GIVE * (1f / (1f - share) - 1f)
        }
    }
}

/** Puts the page on a rubber band; see [Elastic]. It goes on something around what scrolls, inside what stays put. */
@Composable
fun Modifier.elastic(enabled: Boolean = true): Modifier {
    if (!enabled || LocalLowPower.current) return this
    val scope = rememberCoroutineScope()
    val elastic = remember(scope) { Elastic(scope) }
    elastic.limit = with(LocalDensity.current) { ElasticLimit.toPx() }
    return pointerInput(elastic) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                elastic.hold(event.changes.any { it.pressed && it.type != PointerType.Mouse })
            }
        }
    }
        .nestedScroll(elastic)
        .graphicsLayer {
            val pull = elastic.pull
            if (pull == 0f || size.height <= 0f) return@graphicsLayer
            // Part of it moves and part of it stretches, from the edge it is pulled away from, like cloth held at the top.
            translationY = pull * SLIDE
            scaleY = 1f + abs(pull) * (1f - SLIDE) / size.height
            transformOrigin = TransformOrigin(0.5f, if (pull > 0f) 0f else 1f)
        }
}

private val ElasticLimit = 150.dp

/** How much of the pull moves the whole page; the rest stretches it. */
private const val SLIDE = 0.62f
