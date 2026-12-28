// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import app.sheaf.core.model.Folder
import app.sheaf.core.model.MapPlaces
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.RelatedNotes
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** How far apart the middles of two sheets are at the least, across and down, with room for a name under each. */
private const val APART_X = 160f
private const val APART_Y = 126f

/** How long a link likes to be. */
private const val NEAR = 165f

/** About what a note takes of a map with the gaps between its islands, and how high the room for the whole of it is on a phone, in dp. */
private const val NOTE_ROOM = 50_000f
private const val SEEN_HIGH = 650f

/** How high the name of a neighbourhood is at its smallest, in dp. */
private const val NAME_HIGH = 17f

/** With more new notes than this share of an island, it is laid out anew rather than filled up. */
private const val MOSTLY_NEW = 0.45f

/**
 * The room over a neighbourhood for its name on a map of [notes] notes. Names don't get smaller with the map, so the more there
 * is on it, the more of it they take. It changes only when the library has doubled, so that nothing creeps.
 */
private fun nameRoom(notes: Int, shape: Float): Float = max(HOOD_NAME, sqrt(notes.takeHighestOneBit() * 1.4f * NOTE_ROOM / shape.coerceIn(0.3f, 4f)) * NAME_HIGH / SEEN_HIGH)

/**
 * Works out where everything lies. The same library always gives the same map, and a map that has been there stays: what
 * [before] knows keeps its place, a new note goes to the nearest free spot beside what it is linked to, and an island only
 * moves over when a neighbour has grown into it. [shape] is the width of the screen by its height, which a new map fills.
 */
