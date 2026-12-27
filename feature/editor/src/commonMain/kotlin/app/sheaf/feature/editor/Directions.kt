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
internal class NoteDirection(title: String, private val blocks: List<Block>, private val page: LayoutDirection) {
    private val own: Map<BlockId, LayoutDirection> = buildMap {
        for (block in blocks) if (block.kind.hasText && block.kind !is BlockKind.Code) directionOf(block.text)?.let { put(block.id, it.asLayout()) }
    }

    /** The way most of its lines read. */
    val most: LayoutDirection = run {
        val all = own.values + listOfNotNull(directionOf(title)?.asLayout())
        val rtl = all.count { it == LayoutDirection.Rtl }
        val ltr = all.size - rtl
        when {
            rtl > ltr -> LayoutDirection.Rtl
            ltr > rtl -> LayoutDirection.Ltr
            else -> page
        }
    }

    private val silent: Map<BlockId, LayoutDirection> = buildMap {
        for (level in blocks.groupBy { it.parent }.values) {
            level.forEachIndexed { at, block ->
                if (block.kind.hasText && block.id !in own && block.kind.isItem) {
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

private val BlockKind.isItem: Boolean get() = this == BlockKind.Bullet || this is BlockKind.Numbered || this is BlockKind.Todo || this == BlockKind.Toggle

private fun TextDirection.asLayout() = if (this == TextDirection.Rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
