// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.Caret
import app.sheaf.core.model.TextStyle
import kotlinx.coroutines.flow.collectLatest

/** What the selection was last made or changed with. A finger gets handles to change it by. */
internal enum class RangeInput { Touch, Mouse, Keys }

/** Where a line's text is: set by the line itself, read when a finger has to be found in it. */
internal class FieldPlace {
    var layout: TextLayoutResult? = null
    var at: LayoutCoordinates? = null
}

/**
 * How a hand selects across the note's lines, over the rules in [RangeController].
 *
 * A line's own text field begins every selection (a long press, a double tap, a mouse drag), so all of that stays as
 * the platform does it. The note takes over when the finger leaves the line, or lifts: a field's own handles can't
 * leave it, so a selection made by touch goes straight to the note's, whose handles go anywhere.
 */
@Stable
internal class RangeTouch(private val controller: EditorController, private val list: LazyListState, internal val cover: PageCover = PageCover()) {
    private val range get() = controller.range
    private val fields = HashMap<BlockId, FieldPlace>()

    /** The note's own box, which everything here is measured in. */
    var root: LayoutCoordinates? = null

    /**
     * The lines as they are on screen, those inside a folded toggle left out. Which they are and what kind is always
     * right; what they say may be older, so ask [now].
     */
    var shown: List<Block> = emptyList()

    /** The rows those lines stand in: pictures share theirs. */
    var rows: List<PageRow> = emptyList()

    /** Whether the page is laid out from the right. */
    var rightToLeft = false

    private fun Block.now(): Block = controller.block(id) ?: this

    var input by mutableStateOf(RangeInput.Touch)
        private set

    /** Whether an end is being dragged now. */
    var dragging by mutableStateOf(false)
        private set

    /** Where the end being dragged is wanted. */
    var pointer by mutableStateOf(Offset.Zero)
        private set

    /** The line the keyboard moved the selection's end to, to bring into view. */
    var reveal by mutableStateOf<BlockId?>(null)

    /** The grips that move lines, where they show; a touch there is their own. */
    val grips = HashMap<BlockId, LayoutCoordinates>()

    /** Where the bar with Cut and Copy is; a tap there is its own. */
    var bar = Rect.Zero

    /**
     * Keeps the platform's own bar away: while the note has a selection, and after it until the hand asks a field for
     * something again. A field that began a selection goes on wanting to show its bar, and knows nothing of ours.
     */
    var quiet by mutableStateOf(false)
        private set

    /** The word a hold took, until the selection is changed. */
    private var adopted: NoteRange? = null

    /** Set while whole words are taken: the word the press began on. */
    private var word: Pair<Caret, Caret>? = null
    private var grip = Offset.Zero

    fun place(id: BlockId, place: FieldPlace) {
        fields[id] = place
    }

    fun forget(id: BlockId, place: FieldPlace) {
        if (fields[id] === place) fields.remove(id)
    }

    fun selectAll(by: RangeInput) {
        input = by
        quiet = true
        range.selectAll()
    }

    // ---- Finding places ----

    private class Row(val page: PageRow, val block: Block, val top: Float, val bottom: Float)

    private fun rows(): List<Row> {
        val info = list.layoutInfo
        val byId = rows.associateBy { it.head.id.value }
        return info.visibleItemsInfo.mapNotNull { item ->
            val row = byId[item.key as? String ?: return@mapNotNull null] ?: return@mapNotNull null
            val top = (item.offset - info.viewportStartOffset).toFloat()
            Row(row, row.head.now(), top, top + item.size)
        }
    }

    /** Where the words of [id] are in the note's box; null when they aren't on screen. */
    /** The lines beside pictures as they lie in the page, each with the margins it reaches into on its left and right. */
    val besides = HashMap<BlockId, Triple<LayoutCoordinates, Float, Float>>()

    /** Those of them that are under their picture, for want of room next to it. */
    val underneath = HashSet<BlockId>()

    /** From where to where a line beside a picture goes, and its top, in the note's box. */
    fun besideAt(id: BlockId): Rect? {
        val (at, left, right) = besides[id]?.takeIf { it.first.isAttached } ?: return null
        val box = root?.takeIf { it.isAttached }?.localBoundingBoxOf(at, clipBounds = false) ?: return null
        return Rect(box.left + left, box.top, box.right - right, box.bottom)
    }

