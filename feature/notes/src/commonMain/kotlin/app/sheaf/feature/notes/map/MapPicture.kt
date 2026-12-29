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
import androidx.compose.ui.graphics.drawscope.Fill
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

/** What the map is drawn with. [islands], [parts] and [papers] go by their places in the map; a paper is null when it is plain. */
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
    /** Says how long ago a note was written in, in a word or two. */
    val ago: (Long) -> String,
    val plain: IslandLook,
    val islands: List<IslandLook>,
    val parts: List<IslandLook>,
    val papers: List<Color?>,
    val islandNames: List<String>,
    /** What the place of a sheet is called: its neighbourhood, or its island where that has no name of its own. */
    val partNames: List<String>,
    val names: List<String>,
    /** What stands under the name in a sheet seen from near; a locked note's says only that. */
    val words: List<String>,
    val label: TextStyle,
    val dark: Boolean,
    val rtl: Boolean,
    val lock: Painter,
    val pin: Painter,
    private val of: (NoteMap) -> MapLook,
) {
    /** The same look for [other]: notes can change after a frame was composed and before it is drawn. */
    fun on(other: NoteMap): MapLook = if (map === other) this else of(other)
}

/**
 * Between these parts of a sheet's way to its row the words of the one give way to the other's. They cross in the middle, so
 * that no sheet goes blank on the way.
 */
private const val ROW_FROM = 0.42f
private const val ROW_UNTIL = 0.78f

