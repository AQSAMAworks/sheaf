// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.text.rememberTextMeasurer
import app.sheaf.core.designsystem.drop
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.BlockId
import kotlin.math.abs
import app.sheaf.core.model.Stroke
import app.sheaf.core.model.PictureLayout
import app.sheaf.core.model.CaptionPlace
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.fadeIn
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.squish
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
    /** Opens the picture to crop, turn and draw on it. */
    val edit: ((Block) -> Unit)? = null,
    /** Whether the quiet marks that say what can be done with a picture show: they go with the bars while someone reads on. */
    val marked: () -> Boolean = { true },
    /** Which card is on top of each stack, by its first picture. */
    val tops: MutableMap<BlockId, Int> = mutableStateMapOf(),
) {
    /**
     * Where the pictures of a [row] that carries its ink are now, from the row's [top] in the note's box: in a stack only the
     * card on top is there to be drawn on.
     */
    fun places(row: PageRow, top: Float): Map<BlockId, PicturePlace> = buildMap {
        val box = page()?.takeIf { it.isAttached } ?: return@buildMap
        val on = if (row.layout == PictureLayout.Stack && row.moves) row.blocks.getOrNull((tops[row.head.id] ?: 0).mod(row.blocks.size)) else null
        for (block in row.blocks) {
            if (on != null && block.id != on.id) continue
            val cell = drag.cells[block.id]?.takeIf { it.isAttached }?.let { box.localBoundingBoxOf(it, clipBounds = false) } ?: continue
            val (x, y, width) = wholePicture((block.kind as BlockKind.Image).attachment, cell.width, cell.height)
            put(block.id, PicturePlace(cell.left + x, cell.top - top + y, width))
        }
    }
}

/** Where the whole of a picture lies that fills a cell [width] by [height], its sides or its top and foot cut: from its left edge, its top, and how wide. */
private fun wholePicture(attachment: String, width: Float, height: Float): Triple<Float, Float, Float> {
    val shape = KnownAspects[attachment] ?: (width / height)
    val whole = maxOf(width, height * shape)
    return Triple((width - whole) / 2, (height - whole / shape) / 2, whole)
}

/** The outer corners of a group of pictures, and those between two of them. */
internal val OuterCorner = 16.dp
private val InnerCorner = 4.dp

/** Pictures that stand together, as the first of them says: in rows, in a strip that slides, or one over another as cards. */
@Composable
internal fun PictureGroup(row: PageRow, tools: PictureTools, bleed: Dp, modifier: Modifier = Modifier) = when (row.layout) {
    PictureLayout.Row -> PictureStrip(row, tools, bleed, modifier)
    PictureLayout.Stack -> PictureStack(row, tools, modifier)
    else -> MosaicRow(row, tools, modifier)
}

/** One row of a group of pictures, each whole, as wide as its shape asks. The group's own corners are the round ones. */
@Composable
private fun MosaicRow(row: PageRow, tools: PictureTools, modifier: Modifier = Modifier) {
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
                    PictureCell(block, block.kind as BlockKind.Image, tools, shape, among = true, mark = if (row.opens && last) MarkPlace.On else MarkPlace.None)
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

/** Pictures side by side, all as tall as each other: a strip that slides under a finger, out to the edges of the page ([bleed]). */
@Composable
private fun PictureStrip(row: PageRow, tools: PictureTools, bleed: Dp, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(vertical = PictureMargin.dp)) {
        val tall = stripHeight(row.aspects, maxWidth.value)
        Row(
            Modifier.reachesOut(bleed, bleed).horizontalScroll(rememberScrollState()).padding(horizontal = bleed),
            horizontalArrangement = Arrangement.spacedBy(MosaicGap.dp),
        ) {
            row.blocks.forEachIndexed { i, block ->
                key(block.id) {
                    PictureCell(block, block.kind as BlockKind.Image, tools, RoundedCornerShape(OuterCorner), among = true, Modifier.size((tall * row.aspects[i]).dp, tall.dp), mark = if (i == 0) MarkPlace.On else MarkPlace.None, inked = true)
                }
            }
        }
    }
}

/** Gives what is in a row the margins beside it too, [left] and [right], though the row keeps its width. */
internal fun Modifier.reachesOut(left: Dp, right: Dp) = layout { measurable, constraints ->
    val more = (left + right).roundToPx()
    val placed = measurable.measure(constraints.copy(minWidth = if (constraints.hasFixedWidth) constraints.maxWidth + more else constraints.minWidth, maxWidth = constraints.maxWidth + more))
    layout((placed.width - more).coerceAtLeast(constraints.minWidth), placed.height) { placed.place(-left.roundToPx(), 0) }
}

