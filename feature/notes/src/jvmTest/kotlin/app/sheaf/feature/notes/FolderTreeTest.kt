// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import kotlin.test.Test
import kotlin.test.assertEquals

class FolderTreeTest {
    private fun folder(id: String, parent: String? = null) = Folder(FolderId(id), id, parent?.let(::FolderId), 0)

    @Test
    fun childrenFollowTheirParent() {
        val rows = folderTree(listOf(folder("a"), folder("b"), folder("a1", "a"), folder("a1x", "a1"), folder("orphan", "gone")))
        assertEquals(
            listOf("a" to 0, "a1" to 1, "a1x" to 2, "b" to 0, "orphan" to 0),
            rows.map { it.folder.name to it.depth },
        )
    }

    @Test
    fun loopsStillListEveryFolder() {
        val rows = folderTree(listOf(folder("x", "y"), folder("y", "x")))
        assertEquals(setOf("x", "y"), rows.map { it.folder.name }.toSet())
    }

    @Test
    fun descendantsIncludeTheFolderItself() {
        val all = listOf(folder("a"), folder("a1", "a"), folder("a2", "a"), folder("a1x", "a1"), folder("b"))
        assertEquals(setOf("a", "a1", "a2", "a1x"), folderAndDescendants(all, FolderId("a")).map { it.value }.toSet())
    }
}
