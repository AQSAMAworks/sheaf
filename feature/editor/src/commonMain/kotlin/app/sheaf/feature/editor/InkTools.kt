// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import kotlin.math.abs
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.offset
import app.sheaf.core.model.InkFill
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.outlined.HighlightAlt
import app.sheaf.core.designsystem.motion.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.step
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke


/** What a canvas does with a finger or a pen. */
internal enum class DrawTool(val ink: InkTool?) {
    /** Chooses what is drawn, to move and change it. */
    Select(null),
    Pen(InkTool.Pen),
    Marker(InkTool.Marker),
    Eraser(null),
    Rectangle(InkTool.Rectangle),
    Ellipse(InkTool.Ellipse),
    Diamond(InkTool.Diamond),
    Arrow(InkTool.Arrow),
    Line(InkTool.Line),
    Text(InkTool.Text);

    val isShape: Boolean get() = this in Shapes

    /** Whether it leaves a mark where it goes: once a pen is used, a finger with such a tool only moves the page. */
    val marks: Boolean get() = this != Select && this != Text

    companion object {
        val Shapes: List<DrawTool> get() = listOf(Rectangle, Ellipse, Diamond, Arrow, Line)
    }
}

/** The tools last chosen, kept while the app runs so each drawing starts with the pen it was left with. */
internal object InkChoice {
    var tool by mutableStateOf(DrawTool.Pen)
    var color by mutableStateOf(InkColor.Ink)
    var width by mutableIntStateOf(1)
    var fill by mutableStateOf(InkFill.None)
    var dashed by mutableStateOf(false)

    /** The shape the shape button has. */
    var shape by mutableStateOf(DrawTool.Rectangle)

    /** Whether the colours and widths show over the tools. */
    var styles by mutableStateOf(true)

    /** The width chosen, as thick as the tool makes it. */
    fun widthOf(tool: InkTool): Int = Ink.widths(tool)[width.coerceIn(0, 2)]
}

/** A tool's name. */
internal fun toolName(strings: SheafStrings, tool: DrawTool): String = when (tool) {
    DrawTool.Select -> strings.inkSelect
    DrawTool.Pen -> strings.pen
    DrawTool.Marker -> strings.marker
    DrawTool.Eraser -> strings.eraser
    DrawTool.Rectangle -> strings.shapeRectangle
    DrawTool.Ellipse -> strings.shapeEllipse
    DrawTool.Diamond -> strings.shapeDiamond
    DrawTool.Arrow -> strings.shapeArrow
    DrawTool.Line -> strings.shapeLine
    DrawTool.Text -> strings.inkText
}

