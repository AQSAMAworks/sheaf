// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownloadDone
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.slideInVertically
import app.sheaf.core.designsystem.motion.slideOutVertically
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What a notice is about, which gives it its picture. */
enum class NoticeKind { Done, Saved, Moved, Ordered, Trashed, Restored, Pinned, Copied, Locked, Reminder, Problem }

/** A word on what just happened: [message], and under it, smaller, a [detail] such as where a file went. */
class Notice(
    override val message: String,
    val kind: NoticeKind = NoticeKind.Done,
    val detail: String? = null,
    override val actionLabel: String? = null,
    override val duration: SnackbarDuration = SnackbarDuration.Short,
    override val withDismissAction: Boolean = false,
) : SnackbarVisuals {
    /** Whether it left because something newer was to be said, not because someone was done with it. */
    internal var madeWay = false
}

/**
 * Says what just happened, at once: what was said before makes room, since a notice read long after its moment only confuses.
 * One that stays until it has an answer ([keepSaying]) comes back after it. Returns whether [action] was pressed.
 */
suspend fun SnackbarHostState.say(message: String, kind: NoticeKind = NoticeKind.Done, action: String? = null, detail: String? = null, duration: SnackbarDuration = SnackbarDuration.Short): Boolean {
    currentSnackbarData?.let {
        (it.visuals as? Notice)?.madeWay = true
        it.dismiss()
    }
    return showSnackbar(Notice(message, kind, detail, action, duration)) == SnackbarResult.ActionPerformed
}

/** Says something that stays until it is answered: a word on something else goes first, and then this is there again. Returns whether [action] was pressed. */
suspend fun SnackbarHostState.keepSaying(message: String, kind: NoticeKind, action: String): Boolean {
    while (true) {
        val notice = Notice(message, kind, actionLabel = action, duration = SnackbarDuration.Indefinite, withDismissAction = true)
        if (showSnackbar(notice) == SnackbarResult.ActionPerformed) return true
        if (!notice.madeWay) return false
        do {
            delay(QUIET)
            snapshotFlow { currentSnackbarData }.first { it == null }
            delay(QUIET)
        } while (currentSnackbarData != null)
    }
}

/** How long nothing else is said before a notice that made way comes back. */
private const val QUIET = 300L

private val NoticeKind.icon: ImageVector
    get() = when (this) {
        NoticeKind.Done -> Icons.Rounded.Check
        NoticeKind.Saved -> Icons.Rounded.FileDownloadDone
        NoticeKind.Moved -> Icons.Rounded.Folder
        NoticeKind.Ordered -> Icons.Rounded.SwapVert
        NoticeKind.Trashed -> Icons.Rounded.Delete
        NoticeKind.Restored -> Icons.Rounded.RestoreFromTrash
        NoticeKind.Pinned -> Icons.Rounded.PushPin
        NoticeKind.Copied -> Icons.Rounded.ContentCopy
        NoticeKind.Locked -> Icons.Rounded.Lock
        NoticeKind.Reminder -> Icons.Rounded.NotificationsActive
        NoticeKind.Problem -> Icons.Rounded.PriorityHigh
    }

/**
 * Where notices show: a small piece of the same surface as the dock and the toolbars, no wider than its words. It rises a
 * little from the foot of the page and sinks back into it, the next takes its place, and a flick down or to a side sends it
 * off. While it offers to undo, the ring round its picture empties with the time left; a finger on it stops the clock.
 */
@Composable
fun SheafSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val shown = state.currentSnackbarData
    val accessibility = LocalAccessibilityManager.current
    val left = remember(shown) { mutableFloatStateOf(1f) }
    val held = remember(shown) { booleanArrayOf(false) }
    LaunchedEffect(shown) {
        val data = shown ?: return@LaunchedEffect
        val action = data.visuals.actionLabel != null
        val time = when (data.visuals.duration) {
            SnackbarDuration.Short -> if (action) 5_000L else 2_800L
            SnackbarDuration.Long -> 9_000L
            SnackbarDuration.Indefinite -> return@LaunchedEffect
        }
        val all = accessibility?.calculateRecommendedTimeoutMillis(time, containsIcons = true, containsText = true, containsControls = action) ?: time
        var gone = 0L
        while (gone < all) {
            delay(TICK)
            if (!held[0]) gone += TICK
            left.floatValue = 1f - gone.toFloat() / all
        }
        data.dismiss()
    }
    AnimatedContent(
        shown,
        modifier,
        transitionSpec = {
            // One after another only changes its words; the first rises, the last sinks.
            val follows = initialState != null && targetState != null
            ContentTransform(
                targetContentEnter = if (follows) {
                    fadeIn(tween(160, delayMillis = 60)) + scaleIn(spring(dampingRatio = .8f, stiffness = 500f), initialScale = .94f, transformOrigin = Foot)
                } else {
                    slideInVertically(spring<IntOffset>(dampingRatio = .82f, stiffness = 420f)) { it * 2 / 3 } + fadeIn(tween(160)) + scaleIn(spring(dampingRatio = .82f, stiffness = 420f), initialScale = .92f, transformOrigin = Foot)
                },
                initialContentExit = if (follows) fadeOut(tween(90)) else fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 3 } + scaleOut(tween(200), targetScale = .94f, transformOrigin = Foot),
                sizeTransform = null,
            )
        },
        contentAlignment = Alignment.BottomCenter,
        label = "notice",
    ) { data -> if (data != null) FlickedAway(data, held) { NoticeCard(data, left) } }
}

