// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.hold
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.PictureSide
import coil3.compose.AsyncImage
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a picture in the note can ask of the page around it. */
@Stable
internal class PictureTools(
    val controller: EditorController,
    val drag: BlockDrag,
    val sizing: PictureSizing,
    /** The note's box, which a drag is measured in. */
    val page: () -> LayoutCoordinates?,
    val readOnly: Boolean,
    val attachmentPath: suspend (String) -> String?,
    /** Goes up as files arrive from another device, so one that was missing is looked for again. */
    val arrived: Int,
    val open: (Block) -> Unit,
    val caption: (Block) -> Unit,
)

/** The outer corners of a group of pictures, and those between two of them. */
private val OuterCorner = 16.dp
private val InnerCorner = 4.dp

/** The side of the page a picture stands on, whichever way the note reads. */
internal val PictureSide.alignment: Alignment.Horizontal
    get() = when (this) {
        PictureSide.Left -> AbsoluteAlignment.Left
        PictureSide.Center -> Alignment.CenterHorizontally
        PictureSide.Right -> AbsoluteAlignment.Right
    }

/** One row of a group of pictures, each whole, as wide as its shape asks. The group's own corners are the round ones. */
@Composable
internal fun MosaicRow(row: PageRow, tools: PictureTools, modifier: Modifier = Modifier) {
    val gap = MosaicGap.dp
    Layout(
        content = {
            row.blocks.forEachIndexed { i, block ->
                key(block.id) {
                    fun corner(outside: Boolean) = if (outside) OuterCorner else InnerCorner
                    val first = i == 0
                    val last = i == row.blocks.lastIndex
                    val shape = RoundedCornerShape(
                        topStart = corner(row.opens && first),
                        topEnd = corner(row.opens && last),
                        bottomEnd = corner(row.closes && last),
                        bottomStart = corner(row.closes && first),
                    )
                    PictureCell(block, block.kind as BlockKind.Image, tools, shape, among = true)
                }
            }
        },
        modifier = modifier.fillMaxWidth().padding(top = if (row.opens) PictureMargin.dp else gap, bottom = if (row.closes) PictureMargin.dp else 0.dp),
    ) { cells, constraints ->
        val between = gap.roundToPx()
        val free = constraints.maxWidth - between * (cells.size - 1)
        val shapes = row.aspects.sum()
        val height = (free / shapes).roundToInt()
        var at = 0
        var share = 0f
        val placed = cells.mapIndexed { i, cell ->
            // The last takes what rounding left, so the row always ends at the margin.
            share += row.aspects[i]
            val end = if (i == cells.lastIndex) free else (free * share / shapes).roundToInt()
            val width = end - at
            at = end
            cell.measure(Constraints.fixed(width, height))
        }
        layout(constraints.maxWidth, height) {
            var x = 0
            for (cell in placed) {
                cell.placeRelative(x, 0)
                x += cell.width + between
            }
        }
    }
}

/**
 * A picture on its own, whole and in its own shape, as large as [loneSize] makes it and on the side it was put, with its
 * caption under it. Two fingers change its size, and so do its handles while [PictureSizing] has it.
 */
@Composable
internal fun PictureRow(block: Block, kind: BlockKind.Image, aspect: Float?, tools: PictureTools, modifier: Modifier = Modifier) {
    val sizing = tools.sizing.id == block.id
    Column(modifier.fillMaxWidth().padding(vertical = PictureMargin.dp), horizontalAlignment = kind.side.alignment) {
        BoxWithConstraints {
            val room = maxWidth.value
            val (width, height) = loneSize(kind, aspect, room)
            val part = (width / room * 100).roundToInt()
            Box(if (tools.readOnly) Modifier else Modifier.pinchesSize(block, kind, part, tools.sizing)) {
                PictureCell(block, kind, tools, RoundedCornerShape(OuterCorner), among = false, Modifier.size(width.dp, height.dp), part)
                if (sizing) SizeHandles(block, kind, room, tools.sizing)
            }
        }
        if (sizing) SizeBar(block, kind, tools.sizing, Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp, bottom = 4.dp))
        if (block.text.isNotBlank()) {
            Text(
                block.text,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = directionOf(block.text) ?: MaterialTheme.typography.bodySmall.textDirection),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(MaterialTheme.shapes.small)
                    .then(if (tools.readOnly) Modifier else Modifier.clickable(onClickLabel = SheafTheme.strings.editCaption) { tools.caption(block) })
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .widthIn(max = 480.dp),
            )
        }
    }
}

