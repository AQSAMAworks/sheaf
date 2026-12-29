// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far a row must travel, as a share of its width, before letting go acts. */
private const val SWIPE_THRESHOLD = 0.35f

/** Past the threshold the row follows the finger by this much only: it has gone far enough, and it says so. */
private const val PAST_THRESHOLD = 0.45f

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
    // How far past home the row springs, drawn without uncovering anything.
    var bump by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    // What the row draws from is read as it is drawn, so a swipe composes only where something appears or changes side.
    val progress = { if (width == 0) 0f else (offset / width).coerceIn(-1f, 1f) }
    val side by remember { derivedStateOf { sign(offset).toInt() } }
    val armed by remember { derivedStateOf { abs(progress()) >= SWIPE_THRESHOLD } }
    if (preview != null) LaunchedEffect(preview, width) { if (width > 0) offset = preview * width }

    /** Moves the row to [to] by itself, then does [then]. A finger that takes the row again ends it. */
    fun settle(to: Float, spec: AnimationSpec<Float>, then: () -> Unit = {}) {
        settling?.cancel()
        settling = scope.launch {
            val from = offset
            animate(from, to, animationSpec = spec) { value, _ ->
                // A row that springs back goes no further than home: past it, the other side's action would show for a
                // moment, and a pinned note would flash the red of the trash. What is left of the spring is in [bump].
                val overshot = to == 0f && from * value < 0f
                offset = if (overshot) 0f else value
                bump = if (overshot) value else 0f
            }
            offset = to
            bump = 0f
            then()
        }
    }

    // The row moves within the event that moved the finger. Were a step only asked for here and done later, the last one
    // could come after the row had begun to go back, end that, and leave the row standing open.
    val drag = rememberDraggableState { delta ->
        settling?.cancel()
        // The row resists once letting go would act, so the finger feels the end of the way as well as the tick.
        val past = width > 0 && abs(offset) >= width * SWIPE_THRESHOLD && offset * delta > 0
        offset += if (past) delta * PAST_THRESHOLD else delta
    }
    // Notes began to be picked, say, in the middle of a swipe: nothing will let go of the row any more.
    if (side != 0 && !enabled && preview == null) LaunchedEffect(Unit) { settle(0f, spring(stiffness = Spring.StiffnessMedium)) }

    // The row slides within its own slot, so it never paints over the gutter or the pane's edge.
    Box(modifier.onSizeChanged { width = it.width }.then(if (side != 0) Modifier.clip(shape) else Modifier)) {
        // Nothing of this is there, nor waits to be, before a finger draws the row aside.
        if (side != 0) {
            LaunchedEffect(armed) { if (armed && preview == null) haptics.threshold() }
            val colors = MaterialTheme.colorScheme
            val pin = side > 0
            // Once letting go would act, the icon pops and the ground behind the row takes the full colour.
            val ready by animateFloatAsState(if (armed) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow), label = "swipe ready")
            val quiet = if (pin) colors.tertiaryContainer else colors.errorContainer
            val loud = if (pin) colors.tertiary else colors.error
            val quietInk = if (pin) colors.onTertiaryContainer else colors.onErrorContainer
            val loudInk = if (pin) colors.onTertiary else colors.onError
            val ink by animateColorAsState(if (armed) loudInk else quietInk, label = "swipe ink")
            val grow = Modifier.graphicsLayer {
                val near = (abs(progress()) / SWIPE_THRESHOLD).coerceAtMost(1f)
                scaleX = 0.7f + 0.3f * near + 0.24f * ready
                scaleY = scaleX
            }
            // The words show once the row has moved far enough to uncover all of them, never cut by its edge.
            var labelWidth by remember { mutableIntStateOf(0) }
            val room = with(LocalDensity.current) { (24 + 24 + 12 + 12).dp.toPx() }
            val uncovered by remember(room) { derivedStateOf { labelWidth > 0 && abs(offset) - room >= labelWidth } }
            val words by animateFloatAsState(if (uncovered) 1f else 0f, label = "swipe words")
            val label = Modifier.onSizeChanged { labelWidth = it.width }.graphicsLayer { alpha = words }
            Row(
                Modifier.matchParentSize().clip(shape).drawBehind { drawRect(lerp(quiet, loud, ready.coerceIn(0f, 1f))) }.padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (pin) Arrangement.Start else Arrangement.End,
            ) {
                if (pin) {
                    Icon(if (pinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin, contentDescription = null, tint = ink, modifier = grow)
                    Text(if (pinned) strings.unpin else strings.pin, color = ink, style = MaterialTheme.typography.labelLarge, softWrap = false, modifier = Modifier.padding(start = 12.dp).then(label))
                } else {
                    Text(strings.moveToTrash, color = ink, style = MaterialTheme.typography.labelLarge, softWrap = false, modifier = Modifier.padding(end = 12.dp).then(label))
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = ink, modifier = grow)
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset((offset + bump).roundToInt(), 0) }
                .draggable(
                    state = drag,
                    orientation = Orientation.Horizontal,
                    enabled = enabled,
                    // Offsets are placed relative to the reading direction, so a right-to-left drag is a positive one.
                    reverseDirection = rtl,
                    onDragStopped = {
                        val share = progress()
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