private val Foot = TransformOrigin(0.5f, 1f)

/** How often the time left is looked at. */
private const val TICK = 50L

@Composable
private fun NoticeCard(data: SnackbarData, left: MutableFloatState) {
    val visuals = data.visuals
    val notice = visuals as? Notice
    val kind = notice?.kind ?: NoticeKind.Done
    val colors = MaterialTheme.colorScheme
    val problem = kind == NoticeKind.Problem
    val accent = if (problem) colors.error else colors.primary
    val action = visuals.actionLabel
    val timed = action != null && visuals.duration != SnackbarDuration.Indefinite
    GlassSurface(RoundedCornerShape(26.dp), colors.surfaceContainerHighest, Modifier.padding(horizontal = 16.dp, vertical = 10.dp).widthIn(max = 480.dp), elevation = 6.dp) {
        Row(Modifier.heightIn(min = 52.dp).padding(start = 10.dp, end = if (action != null || visuals.withDismissAction) 6.dp else 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(32.dp).drawBehind {
                    drawCircle(accent.copy(alpha = .14f))
                    if (!timed) return@drawBehind
                    val wide = 2.dp.toPx()
                    drawArc(accent, -90f, 360f * left.floatValue, useCenter = false, topLeft = Offset(wide / 2, wide / 2), size = Size(size.width - wide, size.height - wide), style = Stroke(wide, cap = StrokeCap.Round))
                },
                contentAlignment = Alignment.Center,
            ) { Icon(kind.icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp)) }
            Column(Modifier.weight(1f, fill = false).padding(vertical = 8.dp)) {
                Text(visuals.message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface, maxLines = if (notice?.detail != null) 1 else 3, overflow = TextOverflow.Ellipsis)
                notice?.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (action != null) TextButton(onClick = { data.performAction() }) { Text(action, style = MaterialTheme.typography.labelLarge, color = colors.primary, maxLines = 1) }
            if (visuals.withDismissAction) IconButton(onClick = { data.dismiss() }) { Icon(Icons.Rounded.Close, contentDescription = SheafTheme.strings.close, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
        }
    }
}

/** Lets a finger push [content] down or off to either side, which dismisses [data]; [held] says one is on it. */
@Composable
private fun FlickedAway(data: SnackbarData, held: BooleanArray, content: @Composable () -> Unit) {
    val at = remember(data) { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val size = remember { floatArrayOf(1f, 1f) }
    Box(
        Modifier
            .semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss {
                    data.dismiss()
                    true
                }
            }
            .pointerInput(data) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    held[0] = true
                    try {
                        // Wherever it has gone meanwhile, and whatever it has set off.
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        held[0] = false
                    }
                }
            }
            .pointerInput(data) {
                val speed = VelocityTracker()
                detectDragGestures(
                    onDragStart = { speed.resetTracking() },
                    onDragCancel = {
                        scope.launch { at.animateTo(Offset.Zero, spring(dampingRatio = .7f, stiffness = 500f)) }
                    },
                    onDragEnd = {
                        val v = speed.calculateVelocity()
                        val now = at.value
                        val aside = abs(now.x) > size[0] * .3f || (abs(v.x) > FLICK && sign(v.x) == sign(now.x))
                        val down = now.y > size[1] * .45f || (v.y > FLICK && now.y > 0)
                        scope.launch {
                            when {
                                aside -> at.animateTo(Offset(sign(now.x) * size[0] * 1.1f, now.y), spring(stiffness = 700f), Offset(v.x, 0f))
                                down -> at.animateTo(Offset(now.x, size[1] * 1.4f), spring(stiffness = 700f), Offset(0f, v.y))
                                else -> at.animateTo(Offset.Zero, spring(dampingRatio = .7f, stiffness = 500f))
                            }
                            if (aside || down) data.dismiss()
                        }
                    },
                ) { change, by ->
                    speed.addPointerInputChange(change)
                    change.consume()
                    val next = at.value + by
                    // Up it hardly gives: nothing is there.
                    scope.launch { at.snapTo(if (next.y < 0) Offset(next.x, next.y * .4f) else next) }
                }
            }
            .graphicsLayer {
                size[0] = this.size.width.coerceAtLeast(1f)
                size[1] = this.size.height.coerceAtLeast(1f)
                translationX = at.value.x
                translationY = at.value.y
                alpha = 1f - maxOf(abs(at.value.x) / size[0], at.value.y / size[1]).coerceIn(0f, 1f) * .8f
            },
    ) { content() }
}

/** The speed, in pixels a second, from which a short push is a flick. */
private const val FLICK = 900f
