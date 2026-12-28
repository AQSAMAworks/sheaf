// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Where the strokes of an [InkBoard] are kept. Each call is one step to undo. */
internal interface InkTarget {
    fun add(stroke: Stroke): String?

    /** [gone] go, and each of [put] takes the place of the stroke with its id, or lies on top when there is none or it is among [gone]. */
    fun change(gone: Collection<String>, put: List<Stroke>): List<String>
}

/** Where what is chosen can be taken hold of to change its size: its corners, the sides of words, the ends of a line. */
internal enum class InkHandle { TopLeft, TopRight, BottomRight, BottomLeft, Left, Right, Start, End }

/** Words being written on the canvas: [at] is the corner they start from, the right one when they read from the right. */
internal data class InkWriting(
    /** The words changed; null for new ones. */
    val id: String?,
    val at: Offset,
    val value: TextFieldValue,
    val color: InkColor,
    val size: Int,
    /** How long a line may be; null when only the canvas's edge ends it. */
    val room: Float? = null,
    /** Whether an empty one reads from the right. */
    val rightToLeft: Boolean = false,
    /** The shape they are written in the middle of. */
    val within: Rect? = null,
) {
    val fromRight: Boolean get() = directionOf(value.text)?.let { it == TextDirection.Rtl } ?: rightToLeft

    /** How long a line can be from here. */
    val line: Float get() = (within?.let { it.width - 2 * IN_SHAPE } ?: room ?: if (fromRight) at.x else DrawingCanvas.WIDTH - at.x).coerceAtLeast(size * 2f)
    val left: Float get() = within?.let { it.center.x - line / 2 } ?: if (fromRight) at.x - line else at.x

    private companion object {
        /** Between a shape's side and the words in it. */
        const val IN_SHAPE = 24f
    }
}

/**
 * What is chosen on a canvas and what a finger does with it: moved, made larger, put before or behind the rest. Knows nothing
 * of the screen; all its places are in canvas units, and [bounds] is where strokes may be.
 */
@Stable
internal class InkBoard(private val target: InkTarget, private val letters: TextMeasurer, private val bounds: Rect = Whole) {
    /** The strokes as the note has them. */
    var strokes by mutableStateOf(emptyList<Stroke>())
        private set
    private var ids by mutableStateOf(emptySet<String>())
    private var drag by mutableStateOf<Drag?>(null)
    var writing by mutableStateOf<InkWriting?>(null)
        private set

    private sealed interface Drag {
        data class Move(val by: Offset) : Drag

        data class Fit(val handle: InkHandle, val to: Offset) : Drag

        data class Around(val from: Offset, val to: Offset) : Drag
    }

    /** What is chosen, from the lowest up. */
    val chosen: List<Stroke> by derivedStateOf { strokes.filter { it.id in ids } }

    /** The box being drawn round what to choose. */
    val around: Rect? get() = (drag as? Drag.Around)?.let { Rect(minOf(it.from.x, it.to.x), minOf(it.from.y, it.to.y), maxOf(it.from.x, it.to.x), maxOf(it.from.y, it.to.y)) }

    /** The strokes as they are to be seen now: those under a finger where it has them. */
    val shown: List<Stroke> by derivedStateOf {
        val now = drag?.let(::changed) ?: strokes
        writing?.id?.let { hidden -> now.filter { it.id != hidden } } ?: now
    }

    /** The box round what is chosen, as it is seen now. */
    val frame: Rect? get() = if (writing != null) null else shown.filter { it.id in ids }.box()

    fun show(now: List<Stroke>) {
        strokes = now
        if (ids.isEmpty()) return
        val left = now.mapTo(HashSet()) { it.id }
        if (ids.any { it !in left }) ids = ids intersect left
    }

    fun choose(what: Collection<String>) {
        ids = what.toSet()
    }

    /** Where what is chosen can be held, [room] outside its box. */
    fun handles(room: Float): Map<InkHandle, Offset> {
        val now = shown.filter { it.id in ids }
        val box = frame ?: return emptyMap()
        val one = now.singleOrNull()
        if (one != null && one.tool.isShape && !one.tool.isClosed && one.tool != InkTool.Text) {
            return mapOf(InkHandle.Start to Offset(one.x(0).toFloat(), one.y(0).toFloat()), InkHandle.End to Offset(one.x(1).toFloat(), one.y(1).toFloat()))
        }
        val b = box.inflate(room)
        return buildMap {
            put(InkHandle.TopLeft, b.topLeft)
            put(InkHandle.TopRight, b.topRight)
            put(InkHandle.BottomRight, b.bottomRight)
            put(InkHandle.BottomLeft, b.bottomLeft)
            if (one?.tool == InkTool.Text) {
                put(InkHandle.Left, b.centerLeft)
                put(InkHandle.Right, b.centerRight)
            }
        }
    }