/**
 * The tools under a canvas. In the lower row what a finger does; over it the colour, the width and what a shape is filled
 * with, which the round button folds away. While something on the [board] is chosen they show how that looks, and change it.
 * Over a note there is no board: its words are the note's own, and what is written there keeps to them.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InkTools(modifier: Modifier, board: InkBoard? = null) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val paper = MaterialTheme.colorScheme.surfaceContainerLowest
    val chosen = board?.chosen.orEmpty()
    val writing = board?.writing
    val tool = InkChoice.tool
    fun use(next: DrawTool) {
        board?.keepWriting()
        if (next != DrawTool.Select) board?.choose(emptyList())
        if (next.isShape) InkChoice.shape = next
        InkChoice.tool = next
    }
    // A board's own tools mean nothing over a note.
    LaunchedEffect(board == null) { if (board == null && (tool == DrawTool.Select || tool == DrawTool.Text)) InkChoice.tool = DrawTool.Pen }
    fun style(stroke: (Stroke) -> Stroke) {
        haptics.step()
        if (chosen.isNotEmpty()) board?.restyle(stroke)
    }
    val color = writing?.color ?: chosen.firstOrNull()?.color ?: InkChoice.color
    GlassSurface(MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainerHighest, modifier.widthIn(max = 560.dp), GlassDepth.Card) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(InkChoice.styles, enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom), exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Every colour fits on a phone: a swatch narrows (never under 40dp) before the row has to scroll.
                    BoxWithConstraints {
                        val swatchWidth = (maxWidth / Ink.colors.size).coerceIn(40.dp, 48.dp)
                        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                            for (each in Ink.colors) {
                                Swatch(each, paper, swatchWidth, selected = (tool != DrawTool.Eraser || chosen.isNotEmpty()) && color == each, label = colorName(strings, each)) {
                                    InkChoice.color = each
                                    board?.rewrite { it.copy(color = each) }
                                    style { it.copy(color = each) }
                                    if (tool == DrawTool.Eraser) InkChoice.tool = DrawTool.Pen
                                }
                            }
                        }
                    }
                    Looks(tool, chosen, writing, enabled = tool != DrawTool.Eraser || chosen.isNotEmpty(), board) { style(it) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (board != null) ToolToggle(Icons.Outlined.HighlightAlt, strings.inkSelect, checked = tool == DrawTool.Select) { use(DrawTool.Select) }
                ToolToggle(Icons.Rounded.Draw, strings.pen, checked = tool == DrawTool.Pen) { use(DrawTool.Pen) }
                ToolToggle(Icons.Rounded.BorderColor, strings.marker, checked = tool == DrawTool.Marker) { use(DrawTool.Marker) }
                ToolToggle(EraserIcon, strings.eraser, checked = tool == DrawTool.Eraser) { use(DrawTool.Eraser) }
                ShapeButton(tool, ::use)
                if (board != null) ToolToggle(Icons.Rounded.TextFields, strings.inkText, checked = tool == DrawTool.Text) { use(DrawTool.Text) }
                VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
                StyleButton(color, paper)
            }
        }
    }
}

/** The shape last used; a tap takes it and offers the others. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShapeButton(tool: DrawTool, use: (DrawTool) -> Unit) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    MenuBox({ open = it }, label = strings.shapes) {
        IconToggleButton(
            checked = tool.isShape,
            onCheckedChange = {
                use(InkChoice.shape)
                open = true
            },
            shapes = IconButtonDefaults.toggleableShapes(),
            colors = IconButtonDefaults.iconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier.size(48.dp).semantics { contentDescription = strings.shapes + ", " + toolName(strings, InkChoice.shape) },
        ) {
            Box(contentAlignment = Alignment.Center) {
                ShapeIcon(InkChoice.shape)
                // A small corner says that there is more behind it.
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp).offset(x = 14.dp, y = 12.dp))
            }
        }
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            for (shape in DrawTool.Shapes) {
                SheafMenuItem(
                    text = { Text(toolName(strings, shape)) },
                    leadingIcon = { ShapeIcon(shape) },
                    trailingIcon = if (tool == shape) ({ Icon(Icons.Rounded.Check, contentDescription = null) }) else null,
                    onClick = {
                        open = false
                        use(shape)
                    },
                )
            }
        }
    }
}

@Composable
private fun ShapeIcon(shape: DrawTool) {
    val (icon, turn) = when (shape) {
        DrawTool.Ellipse -> Icons.Rounded.RadioButtonUnchecked to 0f
        DrawTool.Diamond -> Icons.Rounded.CropSquare to 45f
        DrawTool.Arrow -> Icons.Rounded.NorthEast to 0f
        DrawTool.Line -> Icons.Rounded.HorizontalRule to -45f
        else -> Icons.Rounded.CropSquare to 0f
    }
    Icon(icon, contentDescription = null, modifier = Modifier.rotate(turn))
}

/** The colour and width drawn with now, as a dot; a tap folds the choices away or brings them back. */
@Composable
private fun StyleButton(color: InkColor, paper: Color) {
    val strings = SheafTheme.strings
    Labelled(strings.inkStyle) {
        Box(
            Modifier
                .size(48.dp)
                .squish()
                .clip(CircleShape)
                .toggleable(InkChoice.styles, role = Role.Switch) { InkChoice.styles = it }
                .semantics { contentDescription = strings.inkStyle + ", " + colorName(strings, color) },
            contentAlignment = Alignment.Center,
        ) {
            val edge = if (InkChoice.styles) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Box(Modifier.size(30.dp).border(2.dp, edge, CircleShape))
            Box(Modifier.size((10 + InkChoice.width * 5).dp).background(toneOf(color, paper), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .5f), CircleShape))
        }
    }
}

