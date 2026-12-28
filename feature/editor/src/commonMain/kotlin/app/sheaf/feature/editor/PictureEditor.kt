// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.SliderState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SliderDefaults
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as LineStyle
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.step
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.Stroke
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the editor of a picture does now. */
internal enum class PictureTab { Crop, Adjust, Draw }

/** The [attachment] of [block] being edited, or of the note's cover. Kept by the note's editor, so turning the phone loses nothing. */
@Stable
internal class PictureEditing(val block: BlockId, val attachment: String, val cover: Boolean, val size: IntSize, ink: List<Stroke> = emptyList()) {
    /** As it was when it opened. */
    val begun = PictureEdit(ink = ink)

    /** As it is seen: a finger may still be changing it. */
    var now by mutableStateOf(begun)
        private set
    private var kept by mutableStateOf(begun)
    private var past by mutableStateOf(emptyList<PictureEdit>())
    private var future by mutableStateOf(emptyList<PictureEdit>())
    var tab by mutableStateOf(PictureTab.Crop)

    /** The shape the frame keeps to: width to height, or null for any. */
    var ratio by mutableStateOf<Float?>(null)
    var saving by mutableStateOf(false)
    private var strokes = 0

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()
    val isChanged: Boolean get() = kept != begun

    /** Shows [edit] while it is still changing; [keep] makes it a step. */
    fun show(edit: PictureEdit) {
        now = edit
    }

    fun keep(edit: PictureEdit = now) {
        now = edit
        if (edit == kept) return
        past = past + kept
        future = emptyList()
        kept = edit
    }

    fun undo() {
        val last = past.lastOrNull() ?: return
        past = past.dropLast(1)
        future = future + kept
        kept = last
        now = last
    }

    fun redo() {
        val next = future.lastOrNull() ?: return
        future = future.dropLast(1)
        past = past + kept
        kept = next
        now = next
    }

    /** What is left on the picture of what was drawn, once it is cut. */
    fun inkLeft(): List<Stroke> {
        val tall = now.tall(size)
        return if (now.shape != begun.shape) trimmed(now.inkNow(size), tall) else now.inkNow(size).flatMap { if (it.id.startsWith(NEW)) trimmed(listOf(it), tall) else listOf(it) }
    }

    /** How the picture is cut now, from the one that was opened. */
    fun cut() = PictureCut(InkWay.between(size, now.shape, begun.shape), now.tall(size))

    /** Where what is drawn on the picture is kept. */
    val ink = object : InkTarget {
        override fun add(stroke: Stroke): String = change(emptyList(), listOf(stroke)).single()

        override fun change(gone: Collection<String>, put: List<Stroke>): List<String> {
            val out = now.inkNow(size).filterTo(ArrayList()) { it.id !in gone }
            val ids = put.map { s ->
                val named = if (s.id.isEmpty()) s.copy(id = "$NEW${strokes++}") else s
                val at = out.indexOfFirst { it.id == named.id }
                if (at < 0) out += named else out[at] = named
                named.id
            }
            keep(now.copy(ink = out, inkOn = now.shape))
            return ids
        }
    }

    companion object {
        /** Before the id of a stroke that the note doesn't know yet. */
        const val NEW = "new:"
    }
}

