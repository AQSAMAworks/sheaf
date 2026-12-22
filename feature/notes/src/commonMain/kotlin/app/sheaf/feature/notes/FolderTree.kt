// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId

/** A folder and how deep it sits, for drawing the tree as an indented list. */
data class FolderRow(val folder: Folder, val depth: Int)

/**
 * Folders in tree order: each folder followed by the folders inside it, siblings in the order given (the store
 * lists them in the order they were placed). A folder whose parent is missing shows at the top, so nothing disappears.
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

/** The rows of [tree] on show when the folders in [folded] keep what is inside them out of sight. */
fun unfolded(tree: List<FolderRow>, folded: Set<FolderId>): List<FolderRow> {
    var hiddenBelow = Int.MAX_VALUE
    return tree.filter { row ->
        if (row.depth > hiddenBelow) return@filter false
        hiddenBelow = if (row.folder.id in folded) row.depth else Int.MAX_VALUE
        true
    }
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

/** Where a folder dragged in the tree lands, relative to the row it is over. */
sealed interface FolderDrop {
    val target: FolderId

    /** Just above [target], beside it. */
    data class Before(override val target: FolderId) : FolderDrop

    /** Just below [target], beside it. */
    data class After(override val target: FolderId) : FolderDrop

    /** Inside [target], as its first folder. */
    data class Inside(override val target: FolderId) : FolderDrop
}

/**
 * Where [dragged] lands when it is over [target]'s row at [fraction] of the row's height (0 at its top edge): the top
 * quarter puts it before, the bottom quarter after, the middle inside. Null where it can't go: onto itself or into
 * any folder within it, so a loop is never offered.
 */
fun folderDrop(folders: List<Folder>, dragged: FolderId, target: FolderId, fraction: Float): FolderDrop? {
    if (target in folderAndDescendants(folders, dragged)) return null
    return when {
        fraction < 0.25f -> FolderDrop.Before(target)
        fraction > 0.75f -> FolderDrop.After(target)
        else -> FolderDrop.Inside(target)
    }
}

/** A folder's new parent and its index among the folders there (counted without it), as the store places it. */
data class FolderPlace(val parent: FolderId?, val index: Int)

/** Turns a [drop] of [dragged] into the parent and index the store takes. */
fun folderPlace(folders: List<Folder>, dragged: FolderId, drop: FolderDrop): FolderPlace? {
    val target = folders.firstOrNull { it.id == drop.target } ?: return null
    if (drop is FolderDrop.Inside) return FolderPlace(target.id, 0)
    val siblings = siblingsOf(folders, target.parent).filter { it.id != dragged }
    val at = siblings.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
    return FolderPlace(target.parent?.takeIf { p -> folders.any { it.id == p } }, if (drop is FolderDrop.Before) at else at + 1)
}

/** One step up or down among the folders beside it, or null at that end. For Move up and Move down. */
fun folderStep(folders: List<Folder>, id: FolderId, up: Boolean): FolderPlace? {
    val folder = folders.firstOrNull { it.id == id } ?: return null
    val siblings = siblingsOf(folders, folder.parent)
    val at = siblings.indexOfFirst { it.id == id }
    val to = if (up) at - 1 else at + 1
    if (at < 0 || to !in siblings.indices) return null
    return FolderPlace(folder.parent, to)
}

/** Where [id] is now, in the terms [folderPlace] uses: its parent and its index among the folders there. For Undo. */
fun folderPlaceOf(folders: List<Folder>, id: FolderId): FolderPlace? {
    val folder = folders.firstOrNull { it.id == id } ?: return null
    val siblings = siblingsOf(folders, folder.parent)
    val parent = folder.parent?.takeIf { p -> folders.any { it.id == p } }
    // The folders before it are the same with it or without it, so its index counts without it as the store does.
    return FolderPlace(parent, siblings.indexOfFirst { it.id == id })
}

/** Whether putting [id] at [at] would move it at all; an index past the end counts as last, as the store takes it. */
fun folderMoves(folders: List<Folder>, id: FolderId, at: FolderPlace): Boolean {
    val from = folderPlaceOf(folders, id) ?: return false
    val there = siblingsOf(folders, at.parent).count { it.id != id }
    return from != FolderPlace(at.parent?.takeIf { p -> folders.any { it.id == p } }, at.index.coerceIn(0, there))
}

/** The folders a folder can be moved into: every folder outside its own branch (the top level is offered apart). */
fun folderTargets(folders: List<Folder>, id: FolderId): List<FolderRow> {
    val branch = folderAndDescendants(folders, id)
    return folderTree(folders).filter { it.folder.id !in branch }
}

/** The folders directly inside [parent] (or at the top), in their order; a folder whose parent is unknown counts as top. */
private fun siblingsOf(folders: List<Folder>, parent: FolderId?): List<Folder> {
    val ids = folders.mapTo(HashSet()) { it.id }
    val key = parent?.takeIf { it in ids }
    return folders.filter { (it.parent?.takeIf { p -> p in ids }) == key }
}
