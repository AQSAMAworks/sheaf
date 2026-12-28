// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke as LineStyle
import kotlin.math.abs
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import kotlinx.coroutines.delay
import app.sheaf.core.designsystem.tick
import app.sheaf.core.designsystem.drop
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.model.InkFill
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateSet
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.step
import app.sheaf.core.designsystem.keepsPinch
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlin.math.roundToInt


/** A mark being drawn: its points in canvas units, and its pressure when a pen gives it. */
internal class LiveStroke {
    val points = ArrayList<Int>()
    val pressure = ArrayList<Byte>()
    var tick by mutableIntStateOf(0)

    /** Goes up whenever the finger has gone on from where it rested. */
    var rests by mutableIntStateOf(0)
        private set
    private var restX = 0
    private var restY = 0

    /** What the hand meant, once it has held still. From then on the mark is that. */
    var perfect by mutableStateOf<Stroke?>(null)
        private set

    fun clear() {
        points.clear()
        pressure.clear()
        perfect = null
        rests++
        tick++
    }

    fun add(x: Int, y: Int, p: Int?) {
        if (perfect != null) return
        val n = points.size
        if (n >= 2) {
            val dx = x - points[n - 2]
            val dy = y - points[n - 1]
            if (dx * dx + dy * dy < MIN_STEP_SQUARED) return
        }
        if (n == 0 || (x - restX) * (x - restX) + (y - restY) * (y - restY) > REST_SQUARED) {
            restX = x
            restY = y
            rests++
        }
        points += x
        points += y
        if (p != null) pressure += p.coerceIn(0, 100).toByte()
        tick++
    }

    private fun at(i: Int) = Offset(points[2 * i].toFloat(), points[2 * i + 1].toFloat())

    /** The mark under way with the tool, colour and width chosen, holding on to the [shapes] it comes near; null before there is one. */
    fun chosen(shapes: List<Stroke> = emptyList()): Stroke? {
        perfect?.let { return it }
        val tool = InkChoice.tool.ink ?: return null
        if (points.isEmpty() || tool == InkTool.Text) return null
        val (color, width) = InkChoice.color to InkChoice.widthOf(tool)
        if (tool.isShape) {
            val last = points.size / 2 - 1
            if ((at(last) - at(0)).getDistance() < LEAST_SHAPE) return null
            return Stroke("", tool, color, width, shapeBetween(tool, at(0), at(last), shapes), fill = if (tool.isClosed) InkChoice.fill else InkFill.None, dashed = InkChoice.dashed)
        }
        val keepPressure = pressure.size == points.size / 2 && tool == InkTool.Pen
        return Stroke("", tool, color, width, points.toIntArray(), if (keepPressure) pressure.toByteArray() else null)
    }

    /** Turns what was drawn by hand into the shape it was meant to be, if it was one. */
    fun straighten(): Boolean {
        if (perfect != null || InkChoice.tool != DrawTool.Pen) return false
        val (tool, ends) = meant(List(points.size / 2, ::at)) ?: return false
        perfect = Stroke("", tool, InkChoice.color, InkChoice.widthOf(tool), ends)
        tick++
        return true
    }
}

/** Points closer than this (in canvas units, squared) to the one before are skipped: the curve smooths over them. */
private const val MIN_STEP_SQUARED = 4

/** How far a finger that holds still may tremble, in canvas units, squared. */
private const val REST_SQUARED = 24 * 24

/** A shape smaller than this was a tap. */
private const val LEAST_SHAPE = 24f

/** How long a finger holds still at the end of a mark to have it made straight. */
private const val HOLD_MILLIS = 550L

/** Has what the pen drew made a clean shape when the finger holds still before it lifts. */
@Composable
internal fun PerfectsWhenHeld(live: LiveStroke) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(live, live.rests) {
        delay(HOLD_MILLIS)
        if (live.points.size >= 12 && live.straighten()) haptics.threshold()
    }
}

