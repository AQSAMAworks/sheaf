// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.engine.NoteDocument
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.Span
import app.sheaf.core.model.TextStyle

/**
 * What is selected across the lines of a note, from [anchor], where it began, to [head], the end that moves; either may
 * come first. In a block without text (a picture, a table) an offset of 0 is before it and 1 after it.
 */
data class NoteRange(val anchor: Caret, val head: Caret)

/** What of one block is selected, in UTF-16 units; all of a block without text is 0 to 1. */
data class RangePart(val start: Int, val end: Int)

/** How long [this] counts in a selection. */
internal val Block.extent: Int get() = if (kind.hasText) text.length else 1

/** A [NoteRange] laid over the note as it is: its ends in reading order, and what each of its blocks has selected. */
internal class RangeLines(val first: Caret, val last: Caret, val blocks: List<Block>) {
    val parts: Map<BlockId, RangePart> = blocks.associate { block ->
        block.id to RangePart(if (block.id == first.block) first.offset else 0, if (block.id == last.block) last.offset else block.extent)
    }

    val isEmpty: Boolean get() = first == last

    /** The blocks with text, each with what of it is selected. */
    val lines: List<Pair<Block, RangePart>> get() = blocks.filter { it.kind.hasText }.map { it to parts.getValue(it.id) }
}

/** This selection in [blocks], or null once a block at either end is gone. */
internal fun NoteRange.over(blocks: List<Block>): RangeLines? {
    val from = blocks.indexOfFirst { it.id == anchor.block }
    val to = blocks.indexOfFirst { it.id == head.block }
    if (from < 0 || to < 0) return null
    val a = anchor.copy(offset = anchor.offset.coerceIn(0, blocks[from].extent))
    val b = head.copy(offset = head.offset.coerceIn(0, blocks[to].extent))
    val forward = from < to || (from == to && a.offset <= b.offset)
    return RangeLines(if (forward) a else b, if (forward) b else a, blocks.subList(minOf(from, to), maxOf(from, to) + 1))
}

/** What was copied out of a note: its [blocks], cut to what was selected, and the [text] other apps are given. */
internal class NoteClip(val blocks: List<Block>, val text: String)

/** What was last copied, so pasting it back into a note brings the lines as they were and not only their words. */
internal object NoteClipboard {
    var last: NoteClip? = null

    /** What [pasted] was before it became text, if it is what was last copied here. */
    fun match(pasted: String): NoteClip? = last?.takeIf { it.text == pasted }
}

internal fun RangeLines.clip(): NoteClip {
    val cut = blocks.mapNotNull { block ->
        val part = parts.getValue(block.id)
        when {
            block.kind.hasText -> block.copy(spans = block.spans.cut(part.start, part.end), ink = emptyList())
            part.start < part.end -> block.copy(ink = emptyList())
            else -> null
        }
    }
    // One line, or part of one, is its words: what kind of line they came from says nothing about where they go.
    val single = cut.singleOrNull()?.takeIf { it.kind.hasText }
    if (single != null) return NoteClip(listOf(single.copy(kind = BlockKind.Paragraph)), single.text)
    val numbers = listNumbers(cut)
    val shallow = cut.minOfOrNull { it.depth } ?: 0
    return NoteClip(cut, cut.joinToString("\n") { "    ".repeat(it.depth - shallow) + it.asText(numbers[it.id] ?: 1) })
}

/** The runs of text from [start] to [end]. */
internal fun List<Span>.cut(start: Int, end: Int): List<Span> {
    var at = 0
    return mapNotNull { span ->
        val from = (start - at).coerceIn(0, span.text.length)
        val to = (end - at).coerceIn(0, span.text.length)
        at += span.text.length
        if (from < to) span.copy(text = span.text.substring(from, to)) else null
    }
}

/** The block as a line of plain text that still reads as what it is in a message or an email. */
private fun Block.asText(number: Int): String = when (val kind = kind) {
    is BlockKind.Todo -> (if (kind.checked) "☑ " else "☐ ") + text
    BlockKind.Bullet -> "• $text"
    is BlockKind.Numbered -> "$number. $text"
    BlockKind.Divider -> "———"
    is BlockKind.Table -> kind.rows.joinToString("\n") { row -> row.cells.joinToString("\t") }
    else -> text
}

/**
 * Within a step: takes out what [range] covers and joins what is left of its first and last lines. What was nested
 * under a line that goes stays, a level up. Returns where the caret goes.
 */