/**
 * Cuts, turns, brightens and draws on the picture of [editing], over the note. Nothing in the note changes until [onDone], and
 * the picture as it came is kept beside the new one: [onOriginal] brings it back.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PictureEditorScreen(editing: PictureEditing, attachmentPath: suspend (String) -> String?, onDone: () -> Unit, onClose: () -> Unit, onOriginal: (() -> Unit)?) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val letters = rememberTextMeasurer(0)
    val paper = SheafTheme.extras.paper
    val size = editing.size
    var picture by remember(editing) { mutableStateOf<ImageBitmap?>(null) }
    var missing by remember(editing) { mutableStateOf(false) }
    LaunchedEffect(editing) {
        picture = attachmentPath(editing.attachment)?.let { path ->
            withContext(Dispatchers.Default) { loadPicture(path, SEEN_SIDE, SEEN_SIDE, exact = true) }
        }
        missing = picture == null
    }
    val board = remember(editing) { InkBoard(editing.ink, letters) }
    val now = editing.now
    remember(board, now) {
        board.bounds = Rect(0f, 0f, DrawingCanvas.WIDTH.toFloat(), now.tall(size))
        board.show(now.inkNow(size))
    }
    // Whatever takes the page down, as when the phone is turned, words being written are kept with the rest.
    DisposableEffect(board) { onDispose { board.keepWriting() } }
    // What to do once it is known that the changes may go.
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    val asking = { then: () -> Unit -> if (editing.isChanged) leaving = then else then() }
    val leave = { asking(onClose) }
    val inHand = board.writing != null || board.chosen.isNotEmpty()
    EditorBackHandler(enabled = !inHand) { if (!editing.saving) leave() }
    EditorBackHandler(enabled = inHand) { board.putDown() }
    val done = {
        board.keepWriting()
        if (editing.isChanged) onDone() else onClose()
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Surface(
        Modifier.fillMaxSize().focusRequester(focus).focusable().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || editing.saving) return@onPreviewKeyEvent false
            val command = event.isCtrlPressed || event.isMetaPressed
            if (event.key == Key.Escape) {
                if (inHand) board.putDown() else leave()
                return@onPreviewKeyEvent true
            }
            if (board.writing != null) return@onPreviewKeyEvent false
            when {
                command && event.key == Key.Z -> if (event.isShiftPressed) editing.redo() else editing.undo()
                command && event.key == Key.Y -> editing.redo()
                (event.key == Key.Delete || event.key == Key.Backspace) && inHand -> board.remove()
                else -> return@onPreviewKeyEvent false
            }
            true
        },
        color = colors.surfaceContainer,
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.Rounded.Close, strings.cancel, enabled = !editing.saving) { leave() }
                ToolButton(Icons.AutoMirrored.Rounded.Undo, strings.undo, enabled = editing.canUndo && !editing.saving) { editing.undo() }
                ToolButton(Icons.AutoMirrored.Rounded.Redo, strings.redo, enabled = editing.canRedo && !editing.saving) { editing.redo() }
                Spacer(Modifier.weight(1f))
                if (onOriginal != null) TextButton(onClick = { asking(onOriginal) }, enabled = !editing.saving) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(strings.originalPicture, Modifier.padding(start = 6.dp), maxLines = 1)
                }
                Spacer(Modifier.width(4.dp))
                Button(onClick = done, enabled = picture != null && !editing.saving, shapes = ButtonDefaults.shapes()) {
                    if (editing.saving) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = colors.onSurfaceVariant, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Text(strings.doneDrawing, modifier = Modifier.padding(start = 8.dp))
                }
            }
            val shown = picture
            Box(Modifier.weight(1f).fillMaxWidth().deaf(editing.saving), contentAlignment = Alignment.Center) {
                when {
                    missing -> Text(strings.pictureNotEditable, color = colors.onSurfaceVariant)
                    shown == null -> CircularProgressIndicator()
                    editing.tab == PictureTab.Draw -> {
                        val filter = remember(now.look) { now.look.filter() }
                        InkPaper(
                            board, letters, Modifier.fillMaxSize(),
                            tall = now.tall(size),
                            tone = paper,
                            ground = { out -> drawTurned(shown, size, now.shape, now.shape.kept(size), out, filter) },
                        )
                        ChosenTools(board, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
                    }
                    else -> CropStage(editing, shown, size, cutting = editing.tab == PictureTab.Crop) { scale -> drawInk(board.shown, scale, paper, letters) }
                }
            }
            if (shown != null) {
                Box(Modifier.widthIn(max = 560.dp).padding(horizontal = 12.dp).padding(top = 8.dp).deaf(editing.saving), contentAlignment = Alignment.BottomCenter) {
                    when (editing.tab) {
                        PictureTab.Crop -> CropTools(editing, size)
                        PictureTab.Adjust -> LookTools(editing)
                        PictureTab.Draw -> InkTools(Modifier, board)
                    }
                }
                Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    val tabs = PictureTab.entries
                    for (tab in tabs) {
                        ToggleButton(
                            checked = editing.tab == tab,
                            onCheckedChange = {
                                board.keepWriting()
                                board.choose(emptyList())
                                editing.tab = tab
                            },
                            enabled = !editing.saving,
                            shapes = when (tab) {
                                tabs.first() -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                tabs.last() -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.Tab },
                        ) {
                            Icon(tab.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(strings.pictureTab(tab.ordinal), Modifier.padding(start = 8.dp), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    leaving?.let { then ->
        AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text(strings.leavePictureQuestion) },
            confirmButton = {
                TextButton(onClick = {
                    leaving = null
                    then()
                }) { Text(strings.discardChanges) }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text(strings.keepEditing) } },
        )
    }
}

/** Takes no touch while [on]: what is being saved is what was there when it began. */
private fun Modifier.deaf(on: Boolean): Modifier = if (!on) this else pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}