internal fun layOutMap(
    notes: List<NoteSummary>,
    folders: List<Folder>,
    links: List<NoteLink>,
    related: List<RelatedNotes> = emptyList(),
    before: MapPlaces = MapPlaces(),
    shape: Float = 0.5f,
): NoteMap {
    if (notes.isEmpty()) return NoteMap(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), before)
    val index = HashMap<String, Int>(notes.size * 2)
    notes.forEachIndexed { i, note -> index[note.id.value] = i }

    val threads = LinkedHashMap<Long, MapThread>()
    for (link in links) {
        val from = index[link.from.value] ?: continue
        val to = index[link.to.value] ?: continue
        if (from == to) continue
        val key = min(from, to).toLong() shl 32 or max(from, to).toLong()
        val there = threads[key]
        threads[key] = when {
            there == null -> MapThread(from, to, link, null)
            there.a == from -> there
            else -> MapThread(there.a, there.b, there.link, there.back ?: link)
        }
    }
    val hints = related.mapNotNull { pair ->
        val a = index[pair.from.value] ?: return@mapNotNull null
        val b = index[pair.to.value] ?: return@mapNotNull null
        // Locked since it was found: what the two have in common came out of its text.
        if (notes[a].details.locked || notes[b].details.locked) return@mapNotNull null
        if (min(a, b).toLong() shl 32 or max(a, b).toLong() in threads) null else MapHint(a, b, pair)
    }
    val degree = IntArray(notes.size)
    threads.values.forEach { degree[it.a]++; degree[it.b]++ }

    val islands = islandsOf(notes, folders, links, before)
    // The parts the sheets lie together in: each island, and in place of the land of those in no folder its neighbourhoods.
    val land = islands.kinds.indexOf(IslandKind.Loose).takeIf { islands.hoods.isNotEmpty() }
    val whole = islands.kinds.indices.filter { it != land }
    val kinds = whole.map { islands.kinds[it] } + islands.hoods
    val partOf = IntArray(notes.size) { i -> if (islands.of[i] == land) whole.size + islands.hoodOf[i] else whole.indexOf(islands.of[i]) }
    fun keyOf(part: Int) = if (part < whole.size) kinds[part].key else kinds[part].keyInLand
    val held = List(kinds.size) { ArrayList<Int>() }
    partOf.forEachIndexed { note, part -> held[part] += note }

    val x = FloatArray(notes.size)
    val y = FloatArray(notes.size)
    val pulls = threads.values.filter { partOf[it.a] == partOf[it.b] }.map { Pull(it.a, it.b, 0.05f) } +
        // What looks related lies a little nearer too, so an island without links still has an order to it.
        hints.filter { partOf[it.a] == partOf[it.b] }.map { Pull(it.a, it.b, 0.02f) }
    val pullsOf = pulls.groupBy { partOf[it.a] }

    kinds.forEachIndexed { number, kind ->
        val its = held[number]
        // What is left over was the whole of the land before that had neighbourhoods, and is again when they are gone.
        val group = if (kind == IslandKind.Rest || kind == IslandKind.Loose) setOf(IslandKind.Rest.key, IslandKind.Loose.key) else setOf(kind.key)
        val known = its.filter { i ->
            before.notes[notes[i].id]?.takeIf { before.groupOf(notes[i].id) in group }?.also { x[i] = it.x; y[i] = it.y } != null
        }
        if (known.size < its.size * (1f - MOSTLY_NEW)) {
            arrange(its.sortedWith(compareByDescending<Int> { degree[it] }.thenBy { notes[it].createdAt }.thenBy { notes[it].id.value }), pullsOf[number].orEmpty(), x, y)
        } else {
            fill(its, known, pullsOf[number].orEmpty(), x, y)
        }
    }

    // Whole numbers, so what is kept of the map is exactly what was drawn.
    for (i in notes.indices) {
        x[i] = round(x[i])
        y[i] = round(y[i])
    }

    val kept = notes.indices.associate { i -> notes[i].id to MapPlaces.Sheet(keyOf(partOf[i]), x[i], y[i]) }

    // The neighbourhoods find their places in their land first, and then it is one island among the others.
    var spots = emptyList<MapPlaces.Spot>()
    val naming = nameRoom(notes.size, shape)
    if (land != null) {
        val reach = FloatArray(islands.hoods.size) { h -> held[whole.size + h].maxOf { hypot(x[it], y[it]) }.coerceAtLeast(46f) }
        val room = IslandRoom(reach, HOOD_SHORE, besides = HOOD_SHORE + 8f, over = HOOD_SHORE + max(HOOD_NAME - 8f, naming / 2))
        // On its own it is the whole map and fills the screen; among others it is only half as far from round.
        spots = placeIslands(islands.hoods, islands.hoods.map { it.keyInLand }, room, kinship(islands.hoods, threads.values, islands.hoodOf), before, if (whole.isEmpty()) shape else sqrt(shape), enough = 0.95f)
        for (i in notes.indices) islands.hoodOf[i].takeIf { it >= 0 }?.let { h ->
            x[i] += spots[h].x
            y[i] += spots[h].y
        }
    }

    val lands = List(islands.kinds.size) { ArrayList<Int>() }
    islands.of.forEachIndexed { note, island -> lands[island] += note }
    val room = IslandRoom(FloatArray(lands.size) { n -> lands[n].maxOf { hypot(x[it], y[it]) }.coerceAtLeast(46f) }, SHORE, besides = SHORE + 22f, over = SHORE + 58f)
    if (land != null) room.fit(land, lands[land], x, y, HOOD_SHORE + naming)
    val middles = placeIslands(islands.kinds, islands.kinds.map { it.key }, room, kinship(islands.kinds, threads.values, islands.of), before, shape, enough = 0.86f)
    for (i in notes.indices) {
        x[i] += middles[islands.of[i]].x
        y[i] += middles[islands.of[i]].y
    }

    val sheets = notes.indices.map { i -> MapSheet(notes[i], islands.of[i], partOf[i], x[i], y[i], tilt(notes[i].id.value), degree[i]) }
    val hoods = islands.hoods.mapIndexed { h, kind ->
        val its = held[whole.size + h]
        MapIsland(kind, middles[land!!].x + spots[h].x, middles[land].y + spots[h].y, its, shore(corners(its, x, y)), within = land)
    }
    val shores = islands.kinds.mapIndexed { n, kind ->
        // The land goes on over its neighbourhoods as far as their names stand.
        val names = if (n == land) hoods.flatMap { listOf(it.middleX - SHEET_WIDTH / 2 to it.top - naming, it.middleX + SHEET_WIDTH / 2 to it.top - naming) } else emptyList()
        MapIsland(kind, middles[n].x, middles[n].y, lands[n], shore(corners(lands[n], x, y) + names))
    }
    val places = MapPlaces(
        islands = islands.kinds.indices.associate { islands.kinds[it].key to middles[it] } + islands.hoods.indices.associate { islands.hoods[it].keyInLand to spots[it] },
        notes = kept,
    )
    return NoteMap(sheets, shores, whole.map { shores[it] } + hoods, threads.values.toList(), hints, places)
}