/** How much of the way from [from] to [to] this is, 0 to 1, eased at both ends. */
internal fun step(from: Float, to: Float, at: Float): Float = ((at - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Draws [state]'s map. It is one drawing: a frame of moving over it composes, measures and places nothing. */
internal fun Modifier.noteMap(state: NoteMapState, look: MapLook, measurer: TextMeasurer): Modifier =
    this then NoteMapElement(state, look, measurer, only = null)

/** Draws sheet [only] of [state]'s map alone, as large as this, for the node a note's page grows out of. */
internal fun Modifier.mapSheet(state: NoteMapState, look: MapLook, measurer: TextMeasurer, only: Int): Modifier =
    this then NoteMapElement(state, look, measurer, only)

private data class NoteMapElement(val state: NoteMapState, val look: MapLook, val measurer: TextMeasurer, val only: Int?) : ModifierNodeElement<NoteMapNode>() {
    override fun create() = NoteMapNode(state, look, measurer, only)

    override fun update(node: NoteMapNode) {
        node.state = state
        if (node.measurer !== measurer || node.look.label != look.label) node.forgetWords()
        node.look = look
        node.measurer = measurer
        node.only = only
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "noteMap"
    }
}

private class NoteMapNode(var state: NoteMapState, var look: MapLook, var measurer: TextMeasurer, var only: Int?) : Modifier.Node(), DrawModifierNode {
    // What the eye sees on its way to what is meant, so that lighting up, dimming and names coming and going are seen to happen.
    // The first two go by the sheets of the map they were drawn for.
    private var light = FloatArray(0)
    private var there = FloatArray(0)
    private val peopled = HashMap<String, Float>()
    private var islandNames = HashMap<String, Float>()
    private val namesWere = HashMap<String, IslandName>()

    /** How much each paper waits at the edge, away from its place. */
    private var asides = HashMap<NoteId, Float>()
    private var drawnFor: NoteMap? = null
    private var frame = 0L
    private var ease = 1f
    private var restless = false
    private var waiting = false

    private val texts = LinkedHashMap<Words, TextLayoutResult>()
    private var budget = 0
    private var short = false

    private var lines: MapLines? = null
    private val taken = ArrayList<Rect>()

    /** How far sheets without a paper's room show their names small, instead of lines that stand for words. */
    private var plain = 0f

    /** How many did so in this frame: a wall of a window has room for more of them than are kept measured. */
    private var smalls = 0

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

    /** The same for one of an array's; what isn't in sight is there at once. */
    private fun FloatArray.towards(i: Int, target: Float, seen: Boolean): Float {
        val was = this[i]
        val next = if (!seen || was.isNaN() || abs(target - was) < 0.012f) target else was + (target - was) * ease
        if (next != target) restless = true
        this[i] = next
        return next
    }

    private fun FloatArray.on(next: NoteMap, before: NoteMap?) = FloatArray(next.sheets.size) { i -> before?.find(next.sheets[i].note.id)?.let(::getOrNull) ?: Float.NaN }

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
        if (texts.size > WORDS_KEPT) texts.keys.take(WORDS_KEPT / 4).forEach(texts::remove)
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
        } else if (door > 0f || state.rows.isNotEmpty()) {
            // Also in the frame the door shuts in: the rows are still this picture's until it hands them back, a frame later.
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
        smalls = 0
        budget = if (door < 1f) 4 else WORDS_A_FRAME
        if (drawnFor !== map) {
            if (drawnFor == null) ease = 1f
            light = light.on(map, drawnFor)
            there = there.on(map, drawnFor)
            drawnFor = map
        }
        // It comes a step nearer than it will stay, and goes back the same way.
        val camera = if (door < 1f) MapCamera.between(state.camera.let { it.copy(scale = it.scale * 1.12f) }, state.camera, door) else state.camera
        val s = camera.scale
        val here = if (door < 1f) step(0.15f, 0.9f, door) else 1f
        val quiet = state.quiet
        val until = state.until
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
        fun landing(ground: Color, island: Int) = if (state.landing == island) lerp(ground, look.islands[island].dot, 0.3f) else ground
        fun ground(kind: IslandKind, full: Color, under: Color, peopled: Boolean): Color = lerp(under, full, here * this@NoteMapNode.peopled.towards(kind.key, if (peopled) 1f else 0f))
        val grounds = map.islands.mapIndexed { i, island -> ground(island.kind, landing(look.islands[i].ground, i), look.ground, drawn.peopled[i]) }
        val partGrounds = map.parts.mapIndexed { i, part ->
            if (part.within == null) grounds[map.islandOf(i)] else ground(part.kind, landing(look.parts[i].ground, part.within), grounds[part.within], drawn.partsPeopled[i])
        }
        fun DrawScope.land(shore: Path, edge: Float, ground: Color, alpha: Float) {
            if (ground == look.ground) return
            drawPath(shore, ground, alpha, Stroke(edge * 2, join = StrokeJoin.Round, cap = StrokeCap.Round))
            drawPath(shore, ground, alpha)
        }
        fun DrawScope.parts(alpha: Float) = map.parts.forEachIndexed { i, part -> land(drawn.parts[i], part.edge, partGrounds[i], alpha) }
        onMap {
            map.islands.forEachIndexed { i, island -> if (island !in map.parts) land(drawn.shores[i], island.edge, grounds[i], 1f) }
            parts(1f)
            if (far > 0f && !quiet) {
                map.bridges.indices.forEach { i ->
                    if (drawn.spans[i] > 0) drawPath(drawn.bridges[i], look.ink, 0.3f * far * here, Stroke((1.2f + min(5f, drawn.spans[i] * 0.6f)) / s, cap = StrokeCap.Round))
                }
                parts(far)
            }
            val hair = Stroke(1.1f / s, cap = StrokeCap.Round)
            if (!quiet) {
                drawPath(drawn.within, look.ink, 0.3f * here, hair)
                if (far < 1f) drawPath(drawn.across, look.ink, 0.28f * (1f - far) * here, hair)
            } else if (state.hits != null) {
                drawPath(drawn.across, look.ink, 0.05f * here, hair)
            }
        }

        // Who shows a name, and where. Those around the chosen note come to it from wherever they are.
        val near = reading(s)
        val papers = papers(map, camera, near, here, quiet, chosen)

        // The sheets. Those that come out of the list's rows go last, over the others, but for the ones with a name.
        val rows = if (door < 1f) state.rows.entries.mapNotNull { (id, row) -> map.find(id)?.let { it to row } }.toMap() else emptyMap()
        val inNode = state.nodes
        val inHand = map.find(state.carried?.note)
        fun sheet(i: Int, paper: Paper?) {
            val sheet = map.sheets[i]
            val row = rows[i]
            val at = paper?.at ?: place(sheet, window, camera)
            val seen = at.right >= 0 && at.left <= w && at.bottom >= 0 && at.top <= h
            val born = this@NoteMapNode.there.towards(i, if (state.there(i)) 1f else 0f, seen)
            val lit = this@NoteMapNode.light.towards(i, light.getOrElse(i) { 1f }, seen || row != null)
            if (row == null && (!seen || born <= 0f)) return
            val from = row?.let { state.boundsOf(it) }
            if (from != null && place(sheet, window, state.camera).let { it.right < 0 || it.left > w || it.bottom < 0 || it.top > h }) {
                // From near, most sheets are out of sight, and their rows only sink away where they are.
                val less = 0.04f * door
                return drawRow(row, Rect(from.left + from.width * less, from.top + from.height * less, from.right - from.width * less, from.bottom - from.height * less), door)
            }
            val place = if (from != null) lerp(from, at, door) else at
            if (place.right < 0 || place.left > w || place.bottom < 0 || place.top > h) return
            // Drawn by its own node, which the note's page comes out of.
            if (i in inNode && door == 1f || i == inHand) return
            // A pinned card at the edge shows less of itself than there is, so its sheet comes in under it as it leaves.
            val shows = if (from != null) step(0f, 0.12f, door) else here * (if (row != null) 1f else born)
            val marked = i == pointed?.sheet || state.still && i == state.chosenSheet || sheet.note.id == state.entering || sheet.note.id == state.hovered
            drawSheet(sheet, i, place, s * (if (from == null) lerp(0.3f, 1f, born) else 1f), near, lit, shows, if (from != null) 1f - door else 0f, row, marked, paper)
            if (row != null && from != null) drawRow(row, place, door)
        }
        for (i in map.sheets.indices) if (i !in rows && i !in papers) sheet(i, null)
        for (i in rows.keys) if (i !in papers) sheet(i, null)
        // Over what is dimmed: a thread that went under it would look torn, or like a suggestion's dots.
        if (chosen != null) drawThreads(map, papers, chosen, camera, here)
        drawIslandNames(map, camera, here, quiet, grounds, partGrounds)
        // The ones that matter most last, over the others.
        for ((i, paper) in papers.entries.reversed()) sheet(i, paper)
        state.carried?.let { drawCarried(map, it) }
        if (restless || short) again() else frame = 0L
    }

    /** The sheet in the hand: a little larger and higher than the rest, straight, and over all of them. */
    private fun DrawScope.drawCarried(map: NoteMap, hand: Carried) {
        val i = map.find(hand.note) ?: return
        val name = nameOf(i, 1f) ?: return
        val unit = 1.dp.toPx()
        val tag = paperSize(name, false) * unit * 1.12f
        val at = hand.at * unit
        // Over the finger and not under it.
        val place = Rect(Offset(at.x - tag.width / 2, at.y - tag.height * if (hand.landing) 0.5f else 0.9f), tag)
        for (n in 1..3) drawRoundRect(Color.Black, place.topLeft + Offset(0f, n * 3 * unit), place.size, CornerRadius(12 * unit), alpha = if (look.dark) 0.2f else 0.07f)
        drawPaper(place, paperColor(look, i), 12 * unit, 1f, marked = hand.over != null, 1f)
        drawName(Paper(name, place, place.center, 1f, 0f, hint = false), place, 1f)
    }

    /** A sheet as large as its [name] needs, at [at]. [grown] is how far it is that and not just a sheet, [aside] how much it waits at the edge, away from [home]. */
    private class Paper(val name: TextLayoutResult?, val at: Rect, val home: Offset, val grown: Float, val aside: Float, val hint: Boolean)

    /** Where a paper is meant to be: how far from its place, and whether that is at the edge because its place is out of sight. */
    private class Goal(val off: Offset, val aside: Boolean, val chosen: Boolean = false)

    /**
     * The sheets that show their names, whatever the zoom, as papers just large enough for them; the first matter most. From
     * afar those are the few that stand for each island. Around a chosen note they are the ones it goes with, and one whose
     * place is out of sight comes as far as the edge.
     */
    private fun DrawScope.papers(map: NoteMap, camera: MapCamera, near: Float, here: Float, quiet: Boolean, chosen: Int?): Map<Int, Paper> {
        // Where they go is found for where a flight will land, so that nothing looks for a place on the way.
        val aim = state.aim ?: camera
        val s = aim.scale
        val window = state.window
        val room = state.clear
        val unit = 1.dp.toPx()
        val gap = 5 * unit
        val clear = Rect((room.left + 8f) * unit, (room.top + 4f) * unit, size.width - (room.right + 8f) * unit, size.height - (room.bottom + 6f) * unit)
        val goals = LinkedHashMap<Int, Goal>()
        taken.clear()
        val worded = 1f - reading(s)
        val center = chosen?.let { map.sheets[it] }
        if (chosen != null && center != null) {
            val tag = chosenName(chosen)
            if (tag != null) {
                state.tags[center.note.id] = paperSize(tag, false)
                val at = state.heldPaper(center, state.tags.getValue(center.note.id), worded, aim)
                val mine = Rect(at.left * unit, at.top * unit, at.right * unit, at.bottom * unit)
                goals[chosen] = Goal(mine.center - place(center, window, aim).center, aside = false, chosen = true)
                taken += mine.inflate(gap)
            }
        }
        if (chosen != null && (!state.busy || state.joining != null)) {
            val pointed = state.pointed
            var edges = 0
            val around = state.near
            var missed = 0
            for (other in if (pointed == null) around else listOf(pointed) + around) {
                if (other.sheet in goals || goals.size > AROUND_MOST || missed > MISSED_MOST) continue
                val sheet = map.sheets[other.sheet]
                val own = place(sheet, window, aim)
                val aside = !clear.contains(own.center)
                if (aside && edges >= EDGES_MOST) continue
                val name = nameOf(other.sheet, s) ?: continue
                val tag = paperSize(name, aside && !state.still) * unit
                val much = if (aside) tag else Size(max(own.width, lerp(own.width, tag.width, worded)), max(own.height, lerp(own.height, tag.height, worded)))
                val cx = own.center.x.coerceIn(clear.left + much.width / 2, max(clear.left + much.width / 2, clear.right - much.width / 2))
                val cy = own.center.y.coerceIn(clear.top + much.height / 2, max(clear.top + much.height / 2, clear.bottom - much.height / 2))
                val whole = free(Rect(cx - much.width / 2, cy - much.height / 2, cx + much.width / 2, cy + much.height / 2), clear, gap, if (aside) ASIDE.size else NEAR_ASIDE)
                // Without the room for all of it there still is some for its name, as if its place were out of sight.
                val slip = paperSize(name, !state.still) * unit
                val spot = whole ?: free(Rect(cx - slip.width / 2, cy - slip.height / 2, cx + slip.width / 2, cy + slip.height / 2), clear, gap, ASIDE.size)
                if (spot == null) {
                    missed++
                    continue
                }
                if (aside) edges++
                goals[other.sheet] = Goal(spot.center - own.center, aside || whole == null)
            }
        }
        if (!quiet || state.hits != null) {
            // The names of the islands have their places first, but for what is searched for, which they make room for.
            if (state.hits == null) placeNames(map, aim, arrayListOf(underBar())).forEach { taken += it.at.inflate(gap / 2) }
            val hits = state.hits
            var most = NAMES_MOST
            // How much of its part of the map names may cover: from afar, the paper is what makes it one.
            val covered = FloatArray(map.parts.size)
            // What was just put down says where it is before all others.
            val landed = map.find(state.landed)
            for (i in if (landed == null) map.landmarks else listOf(landed) + (map.landmarks - landed)) {
                val sheet = map.sheets[i]
                var asked = false
                if (most <= 0) break
                if (!state.there(i) || worded == 0f) continue
                if (hits != null) {
                    if (sheet.note.id !in hits) continue
                } else {
                    // A lens that lights a few is asked which ones they are, whatever they are to their island.
                    asked = state.lens == MapLens.Recent || state.lens == MapLens.Todos
                    if (i != landed && sheet.note.id != state.hovered && !asked && map.ranks[i] >= (if (s < 0.3f) 3 else if (s < 0.45f) 6 else Int.MAX_VALUE)) continue
                    if (!state.shownBy(state.lens, i)) continue
                }
                val own = place(sheet, window, aim)
                if (own.right < 0 || own.left > size.width || own.bottom < clear.top || own.top > clear.bottom) continue
                val island = map.parts[sheet.part]
                // The island is called after this one already.
                if ((island.kind as? IslandKind.Around)?.note == sheet.note.id && hits == null) continue
                val name = nameOf(i, s) ?: continue
                val tag = paperSize(name, false) * unit
                val wide = max(own.width, lerp(own.width, tag.width, worded))
                val tall = max(own.height, lerp(own.height, tag.height, worded))
                // On its island and nowhere else, and in the window.
                fun within(at: Float, half: Float, from: Float, to: Float) = if (to - from < half * 2) (from + to) / 2 else at.coerceIn(from + half, to - half)
                val cx = within(within(own.center.x, wide / 2, window.across(aim, island.left) * unit, window.across(aim, island.right) * unit), wide / 2, clear.left - 4 * unit, clear.right + 4 * unit)
                val cy = within(own.center.y, tall / 2, window.down(aim, island.top) * unit, window.down(aim, island.bottom) * unit)
                // The day on its corner needs room as well, for which it may move down a little.
                val day = if (state.lens == MapLens.Recent && hits == null) 15.sp.toPx() else 0f
                fun hidden(at: Rect) = taken.any { it.overlaps(Rect(at.left - day, at.top - day, at.right + day, at.bottom)) }
                val spot = Rect(cx - wide / 2, cy - tall / 2, cx + wide / 2, cy + tall / 2).let { at -> if (day > 0f && hidden(at)) at.translate(0f, day * 1.4f) else at }
                // A name that would have to go far from its sheet would be another's.
                if (abs(cx - own.center.x) > max(own.width, wide * 0.5f) || spot.top < clear.top - gap || hidden(spot)) continue
                if (hits == null && s < 0.45f && !asked && i != landed && sheet.note.id != state.hovered) {
                    covered[sheet.part] += wide * tall
                    val whole = (island.right - island.left) * (island.bottom - island.top) * s * s * unit * unit
                    if (covered[sheet.part] > whole * COVERED_MOST) continue
                }
                taken += spot.inflate(gap / 2)
                goals[i] = Goal(spot.center - own.center, aside = false)
                most--
            }
        }

        // The rest say theirs in the room they have, once that is enough for a word or two.
        plain = if (!quiet) step(0.4f, 0.46f, camera.scale) * worded else 0f

        val result = LinkedHashMap<Int, Paper>()
        state.papers.clear()
        val still = state.grown.keys.mapNotNull(map::find).filter { it !in goals }
        if (state.held.isNotEmpty() && state.held.keys.any { id -> state.nodes.none { map.sheets[it].note.id == id } }) state.held.clear()
        for (i in goals.keys + still) {
            val sheet = map.sheets[i]
            val id = sheet.note.id
            val goal = goals[i]
            val grown = state.grown.towards(id, if (goal == null) 0f else 1f, from = 0f)
            val aside = asides.towards(id, if (goal?.aside == true) 1f else 0f, from = 0f)
            val home = place(sheet, window, camera)
            val to = goal?.off ?: Offset.Zero
            val was = (state.offs[id] ?: Offset.Zero) * unit
            val off = if ((to - was).getDistance() < unit / 2) to else (was + (to - was) * ease).also { restless = true }
            state.offs[id] = off / unit
            if (grown <= 0f) {
                state.grown -= id
                state.offs -= id
                asides -= id
                state.tags -= id
                continue
            }
            val held = goal?.chosen == true
            val name = if (held) chosenName(i) else nameOf(i, s)
            val hint = chosen != null && state.near.any { it.sheet == i && it.hint != null }
            val at = if (held) {
                state.heldPaper(sheet, state.tags.getValue(id), grown * (1f - near), camera).let { Rect(it.left * unit, it.top * unit, it.right * unit, it.bottom * unit) }
            } else {
                val tag = (name?.let { paperSize(it, goal?.aside == true && !state.still) } ?: state.tags[id] ?: Size.Zero).also { state.tags[id] = it } * unit
                val much = grown * (1f - near)
                val wide = lerp(max(home.width, lerp(home.width, tag.width, much)), tag.width, aside)
                val tall = lerp(max(home.height, lerp(home.height, tag.height, much)), tag.height, aside)
                val middle = home.center + off
                Rect(middle.x - wide / 2, middle.y - tall / 2, middle.x + wide / 2, middle.y + tall / 2)
            }
            if (i in state.nodes) HeldPaper(state.tags[id] ?: Size.Zero, grown, off / unit).let { if (state.held[id] != it) state.held[id] = it }
            result[i] = Paper(name, at, home.center, grown, aside, hint)
            if (goal != null && here == 1f) state.papers += NamedPaper(id, at, goal.aside)
        }
        return result
    }

    /** The nearest room to [first] in [clear] where it lies on none that has its place already; it is taken then. */
    private fun DrawScope.free(first: Rect, clear: Rect, gap: Float, within: Int): Rect? {
        for (n in 0 until within) {
            val at = first.translate(ASIDE[n].x.dp.toPx(), ASIDE[n].y.dp.toPx())
            if (at.left < clear.left - 1f || at.right > clear.right + 1f || at.top < clear.top - 1f || at.bottom > clear.bottom + 1f) continue
            if (taken.none { it.overlaps(at) }) return at.also { taken += it.inflate(gap) }
        }
        return null
    }

    private fun DrawScope.nameOf(i: Int, s: Float): TextLayoutResult? = write(look.names[i], NAME, width(if (s < 0.3f) 92 else 112), look.label, lines = 2)

    /** A width for names as large as letters are set, though not wider than a phone has room for. */
    private fun DrawScope.width(of: Int): Int = (of * fontScale.coerceIn(1f, 1.4f)).toInt()

    /** The longest of its lines: two of them are measured as wide as they might have been. */
    private fun TextLayoutResult.widest(): Float = if (lineCount < 2) size.width.toFloat() else (0 until lineCount).maxOf { getLineRight(it) - getLineLeft(it) }

    /** The room a paper needs for its [name], in dp, and for an [arrow] beside it. */
    private fun DrawScope.paperSize(name: TextLayoutResult, arrow: Boolean): Size =
        Size(max(44f, name.widest().toDp().value + 18f) + if (arrow) ARROW_ROOM else 0f, name.size.height.toDp().value + 12f)

    /** From the chosen note to each of the others as it lies now: whole for a link, in dots for what is only suggested. */
    private fun DrawScope.drawThreads(map: NoteMap, papers: Map<Int, Paper>, chosen: Int, camera: MapCamera, here: Float) {
        val unit = 1.dp.toPx()
        val dots = PathEffect.dashPathEffect(floatArrayOf(0.1f * unit, 7f * unit))
        fun middle(i: Int) = papers[i]?.at?.center ?: place(map.sheets[i], state.window, camera).center
        val from = middle(chosen)
        state.near.forEachIndexed { i, other ->
            // A thread to nowhere in sight would only be asked about.
            if (other.sheet !in papers && here == 1f && !state.moving) return@forEachIndexed
            val to = middle(other.sheet)
            // The same bend whichever of the two is chosen, or one that keeps clear of the others' names.
            val usual = if ((other.thread?.a ?: other.hint!!.a) == chosen) 0.1f else -0.1f
            fun met(bend: Float) = crossed(from, to, usual * bend, papers, chosen, other.sheet)
            val best = if (other.sheet !in papers) 1f else BENDS.firstOrNull { met(it) == 0 } ?: BENDS.minBy(::met)
            val turn = bends.towards(map.sheets[other.sheet].note.id, usual * best)
            thread.rewind()
            thread.moveTo(from.x, from.y)
            thread.quadraticTo((from.x + to.x) / 2 + (to.y - from.y) * turn, (from.y + to.y) / 2 - (to.x - from.x) * turn, to.x, to.y)
            // While two are looked at, what is between the others is only told of.
            val lit = if (state.pointed.let { it == null || it.sheet == other.sheet }) 1f else 0.45f
            drawPath(thread, look.accent, here * lit, Stroke((if (i == state.card - 1) 4f else 2f) * unit, cap = StrokeCap.Round, pathEffect = dots.takeIf { other.hint != null }))
        }
    }

    /** How many papers other than its two ends a thread bent by [turn] would run behind. */
    private fun crossed(from: Offset, to: Offset, turn: Float, papers: Map<Int, Paper>, a: Int, b: Int): Int {
        val by = Offset((from.x + to.x) / 2 + (to.y - from.y) * turn, (from.y + to.y) / 2 - (to.x - from.x) * turn)
        return papers.count { (i, paper) ->
            i != a && i != b && (1..31).any { n ->
                val t = n / 32f
                paper.at.contains(from * ((1 - t) * (1 - t)) + by * (2 * t * (1 - t)) + to * (t * t))
            }
        }
    }

    private val bends = HashMap<NoteId, Float>()
    private val thread = Path()

    /** A name [at] its place on the map, [large] of the size it was measured in; [inside] when it stands on the papers it is for. */
    private class IslandName(val island: MapIsland, val text: TextLayoutResult, val at: Rect, val large: Float, val inside: Boolean)

    /** What has its name on the map, with that name: the islands first, and then the neighbourhoods. */
    private fun namedGrounds(map: NoteMap): List<Pair<MapIsland, String>> =
        // A name for all there is stands at the top of the window already.
        (if (map.islands.size == 1) emptyList() else map.islands.mapIndexed { i, island -> island to look.islandNames[i] }) +
            map.parts.indices.filter(map::isNamedHood).map { map.parts[it] to look.partNames[it] }

    /**
     * Where the names of the islands stand, as large as their grounds can bear and off everything in [held]. One that finds no
     * room is left out, and so is one that isn't measured yet.
     */
    private fun DrawScope.placeNames(map: NoteMap, camera: MapCamera, held: MutableList<Rect>): List<IslandName> {
        val s = camera.scale
        val window = state.window
        fun x(at: Float) = window.across(camera, at).dp.toPx()
        fun y(at: Float) = window.down(camera, at).dp.toPx()
        val edge = 12.dp.toPx()
        val close = 3.dp.toPx()
        val slack = 2.dp.toPx()
        // Where the papers of each neighbourhood lie, less its corners: no other's name belongs there.
        val papers = map.parts.map { Rect(x(it.left), y(it.top), x(it.right), y(it.bottom)).let { at -> at.deflate(min(at.width, at.height) * 0.12f) } }
        val result = ArrayList<IslandName>()
        for ((island, words) in namedGrounds(map)) {
            if (island.sheets.none(state::there)) continue
            val hood = island.within != null && map.islands.size > 1
            // Dates and the names of notes take a second line rather than losing their end.
            fun written(width: Int) = write(words, ISLAND, (width * fontScale).toInt(), look.label.copy(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold), lines = if (island.within != null) 2 else 1)
            val name = written(if (island.within != null) 280 else 240) ?: continue
            val room = (island.right - island.left) / 2 * s
            // Beside folders a neighbourhood is less than they are. Without any, it is what the map is made of.
            // There are many of those, so with large letters they grow less than what is read: together they would cover it.
            val large = (if (hood) (11f + room * 0.045f).coerceIn(12.5f, 16f) * min(1f, 1.12f / fontScale) else (13f + room * 0.055f).coerceIn(15f, 24f)) / 24f
            val wide = name.size.width * large
            val tall = name.size.height * large
            val left = x(island.left)
            val right = x(island.right)
            // Of an island half out of the window, the name stays where it can be read.
            val whole = left >= 0f && right <= size.width
            fun within(at: Float) = if (whole) at.coerceIn(edge + wide / 2, max(edge + wide / 2, size.width - edge - wide / 2)) else at
            val cx = x(island.middleX).let { middle ->
                val from = max(edge, left) + wide / 2
                val to = min(size.width - edge, right) - wide / 2
                if (from <= to) middle.coerceIn(from, to) else within(middle)
            }
            fun at(cx: Float, foot: Float, inside: Boolean = false, less: Float = 1f, text: TextLayoutResult = name): IslandName {
                val half = text.size.width * large * less / 2
                return IslandName(island, text, Rect(cx - half, foot - text.size.height * large * less, cx + half, foot), large * less, inside)
            }
            val over = at(cx, y(island.top) - close)
            // Two names on a line need a gap to be two.
            fun Rect.bare() = Rect(this.left - slack, top + slack, this.right + slack, bottom - slack)
            fun free(it: IslandName) = it.at.bare().let { at -> held.none { it.overlaps(at) } }
            val best = if (island.within == null) {
                // At the foot of its island where something is in the way over it: below that it would read as the next one's.
                if (free(over) || over.at.bottom < 0f) over else at(cx, y(island.bottom) - close).takeIf(::free)
            } else {
                // How much of it would lie on the papers of others.
                fun strays(it: IslandName) = papers.indices.sumOf { i ->
                    if (map.parts[i] === island) 0.0 else it.at.intersect(papers[i]).let { cut -> if (cut.width <= 0f || cut.height <= 0f) 0.0 else (cut.width * cut.height / (it.at.width * it.at.height)).toDouble() }
                }
                // Over it, in the middle or by one of its sides; else on its own papers, where it can't be another's.
                val side = max(abs(right - left - wide) / 2, wide * 0.2f)
                val middle = (y(island.top) + y(island.bottom)) / 2
                // One wider than its ground is narrower on two lines, and rather a little smaller than not there at all.
                val texts = listOfNotNull(name, if (wide > (right - left) * 1.1f) written(170)?.takeIf { !it.hasVisualOverflow && it.breaksAtAWord() } else null)
                val ways = sequenceOf(1f, 0.86f, 0.74f).flatMap { less ->
                    texts.asSequence().flatMap { text ->
                        val high = text.size.height * large * less
                        val around = sequenceOf(cx, within(cx - side), within(cx + side)).map { at(it, over.at.bottom, less = less, text = text) }
                        // On its own papers it is as narrow as it gets, so that it stays on them.
                        val on = if (text !== texts.last()) emptySequence() else sequenceOf(middle + high / 2, y(island.top) + high, y(island.bottom) - close).map { at(cx, it, inside = true, less = less, text = text) }
                        around + on
                    }.filter(::free)
                }
                if (over.at.bottom < 0f) over else ways.firstOrNull { strays(it) < 0.06 } ?: ways.minByOrNull(::strays)
            } ?: continue
            held += best.at.bare()
            result += best
        }
        return result
    }

    /** The names of the islands, where no paper and no other of them lies. */
    private fun DrawScope.drawIslandNames(map: NoteMap, camera: MapCamera, here: Float, quiet: Boolean, grounds: List<Color>, partGrounds: List<Color>) {
        val most = (1f - step(0.7f, 0.78f, camera.scale)) * (if (quiet) 0.5f else 1f)
        val held = ArrayList<Rect>()
        held += underBar()
        if (quiet) held += taken
        val placed = placeNames(map, camera, held).associateBy { it.island.kind.key }
        for ((island, _) in namedGrounds(map)) {
            val name = placed[island.kind.key]
            val alpha = islandNames.towards(island.kind.key, if (name != null) most else 0f, from = 0f) * here
            // One that lost its place goes out where it was last.
            val shown = name ?: namesWere[island.kind.key] ?: continue
            if (name != null) namesWere[island.kind.key] = name
            if (alpha <= 0.01f || shown.at.right < 0 || shown.at.left > size.width) continue
            val i = if (island.within == null) map.islands.indexOf(island) else map.parts.indexOf(island)
            val ink = if (island.within == null) look.islands[i].ink else look.parts[i].ink
            // What it stands on: its own papers, or the ground around it, which for a neighbourhood is its land.
            val ground = if (shown.inside) partGrounds[i] else grounds[island.within ?: i]
            withTransform({
                translate(shown.at.left, shown.at.top)
                scale(shown.large, shown.large, Offset.Zero)
            }) {
                // A rim in the colour it stands on, so that a thread doesn't strike it out. The letters say that they are filled:
                // on Android a laid out text goes on being drawn the way it was last, and they would be a second rim.
                drawText(shown.text, if (ground == look.ground) look.ground else lerp(look.ground, ground, if (island.within == null) 0.35f else 1f), alpha = alpha, drawStyle = Stroke((if (shown.inside) 9 else 5).dp.toPx(), join = StrokeJoin.Round))
                drawText(shown.text, ink, alpha = alpha, drawStyle = Fill)
            }
        }
    }

    private fun TextLayoutResult.breaksAtAWord() = lineCount == 1 || layoutInput.text[getLineEnd(0) - 1] == ' '

    /** What the buttons over the top of the map cover. */
    private fun DrawScope.underBar() = Rect(0f, 0f, size.width, (state.clear.top - 18f).dp.toPx())

    /** The picture of a list's row at [place], which gives way to its sheet as the [door] opens. */
    private fun DrawScope.drawRow(row: NoteCard, place: Rect, door: Float) {
        val picture = row.picture ?: return
        val gone = 1f - step(1f - ROW_UNTIL, 1f - ROW_FROM, door)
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
     * the note's own words. As a [paper] it says its name. [row] is how much of a row of the list it still is.
     */
    private fun DrawScope.drawSheet(sheet: MapSheet, i: Int, place: Rect, s: Float, near: Float, lit: Float, alpha: Float, row: Float, card: NoteCard?, pointed: Boolean, paper: Paper?) {
        val fill = paperColor(look, i).let { if (look.dark && paper != null) lerp(it, look.ink, 0.1f * paper.grown) else it }.let { if (card != null) lerp(it, card.color, row) else it }
        val shows = lit * alpha
        if (place.width < 17.dp.toPx() && row == 0f && i != state.chosenSheet) {
            val k = if (s < state.camera.scale) s / state.camera.scale else 1f
            drawRoundRect(fill, place.center - Offset(place.width, place.height) * k / 2f, place.size * k, CornerRadius(1.5.dp.toPx()), alpha = shows)
            return
        }
        val grown = paper?.grown ?: 0f
        val k = if (row == 0f) (s / state.camera.scale).coerceAtMost(1f) else 1f
        rotate(sheetTilt(sheet, state.camera.scale) * (1f - row) * (1f - grown), place.center) {
            scale(k, k, place.center) {
                val corner = lerp(max(max(1.5f, 11f * min(s, 1.6f)), 9f * grown).dp.toPx(), (card?.corner ?: 11.dp).toPx(), row)
                drawPaper(place, fill, corner, shows, pointed, s)
                if (paper != null && !pointed && row == 0f) {
                    // Suggested ones have an edge in dots, and one that came from out of sight an edge at all.
                    val rim = if (paper.hint) Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))) else Stroke(1.5.dp.toPx())
                    val strong = if (paper.hint) grown else paper.aside
                    if (strong > 0f) drawRoundRect(look.accent, place.topLeft, place.size, CornerRadius(corner), alpha = shows * strong, style = rim)
                }
                if (row < ROW_UNTIL) drawInside(sheet, i, place, s, near, shows * step(1f - ROW_UNTIL, 1f - ROW_FROM, 1f - row), paper)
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

    private fun DrawScope.drawInside(sheet: MapSheet, i: Int, place: Rect, s: Float, near: Float, alpha: Float, paper: Paper?) {
        val note = sheet.note
        // What is dimmed keeps its name and lets go of the rest, which would be too faint to read and there all the same.
        val quietened = if (only != null) 1f else step(0.5f, 0.9f, light.getOrElse(i) { 1f })
        // How much of it is its name alone, as large as names are on the map.
        val named = if (paper?.name == null) 0f else paper.grown * max(1f - near, paper.aside)
        if (named > 0f && paper?.name != null) drawName(paper, place, alpha * step(0.4f, 1f, named))
        val rtl = look.names[i].firstOrNull { it.isLetter() }?.let { it in '\u0590'..'\u08FF' } ?: look.rtl
        val w = place.width
        val h = place.height
        // The ruled lines are gone before the words come, so the two are never read together.
        val worded = step(0.4f, 1f, near) * (1f - named)
        val small = if (named < 0.5f && near < 0.5f && !note.details.locked) plain * (1f - near * 2) * (1f - named * 2) else 0f
        if (small > 0f && ++smalls < SMALL_MOST) {
            val unit = 1.dp.toPx()
            val wide = (w / unit / 4).toInt() * 4 - 6
            // Smaller where a long word would be cut in two.
            val letters = look.names[i].split(' ').maxOf { it.length }.coerceAtLeast(1)
            val large = min(10f, wide / (letters * 0.68f * fontScale)).coerceAtLeast(7f)
            val name = write(look.names[i], SMALL, wide, look.label.copy(fontSize = large.sp, lineHeight = 12.5.sp), lines = ((h / unit - 6f) / (12.5f * fontScale)).toInt().coerceIn(1, 3))
            if (name != null) clipRect(place.left, place.top, place.right, place.bottom) {
                drawText(name, look.quietInk, Offset(place.center.x - name.size.width / 2f, place.center.y - name.size.height / 2f), alpha = alpha * small)
            }
        }
        if (near < 0.5f && named < 0.5f && (small < 1f || smalls >= SMALL_MOST)) {
            val ruled = alpha * (1f - near * 2) * (1f - named * 2) * 0.8f * if (smalls >= SMALL_MOST) 1f else 1f - small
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
                    drawRoundRect(look.parts[sheet.part].dot, Offset(left, place.top + h * 0.26f), Size(side, side), CornerRadius(3f * s * 1.dp.toPx()), alpha = ruled * 0.4f)
                }
            }
        }
        if (worded > 0f) {
            // As large as the letters elsewhere are set, up to what a sheet can hold; then with fewer lines.
            val large = fontScale.coerceIn(1f, 1.35f)
            val title = write(look.names[i], INSIDE, SHEET_WIDTH.toInt() - 22, look.label.copy(fontSize = 13.sp * large, lineHeight = 16.sp * large, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Start), lines = 2, dp = true)
            val left = SHEET_HEIGHT - 20f - (title?.size?.height ?: 0) / density
            val fit = (left / (13.5f * large)).toInt()
            val words = if (fit <= 0) null else look.words[i].ifEmpty { null }?.let {
                write(it, WORDS, SHEET_WIDTH.toInt() - 22, look.label.copy(fontSize = 10.sp * large, lineHeight = 13.5.sp * large, fontWeight = FontWeight.Normal, textAlign = TextAlign.Start), lines = fit.coerceAtMost(4), dp = true)
            }
            val ink = look.ink
            withTransform({
                translate(place.left, place.top)
                scale(s, s, Offset.Zero)
            }) {
                val edge = 11.dp.toPx()
                val room = place.width / s
                var top = 10.dp.toPx()
                title?.let {
                    drawText(it, ink, Offset(if (it.isRtl()) room - edge - it.size.width else edge, top), alpha = alpha * worded)
                    top += it.size.height + 2.dp.toPx()
                }
                words?.let { drawText(it, ink, Offset(if (it.isRtl()) room - edge - it.size.width else edge, top), alpha = alpha * worded * 0.76f * quietened) }
            }
        }
        if (note.pinned && worded > 0f) {
            val side = 13.dp.toPx() * s
            val left = if (look.rtl) place.left + side * 0.35f else place.right - side * 1.35f
            translate(left, place.top + side * 0.35f) { with(look.pin) { draw(Size(side, side), alpha * worded, androidx.compose.ui.graphics.ColorFilter.tint(look.parts[sheet.part].dot)) } }
        }
        // What a sheet stands out for, said on its corner: how much is left to do, or how long ago it was written in.
        val says = when {
            !state.shownBy(state.lens, i) || w <= 30.dp.toPx() -> null
            state.lens == MapLens.Todos -> if (note.openTodos > 99) "99+" else note.openTodos.toString()
            state.lens == MapLens.Recent && (named > 0.5f || w > 60.dp.toPx()) -> look.ago(note.updatedAt)
            else -> null
        }
        if (says != null) {
            val count = write(says, COUNT, 96, look.label.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)) ?: return
            val tall = count.size.height + 2.dp.toPx()
            val wide = max(tall, count.size.width + 9.dp.toPx())
            val left = if (look.rtl) place.right - wide * 0.7f else place.left - wide * 0.3f
            // A word is as wide as the name under it, so it keeps off its letters.
            val top = place.top - tall * if (wide > tall * 1.5f) 0.68f else 0.4f
            drawRoundRect(look.accent, Offset(left, top), Size(wide, tall), CornerRadius(tall / 2), alpha = alpha)
            drawText(count, look.onAccent, Offset(left + (wide - count.size.width) / 2, top + 1.dp.toPx()), alpha = alpha)
        }
    }

    private fun TextLayoutResult.isRtl() = layoutInput.text.isNotEmpty() && getParagraphDirection(0) == androidx.compose.ui.text.style.ResolvedTextDirection.Rtl

    private fun DrawScope.drawAlone(i: Int) {
        val sheet = state.map.sheets.getOrNull(i) ?: return
        budget = 4
        short = false
        val place = Rect(Offset.Zero, size)
        val s = state.camera.scale
        val chosen = i == state.chosenSheet
        val corner = sheetCorner(s).toPx()
        drawPaper(place, paperColor(look, i), corner, 1f, i == state.pointed?.sheet, s)
        if (chosen) drawRoundRect(look.accent, place.topLeft, place.size, CornerRadius(corner), style = Stroke(2.5.dp.toPx()))
        val name = if (chosen) chosenName(i) else nameOf(i, s)
        // Smaller than its sheet would be there, it is only its name, held at the edge.
        val aside = 1f - step(0.75f, 1f, size.width / (SHEET_WIDTH * s).dp.toPx())
        drawInside(sheet, i, place, s, reading(s), 1f, Paper(name, place, place.center, 1f, aside, hint = false))
        if (short) again()
    }

    /** The [paper]'s name in the middle of it, and on one that waits at the edge an arrow to where its place is. */
    private fun DrawScope.drawName(paper: Paper, place: Rect, alpha: Float) {
        val name = paper.name ?: return
        val unit = 1.dp.toPx()
        val arrow = paper.aside > 0f && !state.still && paper.home != place.center
        val toRight = paper.home.x > place.center.x
        val room = if (arrow) ARROW_ROOM * unit * paper.aside else 0f
        val left = place.left + (place.width - room - name.size.width) / 2 + if (toRight) 0f else room
        clipRect(place.left, place.top, place.right, place.bottom) { drawText(name, look.ink, Offset(left, place.center.y - name.size.height / 2f), alpha = alpha) }
        if (!arrow) return
        val u = unit * 0.9f
        pointer.rewind()
        pointer.moveTo(-4 * u, 0f)
        pointer.lineTo(5 * u, 0f)
        pointer.moveTo(1 * u, -4 * u)
        pointer.lineTo(5 * u, 0f)
        pointer.lineTo(1 * u, 4 * u)
        val at = Offset(if (toRight) place.right - 13 * unit else place.left + 13 * unit, place.center.y)
        withTransform({
            translate(at.x, at.y)
            rotate(atan2(paper.home.y - at.y, paper.home.x - at.x) * 180f / kotlin.math.PI.toFloat(), Offset.Zero)
        }) { drawPath(pointer, look.accent, alpha * paper.aside, style = Stroke(2 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }

    private val pointer = Path()

    private fun DrawScope.chosenName(i: Int): TextLayoutResult? = write(look.names[i], CHOSEN_NAME, width(CHOSEN_WIDE), look.label.copy(fontWeight = FontWeight.SemiBold), lines = 2)

    private companion object {
        const val SETTLE_MS = 75f
        const val WORDS_KEPT = 900
        const val WORDS_A_FRAME = 10
        const val NAMES_MOST = 40
        const val EDGES_MOST = 8

        /** After so many found no room, the rest of a much linked note's neighbours don't look for any. */
        const val MISSED_MOST = 3
        const val COVERED_MOST = 0.3f
        const val AROUND_MOST = 16

        /** The room an arrow takes beside a name, in dp. */
        const val ARROW_ROOM = 15f
        const val ISLAND = 0
        const val NAME = 1
        const val CHOSEN_NAME = 2
        const val CHOSEN_WIDE = 150
        const val INSIDE = 3
        const val WORDS = 4
        const val COUNT = 5
        const val SMALL = 6
        const val SMALL_MOST = 500

        /** How much a thread may bend, as shares of the usual, the first that is free. */
        val BENDS = listOf(1f, -1f, 2.2f, -2.2f, 3.4f, -3.4f, 5f, -5f)
    }
}

/** Steps away from a place, in dp, the nearest first. */
private val ASIDE: List<Offset> = buildList { for (x in -8..8) for (y in -30..30) add(Offset(x * 20f, y * 8f)) }.sortedBy { hypot(it.x, it.y) }

/** How many of them are near enough that a name still seems to come from where it points. */
private val NEAR_ASIDE = ASIDE.count { hypot(it.x, it.y) <= 230f }

/** How far the words on a sheet have taken the place of the lines that stand for them. */
internal fun reading(scale: Float): Float = step(WORDS_FROM, WORDS_FROM * 1.12f, scale)

/** How round a sheet's corners are where it says its name or its words. */
internal fun sheetCorner(scale: Float) = max(9f, 11f * min(scale, 1.6f)).dp

/** How askew a sheet lies, in degrees: less from near, where its words are read. */
internal fun sheetTilt(sheet: MapSheet, scale: Float): Float = sheet.tilt * (1f - reading(scale) * 0.6f)

/** What a sheet is filled with: the note's own colour, or plain paper. */
internal fun paperColor(look: MapLook, i: Int): Color = look.papers.getOrNull(i) ?: look.paper

/** The lines of a map, made once for it and for the moment it is shown at. */
private class MapLines(val map: NoteMap, val until: Long?) {
    private fun there(sheet: Int) = until == null || map.sheets[sheet].note.createdAt <= until

    private fun bridge(a: Int, b: Int): Long = min(a, b).toLong() shl 32 or max(a, b).toLong()

    val peopled = BooleanArray(map.islands.size) { i -> map.islands[i].sheets.any(::there) }
    val partsPeopled = BooleanArray(map.parts.size) { i -> map.parts[i].sheets.any(::there) }
    val shores = map.islands.map { smoothShore(it.shore) }
    val parts = map.parts.map { smoothShore(it.shore) }
    val within = Path()
    val across = Path()

    /** How many threads each bridge stands for at the moment shown. */
    val spans = HashMap<Long, Int>().also { spans ->
        for (thread in map.threads) if (there(thread.a) && there(thread.b)) {
            val a = map.sheets[thread.a].part
            val b = map.sheets[thread.b].part
            if (a != b) spans[bridge(a, b)] = (spans[bridge(a, b)] ?: 0) + 1
        }
    }.let { spans -> IntArray(map.bridges.size) { spans[bridge(map.bridges[it].a, map.bridges[it].b)] ?: 0 } }
    val bridges = map.bridges.map { bridge ->
        val a = map.parts[bridge.a]
        val b = map.parts[bridge.b]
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
            (if (a.part == b.part) within else across).thread(a, b)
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