    fun fieldOf(id: BlockId): FieldPlace? = fields[id]

    fun placeOf(id: BlockId): Rect? {
        val place = fields[id]?.at?.takeIf { it.isAttached } ?: return null
        return root?.takeIf { it.isAttached }?.localBoundingBoxOf(place, clipBounds = false)
    }

    /** The line of [this] row that is at [at] when it is one of those beside a picture; the row itself otherwise. */
    private fun Row.lineAt(at: Offset): Row {
        val lines = page.beside.mapNotNull { b -> placeOf(b.id)?.let { Row(page, b.now(), it.top, it.bottom) to it } }
        val words = lines.firstOrNull()?.second ?: return this
        if (at.x < words.left - WORDS_REACH || at.x > words.right + WORDS_REACH) return this
        if (at.y < words.top && lines.first().first.block.id in underneath) return this
        return (lines.lastOrNull { it.second.top <= at.y } ?: lines.first()).first
    }

    /** The place in the note nearest [at]. */
    fun caretAt(at: Offset): Caret? {
        val rows = rows()
        val row = (rows.firstOrNull { at.y < it.bottom } ?: rows.lastOrNull() ?: return null).lineAt(at)
        val block = row.block
        if (!block.kind.hasText) return if (at.y < (row.top + row.bottom) / 2) Caret(block.id, 0) else Caret(row.page.blocks.last().id, 1)
        if (at.y < row.top) return Caret(block.id, 0)
        if (at.y >= row.bottom) return Caret(block.id, block.text.length)
        val (layout, to) = inField(block.id, at) ?: return Caret(block.id, 0)
        return Caret(block.id, layout.getOffsetForPosition(Offset(to.x, to.y.coerceIn(0f, (layout.size.height - 1f).coerceAtLeast(0f)))).coerceIn(0, block.text.length))
    }

    private fun inField(id: BlockId, at: Offset): Pair<TextLayoutResult, Offset>? {
        val field = fields[id] ?: return null
        val layout = field.layout ?: return null
        val place = field.at?.takeIf { it.isAttached } ?: return null
        val from = root?.takeIf { it.isAttached } ?: return null
        return layout to place.localPositionOf(from, at)
    }

    /** The caret's line at [caret], in the note's box; null when it isn't on screen. */
    fun rectAt(caret: Caret): Rect? {
        val block = shown.firstOrNull { it.id == caret.block } ?: return null
        if (!block.kind.hasText) {
            val row = rows().firstOrNull { caret.block in it.page } ?: return null
            val width = (root?.size?.width ?: 0) / 2f
            return Rect(width, if (caret.offset == 0) row.top else row.bottom - 1f, width, if (caret.offset == 0) row.top + 1f else row.bottom)
        }
        val field = fields[caret.block] ?: return null
        val layout = field.layout ?: return null
        val place = field.at?.takeIf { it.isAttached } ?: return null
        val from = root?.takeIf { it.isAttached } ?: return null
        return layout.getCursorRect(caret.offset.coerceIn(0, layout.layoutInput.text.length)).translate(from.localPositionOf(place, Offset.Zero))
    }

    /** The end whose handle is under a finger at [at]. */
    private fun handleAt(at: Offset, radius: Float, reach: Float): Boolean? {
        if (input != RangeInput.Touch) return null
        val lines = range.lines() ?: return null
        fun away(caret: Caret, atEnd: Boolean): Float {
            val rect = rectAt(caret) ?: return Float.MAX_VALUE
            val left = handleGoesLeft(fields[caret.block]?.layout, caret.offset, atEnd)
            return (at - Offset(rect.left + if (left) -radius else radius, rect.bottom + radius)).getDistance()
        }
        val start = away(lines.first, atEnd = false)
        val end = away(lines.last, atEnd = true)
        return if (minOf(start, end) > reach) null else end <= start
    }

    // ---- Changing the selection ----

