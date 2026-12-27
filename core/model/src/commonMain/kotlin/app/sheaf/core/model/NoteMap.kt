// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * One note's first link to another, both outside the trash: the sentence it stands in, with the link's own text at
 * [link] (UTF-16, end exclusive) in it.
 */
data class NoteLink(val from: NoteId, val to: NoteId, val snippet: String, val link: IntRange)

/** Two notes with no link between them that look related, the surer ones with a higher [score]. */
data class RelatedNotes(val from: NoteId, val to: NoteId, val by: RelatedBy, val score: Double)

/** Why two notes look related, so that a suggestion can be judged at a glance. */
sealed interface RelatedBy {
    /** The one says the other's title in this sentence, at [at] (UTF-16, end exclusive) in it. */
    data class Named(val snippet: String, val at: IntRange) : RelatedBy

    /** They have hashtags and words in common that few other notes have, the most telling first. */
    data class Shared(val tags: List<String>, val words: List<String>) : RelatedBy
}

/** Two notes, whichever of them comes first. */
@ConsistentCopyVisibility
data class NotePair private constructor(val one: NoteId, val other: NoteId) {
    companion object {
        fun of(a: NoteId, b: NoteId): NotePair = if (a.value <= b.value) NotePair(a, b) else NotePair(b, a)

        fun encode(pairs: Collection<NotePair>): String = pairs.joinToString("\n") { "${it.one.value} ${it.other.value}" }

        /** Reads [encode]'s output; a line that can't be read is left out. */
        fun decode(text: String?): Set<NotePair> = text.orEmpty().lineSequence().mapNotNullTo(LinkedHashSet()) { line ->
            val (a, b) = line.split(' ').takeIf { it.size == 2 && it.none(String::isEmpty) } ?: return@mapNotNullTo null
            of(NoteId(a), NoteId(b))
        }
    }
}

/** Where a link made from outside its note was put, for taking it back: on words that were there, or on a line [added] for it. */
data class PlacedLink(val block: BlockId, val start: Int, val end: Int, val added: Boolean)

/** Two notes are linked now: by the link just [placed], or by one that was there already when it is null. */
class Linked(val placed: PlacedLink?)

/**
 * Where each note lies on this device's map, so that it lies there again next time: a map whose notes move is no map.
 * Nothing here is part of a note, and nothing of it is synced.
 *
 * [islands] says where the middle of each is, by its key; [notes] which island a note is on and how far from its middle.
 */
data class MapPlaces(val islands: Map<String, Spot> = emptyMap(), val notes: Map<NoteId, Sheet> = emptyMap()) {
    data class Spot(val x: Float, val y: Float)

    data class Sheet(val island: String, val x: Float, val y: Float)

    fun encode(): String = buildString {
        append(VERSION)
        val index = HashMap<String, Int>()
        islands.forEach { (key, at) ->
            index[key] = index.size
            append('\n').append('i').append(SPACE).append(at.x.toInt()).append(SPACE).append(at.y.toInt()).append(SPACE).append(key)
        }
        notes.forEach { (id, at) ->
            val island = index[at.island] ?: return@forEach
            append('\n').append('n').append(SPACE).append(at.x.toInt()).append(SPACE).append(at.y.toInt()).append(SPACE).append(island).append(SPACE).append(id.value)
        }
    }

    companion object {
        private const val VERSION = "1"
        private const val SPACE = ' '

        /** Further out than any map, so a place that can't be right is dropped. */
        private const val FAR = 1_000_000

        /** Reads [encode]'s output. What it can't read is left out; those notes are given a new place. */
        fun decode(text: String?): MapPlaces {
            val lines = text?.lineSequence()?.iterator() ?: return MapPlaces()
            if (!lines.hasNext() || lines.next() != VERSION) return MapPlaces()
            val islands = LinkedHashMap<String, Spot>()
            val keys = ArrayList<String>()
            val notes = LinkedHashMap<NoteId, Sheet>()
            fun place(word: String): Float? = word.toIntOrNull()?.takeIf { it in -FAR..FAR }?.toFloat()
            for (line in lines) {
                if (line.startsWith("i ")) {
                    val parts = line.split(SPACE, limit = 4)
                    val x = parts.getOrNull(1)?.let(::place)
                    val y = parts.getOrNull(2)?.let(::place)
                    val key = parts.getOrNull(3)
                    keys += key.orEmpty()
                    if (x != null && y != null && !key.isNullOrEmpty()) islands[key] = Spot(x, y)
                } else if (line.startsWith("n ")) {
                    val parts = line.split(SPACE, limit = 5)
                    val x = parts.getOrNull(1)?.let(::place) ?: continue
                    val y = parts.getOrNull(2)?.let(::place) ?: continue
                    val island = parts.getOrNull(3)?.toIntOrNull()?.let(keys::getOrNull)?.takeIf { it in islands } ?: continue
                    val id = parts.getOrNull(4)?.takeIf { it.isNotEmpty() } ?: continue
                    notes[NoteId(id)] = Sheet(island, x, y)
                }
            }
            return MapPlaces(islands, notes)
        }
    }
}