/**
 * One picture. A tap opens it. Held, it lifts: let go there and its menu opens, carried it goes elsewhere in the note, in
 * among other pictures too. A mouse carries it at once and has the menu on its right button.
 */
@Composable
private fun PictureCell(block: Block, kind: BlockKind.Image, tools: PictureTools, shape: Shape, among: Boolean, modifier: Modifier = Modifier, part: Int = 50) {
    val strings = SheafTheme.strings
    // Null while looking; an empty path when this device doesn't have the file (it hasn't synced yet).
    val path by produceState<String?>(null, kind.attachment, tools.arrived) { value = tools.attachmentPath(kind.attachment).orEmpty() }
    var menu by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    val scale by animateFloatAsState(if (held || menu) .97f else 1f, motion.fastSpatialSpec())
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val carried = tools.drag.id == block.id
    Box(
        modifier
            .onPlaced { tools.drag.cells[block.id] = it }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (carried && among) .35f else 1f
            }
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .hoverable(hover)
            .clickable(role = Role.Image, onClickLabel = strings.openPicture) { if (tools.sizing.id == block.id) tools.sizing.end() else tools.open(block) }
            .then(if (tools.readOnly) Modifier else Modifier.carried(block, tools, onHeld = { held = it }, onMenu = { menu = true }))
            .semantics {
                contentDescription = block.text.ifBlank { strings.picture }
                if (!tools.readOnly) onLongClick(strings.blockActions) { menu = true; true }
            },
        contentAlignment = Alignment.Center,
    ) {
        val file = path
        when {
            !file.isNullOrEmpty() -> AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            file != null -> Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!among) {
                    Text(
                        strings.pictureMissing,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        // Among others there is no room under a picture for its words, so they lie along its foot.
        if (among && block.text.isNotBlank()) {
            Text(
                block.text,
                style = MaterialTheme.typography.labelMedium.copy(textDirection = directionOf(block.text) ?: MaterialTheme.typography.labelMedium.textDirection),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .62f))))
                    .padding(start = 10.dp, end = 10.dp, top = 20.dp, bottom = 8.dp),
            )
        }
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
            if (hovered && !tools.readOnly && !carried) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f)).clickable(role = Role.Button, onClickLabel = strings.blockActions) { menu = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            BlockMenu(tools.controller, block, expanded = menu, among = among, onCaption = { tools.caption(block) }, onSize = { tools.sizing.begin(block, part) }) { menu = false }
        }
    }
}