private class Pull(val a: Int, val b: Int, val strength: Float)

/** A little askew, the way paper is put down; always the same for the same note. */
private fun tilt(id: String): Float {
    var hash = 7
    for (c in id) hash = hash * 31 + c.code
    return ((hash ushr 8 and 0xff) / 255f - 0.5f) * 2.9f
}

/**
 * Lays [its] notes out as one island about its middle: the most linked in the middle, linked ones drawn together, and none
 * over another. They push each other about for a while, and then lie still.
 */
private fun arrange(its: List<Int>, pulls: List<Pull>, x: FloatArray, y: FloatArray) {
    val n = its.size
    val radius = (sqrt(n * NEAR * 128f / PI.toFloat()) * 1.04f + if (n < 4) 34f else 12f)
    its.forEachIndexed { i, note ->
        val r = sqrt((i + 0.3f) / n) * radius * 0.9f
        val angle = i * 2.39996f
        x[note] = cos(angle) * r
        y[note] = sin(angle) * r
    }
    if (n == 1) {
        x[its[0]] = 0f
        y[its[0]] = 0f
        return
    }
    val rounds = if (n > 500) 60 else 170
    val cells = HashMap<Long, ArrayList<Int>>()
    // For the last few rounds nothing draws them together any more, so that none is left lying on another.
    val calm = 40
    repeat(rounds + calm) { round ->
        val ease = 1f - round / 200f
        if (round < rounds) for (pull in pulls) {
            val dx = x[pull.b] - x[pull.a]
            val dy = y[pull.b] - y[pull.a]
            val d = hypot(dx, dy).coerceAtLeast(1f)
            val p = max(0f, d - NEAR) / d * pull.strength * ease
            x[pull.a] += dx * p
            y[pull.a] += dy * p
            x[pull.b] -= dx * p
            y[pull.b] -= dy * p
        }
        // Only neighbours can touch, so each looks no further than the squares around its own.
        cells.values.forEach { it.clear() }
        for (note in its) cells.getOrPut(cell(x[note], y[note], 0, 0)) { ArrayList(4) } += note
        for (a in its) {
            for (cx in -1..1) for (cy in -1..1) {
                for (b in cells[cell(x[a], y[a], cx, cy)] ?: continue) {
                    if (b <= a) continue
                    val dx = (x[b] - x[a]) / APART_X
                    val dy = (y[b] - y[a]) / APART_Y
                    if (abs(dx) > 1f || abs(dy) > 1f) continue
                    val d = hypot(dx, dy).coerceAtLeast(0.01f)
                    if (d >= 1f) continue
                    val p = (1f - d) / d * 0.5f
                    x[a] -= dx * p * APART_X
                    y[a] -= dy * p * APART_Y
                    x[b] += dx * p * APART_X
                    y[b] += dy * p * APART_Y
                }
            }
        }
        if (round < rounds) for (note in its) {
            val d = hypot(x[note], y[note])
            val back = if (d > radius) radius / d else 1f
            x[note] *= back * 0.997f
            y[note] *= back * 0.997f
        }
    }
    // Its middle is the middle of what it holds, so that it turns up where it is put.
    val mx = (its.minOf { x[it] } + its.maxOf { x[it] }) / 2
    val my = (its.minOf { y[it] } + its.maxOf { y[it] }) / 2
    for (note in its) {
        x[note] -= mx
        y[note] -= my
    }
}

private fun cell(x: Float, y: Float, dx: Int, dy: Int): Long =
    (floor(x / APART_X).toLong() + dx shl 32) or (floor(y / APART_Y).toLong() + dy and 0xffffffffL)