    /** The finger took hold of the handle at the end, or the start, of the selection. */
    fun grab(atEnd: Boolean, at: Offset) {
        val lines = range.lines() ?: return
        val (still, moving) = if (atEnd) lines.first to lines.last else lines.last to lines.first
        // The end stays as far from the finger as it was, so the line isn't lost under it.
        grip = (rectAt(moving)?.center ?: at) - at
        word = null
        dragging = true
        pointer = at + grip
        range.select(still, moving)
    }

    /** The finger, or the mouse, left the line it began selecting in. */
    fun begin(from: Caret, to: Caret, words: Boolean, at: Offset, by: RangeInput) {
        input = by
        quiet = true
        word = if (words) from to to else null
        grip = Offset.Zero
        dragging = true
        range.select(from, to)
        follow(at)
    }

    /** Moves the end being dragged to [at]. Returns whether it is in another line now. */
    fun follow(at: Offset): Boolean {
        pointer = at + grip
        return follow()
    }

    fun follow(): Boolean {
        val before = range.headBlock
        val head = caretAt(pointer) ?: return false
        val first = word
        if (first == null) {
            range.extend(head)
        } else {
            val back = comesBefore(head, first.first)
            range.select(if (back) first.second else first.first, wordEdge(head, atEnd = !back))
        }
        return range.headBlock != before
    }

    fun drop() {
        dragging = false
        word = null
        // Dragged back onto itself, nothing is selected any more.
        if (range.lines()?.isEmpty == true) range.collapse(toEnd = true)
    }

    /** A selection made by touch in one line's own field, taken over so that it can grow past the line. */
    fun adopt(selection: Selection) {
        input = RangeInput.Touch
        quiet = true
        range.select(Caret(selection.block, selection.start), Caret(selection.block, selection.end))
        adopted = range.range.value
    }

    /**
     * The field of [block] reports [selection] with its text as it was. Returns whether it is the note's to keep: Android
     * may find a moment after a hold that the word is part of an address or a number, and selects all of that.
     */
    fun fieldSelected(block: BlockId, selection: TextRange, before: TextRange): Boolean {
        val now = range.range.value
        if (now == null) {
            if (selection != before) quiet = false
            return false
        }
        if (selection.collapsed && selection.end == before.end) return false
        if (!selection.collapsed && !dragging && now == adopted && now.head.block == block) {
            range.select(Caret(block, selection.min), Caret(block, selection.max))
            return true
        }
        // The field was given a selection or another caret: the note's own gives way to it.
        range.clear()
        return false
    }

    private fun comesBefore(a: Caret, b: Caret): Boolean {
        if (a.block == b.block) return a.offset < b.offset
        return shown.indexOfFirst { it.id == a.block } < shown.indexOfFirst { it.id == b.block }
    }

    private fun wordEdge(at: Caret, atEnd: Boolean): Caret {
        val layout = fields[at.block]?.layout ?: return at
        val length = layout.layoutInput.text.length
        if (at.offset !in 0..length || length == 0) return at
        val around = layout.getWordBoundary(at.offset.coerceAtMost(length - 1))
        return at.copy(offset = if (atEnd) maxOf(around.end, at.offset).coerceAtMost(length) else minOf(around.start, at.offset))
    }

    // ---- The keyboard ----

    /**
     * An arrow with Shift: moves the selection's end on from [selection] in [block], or from where it is when it
     * already crosses lines. False leaves the key to the field, for as long as it can answer in its own line.
     */
    fun extendByKey(key: Key, block: BlockId, selection: TextRange): Boolean {
        val across = range.isActive
        val from = range.range.value?.head ?: Caret(block, selection.end)
        val to = step(key, from) ?: return across
        if (!across && to.block == block) return false
        input = RangeInput.Keys
        quiet = true
        if (across) range.extend(to) else range.select(Caret(block, selection.start), to)
        reveal = to.block
        return true
    }

