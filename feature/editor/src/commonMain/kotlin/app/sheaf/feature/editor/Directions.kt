// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind

/** How much of a line is read to tell which way it goes: enough for its words to speak for the rest. */
private const val DirectionReach = 240

/**
 * [text]'s own direction, by most of its words: Arabic and Hebrew right to left, any other letter left to right. So a line
 * that begins with an app's name but is written in Arabic reads as Arabic. As many of each go by the first. Set explicitly
 * rather than left to the text engine, so an Arabic line in an English note (and the reverse) also aligns to its own side
 * on every platform. Null for text with no letter yet.
 */
internal fun directionOf(text: String): TextDirection? {
    var first: TextDirection? = null
    // Words read from the right, less those read from the left.
    var lean = 0
    var inWord = false
    for (i in 0 until minOf(text.length, DirectionReach)) {
        val c = text[i]
        if (c.isWhitespace()) {
            inWord = false
            continue
        }
        if (inWord) continue
        val rtl = c.isRightToLeft()
        if (!rtl && !c.isLetter()) continue
        // A word goes by its first letter, whatever it is joined to: an address is one word.
        inWord = true
        lean += if (rtl) 1 else -1
        if (first == null) first = if (rtl) TextDirection.Rtl else TextDirection.Ltr
    }
    return when {
        lean > 0 -> TextDirection.Rtl
        lean < 0 -> TextDirection.Ltr
        else -> first
    }
}

private fun Char.isRightToLeft(): Boolean {
    val code = code
    // An Arabic digit or comma says nothing about the words around it.
    return (code in 0x0590..0x08FF && isLetter()) || code in 0xFB1D..0xFDFF || code in 0xFE70..0xFEFF
}

internal fun TextStyle.withDirectionOf(text: String, otherwise: LayoutDirection? = null): TextStyle {
    if (textDirection == TextDirection.Ltr) return this // code stays left to right
    val direction = directionOf(text) ?: otherwise?.asText() ?: return this
    return copy(textDirection = direction)
}

internal fun LayoutDirection.asText(): TextDirection = if (this == LayoutDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr

/**
 * Which way a note reads, for its lines that don't say: those with no words yet. An item of a list goes with the list, and
 * any other line as most of the note does; a note with nothing in it goes as the [page], which is the language of the device.
 */
internal class NoteDirection(title: String, private val blocks: List<Block>, private val page: LayoutDirection, known: LineDirections = LineDirections()) {
    /** The way of each of [blocks] by its own words, null where it says none. */
    private val own: List<LayoutDirection?> = known.of(blocks)

    /** The way most of its lines read. */
    val most: LayoutDirection = run {
        val called = directionOf(title)?.asLayout()
        val rtl = own.count { it == LayoutDirection.Rtl } + if (called == LayoutDirection.Rtl) 1 else 0
        val ltr = own.count { it == LayoutDirection.Ltr } + if (called == LayoutDirection.Ltr) 1 else 0
        when {
            rtl > ltr -> LayoutDirection.Rtl
            ltr > rtl -> LayoutDirection.Ltr
            else -> page
        }
    }

    private val silent: Map<BlockId, LayoutDirection> = if (blocks.indices.none { own[it] == null && blocks[it].kind.isItem }) emptyMap() else buildMap {
        val own = HashMap<BlockId, LayoutDirection>()
        blocks.forEachIndexed { at, block -> this@NoteDirection.own[at]?.let { own[block.id] = it } }
        for (level in blocks.groupBy { it.parent }.values) {
            level.forEachIndexed { at, block ->
                if (block.id !in own && block.kind.isItem) {
                    val list = { i: Int -> level.getOrNull(i)?.takeIf { it.kind.isItem } }
                    val above = generateSequence(at - 1) { it - 1 }.map(list).takeWhile { it != null }.firstNotNullOfOrNull { own[it!!.id] }
                    val under = { generateSequence(at + 1) { it + 1 }.map(list).takeWhile { it != null }.firstNotNullOfOrNull { own[it!!.id] } }
                    (above ?: under() ?: block.parent?.let(own::get))?.let { put(block.id, it) }
                }
            }
        }
    }

    /** The way the line [id] reads while it says nothing. */
    fun of(id: BlockId): LayoutDirection = silent[id] ?: most
}

/** The ways the lines of a note read by their own words. It keeps them, so that a line added to a long note has only that line read. */
internal class LineDirections {
    private var before: List<Block> = emptyList()
    private var ways: List<LayoutDirection?> = emptyList()

    /**
     * The way of each of [blocks], null for one that says none. An edit leaves the lines above and below it as they were, and
     * those aren't read again; nor are lines between them that only moved.
     */
    fun of(blocks: List<Block>): List<LayoutDirection?> {
        val most = minOf(blocks.size, before.size)
        var above = 0
        while (above < most && blocks[above] === before[above]) above++
        var below = 0
        while (below < most - above && blocks[blocks.size - 1 - below] === before[before.size - 1 - below]) below++
        val was = HashMap<BlockId, Int>()
        for (at in above until before.size - below) was[before[at].id] = at
        val now = ArrayList<LayoutDirection?>(blocks.size)
        for (at in 0 until above) now += ways[at]
        for (at in above until blocks.size - below) {
            val block = blocks[at]
            val known = was[block.id]?.takeIf { before[it] === block }
            now += if (known != null) ways[known] else read(block)
        }
        for (at in ways.size - below until ways.size) now += ways[at]
        before = blocks
        ways = now
        return now
    }

    private fun read(block: Block) = if (!block.kind.hasText || block.kind is BlockKind.Code) null else directionOf(block.text)?.asLayout()
}

private val BlockKind.isItem: Boolean get() = this == BlockKind.Bullet || this is BlockKind.Numbered || this is BlockKind.Todo || this == BlockKind.Toggle

private fun TextDirection.asLayout() = if (this == TextDirection.Rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
