// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    private val tree = listOf(folder("a"), folder("a1", "a"), folder("a2", "a"), folder("a1x", "a1"), folder("b"), folder("c"))

    @Test
    fun aFoldedFolderHidesItsWholeBranchAndNothingElse() {
        fun shown(vararg folded: String) = unfolded(folderTree(tree), folded.mapTo(HashSet(), ::FolderId)).map { it.folder.name }
        assertEquals(listOf("a", "a1", "a1x", "a2", "b", "c"), shown())
        assertEquals(listOf("a", "b", "c"), shown("a"))
        assertEquals(listOf("a", "a1", "a2", "b", "c"), shown("a1"))
        // Folded inside a folded one stays out of sight, and one with nothing inside changes nothing.
        assertEquals(listOf("a", "b", "c"), shown("a", "a1", "b"))
    }

    @Test
    fun aDraggedFolderLandsBeforeAfterOrInsideTheRowItIsOver() {
        val b = FolderId("b")
        assertEquals(FolderDrop.Before(FolderId("c")), folderDrop(tree, b, FolderId("c"), 0.1f))
        assertEquals(FolderDrop.Inside(FolderId("c")), folderDrop(tree, b, FolderId("c"), 0.5f))
        assertEquals(FolderDrop.After(FolderId("c")), folderDrop(tree, b, FolderId("c"), 0.9f))
    }

    @Test
    fun aFolderIsNeverOfferedItselfOrAFolderWithinIt() {
        val a = FolderId("a")
        for (target in listOf("a", "a1", "a2", "a1x")) {
            for (fraction in listOf(0f, 0.5f, 1f)) assertNull(folderDrop(tree, a, FolderId(target), fraction), "$target at $fraction")
        }
        assertEquals(listOf("b", "c"), folderTargets(tree, a).map { it.folder.name })
        // A leaf can go anywhere but onto itself.
        assertEquals(listOf("a", "a1", "a2", "b", "c"), folderTargets(tree, FolderId("a1x")).map { it.folder.name })
    }

    @Test
    fun dropsBecomeTheParentAndIndexTheStoreTakes() {
        val c = FolderId("c")
        // Before a: first at the top.
        assertEquals(FolderPlace(null, 0), folderPlace(tree, c, FolderDrop.Before(FolderId("a"))))
        // After a2, inside a: a's second folder... after a1 and a2, so index 2.
        assertEquals(FolderPlace(FolderId("a"), 2), folderPlace(tree, c, FolderDrop.After(FolderId("a2"))))
        // Inside b: its first folder.
        assertEquals(FolderPlace(FolderId("b"), 0), folderPlace(tree, c, FolderDrop.Inside(FolderId("b"))))
        // b after c, counted without b itself: [a, c] -> index 2.
        assertEquals(FolderPlace(null, 2), folderPlace(tree, FolderId("b"), FolderDrop.After(c)))
        // a before c, without a: [b, c] -> index 1.
        assertEquals(FolderPlace(null, 1), folderPlace(tree, FolderId("a"), FolderDrop.Before(c)))
    }

    @Test
    fun foldersStepUpAndDownAmongTheirSiblings() {
        assertEquals(FolderPlace(null, 0), folderStep(tree, FolderId("b"), up = true))
        assertEquals(FolderPlace(null, 2), folderStep(tree, FolderId("b"), up = false))
        assertNull(folderStep(tree, FolderId("a"), up = true))
        assertNull(folderStep(tree, FolderId("c"), up = false))
        assertEquals(FolderPlace(FolderId("a"), 1), folderStep(tree, FolderId("a1"), up = false))
        assertNull(folderStep(tree, FolderId("a1x"), up = false))
    }

    @Test
    fun aFolderKnowsWhereItIsSoAMoveCanBeUndone() {
        assertEquals(FolderPlace(null, 1), folderPlaceOf(tree, FolderId("b")))
        assertEquals(FolderPlace(FolderId("a"), 1), folderPlaceOf(tree, FolderId("a2")))
        assertEquals(FolderPlace(FolderId("a1"), 0), folderPlaceOf(tree, FolderId("a1x")))
        assertNull(folderPlaceOf(tree, FolderId("gone")))
        // Putting it back where it was, after it moved, restores the order.
        val c = FolderId("c")
        val from = folderPlaceOf(tree, c)!!
        val moved = listOf(folder("c"), folder("a"), folder("a1", "a"), folder("a2", "a"), folder("a1x", "a1"), folder("b"))
        assertEquals(FolderPlace(null, 0), folderPlaceOf(moved, c))
        assertEquals(FolderPlace(null, 2), from)
    }

    @Test
    fun aDropWhereTheFolderAlreadyIsIsNoMove() {
        val b = FolderId("b")
        // After a, or before c, is where b is now.
        assertFalse(folderMoves(tree, b, folderPlace(tree, b, FolderDrop.After(FolderId("a")))!!))
        assertFalse(folderMoves(tree, b, folderPlace(tree, b, FolderDrop.Before(FolderId("c")))!!))
        assertTrue(folderMoves(tree, b, folderPlace(tree, b, FolderDrop.After(FolderId("c")))!!))
        assertTrue(folderMoves(tree, b, FolderPlace(FolderId("a"), 0)))
        // Moved into the top level, last, where c already is: no move; b to last is one.
        assertFalse(folderMoves(tree, FolderId("c"), FolderPlace(null, Int.MAX_VALUE)))
        assertTrue(folderMoves(tree, b, FolderPlace(null, Int.MAX_VALUE)))
    }
}