/**
 * A picture that shares its row with no other, whole and in its own shape, as large as [loneSize] makes it and where it was
 * put, with its caption around it, or with lines of the note [beside] it. Two fingers change its size, and so do its handles
 * while [PictureSizing] has it. Next to one that leaves room there is a way to write there.
 */
@Composable
internal fun PictureRow(row: PageRow, aspect: Float?, tools: PictureTools, modifier: Modifier = Modifier, beside: (@Composable (LinesPlace) -> Unit)? = null) {
    val block = row.head
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val kind = row.standing(block.kind as BlockKind.Image, rtl)
    val sizing = tools.sizing.id == block.id
    val density = LocalDensity.current
    val said = block.text.isNotBlank()
    // Where a finger let go of one that keeps to the sides, and how far it is from there to its side.
    val letGo = remember(block.id) { arrayOfNulls<Float>(1) }
    val settled = remember(block.id) { Animatable(0f) }
    Column(modifier.fillMaxWidth().padding(top = if (row.opens) PictureMargin.dp else MosaicGap.dp, bottom = if (row.closes) PictureMargin.dp else 0.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val room = maxWidth.value
            val lines = row.hasLinesBeside
            val sides = row.keepsToSides
            val (width, height) = row.pictureSize(kind, aspect, room)
            val part = (width / room * 100).roundToInt()
            val most = if (lines) (besideMost(room) / room * 100).toInt() else 100
            val slid = tools.sizing.sliding == block.id
            val drift = tools.sizing.drift?.takeIf { slid }
            // Where it stands, unless a finger has it; one that keeps to the sides goes on to its side from where it is let go.
            val stands = row.pictureLeft(kind, room, width, rtl)
            val held = drift?.let { (room - width) * it.share }
            if (held != null) letGo[0] = held.takeIf { sides }
            LaunchedEffect(drift == null) {
                if (drift != null) return@LaunchedEffect settled.snapTo(0f)
                if (letGo[0] == null) return@LaunchedEffect
                settled.animateTo(1f, spring(stiffness = 700f))
                letGo[0] = null
            }
            val left = held ?: letGo[0]?.let { it + (stands - it) * settled.value } ?: stands
            // On a small picture its mark would hide much of it: there it is beside it while nothing else is, and smaller otherwise.
            val small = width < SmallPictureWidth || height < SmallPictureWidth / 2
            val mark = when {
                !row.opens -> MarkPlace.None
                !small -> MarkPlace.On
                lines -> MarkPlace.Small
                kind.side.leaves(rtl) -> MarkPlace.Left
                else -> MarkPlace.Right
            }
            val picture = @Composable { place: Modifier ->
                Box((if (tools.readOnly) place else place.pinchesSize(block, kind, part, most, tools.sizing))) {
                    PictureCell(
                        block, kind, tools, RoundedCornerShape(OuterCorner), among = false, Modifier.size(width.dp, height.dp), part = part, mark = mark, inked = row.carriesInk,
                        slides = SlideRoom(with(density) { room.dp.toPx() }, sides, lines),
                    )
                    if (sizing) SizeHandles(block, kind, part, room, most, small, tools.sizing)
                }
            }
            if (lines) {
                val place = row.linesPlace(kind, room, width, rtl)
                BesidePicture(place, stands, left, width) {
                    Column {
                        if (said && kind.caption.place == CaptionPlace.Beside) Caption(block, kind, tools, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                        beside?.invoke(place)
                    }
                    Column {
                        if (said && kind.caption.place == CaptionPlace.Above) Caption(block, kind, tools, Modifier.fillMaxWidth().padding(bottom = 4.dp))
                        Box(if (slid && !sides) Modifier.stops(kind.side, left, room, MaterialTheme.colorScheme.primary) else Modifier) { picture(Modifier) }
                        if (said && kind.caption.place == CaptionPlace.Below) Caption(block, kind, tools, Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                    // The place it will take beside its caption.
                    if (drift != null && sides) {
                        val ink = MaterialTheme.colorScheme.primary
                        Box(
                            Modifier.absoluteOffset(x = ((room - width) * drift.to.share).dp).size(width.dp, height.dp)
                                .background(ink.copy(alpha = .12f), RoundedCornerShape(OuterCorner)).border(2.dp, ink, RoundedCornerShape(OuterCorner)),
                        )
                    }
                }
            } else {
                Column {
                    if (said && kind.caption.place == CaptionPlace.Above) Caption(block, kind, tools, Modifier.align(AbsoluteAlignment.Left).underPicture(left, width, room).padding(bottom = 4.dp))
                    Box(Modifier.fillMaxWidth().then(if (slid) Modifier.stops(kind.side, 0f, room, MaterialTheme.colorScheme.primary) else Modifier)) {
                        picture(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(x = left.dp))
                        if (!tools.readOnly && !sizing && !slid) {
                            WriteHere(tools, block, height, left, PictureSide.Right, Modifier.align(AbsoluteAlignment.TopLeft))
                            WriteHere(tools, block, height, room - left - width, PictureSide.Left, Modifier.align(AbsoluteAlignment.TopRight))
                        }
                    }
                    if (said && (kind.caption.place == CaptionPlace.Below)) Caption(block, kind, tools, Modifier.align(AbsoluteAlignment.Left).underPicture(left, width, room).padding(top = 4.dp))
                }
            }
        }
        if (sizing) {
            BoxWithConstraints(Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp, bottom = 4.dp)) {
                val room = maxWidth.value
                SizeBar(block, kind, row.keepsToSides, if (row.hasLinesBeside) (besideMost(room) / room * 100).toInt() else 100, tools.sizing)
            }
        }
    }
}

/** A picture narrower than this, in dp, or lower than half of it, is too small for anything to lie on it. */
private const val SmallPictureWidth = 96f

/** Where the mark is that opens a picture's options: on its corner, there but small, or next to it. */
internal enum class MarkPlace { None, On, Small, Left, Right }

/** Centred on a picture that stands [left] dp into a [room], as wide as it or a little more. */
private fun Modifier.underPicture(left: Float, width: Float, room: Float): Modifier {
    val wide = minOf(maxOf(width, 200f), room)
    return absoluteOffset(x = (left + width / 2 - wide / 2).coerceIn(0f, maxOf(0f, room - wide)).dp).width(wide.dp)
}

/** A picture's caption outside of it; a tap changes it. */
@Composable
private fun Caption(block: Block, kind: BlockKind.Image, tools: PictureTools, modifier: Modifier) {
    val centred = kind.caption.place != CaptionPlace.Beside
    Box(modifier, contentAlignment = if (centred) Alignment.Center else Alignment.TopStart) {
        CaptionWords(
            block.text,
            kind.caption,
            Modifier
                .clip(MaterialTheme.shapes.small)
                .then(if (tools.readOnly) Modifier else Modifier.clickable(onClickLabel = SheafTheme.strings.editCaption) { tools.caption(block) })
                .padding(horizontal = if (centred) 12.dp else 0.dp, vertical = 4.dp),
            centred = centred,
        )
    }
}

/**
 * What is next to a picture, the picture, and what else shows behind it while it moves. The first goes to its [place] by where the
 * picture [stands] in dp, [width] wide, though a finger may have it at [left] now. It is one node whatever the place, so a
 * line that is being written in keeps the caret as the picture goes by.
 */
@Composable
private fun BesidePicture(place: LinesPlace, stands: Float, left: Float, width: Float, content: @Composable () -> Unit) =
    Layout(content, Modifier.fillMaxWidth()) { parts, constraints ->
        val room = constraints.maxWidth
        val gap = BesideGap.dp.roundToPx()
        val at = stands.dp.roundToPx()
        val picture = parts[1].measure(Constraints.fixedWidth(width.dp.roundToPx()))
        val from = if (place == LinesPlace.Right) at + picture.width + gap else 0
        val to = if (place == LinesPlace.Left) at - gap else room
        val lines = parts[0].measure(Constraints.fixedWidth((to - from).coerceAtLeast(1)))
        val behind = parts.getOrNull(2)?.measure(Constraints())
        val top = if (place == LinesPlace.Under) picture.height + UnderLine.dp.roundToPx() else 0
        layout(room, maxOf(picture.height, top + lines.height)) {
            lines.place(from, top)
            behind?.place(0, 0)
            picture.place(left.dp.roundToPx(), 0)
        }
    }

/** A line down the page, [room] dp wide and beginning [left] dp before this, where a picture being slid has come to a stop: at a side, or in the middle. */
private fun Modifier.stops(side: PictureSide, left: Float, room: Float, color: Color) = drawBehind {
    if (side.at !in listOf(0, 50, 100)) return@drawBehind
    val x = (room * side.share - left).dp.toPx()
    drawLine(color, Offset(x, -8.dp.toPx()), Offset(x, size.height + 8.dp.toPx()), 1.5.dp.toPx(), cap = StrokeCap.Round)
}

/** The way to write in the [free] room next to a picture, which goes to [side] to leave more of it. */
@Composable
private fun WriteHere(tools: PictureTools, block: Block, height: Float, free: Float, side: PictureSide, modifier: Modifier) {
    if (free < 60f || height < 48f) return
    val strings = SheafTheme.strings
    AnimatedVisibility(tools.marked(), modifier.size(free.dp, height.dp), enter = fadeIn(), exit = fadeOut()) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                Modifier
                    .squish()
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = strings.writeBeside) { tools.controller.writeBeside(block.id, side) }
                    .defaultMinSize(48.dp, 48.dp)
                    .padding(horizontal = 12.dp)
                    .semantics(mergeDescendants = true) { contentDescription = strings.writeBeside },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                val ink = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .75f)
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                if (free > 132f) Text(strings.writeHere, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
            }
        }
    }
}

