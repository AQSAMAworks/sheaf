// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateSet
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlin.math.roundToInt

/** What the canvas does with a finger or a pen: draw with a pen or a marker, or erase whole strokes. */
internal enum class DrawTool { Pen, Marker, Eraser }

/** The tools last chosen, kept while the app runs so each drawing starts with the pen it was left with. */
internal object InkChoice {
    var tool by mutableStateOf(DrawTool.Pen)
    var color by mutableStateOf(InkColor.Ink)
    var width by mutableIntStateOf(1)
}

/**
 * The drawing canvas: the drawing [id] of [controller]'s note on its paper, filling the editor (the whole screen on
 * a phone, the note's pane on a large screen), with undo, redo, clear and done above it and the tools below.
 *
 * One finger, a mouse or a pen draws; two fingers pan and zoom without drawing. Once a pen has touched the canvas a
 * finger only pans, so a palm resting on the screen leaves no marks. The end of a pen that erases erases, whatever
 * tool is chosen. Each stroke is added to the note as it is lifted, one change and one undo step, so there is
 * nothing to save when the canvas closes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DrawingCanvasScreen(controller: EditorController, id: BlockId, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val content by controller.content.collectAsState()
    val strokes = (content.blocks.firstOrNull { it.id == id }?.kind as? BlockKind.Drawing)?.strokes
    if (strokes == null) {
        // The drawing went (undone, deleted on another device): nothing is left to draw on.
        LaunchedEffect(Unit) { onClose() }
        return
    }
    var confirmingClear by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val history by controller.canvasHistory.collectAsState()

    Surface(
        modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val command = event.isCtrlPressed || event.isMetaPressed
                when {
                    event.key == Key.Escape -> onClose()
                    command && event.key == Key.Z -> if (event.isShiftPressed) controller.redoDrawing() else controller.undoDrawing()
                    command && event.key == Key.Y -> controller.redoDrawing()
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolButton(Icons.AutoMirrored.Rounded.Undo, strings.undo, enabled = history.canUndo) { controller.undoDrawing() }
                ToolButton(Icons.AutoMirrored.Rounded.Redo, strings.redo, enabled = history.canRedo) { controller.redoDrawing() }
                Spacer(Modifier.weight(1f))
                ToolButton(Icons.Rounded.DeleteSweep, strings.clearDrawing, enabled = strokes.isNotEmpty()) { confirmingClear = true }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onClose, shapes = androidx.compose.material3.ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(strings.doneDrawing, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Paper(controller, id, strokes, Modifier.weight(1f).fillMaxWidth())
            InkTools(Modifier.align(Alignment.CenterHorizontally).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp))
        }
    }

    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            title = { Text(strings.clearDrawing) },
            text = { Text(strings.clearDrawingQuestion) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingClear = false
                    controller.clearDrawing(id)
                }) { Text(strings.clear) }
            },
            dismissButton = { TextButton(onClick = { confirmingClear = false }) { Text(strings.cancel) } },
        )
    }
}

/** A stroke being drawn: its points in canvas units, and its pressure when a pen gives it. */
private class LiveStroke {
    val points = ArrayList<Int>()
    val pressure = ArrayList<Byte>()
    var tick by mutableIntStateOf(0)

    fun clear() {
        points.clear()
        pressure.clear()
        tick++
    }

    fun add(x: Int, y: Int, p: Int?) {
        val n = points.size
        if (n >= 2) {
            val dx = x - points[n - 2]
            val dy = y - points[n - 1]
            if (dx * dx + dy * dy < MIN_STEP_SQUARED) return
        }
        points += x
        points += y
        if (p != null) pressure += p.coerceIn(0, 100).toByte()
        tick++
    }

    fun stroke(tool: InkTool, color: InkColor, width: Int): Stroke? {
        if (points.isEmpty()) return null
        val keepPressure = pressure.size == points.size / 2 && tool == InkTool.Pen
        return Stroke("", tool, color, width, points.toIntArray(), if (keepPressure) pressure.toByteArray() else null)
    }
}

/** Points closer than this (in canvas units, squared) to the one before are skipped: the curve smooths over them. */
private const val MIN_STEP_SQUARED = 4

private enum class Gesture { Draw, Erase, Transform }

