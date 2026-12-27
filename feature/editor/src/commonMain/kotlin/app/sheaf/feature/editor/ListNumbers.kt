// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.engine.NoteDocument
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind

/**
 * The number each numbered item shows: items count up within a run of numbered siblings, and any other block
 * between them at the same level starts the count again, unless the item goes on from the list above or has a number of its
 * own. Nested blocks don't break their parent's run.
 */
internal fun listNumbers(blocks: List<Block>): Map<BlockId, Int> {
    val numbers = HashMap<BlockId, Int>()
    // The count running at each level, and the last number shown there, keyed by parent.
    val running = HashMap<BlockId?, Int>()
    val last = HashMap<BlockId?, Int>()
    for (block in blocks) {
        val kind = block.kind
        if (kind is BlockKind.Numbered) {
            val n = kind.start ?: running[block.parent]?.plus(1) ?: if (kind.goesOn) (last[block.parent] ?: 0) + 1 else 1
            running[block.parent] = n
            last[block.parent] = n
            numbers[block.id] = n
        } else {
            running.remove(block.parent)
        }
    }
    return numbers
}

/** The number the list above [id] would give it next, past whatever stands between them; null with no list above at its level. */
internal fun numberAbove(blocks: List<Block>, id: BlockId): Int? {
    val at = blocks.indexOfFirst { it.id == id }
    if (at < 0) return null
    val above = blocks.subList(0, at)
    val last = above.lastOrNull { it.parent == blocks[at].parent && it.kind is BlockKind.Numbered } ?: return null
    return listNumbers(above).getValue(last.id) + 1
}

/** How [id] is to be numbered so that it shows [number], in as few words as that takes: it follows the list where that already gives it. */
internal fun numbering(blocks: List<Block>, id: BlockId, number: Int): BlockKind.Numbered {
    val block = blocks.first { it.id == id }
    val before = blocks.filter { it.parent == block.parent }.let { siblings -> siblings.getOrNull(siblings.indexOfFirst { it.id == id } - 1) }
    val next = numberAbove(blocks, id)
    return when {
        before?.kind is BlockKind.Numbered -> BlockKind.Numbered(number.takeIf { it != next })
        number == 1 -> BlockKind.Numbered()
        number == next -> BlockKind.Numbered(goesOn = true)
        else -> BlockKind.Numbered(number)
    }
}

/**
 * What has to change so that lists go on counting as they did: the note as it is [now] against how it stood [before], when
 * [moved] is what someone moved in it. Their numbers follow four rules:
 * - A line moved into a list counts with it; put above its first line, it begins the list instead.
 * - A line moved out of its list, to stand alone further down, goes on counting from the list above it.
 * - A list parted by something put in its middle goes on below it.
 * - A list whose beginning has gone begins with the next line, at the same number.
 */
internal fun recount(before: List<Block>, now: List<Block>, moved: BlockId?): Map<BlockId, BlockKind.Numbered> {
    val plain = BlockKind.Numbered()
    val was = Siblings(before)
    val stands = Siblings(now)
    val kinds = now.associateTo(HashMap()) { it.id to it.kind }
    val out = LinkedHashMap<BlockId, BlockKind.Numbered>()
    fun numbered(id: BlockId?) = id != null && kinds[id] is BlockKind.Numbered
    fun set(id: BlockId, kind: BlockKind.Numbered) {
        if (kinds[id] == kind) return
        kinds[id] = kind
        out[id] = kind
    }

    var alone = false
    val own = moved?.let(was::numbered)
    if (own != null && numbered(moved)) {
        val under = stands.after(moved)
        if (numbered(stands.above(moved))) {
            set(moved, plain)
        } else if (under != null && was.numbered(under) != null && numbered(under) && was.above(under) != moved) {
            set(moved, kinds.getValue(under) as BlockKind.Numbered)
            set(under, plain)
        } else {
            alone = true
            val led = was.after(moved)?.let(was::numbered) == plain
            val above = stands.before(moved).any(::numbered)
            when {
                own.start != null && !(led && above) -> Unit
                else -> set(moved, if (above) BlockKind.Numbered(goesOn = true) else plain)
            }
        }
    }

    for (block in now) {
        val id = block.id
        if (id == moved || kinds[id] != plain || numbered(stands.above(id)) || was.parent(id) != block.parent) continue
        var head = was.above(id)?.takeIf { was.numbered(it) != null } ?: continue
        val list = ArrayList<BlockId>()
        while (true) {
            list += head
            if (was.numbered(head) != plain) break
            head = was.above(head)?.takeIf { was.numbered(it) != null } ?: break
        }
        val above = stands.before(id).toSet()
        val parted = list.any { it in above && numbered(it) && (it != moved || alone) }
        set(id, if (parted) BlockKind.Numbered(goesOn = true) else was.numbered(head) ?: plain)
    }
    return out
}

/** The blocks of a note by who stands above whom at each level. */
private class Siblings(blocks: List<Block>) {
    private val byId = blocks.associateBy { it.id }
    private val levels = blocks.groupBy({ it.parent }, { it.id })
    private val places = levels.values.flatMap { level -> level.mapIndexed { i, id -> id to i } }.toMap()

    private fun level(id: BlockId): List<BlockId> = byId[id]?.let { levels[it.parent] }.orEmpty()

    fun parent(id: BlockId): BlockId? = byId[id]?.parent

    fun above(id: BlockId): BlockId? = places[id]?.let { level(id).getOrNull(it - 1) }

    fun after(id: BlockId): BlockId? = places[id]?.let { level(id).getOrNull(it + 1) }

    /** All that stands above [id] at its level. */
    fun before(id: BlockId): List<BlockId> = level(id).subList(0, places[id] ?: 0)

    fun numbered(id: BlockId): BlockKind.Numbered? = byId[id]?.kind as? BlockKind.Numbered
}

/** Within a step: makes [change], and keeps the numbered lists of the note, as it stood [before], counting as they did. */
internal fun <R> NoteDocument.counting(before: List<Block>, moved: BlockId? = null, change: NoteDocument.() -> R): R {
    val result = change()
    if (before.any { it.kind is BlockKind.Numbered }) recount(before, blocks(), moved).forEach { (id, kind) -> setKind(id, kind) }
    return result
}

/** A number typed at the start of a line to number it: "3. ", "3) " or "3- ", in the digits of any of the keyboards here. */
internal class TypedNumber(val number: Int, val length: Int)

/** The [TypedNumber] that ends with the space before [caret], if [text] starts with one. Three digits at most: "2024. " opens a sentence. */
internal fun typedNumber(text: String, caret: Int): TypedNumber? {
    val digits = text.takeWhile { digit(it) != null }
    if (digits.length !in 1..3 || caret != digits.length + 2 || text.length < caret) return null
    if (text[digits.length] !in ".)-" || text[caret - 1] != ' ') return null
    return TypedNumber(digits.fold(0) { n, c -> n * 10 + digit(c)!! }, caret)
}

/** The value of a Latin, Arabic or Persian digit. */
internal fun digit(c: Char): Int? = when (c) {
    in '0'..'9' -> c - '0'
    in '\u0660'..'\u0669' -> c - '\u0660'
    in '\u06F0'..'\u06F9' -> c - '\u06F0'
    else -> null
}