/** The longest side of the copy of a picture that is seen while it is edited. */
private const val SEEN_SIDE = 2048

private val PictureTab.icon: ImageVector
    get() = when (this) {
        PictureTab.Crop -> Icons.Rounded.Crop
        PictureTab.Adjust -> Icons.Rounded.Tune
        PictureTab.Draw -> Icons.Rounded.Draw
    }

/** What a screen reader does with the frame: a tenth of it to a side, or larger and smaller. */
private enum class CropStep(val x: Int, val y: Int, val zoom: Float = 1f) { Left(-1, 0), Right(1, 0), Up(0, -1), Down(0, 1), Larger(0, 0, 1 / 1.1f), Smaller(0, 0, 1.1f) }

/** How far from a corner or a side of the frame a finger still has hold of it. */
private val Grip = 28.dp

/** Between the frame and the edge of what is seen, so there is room to pull it larger. */
private val StageMargin = 28.dp

/**
 * The turned picture with the frame that cuts it. A corner or a side of the frame is pulled; inside it the picture is moved
 * under it, and brought closer with two fingers. Once let go, what is kept fills the room there is.
 */
@Composable
private fun CropStage(editing: PictureEditing, picture: ImageBitmap, size: IntSize, cutting: Boolean, ink: DrawScope.(Float) -> Unit) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val edit = editing.now
    val shape = edit.shape
    val filter = remember(edit.look) { edit.look.filter() }
    // The part of the turned picture that fills the room there is: what is kept, once a finger has let go of it.
    val view = remember(editing) { Animatable(shape.kept(size), Rect.VectorConverter) }
    var holding by remember { mutableStateOf(false) }
    var pulled by remember { mutableStateOf(false) }
    val turned = remember { mutableStateOf(shape.turns) }
    LaunchedEffect(shape, holding) {
        if (holding) return@LaunchedEffect
        val to = shape.kept(size)
        val isTurned = turned.value != shape.turns
        turned.value = shape.turns
        // Turned, the places of before mean nothing.
        if (isTurned) view.snapTo(to) else view.animateTo(to, spring(dampingRatio = .9f, stiffness = 380f))
    }
    val now by rememberUpdatedState(shape)
    val backdrop = MaterialTheme.colorScheme.surfaceContainer
    val margin = with(LocalDensity.current) { StageMargin.toPx() }
    val grip = with(LocalDensity.current) { Grip.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val (w, h) = constraints.maxWidth.toFloat() to constraints.maxHeight.toFloat()

        /** Pixels on the screen to one of the picture, and where the turned picture's corner is. */
        fun place(): Pair<Float, Offset> {
            val v = view.value
            val scale = minOf((w - 2 * margin) / v.width, (h - 2 * margin) / v.height)
            return scale to Offset(w / 2 - v.center.x * scale, h / 2 - v.center.y * scale)
        }
        val percent = strings.keptPart((shape.crop.width * 100).roundToInt(), (shape.crop.height * 100).roundToInt())
        Canvas(
            Modifier
                .fillMaxSize()
                .claimsPage()
                .semantics {
                    contentDescription = strings.cropFrame
                    stateDescription = percent
                    if (cutting) customActions = CropStep.entries.map { step ->
                        CustomAccessibilityAction(strings.cropStep(step.ordinal)) {
                            val frame = editing.now.shape.frame(size)
                            val was = editing.now.shape.kept(size)
                            val next = was.moved(Offset(step.x * was.width, step.y * was.height) / 10f, step.zoom, Rect(Offset.Zero, frame), maxOf(minOf(frame.width, frame.height) / 24, 1f))
                            editing.keep(editing.now.copy(shape = editing.now.shape.copy(crop = Rect(next.left / frame.width, next.top / frame.height, next.right / frame.width, next.bottom / frame.height))))
                            true
                        }
                    }
                }
                .pointerInput(editing, size, cutting) {
                    if (!cutting) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val (scale, corner) = place()
                        val frame = now.frame(size)
                        val all = Rect(Offset.Zero, frame)
                        val least = maxOf(minOf(frame.width, frame.height) / 24, 1f)
                        var kept = now.kept(size)
                        fun keep(next: Rect) {
                            kept = next
                            editing.show(editing.now.copy(shape = editing.now.shape.copy(crop = Rect(next.left / frame.width, next.top / frame.height, next.right / frame.width, next.bottom / frame.height))))
                        }
                        val at = (down.position - corner) / scale
                        // A corner before a side, where both are near.
                        val handle = CropHandle.entries.filter { h ->
                            val on = h.on(kept)
                            val near = grip / scale
                            abs(at.x - on.x) <= (if (h.x == 0) maxOf(kept.width / 2 - near, near / 2) else near) && abs(at.y - on.y) <= (if (h.y == 0) maxOf(kept.height / 2 - near, near / 2) else near)
                        }.minByOrNull { if (it.x != 0 && it.y != 0) 0 else 1 }
                        val between = handle?.let { at - it.on(kept) } ?: Offset.Zero
                        holding = true
                        pulled = handle != null
                        if (handle != null) haptics.tick()
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.none { it.pressed }) break
                                if (handle != null) {
                                    keep(kept.pulled(handle, (event.changes.first().position - corner) / scale - between, all, editing.ratio, least))
                                } else {
                                    val (nowScale, _) = place()
                                    keep(kept.moved(-event.calculatePan() / nowScale, event.calculateZoom(), all, least))
                                    // The frame stays where it is seen and the picture goes under it.
                                    scope.launch { view.snapTo(kept) }
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } finally {
                            editing.keep()
                            pulled = false
                            holding = false
                        }
                    }
                },
        ) {
            val (scale, corner) = place()
            val frame = shape.frame(size)
            val kept = shape.kept(size)
            val box = Rect(corner + kept.topLeft * scale, kept.size * scale)
            translate(corner.x, corner.y) { drawTurned(picture, size, shape, Rect(Offset.Zero, frame), Size(frame.width * scale, frame.height * scale), filter) }
            translate(box.left, box.top) { ink(box.width / DrawingCanvas.WIDTH) }
            // What is cut away is still seen a little while it is being cut.
            val veil = backdrop.copy(alpha = if (cutting) .74f else 1f)
            drawRect(veil, Offset.Zero, Size(this.size.width, box.top.coerceAtLeast(0f)))
            drawRect(veil, Offset(0f, box.bottom), Size(this.size.width, (this.size.height - box.bottom).coerceAtLeast(0f)))
            drawRect(veil, Offset(0f, box.top), Size(box.left.coerceAtLeast(0f), box.height))
            drawRect(veil, Offset(box.right, box.top), Size((this.size.width - box.right).coerceAtLeast(0f), box.height))
            if (cutting) drawFrame(box, lines = holding || shape.tilt != edit.inkOn.tilt)
        }
    }
}