/**
 * One picture. A tap opens it. Held, it lifts: let go there and its menu opens; drawn sideways it slides across the page, and
 * carried up or down it goes elsewhere in the note, in among other pictures too. A mouse carries it at once and has the menu on
 * its right button. A quiet [mark] on it opens the same menu, for whoever doesn't know of the hold.
 */
@Composable
internal fun PictureCell(
    block: Block,
    kind: BlockKind.Image,
    tools: PictureTools,
    shape: Shape,
    among: Boolean,
    modifier: Modifier = Modifier,
    part: Int = 50,
    mark: MarkPlace = MarkPlace.None,
    /** Draws the ink over it too, which the page doesn't: the picture moves in its row. */
    inked: Boolean = false,
    /** How it goes sideways, when it stands alone. */
    slides: SlideRoom? = null,
) {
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
    val paper = SheafTheme.extras.paper
    Box(
        modifier
            .onPlaced { tools.drag.cells[block.id] = it }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (carried && among) .35f else 1f
            },
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .hoverable(hover)
                .clickable(role = Role.Image, onClickLabel = strings.openPicture) { if (tools.sizing.id == block.id) tools.sizing.end() else tools.open(block) }
                .then(if (tools.readOnly) Modifier else Modifier.carried(block, kind, tools, slides, onHeld = { held = it }, onMenu = { menu = true }))
                .semantics {
                    contentDescription = block.text.ifBlank { strings.picture }
                    if (tools.readOnly) return@semantics
                    onLongClick(strings.blockActions) { menu = true; true }
                    customActions = listOf(
                        CustomAccessibilityAction(if (among) strings.moveEarlier else strings.moveUp) { tools.controller.moveUp(block.id) },
                        CustomAccessibilityAction(if (among) strings.moveLater else strings.moveDown) { tools.controller.moveDown(block.id) },
                    )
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
            if (block.text.isNotBlank() && (among || kind.caption.place.isOnPicture)) CaptionOver(block.text, kind.caption, Modifier.fillMaxSize())
        }
        if (inked && block.ink.isNotEmpty()) {
            val pieces = remember(block.id) { HashMap<Stroke, List<InkPiece>>() }
            val letters = rememberTextMeasurer(0)
            Canvas(Modifier.matchParentSize()) {
                val (x, y, width) = wholePicture(kind.attachment, size.width, size.height)
                val scaled = width / DrawingCanvas.WIDTH
                translate(x, y - INK_ABOVE_PICTURE * scaled) { drawInk(block.ink, scaled, paper, letters, pieces) }
            }
        }
        Box(Modifier.matchParentSize()) {
            // One as wide as the page reaches under the line's grip.
            val corner = when (mark) {
                MarkPlace.Left -> Modifier.align(AbsoluteAlignment.TopLeft).wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true).absoluteOffset(x = (-44).dp)
                MarkPlace.Right -> Modifier.align(AbsoluteAlignment.TopRight).wrapContentSize(AbsoluteAlignment.TopRight, unbounded = true).absoluteOffset(x = 44.dp)
                MarkPlace.Small -> Modifier.align(Alignment.TopEnd)
                else -> Modifier.align(Alignment.TopEnd).padding(end = if (among) 0.dp else 10.dp)
            }
            Box(corner) {
                val show = !tools.readOnly && !carried && tools.sizing.id != block.id && tools.sizing.sliding != block.id && (hovered || mark != MarkPlace.None && tools.marked())
                androidx.compose.animation.AnimatedVisibility(show, enter = fadeIn(), exit = fadeOut()) { MoreMark(strings.pictureOptions, small = mark == MarkPlace.Small) { menu = true } }
                if (menu) PictureMenu(block, kind, tools, part) { menu = false }
            }
        }
    }
}

