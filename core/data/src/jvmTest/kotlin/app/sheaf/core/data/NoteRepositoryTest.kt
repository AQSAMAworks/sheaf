// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Folder
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.MapPlaces
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.TextStyle
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class NoteRepositoryTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-repo").toString())

    private fun TestScope.repository(store: NoteStore = this@NoteRepositoryTest.store, now: () -> Long = System::currentTimeMillis) =
        NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler), saveDelay = 400.milliseconds, now = now)

    /** Counts queries and attachment clean-ups, to see how often the repository asks the store. */
    private class CountingStore(private val inner: NoteStore) : NoteStore by inner {
        var folderQueries = 0
        var cleanUps = 0

        /** How often it was asked for the whole library: its notes, a view of them, its tags or its counts. */
        var listings = 0

        override fun listFolders(): List<Folder> = inner.listFolders().also { folderQueries++ }

        override fun listNotes(trashed: Boolean) = inner.listNotes(trashed).also { listings++ }

        override fun listView(view: NoteView, sort: NoteSort) = inner.listView(view, sort).also { listings++ }

        override fun listTags() = inner.listTags().also { listings++ }

        override fun libraryCounts() = inner.libraryCounts().also { listings++ }

        override fun removeUnusedAttachments(): Int = inner.removeUnusedAttachments().also { cleanUps++ }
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
    fun writingAsksTheStoreForNothingButTheNote() = runTest {
        val counting = CountingStore(store)
        val notes = repository(counting)
        val folder = notes.createFolder("Work")
        val other = notes.importMarkdown("# Other\n\n#home")
        val id = notes.importMarkdown("# Plan\n\nfirst")
        val session = notes.open(id)
        val block = session.content.value.blocks.single().id

        // What a library shows, collected as a screen does.
        val views = listOf(NoteView.All to NoteSort.Edited, NoteView.All to NoteSort.Created, NoteView.InFolder(folder) to NoteSort.Edited, NoteView.Pinned to NoteSort.Edited, NoteView.Todos to NoteSort.Edited)
        val shown = HashMap<Any, Any>()
        for ((view, sort) in views) backgroundScope.launch { notes.view(view, sort).collect { shown[view to sort] = it } }
        backgroundScope.launch { notes.notes.collect { shown["notes"] = it } }
        backgroundScope.launch { notes.trash.collect { shown["trash"] = it } }
        backgroundScope.launch { notes.tags.collect { shown["tags"] = it } }
        backgroundScope.launch { notes.counts.collect { shown["counts"] = it } }
        backgroundScope.launch { notes.folders.collect { shown["folders"] = it } }
        runCurrent()

        fun shownAsStored(what: String) {
            for ((view, sort) in views) assertEquals(store.listView(view, sort), shown[view to sort], "$what: $view by $sort")
            assertEquals(store.listNotes(trashed = false), shown["notes"], what)
            assertEquals(store.listNotes(trashed = true), shown["trash"], what)
            assertEquals(store.listTags(), shown["tags"], what)
            assertEquals(store.libraryCounts(), shown["counts"], what)
            assertEquals(store.listFolders(), shown["folders"], what)
        }
        suspend fun change(what: String, change: suspend () -> Unit): Int {
            val before = counting.listings + counting.folderQueries
            // The store's clock tells milliseconds, and two notes written in the same one stand in any order.
            Thread.sleep(2)
            change()
            // Past the save; the collectors above are in the background, which nothing waits for.
            advanceTimeBy(500.milliseconds)
            runCurrent()
            shownAsStored(what)
            return counting.listings + counting.folderQueries - before
        }

        change("the first letter") { session.editText(block) { insertText(block, 0, "a") } }
        repeat(3) { assertEquals(0, change("a letter") { session.editText(block) { insertText(block, 0, "b") } }) }
        assertEquals(0, change("a line") { session.split(block, 2) })
        assertEquals(0, change("the title") { session.edit { setTitle("A new plan") } })

        // What puts the note elsewhere shows everywhere.
        change("a tag") { session.editText(block) { insertText(block, 0, "#idea ") } }
        assertTrue(store.listTags().any { it.label == "idea" })
        change("a to-do") { session.edit { setKind(block, BlockKind.Todo(false)) } }
        assertEquals(1, store.libraryCounts().todos)
        change("a folder") { session.edit { setFolder(folder) } }
        change("a pin") { session.edit { setPinned(true) } }
        assertEquals(1, store.libraryCounts().pinned)
        change("another note's tag") { notes.setPinned(other, true) }
        change("a letter, after another note changed") { session.editText(block) { insertText(block, 0, "c") } }
        change("the trash") { notes.trash(id) }
        session.close()
    }

    @Test
    fun picturesThatComeLateGoToTheEndOfTheirNoteOrOneOfTheirOwn() = runTest {
        val notes = repository()
        val id = notes.importMarkdown("# Trip\n\n- one\n    - two")
        val hashes = listOf(1, 2).map { notes.putAttachment(byteArrayOf(it.toByte()), "image/png") }
        notes.addPictures(id, hashes)
        fun pictures(note: NoteId) = store.openNote(note).let { made -> made.blocks().also { made.close() } }
        assertEquals(hashes, pictures(id).takeLast(2).map { (it.kind as BlockKind.Image).attachment })
        notes.deleteForever(id)
        notes.addPictures(id, hashes.take(1))
        val own = notes.notes.first().single()
        assertEquals(hashes.take(1), pictures(own.id).mapNotNull { (it.kind as? BlockKind.Image)?.attachment })
    }

    @Test
    fun anOwnOrderIsKeptOnThisDeviceAndTouchesNoNote() = runTest {
        val notes = repository()
        val (a, b, c) = listOf("A", "B", "C").map { notes.importMarkdown("# $it") }
        val before = notes.notes.first()
        val sent = store.notesToSend("remote")
        suspend fun order(view: NoteView = NoteView.All, from: NoteRepository = notes) = from.view(view, NoteSort.Manual).first().map { it.title }
        val first = order()
        notes.arrange(c, after = null, before = notes.view(NoteView.All, NoteSort.Manual).first().first { it.id != c }.id)
        assertEquals("C", order().first())
        notes.arrange(c, after = b, before = null)
        assertEquals(order().indexOf("B") + 1, order().indexOf("C"))
        notes.arrange(a, after = c, before = null)
        assertEquals(listOf("B", "C", "A"), order())
        assertEquals(3, first.size)

        assertEquals(before.toSet(), notes.notes.first().toSet(), "no note was edited")
        assertEquals(sent.toSet(), store.notesToSend("remote").toSet())
        assertEquals(listOf("B", "C", "A"), order(from = repository()), "it is there the next time")

        // One in the trash comes back to its place, and the trash itself has no such order.
        notes.trash(c)
        assertEquals(listOf("B", "A"), order())
        assertEquals(listOf("C"), order(NoteView.Trash))
        notes.arrange(a, after = null, before = b)
        notes.restore(c)
        assertEquals(listOf("A", "B", "C"), order())
    }

    @Test
    fun aLinkMadeFromOutsideShowsInAnOpenNoteAndIsTakenBack() = runTest {
        val notes = repository()
        val trip = notes.importMarkdown("# Trip\n\nPack light.")
        val plan = notes.importMarkdown("# Plan\n\nBook the trip first.")
        assertTrue(notes.links.first().isEmpty())
        val editor = notes.open(plan)
        val placed = assertNotNull(notes.linkNotes(plan, trip, "Trip")?.placed)
        assertFalse(placed.added)
        assertEquals("trip", editor.content.value.blocks.single().spans[1].text, "an open editor shows it at once")
        val link = notes.links.first().single()
        assertEquals(plan to trip, link.from to link.to)
        assertEquals("Book the trip first.", link.snippet)
        assertEquals("trip", link.snippet.substring(link.link))
        assertNull(assertNotNull(notes.linkNotes(plan, trip, "Trip"), "they are linked").placed, "and by one link")
        assertTrue(notes.unlinkNotes(plan, trip, placed))
        assertTrue(notes.links.first().isEmpty())
        editor.close()

        // With no such words, a line of its own; written over since, it stays.
        val added = assertNotNull(notes.linkNotes(trip, plan, "Plan")?.placed)
        assertTrue(added.added)
        assertTrue("[Plan](sheaf://note/${plan.value})" in notes.exportMarkdown(trip))
        val again = notes.open(trip)
        again.edit { insertText(added.block, 0, "The ") }
        again.close()
        assertFalse(notes.unlinkNotes(trip, plan, added))
        assertEquals(1, notes.links.first().size)

        assertNull(notes.linkNotes(trip, plan, " "), "a note without a name can't be linked to")
        notes.deleteForever(plan)
        assertNull(notes.linkNotes(trip, plan, "Plan"))
        assertFalse(notes.unlinkNotes(plan, trip, placed))
    }

    @Test
    fun theMapIsKeptOnThisDeviceAndTouchesNoNote() = runTest {
        val notes = repository()
        val id = notes.importMarkdown("# Trip")
        val before = notes.notes.first()
        assertEquals(MapPlaces(), notes.mapPlaces())
        val places = MapPlaces(mapOf("folder:one two" to MapPlaces.Spot(-120f, 40f), "loose" to MapPlaces.Spot(0f, 7f)), mapOf(id to MapPlaces.Sheet("loose", -3f, 9f)))
        notes.keepMapPlaces(places)
        assertEquals(places, repository().mapPlaces(), "it is there the next time")
        assertEquals(before, notes.notes.first())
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
    fun aToDoIsTickedWithoutOpeningItsNoteAndAnOpenEditorShowsIt() = runTest {
        val notes = repository()
        val id = notes.importMarkdown("# Groceries\n\n- [ ] eggs\n- [x] milk\n- [ ] \n\nFor the week")
        val eggs = notes.todos(id).first()
        assertEquals(listOf("eggs" to false, "milk" to true), notes.todos(id).map { it.text to it.checked }, "empty to-dos are left out")

        notes.tick(id, eggs.block, true)
        assertEquals(2, notes.notes.first().single().doneTodos)

        val editor = notes.open(id)
        editor.editText(eggs.block) { insertText(eggs.block, 4, "!") }
        notes.tick(id, eggs.block, false)
        assertEquals(BlockKind.Todo(false), editor.content.value.blocks.first { it.id == eggs.block }.kind)
        assertEquals("eggs!", notes.todos(id).first().text, "an open note answers with its edits")
        editor.undo()
        val back = editor.content.value.blocks.first { it.id == eggs.block }
        assertEquals("eggs!" to true, back.text to (back.kind as BlockKind.Todo).checked, "only the tick is undone")
        assertNotNull((back.kind as BlockKind.Todo).doneAt, "with the date it had")

        // Gone or changed meanwhile: nothing happens.
        editor.edit { setKind(eggs.block, BlockKind.Paragraph) }
        notes.tick(id, eggs.block, true)
        assertEquals(BlockKind.Paragraph, editor.content.value.blocks.first { it.id == eggs.block }.kind)
        editor.close()
        notes.deleteForever(id)
        assertEquals(emptyList(), notes.todos(id))
    }

    @Test
    fun severalToDosTickedTogetherAreOneUndo() = runTest {
        val notes = repository()
        val id = notes.importMarkdown("# Groceries\n\n- [ ] eggs\n- [x] milk\n- [ ] bread\n- [ ] salt")
        val blocks = notes.todos(id).map { it.block }
        val editor = notes.open(id)
        notes.tick(id, blocks.take(3), true)
        assertEquals(listOf(true, true, true, false), notes.todos(id).map { it.checked })
        editor.undo()
        assertEquals(listOf(false, true, false, false), notes.todos(id).map { it.checked })
        editor.close()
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
        advanceTimeBy(2_000.milliseconds) // releases run in the background scope, which advanceUntilIdle skips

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
    fun undoRightAfterTrashingFromTheEditorRestores() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("Oops") }
        session.release(discardIfEmpty = true, thenTrash = true)
        notes.restore(id) // the snackbar's Undo, before the trash has run
        advanceTimeBy(5_000.milliseconds)
        assertTrue(notes.trash.first().isEmpty())
        assertEquals("Oops", notes.summary(id).first()?.title)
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
    fun lockedNotesCanBeLeftOutOfAnExport() = runTest {
        val notes = repository()
        notes.importMarkdown("# One")
        val diary = notes.importMarkdown("# Diary\n\nSecret")
        notes.changeDetails(diary) { it.copy(locked = true) }
        assertEquals(setOf("One", "Diary"), notes.exportAllMarkdown().map { it.first }.toSet())
        assertEquals(listOf("One"), notes.exportAllMarkdown(locked = false).map { it.first })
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

    @Test
    fun anEmptyNewNoteReleasedAndReopenedAtOnceIsKept() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val first = notes.open(id)
        first.release(discardIfEmpty = true)
        // The screen comes back (rotation, a layout change) just after the old one let go.
        advanceTimeBy(300.milliseconds)
        val again = notes.open(id)
        advanceTimeBy(5_000.milliseconds)
        assertEquals(id, notes.summary(id).first()?.id, "still there")
        again.edit { setTitle("Written after all") }
        again.release(discardIfEmpty = true)
        advanceTimeBy(5_000.milliseconds)
        assertEquals("Written after all", notes.summary(id).first()?.title)
    }

    @Test
    fun aReleasedNoteReopensWithItsLastEdit() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val first = notes.open(id)
        first.edit { setTitle("Draft") }
        first.edit { insertBlock(null, 0, BlockKind.Paragraph, "typed just before turning the phone") }
        first.release(discardIfEmpty = true)
        runCurrent()
        val again = notes.open(id)
        assertEquals("Draft", again.content.value.title)
        assertEquals("typed just before turning the phone", again.content.value.blocks.single().text)
        again.release(discardIfEmpty = true)

        // And once it has really closed, the store has the edit.
        advanceTimeBy(5_000.milliseconds)
        val later = notes.open(id)
        assertEquals("typed just before turning the phone", later.content.value.blocks.single().text)
        later.close()
    }

    @Test
    fun twoHandlesShareOneDocument() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val a = notes.open(id)
        val b = notes.open(id)
        a.edit { setTitle("Shared") }
        assertEquals("Shared", b.content.value.title)
        a.release(discardIfEmpty = true)
        advanceTimeBy(5_000.milliseconds)
        b.edit { setTitle("Still open") }
        assertEquals("Still open", a.content.value.title)
        b.close()
        assertEquals("Still open", notes.summary(id).first()?.title)
    }

    @Test
    fun anEmptiedNoteFromAnEarlierRunIsKept() = runTest {
        val id = repository().createNote()
        val nextRun = repository()
        val session = nextRun.open(id)
        session.edit { setTitle("x") }
        session.edit { setTitle("") }
        session.release(discardIfEmpty = true)
        advanceTimeBy(5_000.milliseconds)
        assertEquals(id, nextRun.summary(id).first()?.id)
    }

    @Test
    fun deletingAnOpenNoteLeavesItsSessionQuiet() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("About to go") }
        notes.trash(id)
        notes.deleteForever(id)
        session.edit { setTitle("Typed after the delete") }
        advanceTimeBy(1_000.milliseconds) // the pending save finds no note, and doesn't fail
        session.flush()
        session.release(discardIfEmpty = true, thenTrash = true)
        advanceTimeBy(5_000.milliseconds)
        assertEquals(null, notes.summary(id).first(), "not brought back")

        val other = notes.open(notes.createNote())
        other.edit { setTitle("x") }
        notes.emptyTrash()
        other.close()
    }

    @Test
    fun aSessionKnowsWhenItsNoteIsDeletedForGood() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("Open beside the list") }
        notes.trash(id)
        assertFalse(session.gone.value, "in the trash, still there")
        notes.deleteForever(id)
        assertTrue(session.gone.value)

        var clock = System.currentTimeMillis()
        val later = repository(now = { clock })
        val old = later.createNote()
        val open = later.open(old)
        open.edit { setTitle("Kept too long") }
        later.trash(old)
        val outside = later.open(later.createNote())
        clock += 40.days.inWholeMilliseconds
        later.purgeTrash(30)
        assertTrue(open.gone.value, "purged by the trash's retention")
        assertFalse(outside.gone.value)
        session.close()
        open.close()
        outside.close()
    }

    @Test
    fun closeAllSavesEveryOpenNote() = runTest {
        val notes = repository()
        val kept = notes.createNote()
        val empty = notes.createNote()
        val session = notes.open(kept)
        notes.open(empty)
        session.edit { setTitle("Unsaved at quit") }
        notes.closeAll()
        assertEquals("Unsaved at quit", notes.summary(kept).first()?.title)
        assertEquals(null, notes.summary(empty).first(), "a new note left empty goes, as leaving it would")
        assertFailsWith<IllegalStateException> { session.edit { setTitle("too late") } }
        notes.closeAll()
        session.release()
        advanceTimeBy(5_000.milliseconds)
    }

    @Test
    fun flushAllSavesWithoutWaiting() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("Backgrounded") }
        notes.flushAll().join()
        assertEquals("Backgrounded", notes.summary(id).first()?.title)
        session.close()
    }

    @Test
    fun unusedPicturesAreLeftAloneWhileANoteIsOpen() = runTest {
        val counting = CountingStore(store)
        val notes = repository(store = counting)
        val session = notes.open(notes.createNote())
        val picture = notes.putAttachment(byteArrayOf(1, 2, 3), "image/png")
        session.edit { insertBlock(null, 0, BlockKind.Image(picture)) }
        assertEquals(0, notes.removeUnusedAttachments())
        assertEquals(0, counting.cleanUps, "the store is not asked while a note is open")
        session.close()

        var clock = System.currentTimeMillis()
        val later = repository(store = counting, now = { clock })
        val old = later.createNote()
        later.trash(old)
        clock += 40.days.inWholeMilliseconds
        later.startupMaintenance(trashDays = 30)
        assertEquals(1, counting.cleanUps)
        assertEquals(null, later.summary(old).first(), "the trash was purged first")
        assertTrue(notes.attachmentPath(picture) != null, "a picture a note uses stays")
    }

    @Test
    fun theTrashIsKeptWhenHowLongToKeepItIsNotKnown() = runTest {
        var clock = System.currentTimeMillis()
        val notes = repository(now = { clock })
        val id = notes.importMarkdown("# Old\n\nstill wanted")
        notes.trash(id)
        clock += 400.days.inWholeMilliseconds
        notes.startupMaintenance(trashDays = null)
        assertEquals(id, notes.trash.first().single().id, "unreadable settings never purge")
        notes.startupMaintenance(trashDays = 0)
        assertEquals(id, notes.trash.first().single().id, "0 keeps the trash forever")
    }

    @Test
    fun startupRemovesOnlyEmptyNotesLeftBehind() = runTest {
        var clock = System.currentTimeMillis()
        val earlier = repository(now = { clock })
        // A note made with + whose editor added its first line, then the app was stopped before it could discard it.
        val leftover = earlier.createNote()
        earlier.open(leftover).run {
            edit { insertBlock(null, 0, BlockKind.Paragraph) }
            close()
        }
        val untouched = earlier.createNote()
        // Made with + in the pinned view and never written in: a pin alone is not content.
        val pinned = earlier.createNote()
        earlier.setPinned(pinned, true)
        val titled = earlier.createNote()
        earlier.open(titled).run {
            edit { setTitle("Kept") }
            close()
        }
        val divider = earlier.createNote()
        earlier.open(divider).run {
            edit { insertBlock(null, 0, BlockKind.Divider) }
            close()
        }
        // Text only in a line nested under an empty one.
        val nested = earlier.createNote()
        earlier.open(nested).run {
            val outer = edit { insertBlock(null, 0, BlockKind.Paragraph) }
            edit { insertBlock(outer, 0, BlockKind.Paragraph, "inside") }
            close()
        }
        val restored = earlier.createNote()
        val reopened = earlier.createNote()

        // The next start: the system ended the process with [restored] open, and the app reopens it; [reopened]
        // was opened and left again before the sweep ran.
        val notes = repository(now = { clock })
        val session = notes.open(restored)
        notes.open(reopened).close()
        assertEquals(0, notes.removeEmptyNotes(), "a note made in the last minute may be about to be written in")
        clock += 2 * 60_000
        notes.startupMaintenance(trashDays = 30)
        val left = notes.notes.first().map { it.id }.toSet()
        assertEquals(setOf(titled, divider, nested, restored, reopened), left)
        assertFalse(leftover in left || untouched in left || pinned in left)
        session.close()
    }

    @Test
    fun pinningOrMovingFromTheListShowsInTheOpenEditor() = runTest {
        val notes = repository()
        val id = notes.importMarkdown("# Trip\n\npack")
        val folder = notes.createFolder("Travel")
        val session = notes.open(id)
        session.edit { setTitle("Trip plan") }

        notes.setPinned(id, true)
        notes.moveNote(id, folder)
        assertTrue(session.content.value.pinned)
        assertEquals(folder, session.content.value.folder)
        val listed = notes.summary(id).first()!!
        assertTrue(listed.pinned)
        assertEquals(folder, listed.folder)
        assertEquals("Trip plan", listed.title, "the open note's edits were saved with it")

        // The editor's next save keeps them.
        session.edit { setTitle("Trip plan, final") }
        session.close()
        val saved = notes.summary(id).first()!!
        assertTrue(saved.pinned)
        assertEquals(folder, saved.folder)

        notes.setPinned(id, false)
        assertFalse(notes.summary(id).first()!!.pinned, "a note that isn't open changes in the store")
    }

    @Test
    fun typingReadsBackOnlyItsBlockAndMatchesAFullRead() = runTest {
        val notes = repository()
        val id = notes.importMarkdown("# Plan\n\n- [ ] one\n- [ ] two\n\nend")
        val session = notes.open(id)
        val block = session.content.value.blocks[1].id
        session.editText(block) {
            insertText(block, 3, " more")
            addStyle(block, 0, 3, TextStyle.Bold)
        }
        session.editText(block) { deleteText(block, 0, 1) }
        val fast = session.content.value
        assertEquals("wo more", fast.blocks[1].text)
        session.edit { } // a full read
        assertEquals(fast, session.content.value)
        session.close()
    }

    @Test
    fun enterReadsBackOnlyItsTwoLinesAndMatchesAFullRead() = runTest {
        val notes = repository()
        val session = notes.open(notes.importMarkdown("# Plan\n\n- [x] one\n  - inner\n    - deeper\n- [ ] two\n\n## Head\n\nend"))
        // In the middle of a line with others nested in it, at its end, at its start, in a heading and in the last line.
        for ((line, offset) in listOf("one" to 2, "deeper" to 6, "on" to 0, "Head" to 2, "end" to 1)) {
            val before = session.content.value.blocks
            val caret = session.split(before.first { it.text == line }.id, offset)
            val fast = session.content.value
            assertEquals(before.size + 1, fast.blocks.size)
            assertEquals(0, caret.offset)
            assertTrue(fast.blocks.any { it.id == caret.block })
            session.edit { } // a full read
            assertEquals(fast, session.content.value, "split $line at $offset")
        }
        val lines = session.content.value.blocks.map { it.text }
        assertEquals(listOf("", "on", "inner", "deeper", "", "e", "two", "He", "ad", "e", "nd"), lines)
        session.close()
    }

    @Test
    fun aScreenStartsWithWhatWasReadBeforeIt() = runTest {
        val notes = repository()
        notes.createFolder("Inbox")
        val older = notes.importMarkdown("# Older")
        Thread.sleep(3)
        notes.importMarkdown("# Newer")
        assertEquals(null, notes.lastSeen(NoteView.All), "nothing read yet")

        notes.preload(NoteSort.Edited)
        assertEquals(listOf("Newer", "Older"), notes.lastSeen(NoteView.All)?.map { it.title })
        assertEquals(notes.lastSeen(NoteView.All), notes.lastSeen(NoteView.Calendar), "the calendar shows the same notes")
        assertEquals(null, notes.lastSeen(NoteView.All, NoteSort.Title), "another order is another list")
        assertEquals(listOf("Inbox"), notes.lastFolders.map { it.name })

        // Writing in a note keeps the list good: the note comes first and says what it says now.
        Thread.sleep(3)
        val session = notes.open(older)
        session.edit { setTitle("Older, changed") }
        session.flush()
        assertEquals(listOf("Older, changed", "Newer"), notes.lastSeen(NoteView.All)?.map { it.title })
        assertEquals(notes.view(NoteView.All).first(), notes.lastSeen(NoteView.All), "as a fresh read has it")
        session.close()
    }

    @Test
    fun whatALockedNoteSaidIsNotShownFromAnEarlierRead() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Something happens between the reading of a list and its arrival.
        var meanwhile = {}
        val slow = object : NoteStore by store {
            override fun listView(view: NoteView, sort: NoteSort) = store.listView(view, sort).also { meanwhile() }
        }
        val notes = NoteRepository(slow, scope = scope, io = Dispatchers.IO)
        val diary = notes.importMarkdown("# Diary\n\nSecret words")
        meanwhile = {
            meanwhile = {}
            runBlocking { notes.changeDetails(diary) { it.copy(locked = true) } }
        }
        notes.view(NoteView.All, NoteSort.Title).first()
        assertFalse("Secret" in notes.lastSeen(NoteView.All, NoteSort.Title).toString(), "read before the note was locked")

        notes.preload(NoteSort.Title)
        val now = notes.lastSeen(NoteView.All, NoteSort.Title)?.single()
        assertEquals(true, now?.details?.locked)
        assertFalse("Secret" in now.toString())
        scope.cancel()
    }

    @Test
    fun aTickFromOutsideCanMoveTheItemToTheBottomAsTheEditorDoes() = runTest {
        val notes = repository()
        val id = notes.importMarkdown("# Groceries\n\n- [ ] eggs\n- [ ] milk\n- [x] tea\n\nFor the week")
        val eggs = notes.todos(id).first()
        notes.tick(id, eggs.block, true, toBottom = true)
        assertEquals(listOf("milk", "tea", "eggs"), notes.todos(id).map { it.text })
        notes.tick(id, eggs.block, false, toBottom = true)
        assertEquals(listOf("milk", "eggs", "tea"), notes.todos(id).map { it.text })
        notes.tick(id, eggs.block, true)
        assertEquals(listOf("milk", "eggs", "tea"), notes.todos(id).map { it.text })
    }
}