internal fun NoteDocument.deleteRange(range: RangeLines): Caret {
    val (first, last) = range.first to range.last
    val top = range.blocks.first()
    val foot = range.blocks.last()
    if (top.id == foot.id && top.kind.hasText) {
        if (last.offset > first.offset) deleteText(top.id, first.offset, last.offset - first.offset)
        return Caret(top.id, first.offset)
    }
    val goes = range.blocks.filter { block ->
        val part = range.parts.getValue(block.id)
        if (block.id == top.id || block.id == foot.id) !block.kind.hasText && part.start < part.end else true
    }
    val going = goes.mapTo(HashSet()) { it.id }
    // Where writing goes on when both ends are pictures or the like, which leave no line behind.
    val spare = if (top.kind.hasText || foot.kind.hasText) {
        null
    } else {
        insertBlock(top.parent, blocks().filter { it.parent == top.parent }.indexOfFirst { it.id == top.id } + if (top.id in going) 0 else 1, BlockKind.Paragraph)
    }
    if (top.kind.hasText && first.offset < top.text.length) deleteText(top.id, first.offset, top.text.length - first.offset)
    if (foot.kind.hasText && last.offset > 0) deleteText(foot.id, 0, last.offset)
    // Only what the last block is nested in can hold anything that stays: the rest goes with all it holds.
    val above = HashSet<BlockId>()
    var parent = foot.parent
    val byId = range.blocks.associateBy { it.id }
    while (parent != null) {
        above += parent
        parent = byId[parent]?.parent
    }
    for (block in goes) if (block.id !in above && block.parent.let { it !in going || it in above }) deleteBlock(block.id)
    for (block in goes.asReversed()) {
        if (block.id !in above) continue
        val now = blocks()
        val index = now.filter { it.parent == block.parent }.indexOfFirst { it.id == block.id }
        now.filter { it.parent == block.id }.forEachIndexed { n, child -> moveBlock(child.id, block.parent, index + n) }
        deleteBlock(block.id)
    }
    if (spare != null) return Caret(spare, 0)
    if (!top.kind.hasText) return Caret(foot.id, 0)
    if (foot.kind.hasText) mergeIntoPrevious(foot.id)
    // A line emptied from its start is a new line, not an empty heading or to-do.
    if (first.offset == 0 && top.kind != BlockKind.Paragraph && block(top.id).text.isEmpty()) setKind(top.id, BlockKind.Paragraph)
    return first
}

/** Within a step: writes [text] at [at], a new line for each line break. Returns the caret after it. */
internal fun NoteDocument.writeLines(at: Caret, text: String): Caret {
    var caret = at
    text.split('\n').forEachIndexed { i, line ->
        if (i > 0) caret = splitBlock(caret.block, caret.offset)
        if (line.isNotEmpty()) {
            insertText(caret.block, caret.offset, line)
            caret = caret.copy(offset = caret.offset + line.length)
        }
    }
    return caret
}

/** Within a step: puts [clip] at [at], its lines as the kinds they were. Returns the caret after it. */
internal fun NoteDocument.paste(at: Caret, clip: NoteClip): Caret {
    val only = clip.blocks.singleOrNull()?.takeIf { it.kind.hasText }
    if (only != null) {
        write(at, only.spans)
        return at.copy(offset = at.offset + only.text.length)
    }
    val line = block(at.block)
    val blank = line.text.isEmpty()
    // Into a line with words: what follows the caret goes on after what is pasted.
    val tail = if (blank) line.id else splitBlock(line.id, at.offset).let { below -> if (at.offset == 0) line.id else below.block }
    val siblings = blocks().filter { it.parent == line.parent }
    var index = siblings.indexOfFirst { it.id == tail }
    var from = clip.blocks
    val head = from.first()
    if (!blank && at.offset > 0 && head.kind.hasText) {
        write(at, head.spans)
        from = from.drop(1)
    }
    val made = HashMap<BlockId, BlockId>()
    val under = HashMap<BlockId, Int>()
    var end: Pair<BlockId, Block>? = null
    for (block in from) {
        val parent = block.parent?.let { made[it] }
        val id = if (parent == null) insertCopy(line.parent, index++, block) else insertCopy(parent, under.getOrElse(parent) { 0 }.also { under[parent] = it + 1 }, block)
        made[block.id] = id
        end = id to block
    }
    val (id, block) = end ?: return Caret(line.id, at.offset + head.text.length)
    if (!block.kind.hasText) return Caret(tail, 0)
    // The empty line it was pasted on has done its work; otherwise what followed the caret joins the last line pasted.
    mergeIntoPrevious(tail)
    return Caret(id, block.text.length)
}

private fun NoteDocument.write(at: Caret, spans: List<Span>) {
    insertText(at.block, at.offset, spans.joinToString("") { it.text })
    var from = at.offset
    val around = HashSet<TextStyle>()
    for (span in block(at.block).spans) around += span.styles
    for (span in spans) {
        val to = from + span.text.length
        // Text put inside a bold word is bold only if it was where it came from.
        for (style in around - span.styles) removeStyle(at.block, from, to, style)
        for (style in span.styles) addStyle(at.block, from, to, style)
        from = to
    }
}

/** Within a step: a copy of [block] alone, what its kind holds (a table's cells, a drawing's strokes) included. */
private fun NoteDocument.insertCopy(parent: BlockId?, index: Int, block: Block): BlockId {
    val id = insertBlock(parent, index, block.kind, if (block.kind.hasText) block.text else "")
    var at = 0
    for (span in block.spans) {
        for (style in span.styles) addStyle(id, at, at + span.text.length, style)
        at += span.text.length
    }
    return id
}