/** Three small dots on a shade of their own at the corner of a picture. What can be touched is larger than what is seen. */
@Composable
internal fun MoreMark(label: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Rounded.MoreHoriz, small: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier
            .size(if (small) 28.dp else 44.dp)
            .keepsTextFocus()
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box((if (small) Modifier.size(width = 20.dp, height = 12.dp) else Modifier.size(width = 30.dp, height = 24.dp)).clip(CircleShape).background(Color.Black.copy(alpha = .42f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (small) 14.dp else 18.dp))
        }
    }
}

/** Lifts the picture under a held finger, or under a mouse that sets off with it. */
@Composable
private fun Modifier.carried(block: Block, kind: BlockKind.Image, tools: PictureTools, slides: SlideRoom?, onHeld: (Boolean) -> Unit, onMenu: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val pinnable = LocalPinnableContainer.current
    val now by rememberUpdatedState(tools)
    val stands by rememberUpdatedState(kind)
    val within by rememberUpdatedState(slides)
    return pointerInput(block.id) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val mouse = down.type == PointerType.Mouse
            if (mouse && currentEvent.buttons.isSecondaryPressed) {
                down.consume()
                return@awaitEachGesture onMenu()
            }
            val sizing = now.sizing
            fun onPage(at: Offset): Offset? {
                val cell = now.drag.cells[block.id]?.takeIf { it.isAttached } ?: return null
                return now.page()?.takeIf { it.isAttached }?.localPositionOf(cell, at)
            }
            // With its handles out it is held already, and goes sideways at once.
            val taken = sizing.id == block.id && !mouse
            if (taken) {
                awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
            } else if (!mouse) {
                awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                haptics.hold()
                onHeld(true)
            }
            val from = onPage(down.position)
            val drag = now.drag
            fun follow(at: Offset) {
                val point = onPage(at) ?: return
                // Several things selected together go between lines, not beside a picture.
                drag.pointerX = if (drag.group.isEmpty()) point.x else -1f
                drag.pointerY = point.y
            }
            // A lifted finger that has not moved wants the menu; one that has is carrying the picture.
            val slop = if (mouse) 4.dp.toPx() else viewConfiguration.touchSlop
            var pin: PinnableContainer.PinnedHandle? = null
            var slide: PictureSlide? = null
            fun slideIn(room: SlideRoom) = PictureSlide(block.id, stands, drag.cells[block.id]?.takeIf { it.isAttached }?.size?.width ?: 0, room, sizing, haptics)
            if (taken) slide = within?.let(::slideIn)
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val sliding = slide
                    if (sliding != null) {
                        change.consume()
                        if (!change.pressed) {
                            haptics.drop()
                            sizing.keep()
                            break
                        }
                        val at = onPage(change.position)
                        val cell = drag.cells[block.id]?.takeIf { it.isAttached }
                        if (at != null && from != null) {
                            val away = 32.dp.toPx()
                            if (!taken && cell != null && change.position.y !in -away..cell.size.height + away) {
                                // Up or down out of its row it is carried from there.
                                sizing.drop()
                                slide = null
                            } else {
                                sliding.by(at.x - from.x)
                                continue
                            }
                        } else {
                            continue
                        }
                    }
                    if (drag.id == null) {
                        if (!change.pressed) {
                            if (!mouse) {
                                change.consume()
                                onMenu()
                            }
                            break
                        }
                        if (!mouse) change.consume()
                        val moved = change.position - down.position
                        if (moved.getDistance() < slop) continue
                        pin = pin ?: pinnable?.pin()
                        drag.group = now.controller.range.lines()?.blocks?.map { it.id }?.takeIf { it.size > 1 && block.id in it }.orEmpty()
                        val room = within
                        if (room != null && sliding == null && drag.group.isEmpty() && abs(moved.x) > abs(moved.y)) {
                            slide = slideIn(room)
                            haptics.threshold()
                            continue
                        }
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
                if (slide != null) sizing.rest()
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

internal val KnownAspects = mutableStateMapOf<String, Float>()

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
    // The finger's place is the page's own, whichever way it reads.
    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        Surface(
            shape = RoundedCornerShape(OuterCorner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
            modifier = Modifier.absoluteOffset { IntOffset((tools.drag.pointerX - side.toPx() / 2).roundToInt(), (tools.drag.pointerY - side.toPx() - 12.dp.toPx()).roundToInt()) }.size(side),
        ) { AsyncImage(model = path, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}
