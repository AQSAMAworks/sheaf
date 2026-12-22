// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncEngineTest {
    private val remote = MemoryStorage()
    private val phone = Device("phone", remote)
    private val laptop = Device("laptop", remote)

    @Test
    fun editsMadeOnTwoDevicesAtOnceAreBothKept() = runBlocking {
        val id = phone.notes.importMarkdown("# Trip\n\nTickets")
        phone.sync()
        laptop.sync()
        phone.write(id, "from the phone")
        laptop.write(id, "from the laptop")
        assertSame(phone, laptop)
        val text = phone.store.exportMarkdown(id)
        assertContains(text, "from the phone")
        assertContains(text, "from the laptop")
    }

    @Test
    fun threeDevicesAgreeOnFoldersTrashDeletionsAndPictures() = runBlocking {
        val tablet = Device("tablet", remote)
        val work = phone.notes.createFolder("Work")
        val home = laptop.notes.createFolder("المنزل")
        val moved = phone.notes.importMarkdown("# Moved")
        phone.notes.moveNote(moved, work)
        phone.notes.setPinned(moved, true)
        val trashed = laptop.notes.importMarkdown("# Trashed")
        val deleted = tablet.notes.importMarkdown("# Deleted")
        val hash = phone.notes.putAttachment(picture, "image/png")
        phone.notes.open(moved).run {
            edit { insertBlock(null, 0, BlockKind.Image(hash)) }
            close()
        }
        assertSame(phone, laptop, tablet)
        assertContentEquals(picture, java.io.File(tablet.store.attachmentPath(hash)!!).readBytes())

        phone.notes.trash(trashed)
        laptop.notes.deleteForever(deleted)
        tablet.notes.renameFolder(home, "Home")
        phone.notes.deleteFolder(work)
        assertSame(phone, laptop, tablet)
        assertEquals(setOf(trashed), tablet.library().trash)
        assertNull(tablet.store.note(deleted))
        assertEquals(listOf("Home"), phone.store.listFolders().map { it.name })
        assertTrue(remote.files.keys.none { deleted.value in it }, "a deleted note's files go")
        assertTrue(remote.files.keys.any { moved.value in it })
    }

    @Test
    fun aDeletionBeatsAnEditElsewhere() = runBlocking {
        val id = phone.notes.importMarkdown("# Old")
        assertSame(phone, laptop)
        phone.notes.deleteForever(id)
        laptop.write(id, "one more line")
        assertSame(phone, laptop)
        assertNull(laptop.store.note(id))
        assertTrue(remote.files.keys.none { id.value in it })
    }

    @Test
    fun nothingMovesWhenNothingChanged() = runBlocking {
        phone.notes.importMarkdown("# One")
        phone.notes.createFolder("Work")
        assertSame(phone, laptop)
        remote.log.clear()
        assertFalse(phone.engine.pending())
        assertEquals(SyncReport(0, 0, SkippedFiles()), phone.sync())
        assertEquals(SyncReport(0, 0, SkippedFiles()), laptop.sync())
        assertEquals(emptyList(), remote.transfers())
    }

    @Test
    fun aSyncCutOffAtAnyRequestIsFinishedByTheNext() = runBlocking {
        // How many requests a whole sync takes, then one run for each place it can break.
        var at = 0
        while (true) {
            val storage = MemoryStorage()
            val here = Device("phone", storage)
            val there = Device("laptop", storage)
            val folder = here.notes.createFolder("Work")
            val note = here.notes.importMarkdown("# Shared")
            val gone = here.notes.importMarkdown("# Gone")
            assertSame(here, there)
            there.write(note, "from there")
            there.notes.createFolder("More")
            there.sync()
            here.write(note, "from here")
            here.notes.moveNote(note, folder)
            here.notes.deleteForever(gone)
            val hash = here.notes.putAttachment(picture, "image/png")
            here.notes.open(note).run {
                edit { insertBlock(null, 0, BlockKind.Image(hash)) }
                close()
            }
            storage.left = at
            val whole = runCatching { here.sync() }
            val unused = storage.left!!
            storage.left = null
            assertSame(here, there)
            assertContains(there.store.exportMarkdown(note), "from here")
            assertContains(here.store.exportMarkdown(note), "from there")
            assertNull(there.store.note(gone))
            if (whole.isSuccess && unused > 0) break
            at++
        }
        assertTrue(at >= 6, "the sync was cut off at $at places")
    }

    @Test
    fun damagedAndNewerFilesAreLeftAloneAndTheRestArrives() = runBlocking {
        val good = phone.notes.importMarkdown("# Good")
        phone.notes.createFolder("Work")
        phone.sync()
        fun other(n: Int) = "notes/${n.toString(16).padStart(32, '0')}_00000000000000ff.sheaf"
        val whole = remote.files.entries.first { it.key.startsWith("notes/") }.value.first
        remote.plant(other(1), "not a note".encodeToByteArray())
        remote.plant(other(2), whole.copyOf(whole.size - 20))
        remote.plant(other(3), whole.copyOf().also { it[7] = 9 })
        remote.plant(other(4), ByteArray(0))
        remote.plant("library_00000000000000ff.json", "{\"format\":1,\"folders\":[{".encodeToByteArray())
        remote.plant("library_00000000000000fe.json", "{\"format\":2,\"shape\":\"unknown\"}".encodeToByteArray())
        remote.plant("notes/../../etc/passwd", "x".encodeToByteArray())
        remote.plant("holiday.jpg", "x".encodeToByteArray())
        val before = remote.files.keys.toSet()

        assertEquals(SkippedFiles(unreadable = 4, newer = 2), laptop.sync().skipped)
        assertNotNull(laptop.store.note(good))
        assertEquals(listOf("Work"), laptop.store.listFolders().map { it.name })
        assertTrue(remote.files.keys.containsAll(before), "nothing unknown is deleted")

        // Counted again, and not fetched again, until they change or the person asks.
        remote.log.clear()
        assertEquals(SkippedFiles(unreadable = 4, newer = 2), laptop.sync().skipped)
        assertEquals(emptyList(), remote.transfers())
        laptop.sync(retry = true)
        assertEquals(4, remote.transfers().size)
        remote.plant(other(2), whole)
        assertEquals(SkippedFiles(unreadable = 3, newer = 2), laptop.sync().skipped)
        assertNotNull(laptop.store.note(NoteId("2".padStart(32, '0'))))
        Unit
    }

    @Test
    fun rowsThatMakeNoSenseDoNotHoldUpALibrary() {
        val good = "a".repeat(32)
        val text = """{"format":1,"folders":[
            {"id":"../x","name":"Bad id","stamp":1},
            {"id":"$good","name":"Good","parent":"nonsense","position":-4,"color":"<script>","stamp":5},
            {"id":"${"b".repeat(32)}","name":"   ","stamp":5}],
            "notes":[{"id":"$good","stamp":-1},{"id":"$good","stamp":${Long.MAX_VALUE}}]}"""
        val state = LibraryFile.decode(text.encodeToByteArray())
        val folder = state.folders.single()
        assertEquals("Good", folder.name)
        assertNull(folder.parent)
        assertNull(folder.color)
        assertEquals(0, folder.position)
        assertEquals(emptyList(), state.notes)
    }

    @Test
    fun aPictureWithOtherBytesIsRefusedUntilItIsMended() = runBlocking {
        val id = phone.notes.importMarkdown("# Picture")
        val hash = phone.notes.putAttachment(picture, "image/png")
        phone.notes.open(id).run {
            edit { insertBlock(null, 0, BlockKind.Image(hash)) }
            close()
        }
        phone.sync()
        // Cut short, as an upload that broke off leaves it on a server that writes in place.
        remote.plant("files/$hash", picture.copyOf(4))
        assertEquals(1, laptop.sync().skipped.unreadable)
        assertEquals(listOf(hash), laptop.store.missingAttachments())
        assertSame(phone, laptop)
    }

    @Test
    fun aClearedFolderIsFilledAgain() = runBlocking {
        val id = phone.notes.importMarkdown("# Kept")
        phone.notes.createFolder("Work")
        assertSame(phone, laptop)
        remote.files.clear()
        phone.sync()
        val tablet = Device("tablet", remote)
        tablet.sync()
        assertNotNull(tablet.store.note(id))
        assertSame(phone, laptop, tablet)
    }

    @Test
    fun oneFileTheServerFailsForDoesNotStopTheRest() = runBlocking {
        val ids = (1..5).map { phone.notes.importMarkdown("# Note $it") }
        phone.sync()
        val bad = RemoteName.Note(ids[2], phone.id).path
        remote.cursed += bad
        assertEquals(1, laptop.sync().skipped.unreadable)
        assertEquals(4, laptop.store.listNotes().size)
        remote.cursed.clear()
        assertSame(phone, laptop)

        remote.cursed += remote.files.keys
        laptop.notes.importMarkdown("# More")
        (1..5).forEach { phone.write(ids[it - 1], "again") }
        assertEquals(SyncProblem.ServerTrouble, assertFailsWith<SyncException> { phone.sync() }.problem)
        remote.cursed.clear()
        assertSame(phone, laptop)
    }

    @Test
    fun whatIsStillBeingTypedGoesToo() = runBlocking {
        val id = phone.notes.importMarkdown("# Draft")
        val open = phone.notes.open(id)
        open.edit { insertBlock(null, 0, BlockKind.Paragraph, "just typed") }
        phone.sync()
        laptop.sync()
        assertContains(laptop.store.exportMarkdown(id), "just typed")
        open.close()
    }

    @Test
    fun namesSayWhatAFileIs() {
        val id = "0123456789abcdef".repeat(2)
        val device = "00000000000000aa"
        assertEquals(RemoteName.Note(NoteId(id), device), RemoteName.parse("notes/${id}_$device.sheaf"))
        assertEquals(RemoteName.Library(device), RemoteName.parse("library_$device.json"))
        assertEquals(RemoteName.Part("notes/${id}_$device.part", device), RemoteName.parse(RemoteName.part(RemoteName.Note(NoteId(id), device), device)))
        for (odd in listOf("notes/${id}_$device.sync-conflict-1.sheaf", "notes/${id.uppercase()}_$device.sheaf", "notes/$id.sheaf", "notes/x/${id}_$device.sheaf", "library_.json", "files/abc", "library_$device.JSON")) {
            assertNull(RemoteName.parse(odd), odd)
        }
    }
}