    /**
     * A key pressed in the field of [block], whose own selection is [selection]: while the note has a selection the keys
     * that act on one act on it, and Ctrl+A or an arrow with Shift makes one. False leaves the key to the field.
     */
    fun onKey(event: KeyEvent, controller: EditorController, block: BlockId, selection: TextRange, clipboard: TextClipboard): Boolean {
        val command = event.isCtrlPressed || event.isMetaPressed
        val arrow = event.key in Arrows
        when {
            command && event.key == Key.A -> selectAll(RangeInput.Keys)
            arrow && event.isShiftPressed && !event.isAltPressed && !command -> return extendByKey(event.key, block, selection)
            !range.isActive -> return false
            command && event.key == Key.C -> clipboard.copy(range)
            command && event.key == Key.X -> if (clipboard.copy(range)) range.delete()
            command && event.key == Key.V -> clipboard.get()?.let(range::paste)
            command && event.key in Styles -> controller.toggleStyle(Styles.getValue(event.key))
            command || event.isAltPressed -> return false
            event.key == Key.Backspace || event.key == Key.Delete -> range.delete()
            event.key == Key.Escape -> range.collapse(toEnd = true)
            arrow -> range.collapse(toEnd = event.key == Key.DirectionDown || event.key == Key.DirectionRight)
            // Tab would indent the one line that has the caret.
            event.key == Key.Tab -> Unit
            else -> return false
        }
        return true
    }

    private fun step(key: Key, from: Caret): Caret? {
        val at = shown.indexOfFirst { it.id == from.block }
        val block = shown.getOrNull(at)?.now() ?: return null
        val layout = fields[from.block]?.layout?.takeIf { block.kind.hasText }
        val length = block.extent
        fun neighbour(down: Boolean): Block? = shown.getOrNull(if (down) at + 1 else at - 1)?.now()
        when (key) {
            Key.DirectionUp, Key.DirectionDown -> {
                val down = key == Key.DirectionDown
                val x = layout?.getCursorRect(from.offset.coerceIn(0, length))?.left ?: 0f
                if (layout != null) {
                    val line = layout.getLineForOffset(from.offset.coerceIn(0, length)) + if (down) 1 else -1
                    if (line in 0 until layout.lineCount) return from.copy(offset = layout.getOffsetForPosition(Offset(x, middle(layout, line))))
                }
                val next = neighbour(down) ?: return from.copy(offset = if (down) length else 0)
                val there = fields[next.id]?.layout?.takeIf { next.kind.hasText } ?: return Caret(next.id, if (down) next.extent else 0)
                return Caret(next.id, there.getOffsetForPosition(Offset(x, middle(there, if (down) 0 else there.lineCount - 1))))
            }
            Key.DirectionLeft, Key.DirectionRight -> {
                val rtl = layout?.getParagraphDirection(0) == ResolvedTextDirection.Rtl
                val on = (key == Key.DirectionRight) != rtl
                val next = neighbour(on)
                if (on && from.offset >= length) return next?.let { Caret(it.id, if (it.kind.hasText) 0 else 1) }
                if (!on && from.offset <= 0) return next?.let { Caret(it.id, if (it.kind.hasText) it.extent else 0) }
                var to = from.offset + if (on) 1 else -1
                // Never between the two halves of an emoji.
                if (block.text.getOrNull(to)?.isLowSurrogate() == true && block.text.getOrNull(to - 1)?.isHighSurrogate() == true) to += if (on) 1 else -1
                return from.copy(offset = to)
            }
            else -> return null
        }
    }

    private fun middle(layout: TextLayoutResult, line: Int) = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2

    // ---- Touch ----