/** Puts those of [its] that aren't [known] yet into free spots, each as near as it gets to what it is linked to. */
private fun fill(its: List<Int>, known: List<Int>, pulls: List<Pull>, x: FloatArray, y: FloatArray) {
    if (known.size == its.size) return
    val taken = ArrayList(known)
    val there = known.toHashSet()
    for (note in its) {
        if (note in there) continue
        val beside = pulls.mapNotNull { if (it.a == note) it.b else if (it.b == note) it.a else null }.filter { it in there }
        val tx = if (beside.isEmpty()) 0f else beside.map { x[it] }.average().toFloat()
        val ty = if (beside.isEmpty()) 0f else beside.map { y[it] }.average().toFloat()
        var step = 0
        while (true) {
            // Round and round, outwards.
            val r = sqrt(step.toFloat()) * 44f
            val angle = step * 2.39996f
            val px = tx + cos(angle) * r
            val py = ty + sin(angle) * r * (APART_Y / APART_X)
            if (taken.none { hypot((x[it] - px) / APART_X, (y[it] - py) / APART_Y) < 0.98f }) {
                x[note] = px
                y[note] = py
                break
            }
            step++
        }
        taken += note
        there += note
    }
}

/** How much two islands belong together: a folder and the ones in it, and those with many links between them. */
private fun kinship(kinds: List<IslandKind>, threads: Collection<MapThread>, of: IntArray): Array<FloatArray> {
    val kin = Array(kinds.size) { FloatArray(kinds.size) }
    for (thread in threads) {
        val a = of[thread.a]
        val b = of[thread.b]
        if (a == b || a < 0 || b < 0) continue
        kin[a][b] = min(kin[a][b] + 0.05f, 0.25f)
        kin[b][a] = kin[a][b]
    }
    for (a in kinds.indices) for (b in kinds.indices) {
        if (a == b) continue
        val inside = (kinds[b] as? IslandKind.InFolder)?.folder?.id
        if (inside != null && parentOf(kinds[a]) == inside || parentOf(kinds[a]) != null && parentOf(kinds[a]) == parentOf(kinds[b])) {
            kin[a][b] = 0.7f
            kin[b][a] = 0.7f
        }
    }
    return kin
}

/** The room each island takes about its middle: as far as its sheets [reach], what lies [besides] them, and [over] them its name too. */
private class IslandRoom(reach: FloatArray, private val shore: Float, private val besides: Float, private val over: Float) {
    val across = FloatArray(reach.size) { reach[it] + SHEET_WIDTH / 2 + besides }
    val down = FloatArray(reach.size) { reach[it] + SHEET_HEIGHT / 2 + over }

    /** Makes the room of [n], a land that may be much longer than wide, as narrow as [its] sheets, with [name] over them, let it be. */
    fun fit(n: Int, its: List<Int>, x: FloatArray, y: FloatArray, name: Float) {
        full = n
        val wide = its.maxOf { abs(x[it]) } + SHEET_WIDTH / 2
        val tall = its.maxOf { abs(y[it]) } + SHEET_HEIGHT / 2 + name
        val reach = its.maxOf { hypot((abs(x[it]) + SHEET_WIDTH / 2) / wide, (abs(y[it]) + SHEET_HEIGHT / 2 + name) / tall) }
        across[n] = wide * reach + besides
        down[n] = tall * reach + over
    }

    /** The one made to [fit], whose shape is unlike the others'. */
    private var full = -1

    /** How close [a] and [b] may be left: [enough], and for large ones no closer than that the [shore] of one keeps off the sheets of the other. */
    fun enough(a: Int, b: Int, enough: Float): Float = max(enough, 1f - (2 * besides - shore) / (across[a] + across[b]))

    /** How far [a] and [b] are from each other, 1 where they would just touch. Twice as far apart is twice as much. */
    fun apart(a: Int, b: Int, dx: Float, dy: Float): Float {
        if (a != full && b != full) return hypot(dx / (across[a] + across[b]), dy / (down[a] + down[b]))
        // A long oval and a round one touch before their sides added up say so: what counts is the way they are farthest apart in.
        var most = 0f
        for (way in 0 until WAYS) {
            val cos = WAY_X[way]
            val sin = WAY_Y[way]
            val room = hypot(across[a] * cos, down[a] * sin) + hypot(across[b] * cos, down[b] * sin)
            most = max(most, abs(dx * cos + dy * sin) / room)
        }
        return most
    }

    private companion object {
        const val WAYS = 24
        val WAY_X = FloatArray(WAYS) { cos(it * PI.toFloat() / WAYS) }
        val WAY_Y = FloatArray(WAYS) { sin(it * PI.toFloat() / WAYS) }
    }
}