/** Lifts the picture under a held finger, or under a mouse that sets off with it. */
@Composable
private fun Modifier.carried(block: Block, tools: PictureTools, onHeld: (Boolean) -> Unit, onMenu: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val pinnable = LocalPinnableContainer.current
    val now by rememberUpdatedState(tools)
    return pointerInput(block.id) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val mouse = down.type == PointerType.Mouse
            if (mouse && currentEvent.buttons.isSecondaryPressed) {
                down.consume()
                return@awaitEachGesture onMenu()
            }
            if (!mouse) {
                awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                haptics.hold()
                onHeld(true)
            }
            val drag = now.drag
            fun follow(at: Offset) {
                val cell = drag.cells[block.id]?.takeIf { it.isAttached } ?: return
                val page = now.page()?.takeIf { it.isAttached } ?: return
                val point = page.localPositionOf(cell, at)
                // Several things selected together go between lines, not beside a picture.
                drag.pointerX = if (drag.group.isEmpty()) point.x else -1f
                drag.pointerY = point.y
            }
            // A lifted finger that has not moved wants the menu; one that has is carrying the picture.
            val slop = if (mouse) 4.dp.toPx() else viewConfiguration.touchSlop
            var pin: PinnableContainer.PinnedHandle? = null
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (drag.id == null) {
                        if (!change.pressed) {
                            if (!mouse) {
                                change.consume()
                                onMenu()
                            }
                            break
                        }
                        if (!mouse) change.consume()
                        if ((change.position - down.position).getDistance() < slop) continue
                        pin = pinnable?.pin()
                        drag.group = now.controller.range.lines()?.blocks?.map { it.id }?.takeIf { it.size > 1 && block.id in it }.orEmpty()
                        follow(change.position)
                        drag.scrolled = 0f
                        drag.id = block.id
                        haptics.threshold()
                    }
                    change.consume()
                    if (!change.pressed) {
                        drag.drop(now.controller, haptics)
                        break
                    }
                    follow(change.position)
                }
            } finally {
                if (drag.id == block.id) drag.reset()
                pin?.release()
                onHeld(false)
            }
        }
    }
}

/**
 * Each picture's shape, width over height, by attachment; one whose file isn't here, or hasn't been looked at yet, is
 * left out. Only a file's first bytes are read for it, and what is known is kept while the app runs, so a note opened
 * again is laid out right from its first frame.
 */
@Composable
internal fun rememberAspects(blocks: List<Block>, attachmentPath: suspend (String) -> String?, arrived: Int): Map<String, Float> {
    val wanted = remember(blocks) { blocks.mapNotNullTo(LinkedHashSet()) { (it.kind as? BlockKind.Image)?.attachment } }
    return rememberShapes(wanted, attachmentPath, arrived)
}

/** The same for the pictures [wanted] by their attachments. */
@Composable
internal fun rememberShapes(wanted: Collection<String>, attachmentPath: suspend (String) -> String?, arrived: Int): Map<String, Float> {
    LaunchedEffect(wanted, arrived) {
        val missing = wanted.filter { it !in KnownAspects }
        if (missing.isEmpty()) return@LaunchedEffect
        val found = withContext(Dispatchers.Default) {
            missing.mapNotNull { hash -> attachmentPath(hash)?.let(::pictureSize)?.let { hash to it.width.toFloat() / it.height } }
        }
        // All at once, so the page settles in one step.
        Snapshot.withMutableSnapshot { KnownAspects.putAll(found) }
    }
    // A map of its own for this note, so the page is laid out again only when one of its own pictures becomes known.
    return remember(wanted) { derivedStateOf { wanted.mapNotNull { hash -> KnownAspects[hash]?.let { hash to it } }.toMap() } }.value
}

private val KnownAspects = mutableStateMapOf<String, Float>()

/** A picture in little, whole, as high as [modifier] makes it. */
@Composable
internal fun SmallPicture(kind: BlockKind.Image, tools: PictureTools, modifier: Modifier) {
    val path by produceState<String?>(null, kind.attachment) { value = tools.attachmentPath(kind.attachment) }
    AsyncImage(model = path, contentDescription = null, contentScale = ContentScale.FillHeight, modifier = modifier)
}

/** The picture being carried, small under the finger, while its place in the note waits faded. */
@Composable
internal fun CarriedPicture(kind: BlockKind.Image, tools: PictureTools) {
    val path by produceState<String?>(null, kind.attachment) { value = tools.attachmentPath(kind.attachment) }
    val side = 88.dp
    Surface(
        shape = RoundedCornerShape(OuterCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
        modifier = Modifier.absoluteOffset { IntOffset((tools.drag.pointerX - side.toPx() / 2).roundToInt(), (tools.drag.pointerY - side.toPx() - 12.dp.toPx()).roundToInt()) }.size(side),
    ) { AsyncImage(model = path, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
}
