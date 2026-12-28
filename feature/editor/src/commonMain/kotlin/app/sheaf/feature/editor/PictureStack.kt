// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.step
import app.sheaf.core.model.BlockKind
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** How many cards show under the one on top. */
private const val UNDER = 2

/** How far a card has been turned over, from its place on top (0) to under the others (1), before it goes on by itself. */
private const val TURNS_AT = .22f

/**
 * Pictures on top of each other like cards. Drawn off to the side where reading begins, the one on top goes under the others;
 * drawn the other way, the one before comes back on top. The two small arrows under them do the same.
 */
@Composable
internal fun PictureStack(row: PageRow, tools: PictureTools, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val blocks = row.blocks
    val count = blocks.size
    val top = (tools.tops[row.head.id] ?: 0).mod(count)
    // Above 0 the card on top is on its way off, below 0 the one before it is on its way back.
    val turn = remember(row.head.id) { Animatable(0f) }
    // Cards leave to the left in a page that reads from the left.
    val out = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    val now by rememberUpdatedState(top)
    fun go(to: Int, haptics: HapticFeedback) = scope.launch {
        turn.animateTo(to.toFloat(), spring(dampingRatio = .9f, stiffness = 380f))
        if (to == 0) return@launch
        tools.tops[row.head.id] = (now + to).mod(count)
        turn.snapTo(0f)
        haptics.step()
    }
    BoxWithConstraints(modifier.fillMaxWidth().padding(vertical = PictureMargin.dp)) {
        val room = maxWidth.value
        val sizes = row.aspects.map { cardSize(it, room) }
        val exit = room * 1.05f * density
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height((sizes.maxOf { it.second } + 40).dp)
                    .draggable(
                        rememberDraggableState { by -> scope.launch { turn.snapTo((turn.value + by * out / exit).coerceIn(-1f, 1f)) } },
                        Orientation.Horizontal,
                        onDragStopped = { speed ->
                            val pace = speed * out / exit
                            val at = turn.value
                            go(if (abs(at + pace * .15f) < TURNS_AT || at * pace < -.4f) 0 else if (at > 0) 1 else -1, haptics)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                // The one before, for as long as it is on its way back; the others lie as they follow each other.
                val back = turn.value < 0f
                val before = (top - 1).mod(count)
                blocks.forEachIndexed { i, block ->
                    val under = (i - top).mod(count)
                    val returning = back && i == before
                    // One more than shows, which appears as the one on top leaves.
                    if (!returning && under > UNDER + 1) return@forEachIndexed
                    key(block.id) {
                        PictureCell(
                            block, block.kind as BlockKind.Image, tools, RoundedCornerShape(OuterCorner), among = true,
                            Modifier
                                .zIndex(if (returning) 1f else -under.toFloat())
                                .graphicsLayer {
                                    val p = turn.value
                                    if (returning || under == 0 && p > 0f) {
                                        val away = if (returning) 1f + p else p
                                        translationX = out * away * exit
                                        rotationZ = out * away * 9f
                                        return@graphicsLayer
                                    }
                                    val depth = (under - p).coerceAtLeast(0f)
                                    scaleX = 1f - .03f * depth
                                    scaleY = scaleX
                                    // The ones under it lie a little askew, each its own way, as things put down by hand do.
                                    rotationZ = depth.coerceAtMost(1f) * (if (i % 2 == 0) 4.4f else -3.8f) * (1f + .3f * (depth - 1f).coerceAtLeast(0f))
                                    translationX = depth.coerceAtMost(1.5f) * (if (i % 2 == 0) 7 else -7).dp.toPx()
                                    translationY = depth * 6.dp.toPx()
                                    alpha = (UNDER + 1f - depth).coerceIn(0f, 1f)
                                }
                                .size(sizes[i].first.dp, sizes[i].second.dp),
                            mark = if (under == 0 && !back) MarkPlace.On else MarkPlace.None,
                            inked = true,
                        )
                    }
                }
            }
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                val ink = MaterialTheme.colorScheme.onSurfaceVariant
                IconButton(onClick = { go(-1, haptics) }, Modifier.size(44.dp).keepsTextFocus()) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = strings.previousCard, tint = ink) }
                val shown = (top + turn.value.roundToInt()).mod(count) + 1
                Text(
                    strings.cardOf(shown, count),
                    style = MaterialTheme.typography.labelLarge,
                    color = ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 40.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                IconButton(onClick = { go(1, haptics) }, Modifier.size(44.dp).keepsTextFocus()) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = strings.nextCard, tint = ink) }
            }
        }
    }
}