/** Where the paper lies in its view, in pixels, and how much of a canvas it shows; [unit] pixels make one canvas unit. */
private class PaperSheet(val viewW: Float, val viewH: Float, val margin: Float, widest: Float, strokes: List<Stroke>, fixed: Float?) {
    val paperW = if (fixed == null) minOf(viewW - 2 * margin, widest) else minOf(viewW - 2 * margin, (viewH - 2 * margin).coerceAtLeast(1f) * DrawingCanvas.WIDTH / fixed)
    val unit = paperW / DrawingCanvas.WIDTH
    val paperUnits = fixed ?: maxOf((viewH - 2 * margin) / unit, DrawingCanvas.height(strokes) + DrawingCanvas.MIN_HEIGHT / 2f)
        .coerceAtMost(DrawingCanvas.MAX_HEIGHT.toFloat())
    val originX = (viewW - paperW) / 2
    val originY = if (fixed == null) margin else (viewH - paperUnits * unit) / 2
}

/** What a finger does with the paper from where it came down. */
private enum class Hold { Mark, Chosen, Words }

/**
 * The paper of a [board], at the canvas's width, with room below to keep drawing, zoomed and panned by two fingers. One that is
 * [tall] units is all there is of it, as of a picture, which [ground] draws: it is given the paper's size in pixels.
 */
