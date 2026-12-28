// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlignHorizontalCenter
import androidx.compose.material.icons.rounded.AlignHorizontalLeft
import androidx.compose.material.icons.rounded.AlignHorizontalRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.keepsPinch
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.drop
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.step
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.PictureSide
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The picture that is being given another size or another side, and what it is given meanwhile: the page is laid out by that at
 * every step, and the note is told once the finger lifts.
 */
@Stable
internal class PictureSizing(private val controller: EditorController) {
    /** The picture with handles at its corners and the bar under it. */
    var id by mutableStateOf<BlockId?>(null)
        private set
    private var live by mutableStateOf<Pair<BlockId, BlockKind.Image>?>(null)

    /** The picture that goes sideways under a finger. */
    var sliding by mutableStateOf<BlockId?>(null)
        private set

    /** Shows the handles on [block], which is [width] hundredths of the page wide now and stands alone from here on. */
    fun begin(block: Block, width: Int) {
        val kind = block.kind as? BlockKind.Image ?: return
        id = block.id
        live = block.id to if (kind.width > 0) kind else kind.copy(width = width.coerceIn(BlockKind.Image.WIDTHS))
    }

    fun show(block: BlockId, kind: BlockKind.Image) {
        live = block to kind
    }

    /** The same while it is drawn across the page. */
    fun slide(block: BlockId, kind: BlockKind.Image) {
        sliding = block
        show(block, kind)
    }

    /** It is where it was: the finger went on to do something else with it. */
    fun drop() {
        sliding = null
        if (id == null) live = null
    }

    fun rest() {
        sliding = null
    }

    /** Lets the note keep what is shown. */
    fun keep() {
        val (block, kind) = live ?: return
        controller.placePicture(block, kind.width, kind.side)
        if (id != block) live = null
    }

    fun end() {
        id = null
        live = null
    }

    /** What decides the page's rows. */
    val shown: Any? get() = live

    fun over(block: Block): Block = live?.takeIf { it.first == block.id && block.kind is BlockKind.Image }?.let { block.copy(kind = it.second) } ?: block

    fun over(blocks: List<Block>): List<Block> = if (live == null) blocks else blocks.map(::over)
}

/** The widths a picture likes to stop at, in hundredths of the page. */
internal val PictureStops = listOf(25, 33, 50, 67, 75, 100)

/** The width nearest to [wanted] that a picture may have: a stop when it is close to one. */
internal fun pictureWidth(wanted: Float): Int {
    val stop = PictureStops.minBy { abs(it - wanted) }
    return if (abs(stop - wanted) <= 2f) stop else wanted.roundToInt().coerceIn(BlockKind.Image.WIDTHS)
}

/** Where a picture stands that was drawn to [wanted] hundredths of its room: at a side or in the middle when it is close to that. */
internal fun pictureSide(wanted: Float): PictureSide {
    val stop = listOf(0, 50, 100).minBy { abs(it - wanted) }
    return PictureSide(if (abs(stop - wanted) <= 6f) stop else wanted.roundToInt().coerceIn(0, 100))
}

/**
 * A picture going sideways with a finger, that was [from] and [width] pixels wide on a page of [page] pixels when it was taken.
 * One that fills the page has nowhere to go, so it is made smaller on its way, and fills it again when it is brought back.
 */
internal class PictureSlide(private val block: BlockId, private val from: BlockKind.Image, width: Int, page: Float, private val sizing: PictureSizing, private val haptics: HapticFeedback) {
    private val fills = width > page * .8f
    private val room = maxOf(1f, if (fills) page * (1 - ASIDE / 100f) else page * .94f - width)
    private var side = from.side

    /** The finger is [moved] pixels from where it took the picture. */
    fun by(moved: Float) {
        val next = pictureSide(from.side.at + moved / room * 100)
        if (next != side && next.at in listOf(0, 50, 100)) haptics.step()
        side = next
        sizing.slide(block, if (fills && next != from.side) from.copy(width = ASIDE, side = next) else from.copy(side = next))
    }

    private companion object {
        /** How wide a picture is, in hundredths of the page, that filled it and was drawn aside. */
        const val ASIDE = 60
    }
}

/** Shows [kind] at [wanted] hundredths of the page, felt as it comes to a stop. */
private fun PictureSizing.resize(block: BlockId, kind: BlockKind.Image, wanted: Float, haptics: HapticFeedback) {
    val width = pictureWidth(wanted)
    if (width == kind.width) return
    show(block, kind.copy(width = width))
    if (width in PictureStops) haptics.step()
}

