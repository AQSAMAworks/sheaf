// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteView
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class NoteRepositoryTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-repo").toString())

    private fun TestScope.repository() =
        NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler), saveDelay = 400.milliseconds)

    @Test
    fun editsSaveShortlyAfterTheLastOne() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("Draft") }
        session.edit { insertBlock(null, 0, BlockKind.Paragraph, "first line") }
        assertEquals("Draft", session.content.value.title)

        advanceTimeBy(200.milliseconds)
        assertEquals("", notes.notes.first().single().title, "not saved while typing")
        advanceTimeBy(300.milliseconds)
        advanceUntilIdle()
        assertEquals("Draft", notes.notes.first().single().title)
        assertEquals(id, notes.search("first").first().single().id)
        session.close()
    }

    @Test
    fun markdownComesInAsANoteAndGoesBackOut() = runTest {
        val notes = repository()
        val id = notes.importMarkdown("# Groceries\n\n- [ ] eggs\n- [x] **milk**\n\nFor #home")
        val note = notes.notes.first().single()
        assertEquals("Groceries", note.title)
        assertEquals(1, note.openTodos)
        assertEquals(listOf("home"), notes.tags.first().map { it.label })

        val session = notes.open(id)
        assertEquals(listOf(BlockKind.Todo(false), BlockKind.Todo(true), BlockKind.Paragraph), session.content.value.blocks.map { it.kind })
        val markdown = session.markdown()
        assertEquals(markdown, notes.exportMarkdown(id))
        assertTrue(markdown.startsWith("# Groceries\n"), markdown)
        assertTrue("- [x] **milk**" in markdown, markdown)
        session.close()
    }

    @Test
    fun closingSavesWhatIsLeft() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("Quick note") }
        session.close()
        assertEquals("Quick note", notes.notes.first().single().title)

        val reopened = notes.open(id)
        assertEquals("Quick note", reopened.content.value.title)
        reopened.close()
    }

    @Test
    fun trashRestoreAndEmpty() = runTest {
        val notes = repository()
        val id = notes.createNote()
        notes.trash(id)
        assertTrue(notes.notes.first().isEmpty())
        assertEquals(id, notes.trash.first().single().id)
        notes.restore(id)
        assertTrue(notes.trash.first().isEmpty())
        notes.trash(id)
        notes.emptyTrash()
        assertTrue(notes.trash.first().isEmpty() && notes.notes.first().isEmpty())
    }

    @Test
    fun anEmptyNoteIsDiscardedWhenReleased() = runTest {
        val notes = repository()
        val empty = notes.open(notes.createNote())
        empty.edit { insertBlock(null, 0, BlockKind.Paragraph, "  ") }
        empty.release(discardIfEmpty = true)

        val kept = notes.open(notes.createNote())
        kept.edit { setTitle("Keep me") }
        kept.release(discardIfEmpty = true)
        advanceTimeBy(1_000.milliseconds) // releases run in the background scope, which advanceUntilIdle skips

        assertEquals(listOf("Keep me"), notes.notes.first().map { it.title })
    }

    @Test
    fun foldersPinsAndTagsShowInTheirViews() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { insertBlock(null, 0, BlockKind.Paragraph, "plan the #trip") }
        session.edit { setPinned(true) }
        assertTrue(session.content.value.pinned)
        session.close()

        val folder = notes.createFolder("Travel")
        notes.moveNote(id, folder)
        assertEquals(id, notes.view(NoteView.InFolder(folder)).first().single().id)
        assertEquals(id, notes.view(NoteView.Pinned).first().single().id)
        assertEquals(id, notes.view(NoteView.Tagged("TRIP")).first().single().id)
        assertEquals(listOf("trip"), notes.tags.first().map { it.label })
        assertEquals(1, notes.folders.first().single().noteCount)

        notes.deleteFolder(folder)
        assertEquals(id, notes.view(NoteView.Unfiled).first().single().id)
        notes.setPinned(id, false)
        assertTrue(notes.view(NoteView.Pinned).first().isEmpty())
    }

    @Test
    fun releasingWithTrashSavesThenTrashes() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("Old idea") }
        session.release(discardIfEmpty = true, thenTrash = true)
        advanceTimeBy(1000.milliseconds)
        val trashed = notes.trash.first().single()
        assertEquals(id, trashed.id)
        assertEquals("Old idea", trashed.title)
    }
}
