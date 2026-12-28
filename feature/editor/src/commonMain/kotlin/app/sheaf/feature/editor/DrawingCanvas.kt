// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.step
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Stroke

/**
 * The drawing canvas: the drawing [id] of [controller]'s note on its paper, filling the editor (the whole screen on
 * a phone, the note's pane on a large screen), with undo, redo, clear and done above it and the tools below.
 *
 * One finger, a mouse or a pen draws; two fingers pan and zoom without drawing. Once a pen has touched the canvas a
 * finger only pans, so a palm resting on the screen leaves no marks. The end of a pen that erases erases, whatever
 * tool is chosen. Each stroke is added to the note as it is lifted, one change and one undo step, so there is
 * nothing to save when the canvas closes. What is drawn can be chosen again, moved and changed ([InkBoard]).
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
    val letters = rememberTextMeasurer(0)
    val board = remember(controller, id) {
        InkBoard(
            object : InkTarget {
                override fun add(stroke: Stroke) = controller.addStroke(id, stroke)

                override fun change(gone: Collection<String>, put: List<Stroke>) = controller.changeStrokes(id, gone, put)
            },
            letters,
        )
    }
    remember(strokes) { board.show(strokes) }
    // Whatever takes the canvas down, as when the phone is turned, words being written are kept.
    DisposableEffect(board) { onDispose { board.keepWriting() } }
    val close = {
        board.keepWriting()
        onClose()
    }
    // Back puts down what is in hand first, and leaves the canvas only then.
    val inHand = board.writing != null || board.chosen.isNotEmpty()
    EditorBackHandler(enabled = !inHand, onBack = close)
    EditorBackHandler(enabled = inHand) { board.putDown() }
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
                if (event.key == Key.Escape) {
                    if (inHand) board.putDown() else close()
                    return@onPreviewKeyEvent true
                }
                if (board.writing != null) return@onPreviewKeyEvent false
                when {
                    command && event.key == Key.A -> {
                        InkChoice.tool = DrawTool.Select
                        board.choose(strokes.map { it.id })
                    }
                    command && event.key == Key.D -> board.duplicate()
                    (event.key == Key.Delete || event.key == Key.Backspace) && board.chosen.isNotEmpty() -> board.remove()
                    !command && event.key in ToolKeys -> {
                        InkChoice.tool = ToolKeys.getValue(event.key)
                        if (InkChoice.tool != DrawTool.Select) board.choose(emptyList())
                    }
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
                // Beside what takes it back, and away from Done.
                ToolButton(Icons.Rounded.DeleteSweep, strings.clearDrawing, enabled = strokes.isNotEmpty()) { confirmingClear = true }
                Spacer(Modifier.weight(1f))
                content.blocks.firstOrNull { it.id == id }?.let { SaveBlockButton(it) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = close, shapes = androidx.compose.material3.ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(strings.doneDrawing, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                InkPaper(board, letters, Modifier.fillMaxSize())
                ChosenTools(board, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
            }
            InkTools(board = board, modifier = Modifier.align(Alignment.CenterHorizontally).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp))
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

/** The keys that take a tool, as they do on other drawing boards. */
private val ToolKeys = mapOf(
    Key.V to DrawTool.Select, Key.P to DrawTool.Pen, Key.M to DrawTool.Marker, Key.E to DrawTool.Eraser, Key.R to DrawTool.Rectangle,
    Key.O to DrawTool.Ellipse, Key.D to DrawTool.Diamond, Key.A to DrawTool.Arrow, Key.L to DrawTool.Line, Key.T to DrawTool.Text,
)