/** The frame round what is kept, white over a dark edge so it is seen on any picture, with a mark wherever it is held. */
private fun DrawScope.drawFrame(box: Rect, lines: Boolean) {
    val dark = Color.Black.copy(alpha = .35f)
    if (lines) for (i in 1..2) {
        val (x, y) = box.left + box.width * i / 3 to box.top + box.height * i / 3
        for ((color, wide) in listOf(dark to 2.dp, Color.White.copy(alpha = .8f) to 1.dp)) {
            drawLine(color, Offset(x, box.top), Offset(x, box.bottom), wide.toPx())
            drawLine(color, Offset(box.left, y), Offset(box.right, y), wide.toPx())
        }
    }
    drawRect(dark, box.topLeft, box.size, style = LineStyle(3.dp.toPx()))
    drawRect(Color.White, box.topLeft, box.size, style = LineStyle(1.5.dp.toPx()))
    val long = minOf(18.dp.toPx(), box.width / 4, box.height / 4)
    for ((color, wide) in listOf(dark to 7.dp, Color.White to 4.dp)) for (handle in CropHandle.entries) {
        val at = handle.on(box)
        if (handle.x != 0) drawLine(color, at - Offset(0f, if (handle.y == 0) long / 2 else 0f), at + Offset(0f, if (handle.y == 0) long / 2 else -handle.y * long), wide.toPx(), StrokeCap.Round)
        if (handle.y != 0) drawLine(color, at - Offset(if (handle.x == 0) long / 2 else 0f, 0f), at + Offset(if (handle.x == 0) long / 2 else -handle.x * long, 0f), wide.toPx(), StrokeCap.Round)
    }
}