private fun toneOf(color: InkColor, paper: Color): Color = if (color == InkColor.Paper) paper else Color(Ink.argb(color, paper.luminance() < .4f))

/** The width of a line or the size of letters, and for shapes whether the line is broken and what is inside. */
@Composable
private fun Looks(tool: DrawTool, chosen: List<Stroke>, writing: InkWriting?, enabled: Boolean, board: InkBoard?, style: ((Stroke) -> Stroke) -> Unit) {
    val strings = SheafTheme.strings
    val first = chosen.firstOrNull()
    val shapes = if (chosen.isEmpty()) tool.isShape else chosen.any { it.tool.isShape && it.tool != InkTool.Text }
    val closed = if (chosen.isEmpty()) tool.ink?.isClosed == true else chosen.any { it.tool.isClosed }
    val letters = writing != null || if (first == null) tool == DrawTool.Text else first.tool == InkTool.Text
    // Which of the three a line made elsewhere is nearest to.
    val width = first?.let { s -> Ink.widths(s.tool).let { all -> all.indices.minBy { abs(all[it] - s.width) } } } ?: InkChoice.width
    BoxWithConstraints {
        val count = 3 + (if (shapes) 1 else 0) + (if (closed) 4 else 0)
        val each = ((maxWidth - 17.dp) / count).coerceIn(38.dp, 48.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            listOf(strings.strokeFine, strings.strokeMedium, strings.strokeBold).forEachIndexed { i, label ->
                LookToggle(label, checked = width == i, each, enabled = enabled, onClick = {
                    InkChoice.width = i
                    board?.rewrite { it.copy(size = Ink.letterSizes[i]) }
                    style { it.copy(width = Ink.widths(it.tool)[i]) }
                }) { ink ->
                    if (letters) Text(strings.letters, color = ink, fontSize = (12 + i * 4).sp, fontWeight = FontWeight.Medium, maxLines = 1) else Box(Modifier.size((5 + i * 5).dp).background(ink, CircleShape))
                }
            }
            if (shapes) {
                VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
                val dashed = first?.dashed ?: InkChoice.dashed
                LookToggle(strings.dashedLine, checked = dashed, each, role = Role.Switch, onClick = {
                    InkChoice.dashed = !dashed
                    style { if (it.tool.isShape && it.tool != InkTool.Text) it.copy(dashed = !dashed) else it }
                }) { ink ->
                    Canvas(Modifier.size(22.dp)) {
                        val y = size.height / 2
                        drawLine(ink, Offset(0f, y), Offset(size.width, y), 2.5.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
                    }
                }
            }
            if (closed) {
                VerticalDivider(Modifier.height(24.dp).padding(horizontal = 4.dp))
                val fill = chosen.firstOrNull { it.tool.isClosed }?.fill ?: InkChoice.fill
                for (each2 in InkFill.entries) {
                    LookToggle(strings.inkFill(each2), checked = fill == each2, each, onClick = {
                        InkChoice.fill = each2
                        style { if (it.tool.isClosed) it.copy(fill = each2) else it }
                    }) { ink ->
                        val shape = RoundedCornerShape(5.dp)
                        val inside = when (each2) {
                            InkFill.None -> Color.Transparent
                            InkFill.Tint -> ink.copy(alpha = .28f)
                            InkFill.Paper -> MaterialTheme.colorScheme.surfaceContainerLowest
                            InkFill.Solid -> ink
                        }
                        Box(Modifier.size(20.dp).clip(shape).background(inside).border(2.dp, ink, shape), contentAlignment = Alignment.Center) {
                            // Nothing in it: struck through, or it would look like the paper's.
                            if (each2 == InkFill.None) Canvas(Modifier.size(20.dp)) { drawLine(ink, Offset(size.width * .25f, size.height * .75f), Offset(size.width * .75f, size.height * .25f), 1.5.dp.toPx(), StrokeCap.Round) }
                        }
                    }
                }
            }
        }
    }
}

/** One choice of how a line looks, drawn as what it makes. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LookToggle(label: String, checked: Boolean, width: Dp, enabled: Boolean = true, role: Role = Role.RadioButton, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Labelled(label) {
        Box(
            Modifier
                .size(width = width, height = 44.dp)
                .squish(enabled = enabled)
                .padding(2.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(if (checked && enabled) colors.secondaryContainer else Color.Transparent)
                .then(if (role == Role.Switch) Modifier.toggleable(checked, enabled = enabled, role = role) { onClick() } else Modifier.selectable(checked, enabled = enabled, role = role, onClick = onClick))
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { content((if (checked) colors.onSecondaryContainer else colors.onSurfaceVariant).copy(alpha = if (enabled) 1f else .38f)) }
    }
}

/** What can be done with what is chosen on the [board]. */
@Composable
internal fun ChosenTools(board: InkBoard, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    AnimatedVisibility(board.chosen.isNotEmpty() && board.writing == null, modifier, enter = fadeIn() + scaleIn(initialScale = .9f), exit = fadeOut() + scaleOut(targetScale = .9f)) {
        GlassSurface(CircleShape, MaterialTheme.colorScheme.surfaceContainerHighest) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.Rounded.ContentCopy, strings.duplicate) { board.duplicate() }
                ToolButton(Icons.Rounded.FlipToFront, strings.toFront, enabled = !board.isInFront) { board.toFront() }
                ToolButton(Icons.Rounded.FlipToBack, strings.toBack, enabled = !board.isBehind) { board.toBack() }
                ToolButton(Icons.Rounded.DeleteOutline, strings.delete) { board.remove() }
            }
        }
    }
}