    /** The handle at [at], and else whether what is chosen is there to be moved. Begins what the finger does with it. */
    fun take(at: Offset, reach: Float, room: Float, inside: Boolean): Boolean {
        val handle = handles(room).minByOrNull { (it.value - at).getDistance() }?.takeIf { (it.value - at).getDistance() <= reach }
        if (handle != null) {
            held = at - handle.value
            drag = Drag.Fit(handle.key, handle.value - inward(handle.key, room))
            return true
        }
        val on = if (inside) frame?.inflate(room)?.contains(at) == true else chosen.any { it.touches(at.x, at.y, reach / 2) }
        if (!on) return false
        held = at
        drag = Drag.Move(Offset.Zero)
        return true
    }

    /** Between the finger and what it holds. */
    private var held = Offset.Zero
    private var rim = 0f

    private fun inward(handle: InkHandle, room: Float): Offset {
        rim = room
        return when (handle) {
            InkHandle.TopLeft -> Offset(-room, -room)
            InkHandle.TopRight -> Offset(room, -room)
            InkHandle.BottomRight -> Offset(room, room)
            InkHandle.BottomLeft -> Offset(-room, room)
            InkHandle.Left -> Offset(-room, 0f)
            InkHandle.Right -> Offset(room, 0f)
            else -> Offset.Zero
        }
    }

    /** Chooses the stroke at [at], if there is one, and takes hold of it. */
    fun takeStroke(at: Offset, reach: Float): Boolean {
        val on = strokes.at(at.x, at.y, reach, inside = false) ?: return false
        ids = setOf(on.id)
        held = at
        drag = Drag.Move(Offset.Zero)
        return true
    }

    /** Begins a box round what to choose. */
    fun begin(at: Offset) {
        ids = emptySet()
        drag = Drag.Around(at, at)
    }

    fun moveTo(at: Offset) {
        drag = when (val now = drag) {
            is Drag.Move -> Drag.Move(within(at - held))
            is Drag.Fit -> now.copy(to = at - held - inward(now.handle, rim))
            is Drag.Around -> now.copy(to = at)
            null -> null
        }
        around?.let { box -> ids = strokes.filter { it.box.let { b -> b.left >= box.left && b.right <= box.right && b.top >= box.top && b.bottom <= box.bottom } }.mapTo(HashSet()) { it.id } }
    }

    /** Lets go. A change is kept in the note. */
    fun letGo() {
        val now = drag ?: return
        if (now !is Drag.Around) keep(changed(now))
        drag = null
    }

    /** Lets go and leaves everything as it was. */
    fun forget() {
        drag = null
    }

    /** A touch that went nowhere: chooses what is under it, a shape by its inside too. Words tapped a second time are written in. */
    fun tap(at: Offset, reach: Float) {
        drag = null
        val on = strokes.at(at.x, at.y, reach, inside = true)
        if (on != null && on.tool == InkTool.Text && ids == setOf(on.id)) write(on) else ids = setOfNotNull(on?.id)
    }

    private fun within(by: Offset): Offset {
        val box = chosen.box() ?: return by
        fun held(by: Float, from: Float, to: Float, least: Float, most: Float) = if (to - from > most - least) by else by.coerceIn(minOf(least - from, 0f), maxOf(most - to, 0f))
        return Offset(held(by.x, box.left, box.right, bounds.left, bounds.right), held(by.y, box.top, box.bottom, bounds.top, bounds.bottom))
    }

    private fun changed(drag: Drag): List<Stroke> = when (drag) {
        is Drag.Around -> strokes
        is Drag.Move -> if (drag.by == Offset.Zero) strokes else changedTogether(strokes, ids) { s -> s.mapped { it + drag.by } }
        is Drag.Fit -> fitted(drag.handle, Offset(drag.to.x.coerceIn(bounds.left, bounds.right), drag.to.y.coerceIn(bounds.top, bounds.bottom)))
    }