/** Turning, mirroring, the frame's shape, and making a crooked picture level. */
@Composable
private fun CropTools(editing: PictureEditing, size: IntSize) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val edit = editing.now
    val frame = edit.shape.frame(size)
    fun shape(next: PictureShape) {
        haptics.step()
        editing.keep(edit.copy(shape = next))
    }
    fun ratio(next: Float?) {
        editing.ratio = next
        haptics.step()
        if (next == null) return
        val cut = edit.shape.kept(size).shaped(next, Rect(Offset.Zero, frame))
        editing.keep(edit.copy(shape = edit.shape.copy(crop = Rect(cut.left / frame.width, cut.top / frame.height, cut.right / frame.width, cut.bottom / frame.height))))
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Level(strings.straighten, "$LTR${edit.shape.tilt.roundToInt()}°", edit.shape.tilt / MOST_TILT, sided = true, onReset = { editing.keep(edit.copy(shape = edit.shape.copy(tilt = 0f))) }, onSettled = { editing.keep() }) {
            editing.show(edit.copy(shape = edit.shape.copy(tilt = it * MOST_TILT)))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ToolButton(Icons.Rounded.RotateRight, strings.turnPicture) {
                editing.ratio = editing.ratio?.let { 1 / it }
                shape(edit.shape.turned())
            }
            ToolButton(Icons.Rounded.Flip, strings.flipPicture) { shape(edit.shape.flipped()) }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val own = frame.width / frame.height
                val shapes = listOf(strings.cropFree to null, strings.cropAsItWas to own, "1:1" to 1f, "4:3" to 4f / 3, "3:4" to 3f / 4, "16:9" to 16f / 9, "9:16" to 9f / 16)
                val chosen = shapes.indexOfFirst { it.second == editing.ratio || (it.second != null && editing.ratio != null && abs(it.second!! - editing.ratio!!) < .002f) }
                shapes.forEachIndexed { i, (label, ratio) -> FilterChip(selected = i == chosen, onClick = { ratio(ratio) }, label = { Text(label, maxLines = 1) }, modifier = Modifier.squish()) }
            }
        }
    }
}

/** Keeps a number's sign before it among Arabic words. */
private const val LTR = "\u200E"

/** How far a picture can be tilted to make it level, in degrees. */
private const val MOST_TILT = 45f

/** The light and colours of the picture: one is chosen, and the slider changes it. */
@Composable
private fun LookTools(editing: PictureEditing) {
    val strings = SheafTheme.strings
    var chosen by remember { mutableStateOf(0) }
    val edit = editing.now
    val look = edit.look
    val values = listOf(look.brightness, look.contrast, look.saturation, look.warmth)
    val icons = listOf(Icons.Rounded.LightMode, Icons.Rounded.Contrast, Icons.Rounded.Palette, Icons.Rounded.Thermostat)
    fun with(value: Float) = edit.copy(
        look = when (chosen) {
            0 -> look.copy(brightness = value)
            1 -> look.copy(contrast = value)
            2 -> look.copy(saturation = value)
            else -> look.copy(warmth = value)
        },
    )
    fun said(value: Float) = (value * 100).roundToInt().let { if (it > 0) "$LTR+$it" else if (it < 0) "$LTR$it" else "0" }
    Column(Modifier.fillMaxWidth()) {
        Level(strings.pictureLight(chosen), said(values[chosen]), values[chosen], onReset = { editing.keep(with(0f)) }, onSettled = { editing.keep() }) { editing.show(with(it)) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            icons.forEachIndexed { i, icon ->
                FilterChip(
                    selected = i == chosen,
                    onClick = { chosen = i },
                    label = { Text(if (values[i] == 0f) strings.pictureLight(i) else "${strings.pictureLight(i)} ${said(values[i])}", maxLines = 1) },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.squish(),
                )
            }
        }
    }
}

/** A slider with nothing in its middle, from -1 to 1: it holds there a little, and a tap on what it says brings it back. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Level(label: String, said: String, value: Float, sided: Boolean = false, onReset: () -> Unit, onSettled: () -> Unit, onChange: (Float) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val strings = SheafTheme.strings
    val state = remember { SliderState(value, trackRange = -1f..1f) }
    state.value = value
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        // To the right is to the right for a picture, whichever way its words are read.
        CompositionLocalProvider(LocalLayoutDirection provides if (sided) LayoutDirection.Ltr else LocalLayoutDirection.current) {
            Slider(
                state = state,
                onValueChange = { raw: Float ->
                    val next = if (abs(raw) < .025f) 0f else raw
                    if (next == 0f && value != 0f) haptics.step()
                    onChange(next)
                },
                onValueChangeFinished = onSettled,
                // Filled from the middle, where nothing is changed.
                track = { SliderDefaults.CenteredTrack(it) },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics {
                    contentDescription = label
                    stateDescription = said
                },
            )
        }
        TextButton(onClick = onReset, enabled = value != 0f, modifier = Modifier.widthIn(min = 56.dp).semantics { contentDescription = strings.resetTo(label) }) { Text(said, maxLines = 1) }
    }
}