    /** Follows one finger, or the mouse, from its press to its lift. */
    suspend fun AwaitPointerEventScope.gesture(haptics: HapticFeedback) {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (bar.contains(down.position)) return
        val page = root?.takeIf { it.isAttached }
        if (page != null && grips.values.any { it.isAttached && page.localBoundingBoxOf(it, clipBounds = false).contains(down.position) }) return
        val mouse = down.type == PointerType.Mouse
        if (!mouse) {
            val end = handleAt(down.position, HandleRadius.toPx(), HandleReach.toPx())
            if (end != null) {
                down.consume()
                grab(end, down.position)
                return drag(down.id, haptics)
            }
        } else if (currentEvent.buttons.isSecondaryPressed) {
            // The field's own menu knows only its line, and would act on that.
            if (range.isActive) currentEvent.changes.forEach { it.consume() }
            return
        }
        val before = controller.selection.value
        val row = rows().firstOrNull { down.position.y in it.top..it.bottom }?.lineAt(down.position)?.takeIf { it.block.kind.hasText }
        val slop = if (mouse) 0f else viewConfiguration.touchSlop
        var moved = false
        var first: Selection? = null
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return
            // What the field has selected under this finger so far, the press's own word to begin with.
            val made = controller.selection.value?.takeIf { row != null && it.block == row.block.id && !it.collapsed && it != before }
            if (first == null) first = made
            if (!change.pressed) {
                // Taken over before the field sees the lift, so that its own bar and handles never show.
                val now = controller.selection.value
                if (!mouse && now != null && !now.collapsed && now != before) return adopt(now)
                awaitPointerEvent(PointerEventPass.Final)
                if (!moved) {
                    range.clear()
                    quiet = false
                }
                return
            }
            if ((change.position - down.position).getDistance() > slop) moved = true
            if (row == null || change.position.y in row.top..row.bottom) continue
            val word = first
            if (mouse && moved) {
                change.consume()
                val from = caretAt(down.position) ?: return
                begin(from, from, words = false, change.position, RangeInput.Mouse)
                return drag(down.id, haptics)
            } else if (!mouse && word != null) {
                change.consume()
                begin(Caret(word.block, word.start), Caret(word.block, word.end), words = true, change.position, RangeInput.Touch)
                return drag(down.id, haptics)
            }
        }
    }

    private suspend fun AwaitPointerEventScope.drag(id: PointerId, haptics: HapticFeedback) {
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == id } ?: return
                event.changes.forEach { it.consume() }
                if (!change.pressed) return
                if (follow(change.position) && input == RangeInput.Touch) haptics.tick()
            }
        } finally {
            drop()
        }
    }

    // ---- The bar ----

    /** Where a bar of [size] goes in a box of [room], clear of what covers the page: over the selection, under it when there is no room, or at the top. */
    fun barAt(size: IntSize, room: IntSize, gap: Int, handles: Int): IntOffset? {
        val lines = range.lines() ?: return null
        val start = rectAt(lines.first)
        val end = rectAt(lines.last)
        val top = cover.top
        val foot = room.height - cover.bottom
        val over = start?.let { it.top.toInt() - gap - size.height }
        val under = end?.let { it.bottom.toInt() + gap + handles }
        val y = when {
            over != null && over >= top && start.top <= foot -> over
            under != null && under >= top && under + size.height <= foot -> under
            // Both ends are out of sight, or too near the edges: it is all of what shows that is selected.
            start != null && start.top > foot || end != null && end.bottom < top -> return null
            else -> top + gap
        }
        val middle = if (start != null && end != null && start.top == end.top) (start.left + end.left) / 2 else room.width / 2f
        return IntOffset((middle - size.width / 2f).toInt().coerceIn(gap, maxOf(gap, room.width - gap - size.width)), y)
    }
}

/** Watches the note for a selection that leaves its line. */
internal fun Modifier.selectsAcrossLines(touch: RangeTouch, haptics: HapticFeedback): Modifier = pointerInput(touch) {
    awaitEachGesture { with(touch) { gesture(haptics) } }
}

/** Scrolls the note while an end of the selection is dragged near its top or bottom, and brings into view what the keyboard selects. */
@Composable
internal fun RangeScrolling(touch: RangeTouch, list: LazyListState, headerItems: Int) {
    LaunchedEffect(touch.dragging) {
        if (!touch.dragging) return@LaunchedEffect
        snapshotFlow { touch.pointer.y }.collectLatest { y ->
            while (true) {
                val speed = edgeSpeed(y, list.layoutInfo.viewportSize.height.toFloat(), touch.cover)
                if (speed == 0f) break
                withFrameNanos { }
                if (list.scrollBy(speed) == 0f) break
                touch.follow()
            }
        }
    }
    val reveal = touch.reveal
    LaunchedEffect(reveal) {
        val id = reveal ?: return@LaunchedEffect
        touch.reveal = null
        val info = list.layoutInfo
        val index = touch.rows.indexOfFirst { id in it }
        val row = info.visibleItemsInfo.firstOrNull { it.index == index + headerItems }
        if (row != null && row.offset >= info.viewportStartOffset + touch.cover.top && row.offset + row.size <= info.viewportEndOffset - touch.cover.bottom) return@LaunchedEffect
        if (index >= 0) list.animateScrollToItem(index + headerItems, scrollOffset = -info.viewportSize.height / 3)
    }
}

