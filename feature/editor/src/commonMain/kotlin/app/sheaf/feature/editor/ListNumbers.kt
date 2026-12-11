// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind

/**
 * The number each numbered item shows: items count up within a run of numbered siblings, and any other block
 * between them at the same level starts the count again. Nested blocks don't break their parent's run.
 */
internal fun listNumbers(blocks: List<Block>): Map<BlockId, Int> {
    val numbers = HashMap<BlockId, Int>()
    // The count running at each level, keyed by parent.
    val running = HashMap<BlockId?, Int>()
    for (block in blocks) {
        if (block.kind == BlockKind.Numbered) {
            val n = (running[block.parent] ?: 0) + 1
            running[block.parent] = n
            numbers[block.id] = n
        } else {
            running.remove(block.parent)
        }
    }
    return numbers
}
