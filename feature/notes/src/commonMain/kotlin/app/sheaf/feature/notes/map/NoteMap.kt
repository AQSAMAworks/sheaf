// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.runtime.Immutable
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.MapPlaces
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.RelatedNotes
import kotlin.math.max
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

// The map of the library: every note a small sheet of paper, lying on the island of its folder. Lengths here are the map's own
// units, which are dp while the map is at its natural size.

internal const val SHEET_WIDTH = 132f
internal const val SHEET_HEIGHT = 92f

/** How far an island's shore is from the sheets nearest it. */
internal const val SHORE = 34f

/** The same for a neighbourhood, whose ground ends well inside its land's. */
internal const val HOOD_SHORE = 20f

/** The least room over a neighbourhood's ground for its name, which is on the land too. */
internal const val HOOD_NAME = 40f

/** What an island stands for, or a neighbourhood in the land of the notes in no folder. [key] names it among the kept places. */
@Immutable
internal sealed interface IslandKind {
    val key: String

    data class InFolder(val folder: Folder) : IslandKind {
        override val key: String get() = "folder:${folder.id.value}"
    }

    /** Notes with this hashtag, in the land of those in no folder, as are the next three. */
    data class Tagged(val tag: String) : IslandKind {
        override val key: String get() = "tag:${tag.lowercase()}"
    }

    /** Notes that link to one another, called after the one the others gather around. */
    data class Around(val note: NoteId) : IslandKind {
        override val key: String get() = "around:${note.value}"
    }

    /** Notes written from one month to another, both counted from the year 0: for the many who never sort. */
    data class Written(val from: Int, val to: Int) : IslandKind {
        override val key: String get() = "written:$from"
    }

    /** Those in no folder that none of the others holds. */
    data object Rest : IslandKind {
        override val key: String get() = "rest"
    }

    /** The land of the notes in no folder: one, whatever neighbourhoods it falls into. */
    data object Loose : IslandKind {
        override val key: String get() = LOOSE
    }
}

private const val LOOSE = "loose"
private const val IN_LOOSE = "$LOOSE>"

/** What a neighbourhood goes by among the kept places, apart from the islands that such groups were before they shared a land. */
internal val IslandKind.keyInLand: String get() = IN_LOOSE + key

/** The group [note] was in, by its own key, whether that was a neighbourhood or, on an older map, an island. */
internal fun MapPlaces.groupOf(note: NoteId): String? = notes[note]?.island?.removePrefix(IN_LOOSE)

private fun MapPlaces.hadGroup(key: String): Boolean = key in islands || IN_LOOSE + key in islands

/** One note on the map: its middle, and how far it lies askew, in degrees. [part] is where on its [island] it is, of [NoteMap.parts]. */
@Immutable
internal class MapSheet(val note: NoteSummary, val island: Int, val part: Int, val x: Float, val y: Float, val tilt: Float, val links: Int)

/**
 * An island: its [sheets] by their place in [NoteMap.sheets], and its shore as the corners a smooth line runs past. A
 * neighbourhood is one too, with the land it is [within] by its place in [NoteMap.islands].
 */
@Immutable
internal class MapIsland(val kind: IslandKind, val x: Float, val y: Float, val sheets: List<Int>, val shore: List<Float>, val within: Int? = null) {
    /** How far the ground goes on past the corners of [shore]. */
    val edge = if (within == null) SHORE else HOOD_SHORE
    val left = xs(shore).min() - edge
    val right = xs(shore).max() + edge
    val top = ys(shore).min() - edge
    val bottom = ys(shore).max() + edge

    /** Where the threads to other islands end. */
    val middleX get() = (left + right) / 2
    val middleY get() = (top + bottom) / 2

    fun holds(x: Float, y: Float): Boolean {
        if (x < left || x > right || y < top || y > bottom) return false
        var inside = false
        var j = shore.size - 2
        for (i in shore.indices step 2) {
            val (xi, yi, xj, yj) = floatArrayOf(shore[i], shore[i + 1], shore[j], shore[j + 1])
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            // The shore is that much further out than the sheets' corners.
            if (distanceToLine(x, y, xi, yi, xj, yj) < edge) return true
            j = i
        }
        return inside
    }

    private fun xs(of: List<Float>) = of.filterIndexed { i, _ -> i % 2 == 0 }

    private fun ys(of: List<Float>) = of.filterIndexed { i, _ -> i % 2 == 1 }
}