    private fun fitted(handle: InkHandle, to: Offset): List<Stroke> {
        val now = chosen
        val from = now.box() ?: return strokes
        val one = now.singleOrNull()
        if (handle == InkHandle.Start || handle == InkHandle.End) {
            val line = one ?: return strokes
            val (start, end) = Offset(line.x(0).toFloat(), line.y(0).toFloat()) to Offset(line.x(1).toFloat(), line.y(1).toFloat())
            val others = strokes.filter { it.id != line.id }
            // The end held is the one that turns; the other stays where it is, whatever is near it.
            val fixed = if (handle == InkHandle.End) start else end
            val free = heldBy(others, to) ?: shapeBetween(line.tool, fixed, to).let { Offset(it[2].toFloat(), it[3].toFloat()) }
            return strokes.map { s -> if (s.id != line.id) s else s.copy(points = if (handle == InkHandle.End) pair(fixed, free) else pair(free, fixed)) }
        }
        if (one?.tool == InkTool.Text && (handle == InkHandle.Left || handle == InkHandle.Right)) {
            val least = one.width * 2f
            val box = if (handle == InkHandle.Right) Rect(from.left, from.top, maxOf(to.x, from.left + least), from.bottom) else Rect(minOf(to.x, from.right - least), from.top, from.right, from.bottom)
            return strokes.map { if (it.id == one.id) settled(it.mapped { p -> Offset(if (p.x <= from.left) box.left else box.right, p.y) }) else it }
        }
        // The corner across from the one held stays.
        val left = handle == InkHandle.TopLeft || handle == InkHandle.BottomLeft
        val top = handle == InkHandle.TopLeft || handle == InkHandle.TopRight
        val fixed = Offset(if (left) from.right else from.left, if (top) from.bottom else from.top)
        var w = (if (left) fixed.x - to.x else to.x - fixed.x).coerceAtLeast(LEAST)
        var h = (if (top) fixed.y - to.y else to.y - fixed.y).coerceAtLeast(LEAST)
        if (now.keepsShape) {
            val most = minOf((if (left) fixed.x - bounds.left else bounds.right - fixed.x) / from.width.coerceAtLeast(1f), (if (top) fixed.y - bounds.top else bounds.bottom - fixed.y) / from.height.coerceAtLeast(1f))
            val by = maxOf(w / from.width.coerceAtLeast(1f), h / from.height.coerceAtLeast(1f)).coerceAtMost(maxOf(most, 1f))
            w = from.width * by
            h = from.height * by
        }
        val box = Rect(if (left) fixed.x - w else fixed.x, if (top) fixed.y - h else fixed.y, if (left) fixed.x else fixed.x + w, if (top) fixed.y else fixed.y + h)
        // One alone is measured without its line, which stays as thick as it is.
        val line = if (one == null || one.tool == InkTool.Text) 0f else one.width / 2f
        return changedTogether(strokes, ids) { settled(it.fitted(from.deflate(line), box.deflate(minOf(line, box.minDimension / 2)))) }
    }

    private fun pair(a: Offset, b: Offset) = intArrayOf(a.x.roundToInt(), a.y.roundToInt(), b.x.roundToInt(), b.y.roundToInt())

    /** Words with their box as tall as the lines they break into. */
    private fun settled(stroke: Stroke): Stroke {
        if (stroke.tool != InkTool.Text) return stroke
        val b = stroke.box
        val tall = inkWords(letters, stroke.text, stroke.width, b.width + 2).size.height
        return stroke.copy(points = pair(b.topLeft, Offset(b.right, b.top + tall)))
    }

    private fun keep(now: List<Stroke>) {
        val was = strokes.associateBy { it.id }
        val put = now.filter { was[it.id] != it }
        if (put.isEmpty()) return
        // Shown at once; the note says the same in a moment.
        strokes = now
        target.change(emptyList(), put)
    }

    /** Adds a mark just drawn. A shape stays in hand, to be moved or made larger at once. */
    fun add(mark: Stroke) {
        val id = target.add(mark) ?: return
        ids = if (mark.tool.isShape) setOf(id) else emptySet()
    }

    fun erase(gone: Set<String>) {
        target.change(gone, emptyList())
    }

    /** Lets go of the words being written, or else of what is chosen. */
    fun putDown() = if (writing != null) keepWriting() else choose(emptyList())

    /** Gives what is chosen another colour, width, fill or line. */
    fun restyle(change: (Stroke) -> Stroke) = keep(strokes.map { if (it.id in ids) settled(change(it)) else it })

    fun remove() {
        val gone = ids
        ids = emptySet()
        if (gone.isNotEmpty()) target.change(gone, emptyList())
    }