/** Where each of [kinds] lies, which goes by its one of [keys] in [before]. Those that were there move over only when closer than [enough] lets them be. */
private fun placeIslands(kinds: List<IslandKind>, keys: List<String>, room: IslandRoom, kin: Array<FloatArray>, before: MapPlaces, shape: Float, enough: Float): List<MapPlaces.Spot> {
    val x = FloatArray(kinds.size)
    val y = FloatArray(kinds.size)
    val known = kinds.indices.filter { n -> before.islands[keys[n]]?.also { x[n] = it.x; y[n] = it.y } != null }
    // The largest first, each folder followed by the ones inside it, so that these still find room beside it.
    val byFolder = kinds.withIndex().mapNotNull { (n, kind) -> (kind as? IslandKind.InFolder)?.let { it.folder.id to n } }.toMap()
    fun top(n: Int): Int {
        var at = n
        repeat(kinds.size) { at = parentOf(kinds[at])?.let(byFolder::get) ?: return at }
        return at
    }
    val family = kinds.indices.groupBy(::top)
    val bySize = family.values.sortedByDescending { its -> its.maxOf { room.across[it] } }.flatMap { its -> its.sortedByDescending { room.across[it] } }

    /** The spot for [n] beside one of the [put], the best by where it is and whom it belongs with. */
    fun beside(n: Int, put: List<Int>, across: Float, cx: Float, cy: Float) {
        var best = Float.MAX_VALUE
        var bx = 0f
        var by = 0f
        for (p in put) for (step in 0 until 72) {
            val angle = step * PI.toFloat() / 36
            val dx = cos(angle) * (room.across[p] + room.across[n])
            val dy = sin(angle) * (room.down[p] + room.down[n])
            // Just touching it.
            val out = 1f / room.apart(p, n, dx, dy)
            val px = x[p] + dx * out
            val py = y[p] + dy * out
            if (put.any { room.apart(it, n, x[it] - px, y[it] - py) < 0.995f }) continue
            var cost = ((px - cx) * across).let { it * it } + (py - cy) * (py - cy)
            for (it in put) if (kin[n][it] > 0f) {
                val far = hypot(x[it] - px, y[it] - py)
                cost += kin[n][it] * far * far
            }
            if (cost < best) {
                best = cost
                bx = px
                by = py
            }
        }
        x[n] = bx
        y[n] = by
    }

    if (known.size * 2 < kinds.size || known.isEmpty()) {
        val wide = shape.coerceIn(0.3f, 4f)
        var most = 0f
        var bestX = x.copyOf()
        var bestY = y.copyOf()
        // A new map: from several ways to begin, wide or tall, the one that can be brought to fill this screen best.
        for (across in listOf(0.4f, 0.7f, 1f, 1.5f, 2.2f, 3f)) {
            val put = ArrayList<Int>()
            for (n in bySize) {
                x[n] = 0f
                y[n] = 0f
                if (put.isNotEmpty()) beside(n, put, across, 0f, 0f)
                put += n
            }
            val fills = pack(room, kin, wide, x, y)
            if (fills > most) {
                most = fills
                bestX = x.copyOf()
                bestY = y.copyOf()
            }
        }
        return kinds.indices.map { MapPlaces.Spot(round(bestX[it]), round(bestY[it])) }
    }

    val put = ArrayList(known)
    for (n in bySize) if (n !in known) {
        beside(n, put, 1f, put.map { x[it] }.average().toFloat(), put.map { y[it] }.average().toFloat())
        put += n
    }
    // One that has grown into another pushes it over, and nothing else moves.
    repeat(80) { if (!pushApart(room, x, y, enough)) return@repeat }
    return kinds.indices.map { MapPlaces.Spot(round(x[it]), round(y[it])) }
}

/** Moves islands that are closer than [least] away from each other, the larger of two less. Whether any was. */
private fun pushApart(room: IslandRoom, x: FloatArray, y: FloatArray, least: Float): Boolean {
    var moved = false
    for (a in x.indices) for (b in a + 1 until x.size) {
        val enough = room.enough(a, b, least)
        val dx = x[b] - x[a]
        val dy = y[b] - y[a]
        val at = room.apart(a, b, dx, dy)
        if (at >= enough - 0.002f) continue
        moved = true
        val more = if (at < 0.01f) 1f else enough / at - 1f
        val sx = if (at < 0.01f) room.across[a] else dx * more
        val sy = if (at < 0.01f) 0f else dy * more
        val share = room.across[b] / (room.across[a] + room.across[b])
        x[a] -= sx * share
        y[a] -= sy * share
        x[b] += sx * (1 - share)
        y[b] += sy * (1 - share)
    }
    return moved
}