/** A link between two sheets, or two that link to each other: [link] goes from [a] to [b], [back] the other way. */
@Immutable
internal class MapThread(val a: Int, val b: Int, val link: NoteLink?, val back: NoteLink?)

/** Two sheets that look related and have no link. */
@Immutable
internal class MapHint(val a: Int, val b: Int, val related: RelatedNotes)

/** The threads between two parts of the map as one, for seeing them from afar. */
@Immutable
internal class MapBridge(val a: Int, val b: Int, val threads: Int)

/**
 * Everything that lies on the map. It is worked out once when notes change and only drawn after that. [islands] are the
 * folders and the land of the notes in none. [parts] are what the sheets lie together in: the neighbourhoods of that land, and
 * every island that has none, itself.
 */
@Immutable
internal class NoteMap(
    val sheets: List<MapSheet>,
    val islands: List<MapIsland>,
    val parts: List<MapIsland>,
    val threads: List<MapThread>,
    val hints: List<MapHint>,
    val places: MapPlaces,
) {
    private val index = HashMap<NoteId, Int>(sheets.size * 2).also { all -> sheets.forEachIndexed { i, sheet -> all[sheet.note.id] = i } }

    val bridges: List<MapBridge> = threads
        .mapNotNull { thread ->
            val (a, b) = sheets[thread.a].part to sheets[thread.b].part
            if (a == b) null else minOf(a, b) to maxOf(a, b)
        }
        .groupingBy { it }.eachCount()
        .map { (ends, count) -> MapBridge(ends.first, ends.second, count) }

    /** The sheets by how much they stand for: what someone pinned, then what the most links meet at, then what is newest. */
    val landmarks: List<Int> = sheets.indices.sortedWith(
        compareByDescending<Int> { (if (sheets[it].note.pinned) 6 else 0) + sheets[it].links }.thenByDescending { sheets[it].note.updatedAt },
    )

    /** Each sheet's place among the landmarks of its own part, 0 the first. */
    val ranks: IntArray = IntArray(sheets.size).also { ranks ->
        val met = IntArray(parts.size)
        for (i in landmarks) ranks[i] = met[sheets[i].part]++
    }

    private val threadsOf: List<List<MapThread>> = List(sheets.size) { ArrayList<MapThread>(2) }.also { of ->
        threads.forEach { of[it.a] += it; of[it.b] += it }
    }
    private val hintsOf: List<List<MapHint>> = List(sheets.size) { ArrayList<MapHint>(0) }.also { of ->
        hints.forEach { of[it.a] += it; of[it.b] += it }
    }

    /** Whether part [i] is a neighbourhood with a name to show: what is left over has one only where the land itself has none. */
    fun isNamedHood(i: Int): Boolean = parts[i].within != null && (parts[i].kind != IslandKind.Rest || islands.size == 1)

    /** The island part [i] is, or is on. */
    fun islandOf(i: Int): Int = sheets[parts[i].sheets.first()].island

    fun find(id: NoteId?): Int? = id?.let(index::get)

    fun threads(sheet: Int): List<MapThread> = threadsOf[sheet]

    fun hints(sheet: Int): List<MapHint> = hintsOf[sheet]

    private val all = MapBounds.around(sheets)

    /** The room all of them take, with the names of their islands; null when there are none. */
    fun bounds(): MapBounds? = all

    /** The room [some] sheets take. */
    fun bounds(some: Collection<Int>): MapBounds? = MapBounds.around(some.map { sheets[it] })

    companion object {
        val Empty = NoteMap(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), MapPlaces())
    }
}

@Immutable
internal data class MapBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top

    companion object {
        fun around(sheets: List<MapSheet>): MapBounds? = if (sheets.isEmpty()) {
            null
        } else {
            MapBounds(
                sheets.minOf { it.x } - SHEET_WIDTH * 0.75f,
                // An island's name stands over it, a sheet's under it.
                sheets.minOf { it.y } - SHEET_HEIGHT * 1.4f,
                sheets.maxOf { it.x } + SHEET_WIDTH * 0.75f,
                sheets.maxOf { it.y } + SHEET_HEIGHT * 1.1f,
            )
        }
    }
}

private fun distanceToLine(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val long = dx * dx + dy * dy
    val t = if (long == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / long).coerceIn(0f, 1f)
    return hypot(x - ax - t * dx, y - ay - t * dy)
}

internal fun hypot(x: Float, y: Float): Float = kotlin.math.sqrt(x * x + y * y)

/**
 * Which island each note is on, in the notes' order, and which neighbourhood of [hoods] in the land of those in no folder; -1
 * for one that is in a folder, and for all of them while that land is a single place.
 */