private val Arrows = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)

private val Styles = mapOf(Key.B to TextStyle.Bold, Key.I to TextStyle.Italic, Key.U to TextStyle.Underline, Key.E to TextStyle.Code)

/** The size of a selection handle's round part, as Android's own. */
internal val HandleRadius: Dp = 11.dp

/** How far to the side of the words beside a picture a finger is still in them, in pixels. */
private const val WORDS_REACH = 24f

/** How far from a handle's middle a finger still takes it. */
private val HandleReach: Dp = 26.dp

/** Whether the handle at [offset] hangs to the left of it: the start's in a line that reads left to right, the end's in one that reads the other way. */
private fun handleGoesLeft(layout: TextLayoutResult?, offset: Int, atEnd: Boolean): Boolean {
    val length = layout?.layoutInput?.text?.length ?: return !atEnd
    if (length == 0) return !atEnd
    val rtl = layout.getBidiRunDirection((if (atEnd) offset - 1 else offset).coerceIn(0, length - 1)) == ResolvedTextDirection.Rtl
    return atEnd == rtl
}

/** Draws what of a line is selected, and the handles at the ends that are in it. */
internal fun Modifier.selectedPart(part: RangePart, startHandle: Boolean, endHandle: Boolean, wash: Color, handle: Color, layout: () -> TextLayoutResult?): Modifier =
    drawWithContent {
        val laidOut = layout()
        val length = laidOut?.layoutInput?.text?.length ?: 0
        val from = part.start.coerceIn(0, length)
        val to = part.end.coerceIn(from, length)
        if (laidOut != null) {
            if (from < to) {
                drawPath(laidOut.getPathForRange(from, to), wash)
            } else if (!startHandle || !endHandle) {
                // An empty line, or none of the last one's words: a sliver says that the line break is taken.
                val at = laidOut.getCursorRect(from)
                val width = 6.dp.toPx()
                val rtl = laidOut.getParagraphDirection(0) == ResolvedTextDirection.Rtl
                drawRect(wash, Offset(if (rtl) at.left - width else at.left, at.top), Size(width, at.height))
            }
        }
        drawContent()
        if (laidOut != null) {
            if (startHandle) drawHandle(laidOut, from, atEnd = false, handle)
            if (endHandle) drawHandle(laidOut, to, atEnd = true, handle)
        }
    }

/** Android's drop: round, with a square corner at the text. */
private fun DrawScope.drawHandle(layout: TextLayoutResult, offset: Int, atEnd: Boolean, color: Color) {
    val at = layout.getCursorRect(offset)
    val r = HandleRadius.toPx()
    val left = handleGoesLeft(layout, offset, atEnd)
    translate(if (left) at.left - 2 * r else at.left, at.bottom) {
        drawCircle(color, r, Offset(r, r))
        drawRect(color, Offset(if (left) r else 0f, 0f), Size(r, r))
    }
}

/** The handles of a selection that begins or ends at a picture, a table or anything else without words. */
internal fun Modifier.wholeHandles(start: Boolean, end: Boolean, color: Color): Modifier = drawWithContent {
    drawContent()
    val r = HandleRadius.toPx()
    val middle = size.width / 2
    if (start) translate(middle - 2 * r, 0f) {
        drawCircle(color, r, Offset(r, r))
        drawRect(color, Offset(r, 0f), Size(r, r))
    }
    if (end) translate(middle, size.height) {
        drawCircle(color, r, Offset(r, r))
        drawRect(color, Offset.Zero, Size(r, r))
    }
}

/** The wash over a selected picture, drawing, table or divider. */
internal fun Modifier.selectedWhole(selected: Boolean, wash: Color): Modifier =
    if (!selected) this else drawWithContent {
        drawContent()
        drawRoundRect(wash, cornerRadius = CornerRadius(12.dp.toPx()))
    }