    fun duplicate() {
        val box = chosen.box() ?: return
        val by = Offset(if (box.right + ASIDE <= bounds.right) ASIDE else -ASIDE, if (box.bottom + ASIDE <= bounds.bottom) ASIDE else -ASIDE)
        ids = target.change(emptyList(), chosen.map { s -> s.mapped { it + by }.copy(id = "") }).toSet()
    }

    fun toFront() {
        target.change(ids, chosen)
    }

    fun toBack() {
        val others = strokes.filter { it.id !in ids }
        if (others.isNotEmpty()) target.change(others.map { it.id }, others)
    }

    /** Whether what is chosen can go before, or behind, something. */
    val isInFront: Boolean get() = strokes.takeLast(ids.size).all { it.id in ids }
    val isBehind: Boolean get() = strokes.take(ids.size).all { it.id in ids }

    /** Begins to write at [at], or in the words that are there. */
    fun write(at: Offset, reach: Float, size: Int, color: InkColor, rightToLeft: Boolean, room: Float? = null) {
        strokes.lastOrNull { it.tool == InkTool.Text && it.touches(at.x, at.y, reach) }?.let { return write(it) }
        ids = emptySet()
        // In a shape they go to its middle.
        val shape = if (room == null) strokes.at(at.x, at.y, 0f, inside = true)?.takeIf { s -> s.tool.isClosed && s.box.width > size * 2 && strokes.none { it.tool == InkTool.Text && s.holds(it.box.center.x, it.box.center.y) } } else null
        if (shape != null) {
            writing = centred(InkWriting(null, at, TextFieldValue(), color, size, null, rightToLeft, shape.box))
            return
        }
        // The finger points at the middle of the line, not at its top.
        val top = (at.y - size * .68f).coerceIn(bounds.top, bounds.bottom)
        writing = InkWriting(null, Offset(at.x.coerceIn(0f, DrawingCanvas.WIDTH.toFloat()), top), TextFieldValue(), color, size, room, rightToLeft)
    }

    private fun write(words: Stroke) {
        val box = words.box
        val fromRight = directionOf(words.text) == TextDirection.Rtl
        ids = emptySet()
        writing = InkWriting(words.id, if (fromRight) box.topRight else box.topLeft, TextFieldValue(words.text, androidx.compose.ui.text.TextRange(words.text.length)), words.color, words.width, box.width + 2, fromRight)
    }

    fun written(value: TextFieldValue) {
        writing = writing?.copy(value = value)?.let(::centred)
    }

    fun rewrite(change: (InkWriting) -> InkWriting) {
        writing = writing?.let(change)?.let(::centred)
    }

    /** Words in a shape stay in the middle of it as they grow. */
    private fun centred(now: InkWriting): InkWriting {
        val shape = now.within ?: return now
        return now.copy(at = Offset(shape.center.x, shape.center.y - inkWords(letters, now.value.text.ifEmpty { " " }, now.size, now.line).size.height / 2f))
    }

    /** Puts the words written on the canvas. Those left empty are none. */
    fun keepWriting() {
        val now = writing ?: return
        writing = null
        val text = now.value.text.trimEnd().take(MAX_WORDS)
        if (text.isBlank()) {
            now.id?.let { target.change(listOf(it), emptyList()) }
            return
        }
        val size = inkWords(letters, text, now.size, now.line).let { if (now.room != null && now.id != null) now.line - 2 to it.size.height else ceil(it.multiParagraph.maxIntrinsicWidth.coerceAtMost(it.size.width.toFloat())) + 2 to it.size.height }
        val left = if (now.within != null) now.at.x - size.first / 2 else if (now.fromRight) now.at.x - size.first else now.at.x
        val stroke = Stroke(now.id.orEmpty(), InkTool.Text, now.color, now.size, pair(Offset(left, now.at.y), Offset(left + size.first, now.at.y + size.second)), text = text)
        val old = strokes.firstOrNull { it.id == now.id }
        if (old == stroke) return
        ids = if (now.id == null) setOfNotNull(target.add(stroke)) else target.change(emptyList(), listOf(stroke)).toSet()
    }

    companion object {
        /** All of a canvas in a note. */
        val Whole = Rect(0f, 0f, DrawingCanvas.WIDTH.toFloat(), DrawingCanvas.MAX_HEIGHT.toFloat())
        private const val LEAST = 24f
        private const val ASIDE = 60f
        private const val MAX_WORDS = 2000
    }
}