internal class Islands(val kinds: List<IslandKind>, val of: IntArray, val hoods: List<IslandKind>, val hoodOf: IntArray)

/** With this many notes in no folder, they are worth telling apart. */
private const val LOOSE_MANY = 9
private const val TAG_LEAST = 3
private const val AROUND_LEAST = 4
private const val TAGS_MOST = 5
private const val AROUND_MOST = 3

/** So many in no folder and with nothing to hold them together are one grey heap, and are laid out by when they were written. */
private const val HEAP = 24
private const val WRITTEN_LEAST = 8

/**
 * Gives every note its island: its folder's, or the one land of those in no folder. In that land a note has a neighbourhood:
 * that of a hashtag several of them have, or of the notes it is linked with, or of when it was written. So a library without a
 * single folder still falls into places with names, and they don't depend on whether there are folders: the first one made
 * moves nothing but what is put into it. [before] is where they were: a note stays where it is as long as there is a reason to
 * be there.
 */
internal fun islandsOf(notes: List<NoteSummary>, folders: List<Folder>, links: List<NoteLink>, before: MapPlaces, zone: TimeZone = TimeZone.currentSystemDefault()): Islands {
    val byId = folders.associateBy { it.id }
    val of = arrayOfNulls<IslandKind>(notes.size)
    val hood = arrayOfNulls<IslandKind>(notes.size)
    val loose = ArrayList<Int>()
    notes.forEachIndexed { i, note ->
        val folder = note.folder?.let(byId::get)
        if (folder == null) loose += i else of[i] = IslandKind.InFolder(folder)
    }
    // A note filed or thrown away at the limit doesn't undo the places there are.
    val fell = before.notes.values.any { it.island.startsWith(IN_LOOSE) }
    if (loose.size >= if (fell) LOOSE_MANY / 2 else LOOSE_MANY) {
        // By hashtag: a note with several goes with the one most of them share, unless it lay with another of its tags.
        val counts = HashMap<String, Int>()
        val written = HashMap<String, String>()
        for (i in loose) for (tag in notes[i].tags) {
            counts[tag.lowercase()] = (counts[tag.lowercase()] ?: 0) + 1
            written.getOrPut(tag.lowercase()) { tag }
        }
        fun tagOf(i: Int): String? {
            val its = notes[i].tags.map { it.lowercase() }.filter { counts.getValue(it) >= TAG_LEAST }
            val was = before.groupOf(notes[i].id)?.removePrefix("tag:")
            return its.firstOrNull { it == was } ?: its.maxWithOrNull(compareBy<String> { counts.getValue(it) }.thenByDescending { it })
        }
        val tagged = loose.mapNotNull { i -> tagOf(i)?.let { i to it } }.groupBy({ it.second }, { it.first }).entries.filter { it.value.size >= TAG_LEAST }
            // The places there were stay, and then the largest come: many small ones are no map.
            .sortedWith(compareByDescending<Map.Entry<String, List<Int>>> { before.hadGroup("tag:${it.key}") }.thenByDescending { it.value.size }.thenBy { it.key }).take(TAGS_MOST)
        for ((tag, held) in tagged) for (i in held) hood[i] = IslandKind.Tagged(written.getValue(tag))
        around(notes, loose.filter { hood[it] == null }, links, before).forEach { (i, note) -> hood[i] = IslandKind.Around(note) }
        val heap = loose.filter { hood[it] == null }
        val dated = before.notes.values.any { it.island.startsWith(IN_LOOSE + "written:") }
        if (heap.size >= if (dated) HEAP / 2 else HEAP) written(notes, heap, zone).forEach { (i, kind) -> hood[i] = kind }
        if (loose.any { hood[it] != null }) for (i in loose) if (hood[i] == null) hood[i] = IslandKind.Rest
    }
    for (i in loose) of[i] = IslandKind.Loose
    val order = folders.withIndex().associate { (n, folder) -> folder.id to n }
    // The folders in their own order, and the land of those in none last, as in the drawer.
    val islands = numbered(of) { kind -> (kind as? IslandKind.InFolder)?.let { order.getValue(it.folder.id) } ?: Int.MAX_VALUE }
    val hoods = numbered(hood) { kind ->
        when (kind) {
            IslandKind.Rest -> Int.MAX_VALUE
            // Those of a time follow one another, the latest first.
            is IslandKind.Written -> Int.MAX_VALUE / 2 - kind.to
            else -> 0
        }
    }
    return Islands(islands.first, islands.second, hoods.first, hoods.second)
}

