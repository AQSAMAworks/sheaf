// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.sheaf.core.designsystem.motion.pace
import app.sheaf.core.model.NoteId
import app.sheaf.feature.notes.NoteCard
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.launch

/** One island's colours: its [ground], the [ink] of its name, and the [dot] that stands for it elsewhere. */
@Immutable
internal data class IslandLook(val ground: Color, val ink: Color, val dot: Color)

/** What the map is drawn with. [islands] and [papers] go by their places in the map; a paper is null when it is plain. */
@Immutable
internal class MapLook(
    /** The map its lists are about, in the same order. */
    val map: NoteMap,
    val ground: Color,
    val paper: Color,
    val ink: Color,
    val quietInk: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    /** The strongest colour of the [MapLens.Recent] lens. */
    val fresh: Color,
    val plain: IslandLook,
    val islands: List<IslandLook>,
    val papers: List<Color?>,
    val islandNames: List<String>,
    val names: List<String>,
    /** What stands under the name in a sheet seen from near; a locked note's says only that. */
    val words: List<String>,
    val label: TextStyle,
    val dark: Boolean,
    val rtl: Boolean,
    val now: Long,
    val lock: Painter,
    private val of: (NoteMap) -> MapLook,
) {
    /** The same look for [other]: notes can change after a frame was composed and before it is drawn. */
    fun on(other: NoteMap): MapLook = if (map === other) this else of(other)
}

