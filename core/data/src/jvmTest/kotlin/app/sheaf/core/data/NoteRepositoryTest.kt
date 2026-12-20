// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Folder
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteView
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class NoteRepositoryTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-repo").toString())

    private fun TestScope.repository(store: NoteStore = this@NoteRepositoryTest.store, now: () -> Long = System::currentTimeMillis) =
        NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler), saveDelay = 400.milliseconds, now = now)

    /** Counts folder queries, to see how often the repository asks the store. */
    private class CountingStore(private val inner: NoteStore) : NoteStore by inner {
        var folderQueries = 0

        override fun listFolders(): List<Folder> = inner.listFolders().also { folderQueries++ }
    }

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

    @Test
    fun oneNotesSummaryFollowsItsSavesAndTheTrash() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit {
            setTitle("Plan")
            insertBlock(null, 0, BlockKind.Paragraph, "ship it #work")
        }
        session.flush()
        val saved = notes.summary(id).first()
        assertEquals("Plan", saved?.title)
        assertEquals(listOf("work"), saved?.tags)
        assertFalse(saved!!.trashed)

        session.close()
        notes.trash(id)
        assertTrue(notes.summary(id).first()!!.trashed, "a note trashed elsewhere shows as trashed")
        notes.deleteForever(id)
        assertEquals(null, notes.summary(id).first())
    }

    @Test
    fun undoRevertsTypingSavesAndRedoes() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        assertFalse(session.content.value.canUndo)
        session.edit { setTitle("Kept") }
        session.newUndoStep()
        session.edit { setTitle("Kept, then typed") }
        assertTrue(session.content.value.canUndo)

        assertTrue(session.undo())
        assertEquals("Kept", session.content.value.title)
        assertTrue(session.content.value.canRedo)
        advanceTimeBy(500.milliseconds)
        advanceUntilIdle()
        assertEquals("Kept", notes.notes.first().single().title, "an undo saves like an edit")

        assertTrue(session.redo())
        assertEquals("Kept, then typed", session.content.value.title)
        assertFalse(session.content.value.canRedo)
        session.close()
        assertEquals("Kept, then typed", notes.notes.first().single().title)
    }

    @Test
    fun undoLeavesAChangeFromAnotherDevice() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { insertBlock(null, 0, BlockKind.Paragraph, "mine") }
        val remote = store.openNote(id).use { other ->
            other.setTitle("From the laptop")
            other.exportUpdates()
        }
        session.edit { import(remote) }
        assertEquals("From the laptop", session.content.value.title)

        assertTrue(session.undo())
        assertEquals("From the laptop", session.content.value.title)
        assertTrue(session.content.value.blocks.isEmpty())
        assertFalse(session.content.value.canUndo)
        session.close()
    }

    @Test
    fun viewsSortAndCountsMatch() = runTest {
        val notes = repository()
        for (title in listOf("beta", "Alpha", "")) {
            val session = notes.open(notes.createNote())
            session.edit { setTitle(title) }
            session.close()
            Thread.sleep(3)
        }
        assertEquals(listOf("", "Alpha", "beta"), notes.view(NoteView.All).first().map { it.title })
        assertEquals(listOf("Alpha", "beta", ""), notes.view(NoteView.All, NoteSort.Title).first().map { it.title })
        assertEquals(LibraryCounts(all = 3, unfiled = 3), notes.counts.first())

        val copy = notes.duplicate(notes.view(NoteView.All, NoteSort.Title).first().first().id)
        assertEquals("Alpha", notes.view(NoteView.All, NoteSort.Created).first().first().title)
        assertEquals(copy, notes.view(NoteView.All, NoteSort.Created).first().first().id)
        notes.trash(copy)
        assertEquals(LibraryCounts(all = 3, unfiled = 3, trash = 1), notes.counts.first())
    }

    @Test
    fun theTrashKeepsNotesForTheChosenDays() = runTest {
        var clock = System.currentTimeMillis()
        val notes = repository(now = { clock })
        val id = notes.createNote()
        notes.trash(id)
        assertEquals(0, notes.purgeTrash(30))
        clock += 31.days.inWholeMilliseconds
        assertEquals(0, notes.purgeTrash(0), "0 keeps notes forever")
        assertEquals(id, notes.trash.first().single().id)
        assertEquals(1, notes.purgeTrash(30))
        assertTrue(notes.trash.first().isEmpty())
    }

    @Test
    fun everyNoteExportsAsMarkdown() = runTest {
        val notes = repository()
        notes.importMarkdown("# One\n\n- [ ] task")
        notes.trash(notes.importMarkdown("# Gone"))
        assertEquals(listOf("One" to "# One\n\n- [ ] task\n"), notes.exportAllMarkdown())
    }

    @Test
    fun sharedFlowsQueryOncePerChangeAndSkipRepeats() = runTest {
        val counting = CountingStore(store)
        val notes = repository(store = counting)
        notes.createFolder("Inbox")
        val seenByA = mutableListOf<List<Folder>>()
        val seenByB = mutableListOf<List<Folder>>()
        backgroundScope.launch { notes.folders.collect { seenByA += it } }
        backgroundScope.launch { notes.folders.collect { seenByB += it } }
        runCurrent()
        assertEquals(1, counting.folderQueries, "two collectors, one query")
        assertEquals(1, seenByA.size)
        assertEquals(seenByA, seenByB)

        // Typing saves the note, which changes nothing the folders list shows.
        val session = notes.open(notes.createNote())
        session.edit { setTitle("typing") }
        advanceTimeBy(500.milliseconds)
        runCurrent()
        session.close()
        runCurrent()
        assertEquals(1, seenByA.size, "no repeat of an unchanged list")
        assertNotEquals(1, counting.folderQueries)

        notes.createFolder("Work")
        runCurrent()
        assertEquals(listOf(listOf("Inbox"), listOf("Inbox", "Work")), seenByA.map { list -> list.map { it.name } })
        assertEquals(seenByA, seenByB)
    }
}