/** The handles at the lower corners of a picture that is being resized, and a line around it. */
@Composable
internal fun BoxScope.SizeHandles(block: Block, kind: BlockKind.Image, part: Int, room: Float, sizing: PictureSizing) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val now by rememberUpdatedState(kind)
    Box(Modifier.matchParentSize().border(2.dp, scheme.primary, RoundedCornerShape(16.dp)))
    for (left in listOf(true, false)) {
        Box(
            Modifier
                .align(if (left) AbsoluteAlignment.BottomLeft else AbsoluteAlignment.BottomRight)
                .size(48.dp)
                .graphicsLayer {
                    translationX = (if (left) -1 else 1) * 16.dp.toPx()
                    translationY = 16.dp.toPx()
                }
                .pointerInput(block.id, room) {
                    var width = 0f
                    detectDragGestures(
                        onDragStart = { width = now.width.toFloat() },
                        onDragEnd = {
                            haptics.drop()
                            sizing.keep()
                        },
                        onDragCancel = { sizing.keep() },
                    ) { change, by ->
                        change.consume()
                        // It grows to both sides at once, as much to each as it has room there, so the edge stays under the finger.
                        val share = if (left) now.side.share else 1 - now.side.share
                        width += (if (left) -by.x else by.x) / density / room * 100 / (if (share < .25f) 1f else share)
                        sizing.resize(block.id, now, width, haptics)
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(20.dp).background(scheme.surface, CircleShape).padding(3.dp).background(scheme.primary, CircleShape)) }
    }
    Box(Modifier.align(Alignment.TopCenter).padding(8.dp).background(Color.Black.copy(alpha = .55f), CircleShape).padding(horizontal = 12.dp, vertical = 4.dp)) {
        Text(SheafTheme.strings.percent(part), color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

/** Two fingers on a picture make it larger or smaller, as they do anywhere else. */
@Composable
internal fun Modifier.pinchesSize(block: Block, kind: BlockKind.Image, shownWidth: Int, sizing: PictureSizing): Modifier {
    val haptics = LocalHapticFeedback.current
    val now by rememberUpdatedState(kind)
    val shown by rememberUpdatedState(shownWidth)
    // On the note itself two fingers may lead to the map.
    return keepsPinch().pointerInput(block.id) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var apart = 0f
            var from = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.filter { it.pressed }
                if (fingers.isEmpty()) break
                if (fingers.size < 2) {
                    if (apart > 0f) event.changes.forEach { it.consume() }
                    continue
                }
                val span = (fingers[0].position - fingers[1].position).getDistance()
                if (apart == 0f) {
                    apart = span.coerceAtLeast(1f)
                    from = shown.toFloat()
                } else {
                    val base = if (now.width > 0) now else now.copy(width = shown)
                    sizing.resize(block.id, base, from * span / apart, haptics)
                }
                event.changes.forEach { it.consume() }
            }
            if (apart > 0f) sizing.keep()
        }
    }
}

/** Where a picture stands and how wide it is, each a tap away. */
@Composable
internal fun SizeBar(block: Block, kind: BlockKind.Image, sizing: PictureSizing, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val scheme = MaterialTheme.colorScheme
    fun choose(new: BlockKind.Image) {
        sizing.show(block.id, new)
        sizing.keep()
    }
    val choice = @Composable { label: String, on: Boolean, run: () -> Unit, content: @Composable () -> Unit ->
        Box(
            Modifier
                .squish()
                .heightIn(min = 44.dp)
                .widthIn(min = 38.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(if (on) scheme.secondaryContainer else Color.Transparent)
                .selectable(on, onClick = run)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { content() }
    }
    EditorBackHandler(enabled = true, onBack = sizing::end)
    // It opens under the picture, so it may be past the foot of the page.
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(view) {
        withFrameNanos { }
        view.bringIntoView()
    }
    Surface(modifier.bringIntoViewRequester(view).keepsTextFocus(), shape = MaterialTheme.shapes.large, color = SheafTheme.extras.paperFloat, shadowElevation = 3.dp) {
        // The sides are the page's own, whichever way the note reads.
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun ink(on: Boolean) = if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant
            for ((side, label, icon) in listOf(
                Triple(PictureSide.Left, strings.pictureLeft, Icons.Rounded.AlignHorizontalLeft),
                Triple(PictureSide.Center, strings.pictureCenter, Icons.Rounded.AlignHorizontalCenter),
                Triple(PictureSide.Right, strings.pictureRight, Icons.Rounded.AlignHorizontalRight),
            ).let { if (LocalLayoutDirection.current == LayoutDirection.Rtl) it.reversed() else it }) {
                val on = kind.side == side
                choice(label, on, { choose(kind.copy(side = side)) }) { Icon(icon, contentDescription = null, tint = ink(on), modifier = Modifier.size(20.dp)) }
            }
            VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
            for (width in listOf(33, 50, 100)) {
                val on = kind.width == width
                choice(strings.pictureWidth(width), on, { choose(kind.copy(width = width)) }) {
                    Text(strings.percent(width), style = MaterialTheme.typography.labelMedium, color = ink(on), maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
            choice(strings.done, false, sizing::end) { Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp)) }
        }
    }
}