internal fun colorName(strings: SheafStrings, color: InkColor): String = when (color) {
    InkColor.Ink -> strings.colorInk
    InkColor.Paper -> strings.colorPaper
    InkColor.Red -> strings.colorRed
    InkColor.Orange -> strings.colorOrange
    InkColor.Yellow -> strings.colorYellow
    InkColor.Green -> strings.colorGreen
    InkColor.Blue -> strings.colorBlue
    InkColor.Purple -> strings.colorPurple
}

/** One colour: a dot in the tone it draws on this paper, ringed when chosen; the ring springs in. */
@Composable
private fun Swatch(color: InkColor, paper: Color, width: Dp, selected: Boolean, label: String, onClick: () -> Unit) {
    val tone = toneOf(color, paper)
    val ring by animateDpAsState(if (selected) 3.dp else 0.dp, MaterialTheme.motionScheme.fastSpatialSpec())
    val inner by animateDpAsState(if (selected) 22.dp else 28.dp, MaterialTheme.motionScheme.fastSpatialSpec())
    val ringColor = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(width = width, height = 48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(34.dp).border(ring, ringColor, CircleShape))
        Box(
            Modifier
                .size(inner)
                .background(tone, CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .5f), CircleShape),
        )
    }
}

/** An eraser: Material's icon set has none, so Sheaf draws its own on the same 24 dp grid. */
internal val EraserIcon: ImageVector by lazy {
    materialIcon(name = "Rounded.SheafEraser") {
        materialPath(pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd) {
            moveTo(15.14f, 3.0f)
            curveToRelative(0.39f, -0.39f, 1.02f, -0.39f, 1.41f, 0f)
            lineToRelative(4.95f, 4.95f)
            curveToRelative(0.39f, 0.39f, 0.39f, 1.02f, 0f, 1.41f)
            lineTo(12.36f, 18.5f)
            horizontalLineTo(20f)
            curveToRelative(0.55f, 0f, 1f, 0.45f, 1f, 1f)
            reflectiveCurveToRelative(-0.45f, 1f, -1f, 1f)
            horizontalLineTo(8.0f)
            curveToRelative(-0.27f, 0f, -0.52f, -0.11f, -0.71f, -0.29f)
            lineToRelative(-3.79f, -3.8f)
            curveToRelative(-0.39f, -0.39f, -0.39f, -1.02f, 0f, -1.41f)
            close()
            // The worn end, cut out of the body.
            moveTo(6.33f, 15.92f)
            lineToRelative(2.59f, 2.58f)
            horizontalLineToRelative(0.61f)
            lineToRelative(2.3f, -2.29f)
            lineToRelative(-3.0f, -3.0f)
            close()
        }
    }
}