/**
 * Brings the islands together in a frame [wide] times as wide as it is high, which closes in on them until they can't make
 * room for each other any more. Leaves them as they last fitted, and says how well they fill it.
 */
private fun pack(room: IslandRoom, kin: Array<FloatArray>, wide: Float, x: FloatArray, y: FloatArray): Float {
    val all = x.indices
    fun center() {
        val mx = (all.minOf { x[it] - room.across[it] } + all.maxOf { x[it] + room.across[it] }) / 2
        val my = (all.minOf { y[it] - room.down[it] } + all.maxOf { y[it] + room.down[it] }) / 2
        for (n in all) {
            x[n] -= mx
            y[n] -= my
        }
    }
    fun height(): Float = max((all.maxOf { x[it] + room.across[it] } - all.minOf { x[it] - room.across[it] }) / wide, all.maxOf { y[it] + room.down[it] } - all.minOf { y[it] - room.down[it] })
    center()
    var fits = height()
    var fitX = x.copyOf()
    var fitY = y.copyOf()
    val least = max(all.maxOf { room.across[it] } * 2 / wide, all.maxOf { room.down[it] } * 2)
    var tall = fits * 0.95f
    var misses = 0
    while (misses < 3 && tall >= least) {
        repeat(90) { round ->
            // For a while those that belong together are drawn to each other; then they only make room.
            if (round < 40) for (a in all) for (b in a + 1 until x.size) {
                val pull = kin[a][b] * 0.12f
                if (pull == 0f || room.apart(a, b, x[b] - x[a], y[b] - y[a]) < 1.05f) continue
                val dx = (x[b] - x[a]) * pull
                val dy = (y[b] - y[a]) * pull
                x[a] += dx
                y[a] += dy
                x[b] -= dx
                y[b] -= dy
            }
            pushApart(room, x, y, least = 1f)
            for (n in all) {
                val h = (tall * wide / 2 - room.across[n]).coerceAtLeast(0f)
                val v = (tall / 2 - room.down[n]).coerceAtLeast(0f)
                x[n] = x[n].coerceIn(-h, h)
                y[n] = y[n].coerceIn(-v, v)
            }
        }
        val free = all.all { a -> all.all { b -> a >= b || room.apart(a, b, x[b] - x[a], y[b] - y[a]) > 0.965f } }
        if (free) {
            fits = tall
            fitX = x.copyOf()
            fitY = y.copyOf()
            misses = 0
        } else {
            misses++
        }
        tall *= if (free) 0.95f else 0.985f
    }
    fitX.copyInto(x)
    fitY.copyInto(y)
    val bonds = all.sumOf { a -> all.sumOf { b -> if (a < b) (kin[a][b] * room.apart(a, b, x[b] - x[a], y[b] - y[a])).toDouble() else 0.0 } }
    val whole = all.sumOf { a -> all.sumOf { b -> if (a < b) kin[a][b].toDouble() else 0.0 } }
    // Islands that belong together would rather be close than fill the screen, up to a point.
    return 1f / fits / (1f + 0.35f * if (whole > 0) (bonds / whole).toFloat() else 0f)
}

private fun corners(its: List<Int>, x: FloatArray, y: FloatArray): List<Pair<Float, Float>> = its.flatMap { i ->
    listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).map { (a, b) -> x[i] + a * SHEET_WIDTH / 2 to y[i] + b * SHEET_HEIGHT / 2 }
}

/** The corners of the smallest shape without a dent that holds all [points], in order around it: x, y, x, y… */
private fun shore(points: List<Pair<Float, Float>>): List<Float> {
    val corners = points.sortedWith(compareBy({ it.first }, { it.second }))
    fun half(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        val line = ArrayList<Pair<Float, Float>>()
        for (c in points) {
            while (line.size >= 2) {
                val (ax, ay) = line[line.size - 2]
                val (bx, by) = line[line.size - 1]
                if ((bx - ax) * (c.second - ay) - (by - ay) * (c.first - ax) > 0f) break
                line.removeAt(line.size - 1)
            }
            line += c
        }
        return line.dropLast(1)
    }
    return (half(corners) + half(corners.asReversed())).flatMap { listOf(it.first, it.second) }
}
