// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.slideInVertically
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Material's snackbar with the corners the rest of Sheaf has. It bounces up from the foot of the screen, one that
 * follows another takes its place, and a flick to either side sends it off.
 */
@Composable
fun SheafSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val shown = state.currentSnackbarData
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(shown) {
        val data = shown ?: return@LaunchedEffect
        val action = data.visuals.actionLabel != null
        val time = when (data.visuals.duration) {
            SnackbarDuration.Short -> 4_000L
            SnackbarDuration.Long -> 10_000L
            SnackbarDuration.Indefinite -> return@LaunchedEffect
        }
        delay(accessibility?.calculateRecommendedTimeoutMillis(time, containsIcons = true, containsText = true, containsControls = action) ?: time)
        data.dismiss()
    }
    AnimatedContent(
        shown,
        modifier,
        transitionSpec = {
            ContentTransform(
                targetContentEnter = slideInVertically(spring<IntOffset>(dampingRatio = 0.68f, stiffness = 420f)) { it } +
                    fadeIn(tween(140)) + scaleIn(spring(dampingRatio = 0.68f, stiffness = 420f), initialScale = 0.9f, transformOrigin = Foot),
                initialContentExit = fadeOut(tween(150)) + scaleOut(tween(180), targetScale = 0.92f, transformOrigin = Foot),
                sizeTransform = null,
            )
        },
        contentAlignment = Alignment.BottomCenter,
        label = "snackbar",
    ) { data -> if (data != null) FlickedAway(data) { Snackbar(data, shape = MaterialTheme.shapes.large) } }
}

private val Foot = TransformOrigin(0.5f, 1f)

/** Lets a finger push [content] off to either side, which dismisses [data]. */
@Composable
private fun FlickedAway(data: SnackbarData, content: @Composable () -> Unit) {
    val x = remember(data) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val width = remember { floatArrayOf(1f) }
    Box(
        Modifier
            .semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss {
                    data.dismiss()
                    true
                }
            }
            .draggable(
                rememberDraggableState { by -> scope.launch { x.snapTo(x.value + by) } },
                Orientation.Horizontal,
                onDragStopped = { velocity ->
                    val gone = abs(x.value) > width[0] * 0.3f || (abs(velocity) > FLICK && sign(velocity) == sign(x.value))
                    if (gone) {
                        x.animateTo(sign(x.value) * width[0] * 1.1f, spring(stiffness = 700f), initialVelocity = velocity)
                        data.dismiss()
                    } else {
                        x.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 500f), initialVelocity = velocity)
                    }
                },
            )
            .graphicsLayer {
                width[0] = size.width.coerceAtLeast(1f)
                translationX = x.value
                alpha = 1f - (abs(x.value) / width[0]).coerceIn(0f, 1f) * 0.8f
            },
    ) { content() }
}

/** The speed, in pixels a second, from which a short push is a flick. */
private const val FLICK = 900f