/** How much of the way from [from] to [to] this is, 0 to 1, eased at both ends. */
internal fun step(from: Float, to: Float, at: Float): Float = ((at - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** The names of neighbours out of sight, waiting at the edge of the window; found again under a finger. In pixels. */
internal class EdgeName(val index: Int, val at: Rect)

/** Draws [state]'s map. It is one drawing: a frame of moving over it composes, measures and places nothing. */
internal fun Modifier.noteMap(state: NoteMapState, look: MapLook, measurer: TextMeasurer, edges: MutableList<EdgeName>): Modifier =
    this then NoteMapElement(state, look, measurer, edges, only = null)

/** Draws sheet [only] of [state]'s map alone, as large as this, for the node a note's page grows out of. */
internal fun Modifier.mapSheet(state: NoteMapState, look: MapLook, measurer: TextMeasurer, only: Int): Modifier =
    this then NoteMapElement(state, look, measurer, mutableListOf(), only)

private data class NoteMapElement(val state: NoteMapState, val look: MapLook, val measurer: TextMeasurer, val edges: MutableList<EdgeName>, val only: Int?) : ModifierNodeElement<NoteMapNode>() {
    override fun create() = NoteMapNode(state, look, measurer, edges, only)

    override fun update(node: NoteMapNode) {
        node.state = state
        if (node.measurer !== measurer || node.look.label != look.label) node.forgetWords()
        node.look = look
        node.measurer = measurer
        node.edges = edges
        node.only = only
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "noteMap"
    }
}

private class NoteMapNode(var state: NoteMapState, var look: MapLook, var measurer: TextMeasurer, var edges: MutableList<EdgeName>, var only: Int?) : Modifier.Node(), DrawModifierNode {
    // What the eye sees on its way to what is meant, so that lighting up, dimming and names coming and going are seen to happen.
    private var light = HashMap<NoteId, Float>()
    private var there = HashMap<NoteId, Float>()
    private var names = HashMap<NoteId, Float>()
    private var islandNames = HashMap<String, Float>()

    /** How far the names at the edge are there. What lies out of sight is only known once a flight has landed. */
    private var told = 0f
    private var drawnFor: NoteMap? = null
    private var frame = 0L
    private var ease = 1f
    private var restless = false
    private var waiting = false

    private val texts = HashMap<Words, TextLayoutResult>()
    private var budget = 0
    private var short = false

    private var lines: MapLines? = null
    private val taken = ArrayList<Rect>()

    private data class Words(val text: String, val kind: Int, val width: Int)

    fun forgetWords() = texts.clear()

    override fun onDetach() {
        waiting = false
        frame = 0L
    }

    /** Asks for another frame while something is still on its way. */
    private fun again() {
        if (waiting || !isAttached) return
        waiting = true
        coroutineScope.launch {
            androidx.compose.runtime.withFrameNanos { now ->
                val gone = if (frame == 0L) 16f else ((now - frame) / 1e6f).coerceIn(0f, 64f)
                frame = now
                val still = pace <= 0f || coroutineContext[MotionDurationScale]?.scaleFactor == 0f
                ease = if (still) 1f else 1f - exp(-gone * pace / SETTLE_MS)
            }
            waiting = false
            invalidateDraw()
        }
    }

    private fun <K> HashMap<K, Float>.towards(key: K, target: Float, from: Float = target): Float {
        val was = this[key] ?: from
        val next = if (abs(target - was) < 0.012f) target else was + (target - was) * ease
        if (next != target) restless = true
        this[key] = next
        return next
    }

    /** [text] as it is written, or null for this frame when enough was measured in it: the rest comes with the next ones. */
    private fun DrawScope.write(text: String, kind: Int, width: Int, style: TextStyle, lines: Int = 1, dp: Boolean = false): TextLayoutResult? {
        val key = Words(text, kind, width)
        texts[key]?.let { return it }
        if (budget <= 0) {
            short = true
            return null
        }
        budget--
        if (texts.size > WORDS_KEPT) texts.clear()
        return measurer.measure(
            text,
            style.let { if (dp) it.copy(fontSize = it.fontSize.value.dp.toSp(), lineHeight = it.lineHeight.value.dp.toSp()) else it },
            overflow = TextOverflow.Ellipsis,
            maxLines = lines,
            constraints = Constraints(maxWidth = width.dp.roundToPx()),
        ).also { texts[key] = it }
    }

    override fun ContentDrawScope.draw() {
        val door = state.door.value
        look = look.on(state.map)
        val one = only
        if (one != null) {
            // Until it is all map, the map draws this one with the others.
            if (door == 1f) drawAlone(one)
        } else if (door > 0f) {
            drawRect(look.ground, alpha = step(0f, 0.3f, door))
            if (state.loaded) drawMap(door)
        }
        drawContent()
    }

    private fun DrawScope.drawMap(door: Float) {
        val map = state.map
        val window = state.window
        if (window.width <= 0f) return
        restless = false
        short = false
        budget = if (door < 1f) 4 else WORDS_A_FRAME
        if (drawnFor !== map) {
            if (drawnFor == null) ease = 1f
            drawnFor = map
        }
        // It comes a step nearer than it will stay, and goes back the same way.
        val camera = if (door < 1f) MapCamera.between(state.camera.let { it.copy(scale = it.scale * 1.12f) }, state.camera, door) else state.camera
        val s = camera.scale
        val here = if (door < 1f) step(0.15f, 0.9f, door) else 1f
        val quiet = state.quiet
        val until = state.until
        val lens = state.lens
        val far = 1f - step(0.3f, 0.46f, s)
        val pointed = state.pointed
        val chosen = state.chosenSheet
        val light = state.light
        val w = size.width
        val h = size.height
        fun x(at: Float) = window.across(camera, at).dp.toPx()
        fun y(at: Float) = window.down(camera, at).dp.toPx()

        val drawn = lines?.takeIf { it.map === map && it.until == until } ?: MapLines(map, until).also { lines = it }
        val unit = 1.dp.toPx()

        fun DrawScope.onMap(draw: DrawScope.() -> Unit) = withTransform({
            translate(w / 2, h / 2)
            scale(s * unit, s * unit, Offset.Zero)
            translate(-camera.x, -camera.y)
        }) { draw() }

        // The islands, and over them the threads
        val shore = Stroke(SHORE * 2, join = StrokeJoin.Round, cap = StrokeCap.Round)
        val grounds = map.islands.indices.map { i ->
            val full = if (lens == MapLens.Recent) look.plain.ground else look.islands[i].ground
            val peopled = this@NoteMapNode.there.towards(NoteId("island:" + map.islands[i].kind.key), if (drawn.peopled[i]) 1f else 0f)
            lerp(look.ground, full, here * peopled)
        }
        fun DrawScope.lands(alpha: Float) = map.islands.forEachIndexed { i, _ ->
            if (grounds[i] != look.ground) {
                drawPath(drawn.shores[i], grounds[i], alpha, shore)
                drawPath(drawn.shores[i], grounds[i], alpha)
            }
        }
        onMap {
            lands(1f)
            if (far > 0f && !quiet) {
                map.bridges.forEachIndexed { i, bridge ->
                    if (drawn.peopled[bridge.a] && drawn.peopled[bridge.b]) {
                        drawPath(drawn.bridges[i], look.ink, 0.3f * far * here, Stroke((1.2f + min(5f, bridge.threads * 0.6f)) / s, cap = StrokeCap.Round))
                    }
                }
                lands(far)
            }
            val hair = Stroke(1.1f / s, cap = StrokeCap.Round)
            if (!quiet) {
                drawPath(drawn.within, look.ink, 0.3f * here, hair)
                if (far < 1f) drawPath(drawn.across, look.ink, 0.28f * (1f - far) * here, hair)
            } else if (state.hits != null) {
                drawPath(drawn.across, look.ink, 0.05f * here, hair)
            }
            if (chosen != null) {
                val dots = PathEffect.dashPathEffect(floatArrayOf(0.1f / s, 7f / s))
                state.near.forEachIndexed { i, other ->
                    val wide = if (i == state.card - 1) 4f else 2f
                    val line = other.thread?.let { it.a to it.b } ?: (other.hint!!.a to other.hint.b)
                    drawPath(
                        threadBetween(map.sheets[line.first], map.sheets[line.second]),
                        look.accent,
                        here,
                        Stroke(wide / s, cap = StrokeCap.Round, pathEffect = dots.takeIf { other.hint != null }),
                    )
                }
            }
        }

        // The sheets. Those that come out of the list's rows go last, over the others.
        val near = reading(s)
        val rows = if (door < 1f) state.rows else emptyMap()
        val inNode = state.nodes
        val seen = ArrayList<Int>()
        fun sheet(i: Int) {
            val sheet = map.sheets[i]
            val row = rows[i]
            val born = this@NoteMapNode.there.towards(sheet.note.id, if (state.there(i)) 1f else 0f)
            if (born <= 0f && row == null) return
            val at = place(sheet, window, camera)
            val from = row?.let { state.boundsOf(it) }
            if (from != null && place(sheet, window, state.camera).let { it.right < 0 || it.left > w || it.bottom < 0 || it.top > h }) {
                // From near, most sheets are out of sight, and their rows only sink away where they are.
                val less = 0.04f * door
                return drawRow(row, Rect(from.left + from.width * less, from.top + from.height * less, from.right - from.width * less, from.bottom - from.height * less), door)
            }
            val place = if (from != null) lerp(from, at, door) else at
            val lit = this@NoteMapNode.light.towards(sheet.note.id, light.getOrElse(i) { 1f })
            if (place.right < 0 || place.left > w || place.bottom < 0 || place.top > h) return
            if (from == null) seen += i
            // Drawn by its own node, which the note's page comes out of.
            if (i in inNode && door == 1f) return
            // A pinned card at the edge shows less of itself than there is, so its sheet comes in under it as it leaves.
            val shows = if (from != null) step(0f, 0.12f, door) else here * (if (row != null) 1f else born)
            drawSheet(sheet, i, place, s * (if (from == null) lerp(0.3f, 1f, born) else 1f), near, lit, shows, if (from != null) 1f - door else 0f, row, i == state.pointed?.sheet || sheet.note.id == state.entering || sheet.note.id == state.hovered, state)
            if (row != null && from != null) drawRow(row, place, door)
        }
        for (i in map.sheets.indices) if (i !in rows) sheet(i)
        for (i in rows.keys) if (i < map.sheets.size) sheet(i)

        // The names at the edges take their places first, and the others keep clear of them.
        placeEdges(map, camera, chosen, here, ::x, ::y)
        drawNames(map, seen, camera, near, here, quiet, chosen, light, grounds, ::x, ::y)
        drawEdges(map, ::x, ::y)
        if (restless || short) again() else frame = 0L
    }

    /** The names of islands, then of notes: the ones that matter most first, and never one over another. */
    private fun DrawScope.drawNames(
        map: NoteMap,
        seen: List<Int>,
        camera: MapCamera,
        near: Float,
        here: Float,
        quiet: Boolean,
        chosen: Int?,
        light: FloatArray,
        grounds: List<Color>,
        x: (Float) -> Float,
        y: (Float) -> Float,
    ) {
        val s = camera.scale
        val room = state.clear
        taken.clear()
        taken += Rect(0f, 0f, size.width, (room.top - 18f).dp.toPx())
        taken += Rect(0f, size.height - (room.bottom - 8f).dp.toPx(), size.width, size.height)
        edges.forEach { taken += it.at }
        fun free(at: Rect): Boolean {
            for (other in taken) if (other.overlaps(at)) return false
            taken += at
            return true
        }
        val most = (1f - step(0.7f, 0.95f, s)) * (if (quiet) 0.5f else 1f)
        map.islands.forEachIndexed { i, island ->
            val key = island.kind.key
            val name = write(look.islandNames[i], ISLAND, 240, look.label.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold))
            if (name == null) return@forEachIndexed
            val large = (13f + (island.right - island.left) / 2 * s * 0.055f).coerceIn(15f, 24f) / 24f
            val wide = name.size.width * large
            val tall = name.size.height * large
            // Of an island half out of the window, the name stays where it can be read.
            val edge = 12.dp.toPx()
            val cx = x(island.middleX).let { middle ->
                val from = max(edge, x(island.left)) + wide / 2
                val to = min(size.width - edge, x(island.right)) - wide / 2
                if (from <= to) middle.coerceIn(from, to) else if (x(island.left) >= 0f && x(island.right) <= size.width) middle.coerceIn(edge + wide / 2, max(edge + wide / 2, size.width - edge - wide / 2)) else middle
            }
            val foot = y(island.top) - 3.dp.toPx()
            val at = Rect(cx - wide / 2, foot - tall, cx + wide / 2, foot)
            val fits = most > 0f && island.sheets.any(state::there) && free(at.deflate(2.dp.toPx()))
            val alpha = islandNames.towards(key, if (fits) most else 0f, from = 0f) * here
            if (alpha <= 0.01f || at.right < 0 || at.left > size.width) return@forEachIndexed
            withTransform({
                translate(at.left, at.top)
                scale(large, large, Offset.Zero)
            }) { drawText(name, if (state.lens == MapLens.Recent) look.plain.ink else look.islands[i].ink, alpha = alpha) }
        }

        // A name isn't written under a sheet that shows it inside.
        val inside = 1f - near
        val rank = map.ranks
        val chosenFirst = buildList {
            chosen?.let(::add)
            state.pointed?.let { add(it.sheet) }
            state.near.forEach { add(it.sheet) }
        }
        val order = chosenFirst + map.landmarks
        // Around a chosen note there is room for every name: under its sheet or over it, but not across another that is lit.
        val lit = if (chosen == null) emptyList() else chosenFirst.map { place(map.sheets[it], state.window, camera) }
        val onScreen = HashSet(seen)
        val done = HashSet<Int>()
        var written = 0
        for (i in order) {
            if (i !in onScreen || !done.add(i)) continue
            val sheet = map.sheets[i]
            val special = i in chosenFirst || state.hits?.contains(sheet.note.id) == true || sheet.note.pinned && s > 0.2f && s > state.home.scale * 1.12f
            val may = inside > 0f && light.getOrElse(i) { 1f } > 0.5f && written < NAMES_MOST && (special || rank[i] < if (s < 0.2f || s <= state.home.scale * 1.12f) 1 else if (s < 0.3f) 3 else Int.MAX_VALUE)
            val was = names[sheet.note.id] ?: 0f
            if (!may && was == 0f) continue
            val style = look.label.copy(fontWeight = if (i == chosen) FontWeight.SemiBold else FontWeight.Medium)
            val wide = if (i == chosen) CHOSEN_WIDE else if (s < 0.3f) 104 else (SHEET_WIDTH * s * 1.25f / 32).toInt().coerceIn(4, 8) * 32
            val name = write(look.names[i], if (i == chosen) CHOSEN_NAME else NAME, wide, style) ?: continue
            val cx = x(sheet.x)
            val top = y(sheet.y) + SHEET_HEIGHT * s / 2 * 1.dp.toPx() + 2.dp.toPx()
            var at = Rect(cx - name.size.width / 2f, top, cx + name.size.width / 2f, top + name.size.height)
            if (lit.isNotEmpty() && i != chosen && lit.any { it.overlaps(at.deflate(2.dp.toPx())) }) {
                val over = y(sheet.y) - SHEET_HEIGHT * s / 2 * 1.dp.toPx() - 2.dp.toPx() - name.size.height
                val above = at.translate(0f, over - at.top)
                if (lit.none { it.overlaps(above.deflate(2.dp.toPx())) }) at = above
            }
            // Of a sheet that is in sight, the whole name is.
            val margin = 8.dp.toPx()
            if ((i in chosenFirst || x(sheet.x - SHEET_WIDTH / 2) > 0f && x(sheet.x + SHEET_WIDTH / 2) < size.width) && cx > 0f && cx < size.width && at.width < size.width - margin * 2) {
                val within = at.left.coerceIn(margin, size.width - margin - at.width)
                at = at.translate(within - at.left, 0f)
            }
            val fits = may && at.right > 0 && at.left < size.width && free(Rect(at.left - 3.dp.toPx(), at.top + 2.dp.toPx(), at.right + 3.dp.toPx(), at.bottom - 2.dp.toPx()))
            if (fits) written++
            val alpha = names.towards(sheet.note.id, if (fits) 1f else 0f, from = 0f) * inside * here
            if (alpha <= 0.01f) continue
            // A rim in the colour it stands on keeps it readable over threads and other sheets.
            val rim = grounds.getOrElse(sheet.island) { look.ground }
            drawText(name, rim, at.topLeft, alpha = alpha, drawStyle = Stroke(3.5.dp.toPx(), join = StrokeJoin.Round))
            drawText(name, look.ink, at.topLeft, alpha = alpha)
        }
    }

    /** The picture of a list's row at [place], which gives way to its sheet as the [door] opens. */
    private fun DrawScope.drawRow(row: NoteCard, place: Rect, door: Float) {
        val picture = row.picture ?: return
        val gone = 1f - step(0f, 0.55f, door)
        if (picture.size.width == 0 || gone <= 0f) return
        picture.alpha = gone
        val k = place.width / picture.size.width
        clipRect(place.left, place.top, place.right, place.bottom) {
            withTransform({
                translate(place.left, place.top)
                scale(k, k, Offset.Zero)
            }) { drawLayer(picture) }
        }
    }

    private fun DrawScope.placeEdges(map: NoteMap, camera: MapCamera, chosen: Int?, here: Float, x: (Float) -> Float, y: (Float) -> Float) {
        edges.clear()
        if (chosen == null || here < 1f || state.searching || state.choosing) return
        val room = state.clear
        val top = room.top.dp.toPx() + 8.dp.toPx()
        val foot = size.height - room.bottom.dp.toPx() - 8.dp.toPx()
        val tall = 36.dp.toPx()
        val edge = 8.dp.toPx()
        // The chosen note and its name are never under one, and the others that are lit only where there is no other room.
        fun room(sheet: Int) = place(map.sheets[sheet], state.window, camera).let { it.copy(top = it.top - 4.dp.toPx(), bottom = it.bottom + 24.dp.toPx()) }
        val kept = room(chosen)
        val others = state.near.map { room(it.sheet) }
        state.near.forEachIndexed { i, other ->
            val sheet = map.sheets[other.sheet]
            val tx = x(sheet.x)
            val ty = y(sheet.y)
            val margin = 10.dp.toPx()
            if (tx > -margin && tx < size.width + margin && ty > top - margin && ty < foot + margin) return@forEachIndexed
            if (edges.size >= EDGES_MOST) return@forEachIndexed
            val name = edgeName(other.sheet) ?: return@forEachIndexed
            val wide = name.size.width + 38.dp.toPx()
            val firstLeft = (tx - wide / 2).coerceIn(edge, max(edge, size.width - wide - edge))
            val firstTop = (ty - tall / 2).coerceIn(top, max(top, foot - tall))
            // The nearest room to its place, and where there is none near, over a sheet rather than far from where it points.
            fun spot(clear: List<Rect>, within: Int): Rect? {
                for (n in 0 until within) {
                    val left = firstLeft + ASIDE[n].x.dp.toPx()
                    val at = firstTop + ASIDE[n].y.dp.toPx()
                    if (left < edge - 1f || left + wide > size.width - edge + 1f || at < top - 1f || at > foot - tall + 1f) continue
                    val mine = Rect(left - edge / 2, at - edge / 2, left + wide + edge / 2, at + tall + edge / 2)
                    if (!mine.overlaps(kept) && edges.none { it.at.overlaps(mine) } && clear.none { it.overlaps(mine) }) return Rect(left, at, left + wide, at + tall)
                }
                return null
            }
            val place = spot(others, NEAR_ASIDE) ?: spot(emptyList(), ASIDE.size) ?: return@forEachIndexed
            edges += EdgeName(i, place)
        }
    }

    private fun DrawScope.edgeName(sheet: Int): TextLayoutResult? = write(look.names[sheet], CHOSEN_NAME, 120, look.label.copy(fontWeight = FontWeight.SemiBold))

    private fun DrawScope.drawEdges(map: NoteMap, x: (Float) -> Float, y: (Float) -> Float) {
        val target = if (state.flying || state.chosenSheet == null) 0f else 1f
        told = if (abs(target - told) < 0.012f) target else told + (target - told) * ease
        if (told != target) restless = true
        if (told == 0f) return
        val alpha = told
        val arrow = Path()
        for (edge in edges) {
            val other = state.near.getOrNull(edge.index) ?: continue
            val name = edgeName(other.sheet) ?: continue
            val sheet = map.sheets[other.sheet]
            val tx = x(sheet.x)
            val ty = y(sheet.y)
            val place = edge.at
            val left = place.left
            val at = place.top
            val tall = place.height
            val dotted = other.hint != null
            drawRoundRect(if (dotted) look.ground else look.accent, place.topLeft, place.size, CornerRadius(tall / 2), alpha = alpha)
            if (dotted) drawRoundRect(look.accent, place.topLeft, place.size, CornerRadius(tall / 2), alpha = alpha, style = Stroke(1.5.dp.toPx()))
            val ink = if (dotted) look.accent else look.onAccent
            // The arrow is on the side the note is on.
            val end = tx > place.center.x
            drawText(name, ink, Offset(if (end) left + 14.dp.toPx() else left + 24.dp.toPx(), at + (tall - name.size.height) / 2), alpha = alpha)
            val ax = if (end) place.right - 14.dp.toPx() else left + 14.dp.toPx()
            val u = 1.dp.toPx()
            arrow.rewind()
            arrow.moveTo(-4 * u, 0f)
            arrow.lineTo(5 * u, 0f)
            arrow.moveTo(1 * u, -4 * u)
            arrow.lineTo(5 * u, 0f)
            arrow.lineTo(1 * u, 4 * u)
            withTransform({
                translate(ax, place.center.y)
                rotate(atan2(ty - place.center.y, tx - ax) * 180f / kotlin.math.PI.toFloat(), Offset.Zero)
            }) { drawPath(arrow, ink, alpha, style = Stroke(2 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }

    private fun DrawScope.place(sheet: MapSheet, window: MapWindow, camera: MapCamera): Rect {
        val unit = 1.dp.toPx()
        val halfWidth = SHEET_WIDTH * camera.scale / 2 * unit
        val halfHeight = SHEET_HEIGHT * camera.scale / 2 * unit
        val cx = window.across(camera, sheet.x) * unit
        val cy = window.down(camera, sheet.y) * unit
        return Rect(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight)
    }

    /**
     * One sheet in [place], [s] of its own size: from afar a scrap of paper, then ruled as if written on, and from [near] with
     * the note's own words. [row] is how much of a row of the list it still is.
     */
    private fun DrawScope.drawSheet(sheet: MapSheet, i: Int, place: Rect, s: Float, near: Float, lit: Float, alpha: Float, row: Float, card: NoteCard?, pointed: Boolean, state: NoteMapState) {
        val fill = paperOf(sheet, i, state).let { if (card != null) lerp(it, card.color, row) else it }
        val shows = lit * alpha
        if (place.width < 17.dp.toPx() && row == 0f && i != state.chosenSheet) {
            val k = if (s < state.camera.scale) s / state.camera.scale else 1f
            drawRoundRect(fill, place.center - Offset(place.width, place.height) * k / 2f, place.size * k, CornerRadius(1.5.dp.toPx()), alpha = shows)
            return
        }
        val k = if (row == 0f) (s / state.camera.scale).coerceAtMost(1f) else 1f
        rotate(sheetTilt(sheet, state.camera.scale) * (1f - row), place.center) {
            scale(k, k, place.center) {
                drawPaper(place, fill, lerp(max(1.5f, 11f * min(s, 1.6f)).dp.toPx(), (card?.corner ?: 11.dp).toPx(), row), shows, pointed, s)
                if (row < 0.7f) drawInside(sheet, i, place, s, near, shows * (1f - row / 0.7f), state)
            }
        }
    }

    private fun DrawScope.drawPaper(place: Rect, fill: Color, corner: Float, alpha: Float, marked: Boolean, s: Float) {
        if (alpha > 0.5f) {
            drawRoundRect(Color.Black, place.topLeft + Offset(0f, max(1f, 1.6f * s).dp.toPx()), place.size, CornerRadius(corner), alpha = alpha * if (look.dark) 0.3f else 0.08f)
        }
        drawRoundRect(fill, place.topLeft, place.size, CornerRadius(corner), alpha = alpha)
        if (marked) drawRoundRect(look.accent, place.topLeft, place.size, CornerRadius(corner), alpha = alpha, style = Stroke(3.dp.toPx()))
    }

    private fun DrawScope.drawInside(sheet: MapSheet, i: Int, place: Rect, s: Float, near: Float, alpha: Float, state: NoteMapState) {
        val note = sheet.note
        val rtl = look.names[i].firstOrNull { it.isLetter() }?.let { it in '\u0590'..'\u08FF' } ?: look.rtl
        val w = place.width
        val h = place.height
        // The ruled lines are gone before the words come, so the two are never read together.
        val worded = step(0.4f, 1f, near)
        if (near < 0.5f) {
            val ruled = alpha * (1f - near * 2) * 0.8f
            val tall = h / 7
            if (note.details.locked) {
                val side = h * 0.36f
                translate(place.center.x - side / 2, place.center.y - side / 2) { with(look.lock) { draw(Size(side, side), ruled, androidx.compose.ui.graphics.ColorFilter.tint(look.quietInk)) } }
            } else {
                // As many lines as the note has something to say, and a picture where it has one.
                val picture = note.thumbnail != null
                val rows = if (look.words[i].isEmpty()) 1 else if (look.words[i].length < 40) 2 else 3
                for (row in 0 until rows) {
                    val wide = w * (if (row == 0) 0.52f else if (row == rows - 1) 0.62f else 0.74f) * if (picture) 0.62f else 1f
                    val left = if (rtl) place.right - w * 0.12f - wide else place.left + w * 0.12f
                    drawRoundRect(look.line, Offset(left, place.top + h * 0.23f + row * tall * 1.75f), Size(wide, max(0.8.dp.toPx(), tall * 0.55f)), CornerRadius(tall * 0.28f), alpha = ruled)
                }
                if (picture) {
                    val side = h * 0.44f
                    val left = if (rtl) place.left + w * 0.1f else place.right - w * 0.1f - side
                    drawRoundRect(look.islands[sheet.island].dot, Offset(left, place.top + h * 0.26f), Size(side, side), CornerRadius(3f * s * 1.dp.toPx()), alpha = ruled * 0.4f)
                }
            }
        }
        if (worded > 0f) {
            val title = write(look.names[i], INSIDE, SHEET_WIDTH.toInt() - 22, look.label.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Start), lines = 2, dp = true)
            val words = look.words[i].ifEmpty { null }?.let {
                write(it, WORDS, SHEET_WIDTH.toInt() - 22, look.label.copy(fontSize = 9.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Normal, textAlign = TextAlign.Start), lines = if ((title?.lineCount ?: 1) > 1) 2 else 3, dp = true)
            }
            val ink = if (state.lens == MapLens.Recent && !look.dark) Color(0xFF10201A) else look.ink
            withTransform({
                translate(place.left, place.top)
                scale(s, s, Offset.Zero)
            }) {
                val edge = 11.dp.toPx()
                val room = SHEET_WIDTH.dp.toPx()
                var top = 10.dp.toPx()
                title?.let {
                    drawText(it, ink, Offset(if (it.isRtl()) room - edge - it.size.width else edge, top), alpha = alpha * worded)
                    top += it.size.height + 2.dp.toPx()
                }
                words?.let { drawText(it, ink, Offset(if (it.isRtl()) room - edge - it.size.width else edge, top), alpha = alpha * worded * 0.76f) }
            }
        }
        if (note.pinned && w > 24.dp.toPx()) {
            val at = Offset(if (look.rtl) place.left + w * 0.1f else place.right - w * 0.1f, place.top + 1.dp.toPx())
            drawCircle(look.islands[sheet.island].dot, max(2.5f, 5f * min(1f, s * 1.4f)).dp.toPx(), at, alpha = alpha)
        }
        if (state.lens == MapLens.Todos && note.openTodos > 0 && w > 30.dp.toPx()) {
            val count = write(if (note.openTodos > 99) "99+" else note.openTodos.toString(), COUNT, 40, look.label.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)) ?: return
            val tall = count.size.height + 2.dp.toPx()
            val wide = max(tall, count.size.width + 9.dp.toPx())
            val left = if (look.rtl) place.right - wide * 0.7f else place.left - wide * 0.3f
            val top = place.top - tall * 0.4f
            drawRoundRect(look.accent, Offset(left, top), Size(wide, tall), CornerRadius(tall / 2), alpha = alpha)
            drawText(count, look.onAccent, Offset(left + (wide - count.size.width) / 2, top + 1.dp.toPx()), alpha = alpha)
        }
    }

    private fun TextLayoutResult.isRtl() = layoutInput.text.isNotEmpty() && getParagraphDirection(0) == androidx.compose.ui.text.style.ResolvedTextDirection.Rtl

    private fun paperOf(sheet: MapSheet, i: Int, state: NoteMapState): Color = paperColor(look, sheet, i, state)

    private fun DrawScope.drawAlone(i: Int) {
        val sheet = state.map.sheets.getOrNull(i) ?: return
        budget = 4
        short = false
        val place = Rect(Offset.Zero, size)
        drawPaper(place, paperOf(sheet, i, state), 11.dp.toPx(), 1f, i == state.pointed?.sheet, 1f)
        if (i == state.chosenSheet) drawRoundRect(look.accent, place.topLeft, place.size, CornerRadius(11.dp.toPx()), style = Stroke(2.5.dp.toPx()))
        drawInside(sheet, i, place, 1f, reading(state.camera.scale), 1f, state)
    }

    private companion object {
        const val SETTLE_MS = 75f
        const val WORDS_KEPT = 900
        const val WORDS_A_FRAME = 10
        const val NAMES_MOST = 70
        const val EDGES_MOST = 6
        const val ISLAND = 0
        const val NAME = 1
        const val CHOSEN_NAME = 2
        const val CHOSEN_WIDE = 200
        const val INSIDE = 3
        const val WORDS = 4
        const val COUNT = 5
    }
}

/** Steps away from a place, in dp, the nearest first. */
private val ASIDE: List<Offset> = buildList { for (x in -8..8) for (y in -30..30) add(Offset(x * 20f, y * 8f)) }.sortedBy { hypot(it.x, it.y) }

/** How many of them are near enough that a name still seems to come from where it points. */
private val NEAR_ASIDE = ASIDE.count { hypot(it.x, it.y) <= 230f }

/** How far the words on a sheet have taken the place of the lines that stand for them. */
internal fun reading(scale: Float): Float = step(WORDS_FROM, WORDS_FROM * 1.12f, scale)

/** How askew a sheet lies, in degrees: less from near, where its words are read. */
internal fun sheetTilt(sheet: MapSheet, scale: Float): Float = sheet.tilt * (1f - reading(scale) * 0.6f)

/** What a sheet is filled with: the note's own colour, or how lately it was written in. */
internal fun paperColor(look: MapLook, sheet: MapSheet, i: Int, state: NoteMapState): Color {
    if (state.lens != MapLens.Recent) return look.papers.getOrNull(i) ?: look.paper
    val now = state.until ?: look.now
    val days = (now - min(sheet.note.updatedAt, now)) / DAY_MS
    return lerp(look.paper, look.fresh, exp(-days / 70f))
}

private const val DAY_MS = 86_400_000f

/** The lines of a map, made once for it and for the moment it is shown at. */
private class MapLines(val map: NoteMap, val until: Long?) {
    private fun there(sheet: Int) = until == null || map.sheets[sheet].note.createdAt <= until

    val peopled = BooleanArray(map.islands.size) { i -> map.islands[i].sheets.any(::there) }
    val shores = map.islands.map { smoothShore(it.shore) }
    val within = Path()
    val across = Path()
    val bridges = map.bridges.map { bridge ->
        val a = map.islands[bridge.a]
        val b = map.islands[bridge.b]
        Path().apply {
            moveTo(a.middleX, a.middleY)
            quadraticTo((a.middleX + b.middleX) / 2 + (b.middleY - a.middleY) * 0.13f, (a.middleY + b.middleY) / 2 - (b.middleX - a.middleX) * 0.13f, b.middleX, b.middleY)
        }
    }

    init {
        for (thread in map.threads) {
            if (!there(thread.a) || !there(thread.b)) continue
            val a = map.sheets[thread.a]
            val b = map.sheets[thread.b]
            (if (a.island == b.island) within else across).thread(a, b)
        }
    }
}

private fun Path.thread(a: MapSheet, b: MapSheet) {
    moveTo(a.x, a.y)
    quadraticTo((a.x + b.x) / 2 + (b.y - a.y) * 0.1f, (a.y + b.y) / 2 - (b.x - a.x) * 0.1f, b.x, b.y)
}

internal fun threadBetween(a: MapSheet, b: MapSheet): Path = Path().apply { thread(a, b) }

/** A shore without corners, through the middles of the lines between [corners] and bent towards each corner. */
internal fun smoothShore(corners: List<Float>): Path = Path().apply {
    val n = corners.size / 2
    if (n == 0) return@apply
    fun x(i: Int) = corners[(i % n) * 2]
    fun y(i: Int) = corners[(i % n) * 2 + 1]
    moveTo((x(0) + x(1)) / 2, (y(0) + y(1)) / 2)
    for (i in 1..n) quadraticTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2)
    close()
}
