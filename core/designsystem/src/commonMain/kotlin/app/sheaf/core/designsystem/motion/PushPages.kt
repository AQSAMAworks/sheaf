// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch

/** How a page comes over another: quickly off, and slowly into its place. */
val PushEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** How long that takes, in Material's own time. */
const val PUSH_MS = 380

/** How much of the width the page underneath gives way by. */
const val PUSH_GIVES_WAY = 0.24f

/**
 * Pages that go one deeper than another. A deeper one slides in whole from the end's side, over the one before, which gives
 * way a little and darkens; going back takes it off again the same way. Neither ever fades: two pages that are both half
 * gone show the bare ground between them, which is seen as a flash.
 *
 * [page] fills itself, so that nothing is seen through it. A new page is composed and drawn once out of sight before anything
 * moves, and each is a picture while it does. [deeper] says of two pages whether the second lies over the first. While a Back
 * gesture has come [back] of its way, the page follows it towards [under].
 */
@Composable
fun <T> PushPages(
    target: T,
    deeper: (from: T, to: T) -> Boolean,
    modifier: Modifier = Modifier,
    key: (T) -> Any? = { it },
    dark: Boolean = false,
    back: Float = 0f,
    under: T = target,
    page: @Composable (T) -> Unit,
) {
    val seek = remember { SeekableTransitionState(target) }
    LaunchedEffect(target, back) {
        when {
            // Under a Back gesture the page goes part of the way and waits; letting go finishes or takes it back.
            back > 0f && under != target -> seek.seekTo(timeOf(back * BACK_REACH), targetState = under)
            // The same page, told something new.
            seek.currentState != target && key(seek.currentState) == key(target) && key(seek.targetState) == key(target) -> seek.snapTo(target)
            seek.currentState != target -> {
                if (seek.targetState != target) {
                    // It is there, out of sight, before the clock of the movement starts: a page takes longer than a frame to build.
                    seek.seekTo(0f, targetState = target)
                    withFrameNanos { }
                }
                seek.animateTo(target)
            }
            // Taken back: the way it came. Animating to the page it never left would play its entrance again.
            else -> {
                val from = seek.fraction
                if (from > 0f) animate(from, 0f, animationSpec = tween((from * PUSH_MS).toInt())) { at, _ -> launch { if (at > 0f) seek.seekTo(at) } }
                seek.snapTo(target)
            }
        }
    }
    val edge = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val transition = rememberTransition(seek, label = "pages")
    val goesDeeper = deeper(transition.currentState, transition.targetState)
    transition.AnimatedContent(
        modifier = modifier,
        contentKey = key,
        transitionSpec = {
            val slide = tween<IntOffset>(PUSH_MS, easing = PushEasing)
            fun aside(width: Int) = (width * PUSH_GIVES_WAY).toInt()
            if (deeper(initialState, targetState)) {
                (slideInHorizontally(slide) { edge * it } togetherWith slideOutHorizontally(slide) { -edge * aside(it) }).apply { targetContentZIndex = 1f }
            } else {
                (slideInHorizontally(slide) { -edge * aside(it) } togetherWith slideOutHorizontally(slide) { edge * it }).apply { targetContentZIndex = -1f }
            }
        },
    ) { shown ->
        // Underneath is the one that is left for a deeper one, or that is come back to.
        val shade by this.transition.animateFloat({ tween(PUSH_MS, easing = PushEasing) }, label = "shade") { at ->
            if (at == (if (goesDeeper) EnterExitState.PostExit else EnterExitState.PreEnter)) (if (dark) 0.5f else 0.24f) else 0f
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .drawWithContent {
                    drawContent()
                    if (shade > 0f) drawRect(Color.Black, alpha = shade)
                }
                // One picture under the shade, so that a frame of the movement draws nothing of the page again.
                .graphicsLayer(),
        ) { page(shown) }
    }
}

/** How much of the way back a whole Back gesture takes the page before it is let go. */
private const val BACK_REACH = 0.3f

/** When in the movement a page is [way] of its way: a finger moves the page, and not the clock its easing runs by. */
internal fun timeOf(way: Float): Float {
    var early = 0f
    var late = 1f
    repeat(16) {
        val middle = (early + late) / 2f
        if (PushEasing.transform(middle) < way) early = middle else late = middle
    }
    return (early + late) / 2f
}
