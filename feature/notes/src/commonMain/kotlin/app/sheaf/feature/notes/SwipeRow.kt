// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.threshold
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far a row must travel, as a share of its width, before letting go acts. */
private const val SWIPE_THRESHOLD = 0.35f

/**
 * A row that swipes: towards the end edge to pin or unpin (the row springs back), towards the start edge to move it
 * to the trash (the row slides away; the list offers Undo). The action behind the row grows into view with the
 * swipe and settles with a small spring once letting go would act, with a tick of haptics at that point. Start and
 * end follow the layout direction, so Arabic swipes the mirror way. Off while [enabled] is false (picking notes).
 *
 * [preview] holds the row part-way open, for the capture harness: positive towards pin, negative towards trash.
 */
@Composable
internal fun SwipeActionsRow(
    pinned: Boolean,
    enabled: Boolean,
    shape: Shape,
    onPin: () -> Unit,
    onTrash: () -> Unit,
    modifier: Modifier = Modifier,
    preview: Float? = null,
    content: @Composable () -> Unit,
) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var width by remember { mutableIntStateOf(0) }
    // Towards the end edge is positive, in either direction of reading.
    var offset by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val progress = if (width == 0) 0f else (offset / width).coerceIn(-1f, 1f)
    val armed = abs(progress) >= SWIPE_THRESHOLD
    LaunchedEffect(armed) { if (armed && preview == null) haptics.threshold() }
    LaunchedEffect(preview, width) { if (preview != null && width > 0) offset = preview * width }

    /** Moves the row to [to] by itself, then does [then]. A finger that takes the row again ends it. */
    fun settle(to: Float, spec: AnimationSpec<Float>, then: () -> Unit = {}) {
        settling?.cancel()
        settling = scope.launch {
            animate(offset, to, animationSpec = spec) { value, _ -> offset = value }
            then()
        }
    }
    // The row moves within the event that moved the finger. Were a step only asked for here and done later, the last one
    // could come after the row had begun to go back, end that, and leave the row standing open.
    val drag = rememberDraggableState { delta ->
        settling?.cancel()
        offset += delta
    }
    // Notes began to be picked, say, in the middle of a swipe: nothing will let go of the row any more.
    LaunchedEffect(enabled) { if (!enabled && preview == null && offset != 0f) settle(0f, spring(stiffness = Spring.StiffnessMedium)) }

    // The row slides within its own slot, so it never paints over the gutter or the pane's edge.
    Box(modifier.onSizeChanged { width = it.width }.then(if (offset != 0f) Modifier.clip(shape) else Modifier)) {
        if (offset != 0f) {
            val colors = MaterialTheme.colorScheme
            val pin = offset > 0
            val container = if (pin) colors.tertiaryContainer else colors.errorContainer
            val ink = if (pin) colors.onTertiaryContainer else colors.onErrorContainer
            // The icon swells as the swipe nears acting, then pops a little past full size once it would.
            val scale by animateFloatAsState(
                if (armed) 1.15f else 0.7f + 0.3f * (abs(progress) / SWIPE_THRESHOLD).coerceAtMost(1f),
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "swipe icon",
            )
            // The words show once the row has moved far enough to uncover all of them, never cut by its edge.
            var labelWidth by remember { mutableIntStateOf(0) }
            val uncovered = with(LocalDensity.current) { abs(offset) - (24 + 24 + 12 + 12).dp.toPx() >= labelWidth }
            val words by animateFloatAsState(if (labelWidth > 0 && uncovered) 1f else 0f, label = "swipe words")
            val label = Modifier.onSizeChanged { labelWidth = it.width }.graphicsLayer { alpha = words }
            Row(
                Modifier.matchParentSize().clip(shape).background(container).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (pin) Arrangement.Start else Arrangement.End,
            ) {
                if (pin) {
                    Icon(
                        if (pinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                    )
                    Text(if (pinned) strings.unpin else strings.pin, color = ink, style = MaterialTheme.typography.labelLarge, softWrap = false, modifier = Modifier.padding(start = 12.dp).then(label))
                } else {
                    Text(strings.moveToTrash, color = ink, style = MaterialTheme.typography.labelLarge, softWrap = false, modifier = Modifier.padding(end = 12.dp).then(label))
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = ink, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
                .draggable(
                    state = drag,
                    orientation = Orientation.Horizontal,
                    enabled = enabled,
                    // Offsets are placed relative to the reading direction, so a right-to-left drag is a positive one.
                    reverseDirection = rtl,
                    onDragStopped = {
                        val share = if (width == 0) 0f else offset / width
                        when {
                            share >= SWIPE_THRESHOLD -> {
                                haptics.confirm()
                                onPin()
                                settle(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
                            }
                            share <= -SWIPE_THRESHOLD -> {
                                haptics.confirm()
                                settle(-width.toFloat(), tween(180)) {
                                    onTrash()
                                    // Back in place for when Undo brings the note back.
                                    offset = 0f
                                }
                            }
                            else -> settle(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                        }
                    },
                ),
        ) { content() }
    }
}