/** The different ones of [kinds] in the [order] they are given, else as they are met, and which of them each is; -1 for none. */
private fun numbered(kinds: Array<IslandKind?>, order: (IslandKind) -> Int): Pair<List<IslandKind>, IntArray> {
    val sorted = kinds.filterNotNull().distinctBy { it.key }.sortedBy(order)
    val number = sorted.withIndex().associate { (n, kind) -> kind.key to n }
    return sorted to IntArray(kinds.size) { i -> kinds[i]?.let { number.getValue(it.key) } ?: -1 }
}

/**
 * The notes of [heap] by the quarters of the year they were written in, with several quarters together where few were. It
 * begins at the oldest, so a new note only ever comes to the last island.
 */
private fun written(notes: List<NoteSummary>, heap: List<Int>, zone: TimeZone): Map<Int, IslandKind> {
    val quarters = heap.groupBy { i -> Instant.fromEpochMilliseconds(notes[i].createdAt).toLocalDateTime(zone).date.let { it.year * 4 + (it.month.number - 1) / 3 } }
    // With a larger library an island holds more of it, and changes how much only when it has doubled.
    val least = max(WRITTEN_LEAST, (heap.size / 12).takeHighestOneBit())
    val result = HashMap<Int, IslandKind>()
    val held = ArrayList<Int>()
    var from = 0
    val last = quarters.keys.max()
    for (quarter in quarters.keys.sorted()) {
        if (held.isEmpty()) from = quarter
        held += quarters.getValue(quarter)
        if (held.size < least && quarter != last) continue
        val kind = IslandKind.Written(from * 3, quarter * 3 + 2)
        for (i in held) result[i] = kind
        held.clear()
    }
    return result
}

/** The notes among [loose] that are linked into groups, each with the note its group gathers around. */
private fun around(notes: List<NoteSummary>, loose: List<Int>, links: List<NoteLink>, before: MapPlaces): Map<Int, NoteId> {
    val index = loose.associateBy { notes[it].id }
    val near = HashMap<Int, LinkedHashSet<Int>>()
    for (link in links) {
        val a = index[link.from] ?: continue
        val b = index[link.to] ?: continue
        near.getOrPut(a, ::LinkedHashSet) += b
        near.getOrPut(b, ::LinkedHashSet) += a
    }
    if (near.isEmpty()) return emptyMap()
    // Each starts as a group of its own, or in the one it was in, and joins the one most of its links are in, a few times over.
    val group = HashMap<Int, Int>()
    val kept = HashSet<Int>()
    for (i in near.keys) {
        val was = before.groupOf(notes[i].id)?.takeIf { it.startsWith("around:") }?.removePrefix("around:")?.let { index[NoteId(it)] }
        if (was != null && was in near) {
            group[i] = was
            kept += i
        } else {
            group[i] = i
        }
    }
    val turns = near.keys.sortedWith(compareByDescending<Int> { near.getValue(it).size }.thenBy { notes[it].id.value })
    repeat(8) {
        var moved = false
        for (i in turns) {
            if (i in kept && near.getValue(i).any { group[it] == group[i] }) continue
            val votes = HashMap<Int, Int>()
            for (other in near.getValue(i)) votes[group.getValue(other)] = (votes[group.getValue(other)] ?: 0) + 1 + near.getValue(other).size
            val best = votes.entries.maxWith(compareBy<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key }).key
            if (best != group[i]) {
                group[i] = best
                moved = true
            }
        }
        if (!moved) return@repeat
    }
    val result = HashMap<Int, NoteId>()
    val groups = group.entries.groupBy({ it.value }, { it.key }).entries.filter { it.value.size >= AROUND_LEAST }
        .sortedWith(compareByDescending<Map.Entry<Int, List<Int>>> { (was, held) -> held.any { it == was && it in kept } }.thenByDescending { it.value.size }.thenBy { notes[it.key].id.value })
    for ((was, held) in groups.take(AROUND_MOST)) {
        val hub = held.firstOrNull { it == was && it in kept } ?: held.maxWith(compareBy<Int> { near.getValue(it).size }.thenByDescending { notes[it].id.value })
        for (i in held) result[i] = notes[hub].id
    }
    return result
}

/** The folder a folder is inside, for islands that belong near each other. */
internal fun parentOf(kind: IslandKind): FolderId? = (kind as? IslandKind.InFolder)?.folder?.parent
