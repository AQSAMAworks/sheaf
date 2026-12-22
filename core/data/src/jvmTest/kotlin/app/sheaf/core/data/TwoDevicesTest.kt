// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteDetails
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What reaches an open editor and the lists when a note, a folder or a deletion arrives from another device. */
@OptIn(ExperimentalCoroutinesApi::class)
class TwoDevicesTest {
    private fun store() = noteEngine().openStore(Files.createTempDirectory("sheaf-device").toString())

    private fun TestScope.repository(store: NoteStore) = NoteRepository(store, backgroundScope, StandardTestDispatcher(testScheduler))

    @Test
    fun aNoteChangedElsewhereShowsInAnOpenEditorAndKeepsWhatIsBeingTyped() = runTest {
        val (phone, laptop) = store() to store()
        val here = repository(phone)
        val id = here.importMarkdown("# Trip\n\nTickets")
        laptop.receiveNote("dav", id, phone.outgoingNote(id)!!.bytes, 1, 2)
        val there = laptop.openNote(id)
        there.insertBlock(null, 1, BlockKind.Paragraph, "from the laptop")
        laptop.saveNote(id, there)

        val editor = here.open(id)
        editor.edit { insertText(editor.content.value.blocks[0].id, 7, "!") }
        val note = laptop.outgoingNote(id)!!
        assertTrue(here.receiveNote("dav", id, note.bytes, note.createdAt, note.updatedAt))
        assertEquals(listOf("Tickets!", "from the laptop"), editor.content.value.blocks.map { it.text })
        // Undo takes back what was typed here, never what came from the laptop.
        editor.undo()
        assertEquals(listOf("Tickets", "from the laptop"), editor.content.value.blocks.map { it.text })

        phone.trashNote(id)
        phone.deleteNote(id)
        laptop.mergeLibrary(phone.libraryState())
        assertEquals(null, laptop.note(id))
        editor.close()
    }

    @Test
    fun aSyncStoppedAsANoteArrivesStillTellsItsEditor() = runTest {
        val (phone, laptop) = store() to store()
        val main = StandardTestDispatcher(testScheduler, "main")
        val here = NoteRepository(phone, backgroundScope, StandardTestDispatcher(testScheduler), edits = main)
        val id = here.importMarkdown("Tickets")
        laptop.receiveNote("dav", id, phone.outgoingNote(id)!!.bytes, 1, 2)
        val there = laptop.openNote(id)
        there.insertBlock(null, 1, BlockKind.Paragraph, "from the laptop")
        laptop.saveNote(id, there)
        val editor = here.open(id)
        val note = laptop.outgoingNote(id)!!
        val sync = backgroundScope.launch { here.receiveNote("dav", id, note.bytes, note.createdAt, note.updatedAt) }
        // Stopped once the store has it: the file won't be read again, so the editor must hear now.
        while ("laptop" !in phone.exportMarkdown(id)) yield()
        assertEquals(1, editor.content.value.blocks.size)
        sync.cancel()
        delay(5_000)
        assertEquals(listOf("Tickets", "from the laptop"), editor.content.value.blocks.map { it.text })
        editor.close()
    }

    @Test
    fun anEmptyNoteAnotherDeviceMayHaveGoesToTheTrash() = runTest {
        val (phone, laptop) = store() to store()
        val here = repository(phone)
        val id = here.createNote()
        val editor = here.open(id)
        editor.edit { insertBlock(null, 0, BlockKind.Paragraph, "x") }
        editor.edit { deleteBlock(blocks().single().id) }
        editor.flush()
        val note = phone.outgoingNote(id)!!
        laptop.receiveNote("dav", id, note.bytes, note.createdAt, note.updatedAt)
        phone.markSent("dav", id, note.version)
        editor.release(discardIfEmpty = true)
        delay(5_000)
        assertTrue(phone.note(id)!!.trashed)
        assertFalse(phone.libraryState().notes.single().deleted)
    }

    @Test
    fun aNoteDeletedElsewhereTellsItsEditor() = runTest {
        val (phone, laptop) = store() to store()
        val here = repository(phone)
        val id = here.importMarkdown("gone soon")
        laptop.receiveNote("dav", id, phone.outgoingNote(id)!!.bytes, 1, 2)
        laptop.deleteNote(id)
        val editor = here.open(id)
        assertFalse(editor.gone.value)
        assertTrue(here.mergeLibrary(laptop.libraryState()))
        assertTrue(editor.gone.value)
        assertEquals(emptyList(), here.notes.first())
    }

    @Test
    fun detailsChangeInTheEditorOrBehindIt() = runTest {
        val notes = repository(store())
        val id = notes.importMarkdown("Diary")
        notes.changeDetails(id) { it.copy(color = "plum") }
        val editor = notes.open(id)
        notes.changeDetails(id) { it.copy(emoji = "\uD83C\uDF3F") }
        assertEquals(NoteDetails(color = "plum", emoji = "\uD83C\uDF3F"), editor.content.value.details)
        assertEquals("plum", notes.notes.first().single().details.color)
        editor.close()
    }

    @Test
    fun anAttachmentWithOtherBytesIsRefused() = runTest {
        val notes = repository(store())
        val hash = store().putAttachment(byteArrayOf(1, 2), "image/png")
        assertFalse(notes.receiveAttachment(hash, byteArrayOf(9), "image/png"))
        assertEquals(0, notes.arrivedAttachments.value)
        assertTrue(notes.receiveAttachment(hash, byteArrayOf(1, 2), "image/png"))
        assertEquals(1, notes.arrivedAttachments.value)
    }
}
