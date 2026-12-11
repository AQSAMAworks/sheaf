// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId

/** A folder and how deep it sits, for drawing the tree as an indented list. */
data class FolderRow(val folder: Folder, val depth: Int)

/**
 * Folders in tree order: each folder followed by the folders inside it, siblings in the order given (the store
 * sorts by name). A folder whose parent is missing shows at the top, so nothing disappears.
 */
fun folderTree(folders: List<Folder>): List<FolderRow> {
    val ids = folders.mapTo(HashSet()) { it.id }
    val children = folders.groupBy { folder -> folder.parent?.takeIf { it in ids } }
    val out = ArrayList<FolderRow>(folders.size)
    val seen = HashSet<FolderId>()
    fun visit(parent: FolderId?, depth: Int) {
        for (folder in children[parent].orEmpty()) {
            if (!seen.add(folder.id)) continue
            out += FolderRow(folder, depth)
            visit(folder.id, depth + 1)
        }
    }
    visit(null, 0)
    // A loop (which the store refuses, but a sync could bring) would leave folders unvisited; list them at the top.
    folders.filter { it.id !in seen }.forEach { out += FolderRow(it, 0) }
    return out
}

/** The folder and every folder inside it, which a folder can't be moved into. */
fun folderAndDescendants(folders: List<Folder>, id: FolderId): Set<FolderId> {
    val children = folders.groupBy { it.parent }
    val out = LinkedHashSet<FolderId>()
    val queue = ArrayDeque(listOf(id))
    while (queue.isNotEmpty()) {
        val next = queue.removeFirst()
        if (out.add(next)) children[next].orEmpty().forEach { queue.add(it.id) }
    }
    return out
}
