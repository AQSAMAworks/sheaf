// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteView
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Folders the way the drawer arranges them: dragged into order, nested, coloured; notes dropped on them. */
class FolderOrganisationTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-folders").toString())

    private fun TestScope.repository() = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))

    private suspend fun NoteRepository.names(parent: FolderId? = null) = folders.first().filter { it.parent == parent }.map { it.name }

    @Test
    fun foldersKeepTheOrderTheyAreDraggedInto() = runTest {
        val notes = repository()
        val work = notes.createFolder("Work")
        val home = notes.createFolder("Home")
        val trips = notes.createFolder("Trips")
        assertEquals(listOf("Work", "Home", "Trips"), notes.names())

        notes.placeFolder(trips, parent = null, index = 0)
        assertEquals(listOf("Trips", "Work", "Home"), notes.names())

        // Dropped onto Work: nested inside it.
        notes.placeFolder(home, parent = work, index = 0)
        assertEquals(listOf("Trips", "Work"), notes.names())
        assertEquals(listOf("Home"), notes.names(work))

        // Never inside itself or its own folder, and nothing changes when refused.
        assertFailsWith<Exception> { notes.placeFolder(work, parent = home, index = 0) }
        assertFailsWith<Exception> { notes.placeFolder(work, parent = work, index = 0) }
        assertEquals(listOf("Trips", "Work"), notes.names())
    }

    @Test
    fun aFolderKeepsItsColourAndIcon() = runTest {
        val notes = repository()
        val id = notes.createFolder("Recipes")
        notes.setFolderLook(id, color = "amber", icon = "restaurant")
        val folder = notes.folders.first().single()
        assertEquals("amber", folder.color)
        assertEquals("restaurant", folder.icon)
        notes.setFolderLook(id, color = null, icon = null)
        assertNull(notes.folders.first().single().color)
    }

    @Test
    fun notesDroppedTogetherMoveAndPinTogether() = runTest {
        val notes = repository()
        val folder = notes.createFolder("Inbox")
        val a = notes.importMarkdown("# One")
        val b = notes.importMarkdown("# Two")
        notes.moveNotes(listOf(a, b), folder)
        assertEquals(2, notes.view(NoteView.InFolder(folder)).first().size)
        notes.setPinned(listOf(a, b), true)
        assertEquals(2, notes.counts.first().pinned)
        notes.moveNotes(listOf(a, b), null)
        assertEquals(2, notes.counts.first().unfiled)
        assertEquals("# One\n\n# Two", notes.exportMarkdown(listOf(a, b)).trim().replace(Regex("\n{3,}"), "\n\n"))
    }

    @Test
    fun picturesHaveTheirOwnViewAndCount() = runTest {
        val notes = repository()
        notes.importMarkdown("# Words only")
        val hash = notes.putAttachment(byteArrayOf(1, 2, 3), "image/png")
        val pictured = notes.importMarkdown("# Holiday\n\n![](sheaf:$hash)")
        val pictures = notes.view(NoteView.Pictures).first()
        assertEquals(listOf(pictured), pictures.map { it.id })
        assertEquals(1, notes.counts.first().pictures)
        // A note that only speaks is media too, and says for how long until it is locked.
        val spoken = notes.importMarkdown("# Call\n")
        val session = notes.open(spoken)
        for (ms in listOf(61_000L, 5_000L)) session.edit { insertBlock(null, 0, BlockKind.Audio(hash, ms, "09az")) }
        session.close()
        assertEquals(setOf(pictured, spoken), notes.view(NoteView.Pictures).first().map { it.id }.toSet())
        assertEquals(66_000, notes.view(NoteView.All).first().single { it.id == spoken }.voiceMs)
        assertEquals(2, notes.counts.first().pictures)
    }
}