/** Where the paper lies in its view, in pixels, and the [strokes] on it; [unit] pixels make one canvas unit. */
private class PaperSheet(val viewW: Float, val viewH: Float, val margin: Float, widest: Float, val strokes: List<Stroke>) {
    val paperW = minOf(viewW - 2 * margin, widest)
    val unit = paperW / DrawingCanvas.WIDTH
    val paperUnits = maxOf((viewH - 2 * margin) / unit, DrawingCanvas.height(strokes) + DrawingCanvas.MIN_HEIGHT / 2f)
        .coerceAtMost(DrawingCanvas.MAX_HEIGHT.toFloat())
    val originX = (viewW - paperW) / 2
    val originY = margin
}

/** The paper: the drawing at the canvas's width, with room below to keep drawing, zoomed and panned by two fingers. */
@Composable
private fun Paper(controller: EditorController, id: BlockId, strokes: List<Stroke>, modifier: Modifier) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val paper = MaterialTheme.colorScheme.surfaceContainerLowest
    val edge = MaterialTheme.colorScheme.outlineVariant
    val cache = remember(id) { HashMap<Stroke, List<InkPiece>>() }
    val live = remember { LiveStroke() }
    val erasing = remember { SnapshotStateSet<String>() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var stylusSeen by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier
            .clipToBounds()
            .semantics { contentDescription = strings.drawingCanvas + ", " + strings.drawingDescription(strokes.size) },
    ) {
        // The paper keeps a readable width on a wide window, centred.
        val sheet = PaperSheet(
            viewW = constraints.maxWidth.toFloat(),
            viewH = constraints.maxHeight.toFloat(),
            margin = with(density) { (if (maxWidth < 600.dp) 12.dp else 24.dp).toPx() },
            widest = with(density) { 960.dp.toPx() },
            strokes = strokes,
        )
        // A gesture reads the paper as it is now: a stroke arriving from another device, or a resize, must neither
        // restart it nor leave it measuring the old one.
        val now by rememberUpdatedState(sheet)

        // The paper can be moved until its far edge meets the window's margin, never further.
        fun clampPan() {
            val at = now
            val w = at.paperW * zoom
            val h = at.paperUnits * at.unit * zoom
            panX = panX.coerceIn(minOf(0f, at.viewW - at.margin - at.originX - w), 0f)
            panY = panY.coerceIn(minOf(0f, at.viewH - at.margin - at.originY - h), 0f)
        }

        fun toCanvas(position: Offset): Offset =
            Offset((position.x - now.originX - panX) / (now.unit * zoom), (position.y - now.originY - panY) / (now.unit * zoom))

        fun eraseAt(at: Offset) {
            val eraserRadius = with(density) { 14.dp.toPx() } / (now.unit * zoom)
            for (s in now.strokes) {
                if (s.id !in erasing && s.touches(at.x, at.y, eraserRadius)) {
                    erasing += s.id
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        }

        fun addPoint(position: Offset, type: PointerType, pressure: Float) {
            val at = toCanvas(position)
            val p = if (type == PointerType.Stylus && InkChoice.tool == DrawTool.Pen) (pressure * 100).roundToInt() else null
            live.add(at.x.roundToInt(), at.y.roundToInt(), p)
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(id) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                            panY -= delta.y * 48f
                            panX -= delta.x * 48f
                            clampPan()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
                .pointerInput(id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (down.type == PointerType.Stylus || down.type == PointerType.Eraser) stylusSeen = true
                        var gesture = when {
                            down.type == PointerType.Touch && stylusSeen -> Gesture.Transform
                            down.type == PointerType.Eraser || InkChoice.tool == DrawTool.Eraser -> Gesture.Erase
                            else -> Gesture.Draw
                        }
                        live.clear()
                        erasing.clear()
                        when (gesture) {
                            Gesture.Draw -> addPoint(down.position, down.type, down.pressure)
                            Gesture.Erase -> eraseAt(toCanvas(down.position))
                            Gesture.Transform -> Unit
                        }
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break
                            if (pressed >= 2 && gesture != Gesture.Transform) {
                                // A second finger: this was a pinch or a pan all along, not a mark.
                                gesture = Gesture.Transform
                                live.clear()
                                erasing.clear()
                            }
                            when (gesture) {
                                Gesture.Transform -> {
                                    val factor = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    val next = (zoom * factor).coerceIn(1f, 5f)
                                    if (centroid != Offset.Unspecified) {
                                        // Zoom about the fingers: the point under them stays under them.
                                        val k = next / zoom
                                        panX = (centroid.x - now.originX) - k * (centroid.x - now.originX - panX)
                                        panY = (centroid.y - now.originY) - k * (centroid.y - now.originY - panY)
                                    }
                                    zoom = next
                                    panX += pan.x
                                    panY += pan.y
                                    clampPan()
                                }
                                Gesture.Draw, Gesture.Erase -> {
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                                    for (h in change.historical) {
                                        if (gesture == Gesture.Draw) addPoint(h.position, change.type, change.pressure) else eraseAt(toCanvas(h.position))
                                    }
                                    if (gesture == Gesture.Draw) addPoint(change.position, change.type, change.pressure) else eraseAt(toCanvas(change.position))
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                        when (gesture) {
                            Gesture.Draw -> {
                                val tool = if (InkChoice.tool == DrawTool.Marker) InkTool.Marker else InkTool.Pen
                                val widths = if (tool == InkTool.Marker) Ink.markerWidths else Ink.penWidths
                                live.stroke(tool, InkChoice.color, widths[InkChoice.width.coerceIn(0, 2)])?.let { controller.addStroke(id, it) }
                                live.clear()
                            }
                            Gesture.Erase -> {
                                controller.eraseStrokes(id, erasing.toSet())
                                erasing.clear()
                            }
                            Gesture.Transform -> Unit
                        }
                    }
                },
        ) {
            live.tick // redraw as the stroke grows
            val (paperW, paperUnits) = sheet.paperW to sheet.paperUnits
            translate(sheet.originX + panX, sheet.originY + panY) {
                val scale = sheet.unit * zoom
                drawRect(edge, topLeft = Offset(-1f, -1f), size = Size(paperW * zoom + 2f, paperUnits * scale + 2f))
                drawRect(paper, size = Size(paperW * zoom, paperUnits * scale))
                drawInk(strokes, scale, paper, cache, faded = erasing)
                val tool = if (InkChoice.tool == DrawTool.Marker) InkTool.Marker else InkTool.Pen
                val widths = if (tool == InkTool.Marker) Ink.markerWidths else Ink.penWidths
                live.stroke(tool, InkChoice.color, widths[InkChoice.width.coerceIn(0, 2)])?.let { drawInk(listOf(it), scale, paper) }
            }
        }
    }
}

/** The tools under the paper: the colours, then pen, marker and eraser and the three widths. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun InkTools(modifier: Modifier) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val paper = MaterialTheme.colorScheme.surfaceContainerLowest
    val erasing = InkChoice.tool == DrawTool.Eraser
    Surface(
        modifier.widthIn(max = 560.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 3.dp,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Every colour fits on a phone: a swatch narrows (never under 40dp) before the row has to scroll.
            BoxWithConstraints {
                val swatchWidth = (maxWidth / Ink.colors.size).coerceIn(40.dp, 48.dp)
                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    for (color in Ink.colors) {
                        Swatch(color, paper, swatchWidth, selected = !erasing && InkChoice.color == color, label = colorName(strings, color)) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            InkChoice.color = color
                            if (erasing) InkChoice.tool = DrawTool.Pen
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToolToggle(Icons.Rounded.Draw, strings.pen, checked = InkChoice.tool == DrawTool.Pen) { InkChoice.tool = DrawTool.Pen }
                ToolToggle(Icons.Rounded.BorderColor, strings.marker, checked = InkChoice.tool == DrawTool.Marker) { InkChoice.tool = DrawTool.Marker }
                ToolToggle(EraserIcon, strings.eraser, checked = erasing) { InkChoice.tool = DrawTool.Eraser }
                VerticalDivider(Modifier.height(24.dp).padding(horizontal = 8.dp))
                listOf(strings.strokeFine, strings.strokeMedium, strings.strokeBold).forEachIndexed { i, label ->
                    WidthToggle(i, label, checked = InkChoice.width == i, enabled = !erasing) { InkChoice.width = i }
                }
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
    val dark = paper.luminance() < .4f
    val tone = if (color == InkColor.Paper) paper else Color(Ink.argb(color, dark))
    val ring by animateDpAsState(if (selected) 3.dp else 0.dp, MaterialTheme.motionScheme.fastSpatialSpec())
    val inner by animateDpAsState(if (selected) 22.dp else 28.dp, MaterialTheme.motionScheme.fastSpatialSpec())
    val ringColor = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(width = width, height = 48.dp)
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

/** A width choice, drawn as a dot as thick as the line it makes. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WidthToggle(index: Int, label: String, checked: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Labelled(label) {
        IconToggleButton(
            checked = checked,
            onCheckedChange = { onClick() },
            enabled = enabled,
            shapes = IconButtonDefaults.toggleableShapes(),
            colors = IconButtonDefaults.iconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier.size(48.dp).semantics { contentDescription = label },
        ) {
            val color = androidx.compose.material3.LocalContentColor.current
            Box(Modifier.size((5 + index * 5).dp).background(color, CircleShape))
        }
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