@Composable
internal fun InkPaper(board: InkBoard, letters: TextMeasurer, modifier: Modifier, tall: Float? = null, ground: (DrawScope.(Size) -> Unit)? = null, tone: Color? = null) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val sheetColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val paper = tone ?: sheetColor
    val edge = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    val cache = remember(board) { HashMap<Stroke, List<InkPiece>>() }
    val live = remember { LiveStroke() }
    PerfectsWhenHeld(live)
    val erasing = remember { SnapshotStateSet<String>() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    val pen = remember { PenSeen() }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slop = LocalViewConfiguration.current.touchSlop

    BoxWithConstraints(
        modifier
            .clipToBounds()
            .semantics { contentDescription = strings.drawingCanvas + ", " + strings.drawingDescription(board.strokes.size) },
    ) {
        // The paper keeps a readable width on a wide window, centred.
        val sheet = PaperSheet(
            viewW = constraints.maxWidth.toFloat(),
            viewH = constraints.maxHeight.toFloat(),
            margin = with(density) { (if (maxWidth < 600.dp) 12.dp else 24.dp).toPx() },
            widest = with(density) { 960.dp.toPx() },
            strokes = board.strokes,
            fixed = tall,
        )
        // A gesture reads the paper as it is now: a stroke arriving from another device, or a resize, must neither
        // restart it nor leave it measuring the old one.
        val now by rememberUpdatedState(sheet)

        // The paper can be moved until its far edge meets the window's margin, never further.
        fun clampPan() {
            val at = now
            val w = at.paperW * zoom
            val h = at.paperUnits * at.unit * zoom
            panX = panX.coerceIn(minOf(0f, at.viewW - at.margin - at.originX - w), if (tall == null) 0f else maxOf(0f, at.margin - at.originX))
            // While words are written the keyboard may leave a picture little room, so it can go further.
            val further = if (board.writing != null) at.viewH / 2 else 0f
            panY = panY.coerceIn(minOf(0f, at.viewH - at.margin - at.originY - h) - further, if (tall == null) 0f else maxOf(0f, at.margin - at.originY))
        }

        fun toCanvas(position: Offset): Offset =
            Offset((position.x - now.originX - panX) / (now.unit * zoom), (position.y - now.originY - panY) / (now.unit * zoom))

        /** [dp] on the screen in canvas units, as close as the paper is looked at now. */
        fun units(dp: Float) = with(density) { dp.dp.toPx() } / (now.unit * zoom)

        fun eraseAt(at: Offset) {
            for (s in board.strokes) {
                if (s.id !in erasing && s.touches(at.x, at.y, units(14f))) {
                    erasing += s.id
                    haptics.step()
                }
            }
        }

        // Words being written stay in sight as the keyboard comes and as they grow.
        val writing = board.writing
        LaunchedEffect(writing != null, writing?.value?.text, sheet.viewH) {
            val words = board.writing
            if (words == null) {
                clampPan()
                return@LaunchedEffect
            }
            val tallWords = inkWords(letters, words.value.text.ifEmpty { " " }, words.size, words.line).size.height
            val foot = sheet.originY + panY + (words.at.y + tallWords) * sheet.unit * zoom
            val head = sheet.originY + panY + words.at.y * sheet.unit * zoom
            val room = with(density) { 24.dp.toPx() }
            if (foot > sheet.viewH - room) panY -= foot - (sheet.viewH - room) else if (head < room) panY += room - head
            clampPan()
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .claimsPage()
                .keepsPinch()
                .pointerInput(board) {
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
                .pointerInput(board) {
                    inkGestures(pen, object : InkSurface {
                        private var hold: Hold? = null
                        private var from = Offset.Zero
                        private var last = Offset.Zero
                        private var gone = false

                        /** The touch that ended the writing does nothing else. */
                        private var spent = false

                        override fun touched() {
                            spent = board.writing != null
                            if (spent) board.keepWriting()
                        }

                        override fun clear() {
                            hold = null
                            gone = false
                            live.clear()
                            board.forget()
                            erasing.clear()
                        }

                        override fun draw(at: Offset, type: PointerType, pressure: Float) {
                            if (spent) return
                            val on = toCanvas(at)
                            last = at
                            if (hold == null) {
                                from = at
                                hold = begin(on)
                                if (hold == Hold.Mark) add(on, type, pressure)
                                return
                            }
                            if ((at - from).getDistance() > slop) gone = true
                            when (hold) {
                                Hold.Mark -> add(on, type, pressure)
                                Hold.Chosen -> if (gone) board.moveTo(on)
                                else -> Unit
                            }
                        }

                        private fun begin(on: Offset): Hold {
                            val tool = InkChoice.tool
                            val (reach, room) = units(22f) to units(HANDLE_ROOM)
                            if (tool == DrawTool.Text) return Hold.Words
                            // What was just drawn is still in hand: its corners and its line move it before another is begun.
                            if (board.chosen.isNotEmpty() && board.take(on, reach, room, inside = tool == DrawTool.Select)) return Hold.Chosen
                            if (tool == DrawTool.Select) {
                                if (!board.takeStroke(on, units(12f))) board.begin(on) else haptics.tick()
                                return Hold.Chosen
                            }
                            board.choose(emptyList())
                            return Hold.Mark
                        }

                        private fun add(on: Offset, type: PointerType, pressure: Float) {
                            val p = if (type == PointerType.Stylus && InkChoice.tool == DrawTool.Pen) (pressure * 100).roundToInt() else null
                            live.add(on.x.roundToInt(), on.y.roundToInt(), p)
                        }

                        override fun erase(at: Offset) {
                            if (!spent) eraseAt(toCanvas(at))
                        }

                        override fun move(event: PointerEvent) {
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val next = (zoom * event.calculateZoom()).coerceIn(1f, 6f)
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

                        override fun finish(gesture: InkGesture) {
                            if (spent) return
                            if (gesture == InkGesture.Erase) {
                                if (erasing.isNotEmpty()) board.erase(erasing.toSet())
                                erasing.clear()
                                return
                            }
                            if (gesture != InkGesture.Draw) return
                            when (hold) {
                                Hold.Mark -> {
                                    val mark = live.chosen(board.strokes)
                                    live.clear()
                                    if (mark != null) board.add(mark)
                                }
                                Hold.Chosen -> if (gone) {
                                    board.letGo()
                                    haptics.drop()
                                } else {
                                    board.tap(toCanvas(from), units(12f))
                                }
                                Hold.Words -> {
                                    val (a, b) = toCanvas(from) to toCanvas(last)
                                    val size = InkChoice.widthOf(InkTool.Text)
                                    // Drawn across, a line is as long as it was drawn.
                                    if (gone && abs(b.x - a.x) > size * 2) {
                                        val left = minOf(a.x, b.x)
                                        board.write(Offset(if (rtl) maxOf(a.x, b.x) else left, a.y), 0f, size, InkChoice.color, rtl, abs(b.x - a.x))
                                    } else {
                                        board.write(a, units(8f), size, InkChoice.color, rtl)
                                    }
                                }
                                null -> Unit
                            }
                            hold = null
                        }
                    })
                },
        ) {
            live.tick // redraw as the stroke grows
            val (paperW, paperUnits) = sheet.paperW to sheet.paperUnits
            translate(sheet.originX + panX, sheet.originY + panY) {
                val scale = sheet.unit * zoom
                val all = Size(paperW * zoom, paperUnits * scale)
                if (ground == null) {
                    drawRect(edge, topLeft = Offset(-1f, -1f), size = Size(all.width + 2f, all.height + 2f))
                    drawRect(sheetColor, size = all)
                } else {
                    ground(all)
                }
                // Nothing is drawn past the edge of the paper.
                clipRect(0f, 0f, all.width, all.height) {
                    drawInk(board.shown, scale, paper, letters, cache, faded = erasing)
                    live.chosen(board.strokes)?.let { drawInk(listOf(it), scale, paper, letters) }
                }
                board.around?.let { box ->
                    drawRect(accent.copy(alpha = .1f), box.topLeft * scale, box.size * scale)
                    drawRect(accent, box.topLeft * scale, box.size * scale, style = LineStyle(1.dp.toPx()))
                }
                drawChosen(board, scale, accent, sheetColor)
            }
        }
        // The paper's corner is counted from the left, whichever way the app reads.
        if (writing != null) Box(Modifier.align(AbsoluteAlignment.TopLeft)) { WordsField(board, writing, sheet.unit * zoom, Offset(sheet.originX + panX, sheet.originY + panY), paper) }
    }
}

/** How far outside of what is chosen its frame runs, in dp. */
private const val HANDLE_ROOM = 8f

/** The frame round what is chosen, with a knob wherever it can be held to change its size. */
private fun DrawScope.drawChosen(board: InkBoard, scale: Float, accent: Color, knob: Color) {
    val frame = board.frame ?: return
    val room = HANDLE_ROOM.dp.toPx() / scale
    val handles = board.handles(room)
    if (InkHandle.Start !in handles) {
        val box = frame.inflate(room)
        drawRoundRect(accent, box.topLeft * scale, box.size * scale, CornerRadius(3.dp.toPx()), style = LineStyle(1.5.dp.toPx()))
    }
    for (at in handles.values) {
        drawCircle(accent, 7.dp.toPx(), at * scale)
        drawCircle(knob, 5.dp.toPx(), at * scale)
    }
}

/** The words being written, where they will stand and as large, on paper whose units are [scale] pixels and whose corner is at [corner]. */
@Composable
private fun WordsField(board: InkBoard, words: InkWriting, scale: Float, corner: Offset, paper: Color) {
    val density = LocalDensity.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(words.id) { focus.requestFocus() }
    val color = if (words.color == InkColor.Paper) paper else Color(Ink.argb(words.color, paper.luminance() < .4f))
    val size = with(density) { (words.size * scale).toSp() }
    val accent = MaterialTheme.colorScheme.primary
    val label = SheafTheme.strings.inkText
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BasicTextField(
            value = words.value,
            onValueChange = board::written,
            textStyle = TextStyle(
                color = color,
                fontSize = size,
                lineHeight = size * 1.35f,
                fontWeight = FontWeight.Medium,
                textDirection = if (words.fromRight) TextDirection.Rtl else TextDirection.Ltr,
                textAlign = if (words.within != null) TextAlign.Center else TextAlign.Start,
            ),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .offset { IntOffset((corner.x + words.left * scale).roundToInt(), (corner.y + words.at.y * scale).roundToInt()) }
                .width(with(density) { (words.line * scale).toDp() })
                .focusRequester(focus)
                .drawBehind {
                    val room = 6.dp.toPx()
                    drawRoundRect(accent.copy(alpha = .5f), Offset(-room, -room / 2), Size(this.size.width + 2 * room, this.size.height + room), CornerRadius(6.dp.toPx()), style = LineStyle(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
                }
                .semantics { contentDescription = label },
        )
    }
}
