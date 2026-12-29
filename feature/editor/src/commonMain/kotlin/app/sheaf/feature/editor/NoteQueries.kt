// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind

/**
 * One place [findMatches] found the query: in a block, in a table's [cell], or in the title when [block] is null.
 * UTF-16, end exclusive.
 */
data class FindMatch(val block: BlockId?, val start: Int, val end: Int, val cell: TableCell? = null)

/**
 * Every place [query] occurs in the title, the text blocks and the tables, in reading order, ignoring case. Offsets are UTF-16
 * and a match never starts or ends inside a surrogate pair. A blank query finds nothing.
 */
fun findMatches(title: String, blocks: List<Block>, query: String): List<FindMatch> {
    if (query.isBlank()) return emptyList()
    val matches = ArrayList<FindMatch>()
    fun scan(block: BlockId?, text: String, cell: TableCell? = null) {
        var from = 0
        while (from <= text.length - query.length) {
            val at = text.indexOf(query, from, ignoreCase = true)
            if (at < 0) break
            val end = at + query.length
            val splits = (at > 0 && text[at].isLowSurrogate()) || (end < text.length && text[end].isLowSurrogate())
            if (!splits) matches += FindMatch(block, at, end, cell)
            from = if (splits) at + 1 else end
        }
    }
    scan(null, title)
    for (block in blocks) {
        val kind = block.kind
        if (kind is BlockKind.Table) {
            for (row in kind.rows) kind.columns.forEachIndexed { i, column -> scan(block.id, row.cells[i], TableCell(block.id, row.id, column)) }
        } else if (kind.hasText || kind.isNamed) {
            scan(block.id, block.text)
        }
    }
    return matches
}

/**
 * The blocks the editor shows: everything nested under a collapsed toggle is hidden. Collapsing is a view of the
 * note on this screen, not part of the note.
 */
fun visibleBlocks(blocks: List<Block>, collapsed: Set<BlockId>): List<Block> {
    if (collapsed.isEmpty()) return blocks
    val shown = ArrayList<Block>(blocks.size)
    var hideDeeperThan = Int.MAX_VALUE
    for (block in blocks) {
        if (block.depth > hideDeeperThan) continue
        hideDeeperThan = Int.MAX_VALUE
        shown += block
        if (block.kind == BlockKind.Toggle && block.id in collapsed) hideDeeperThan = block.depth
    }
    return shown
}

/** The collapsed toggles that hide [id], so finding text inside one can open it. */
fun togglesHiding(blocks: List<Block>, id: BlockId, collapsed: Set<BlockId>): Set<BlockId> {
    if (collapsed.isEmpty()) return emptySet()
    val byId = blocks.associateBy { it.id }
    val hiding = HashSet<BlockId>()
    var parent = byId[id]?.parent
    while (parent != null) {
        if (parent in collapsed) hiding += parent
        parent = byId[parent]?.parent
    }
    return hiding
}

/** What the note info sheet counts. Characters are Unicode code points, so a surrogate pair counts once. */
data class NoteStats(val words: Int, val characters: Int, val blocks: Int)

fun noteStats(title: String, blocks: List<Block>): NoteStats {
    var words = 0
    var characters = 0
    fun count(text: String) {
        var inWord = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (!c.isLowSurrogate()) characters++
            val letter = !c.isWhitespace()
            if (letter && !inWord) words++
            inWord = letter
            i++
        }
    }
    count(title)
    for (block in blocks) {
        val kind = block.kind
        if (kind is BlockKind.Table) kind.rows.forEach { row -> row.cells.forEach(::count) } else if (kind.hasText) count(block.text)
    }
    return NoteStats(words = words, characters = characters, blocks = blocks.size)
}
