// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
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
    fun smallFilesComeAsManyAtOnceAsTheStorageTakesAndBigOnesAFew() = runBlocking {
        repeat(12) { phone.notes.importMarkdown("# Note $it") }
        phone.sync()
        for ((name, size, most) in listOf(Triple("tablet", 100L, 6), Triple("watch", 2L * 1024 * 1024, 3))) {
            val now = AtomicInteger()
            val seen = AtomicInteger()
            val storage = object : RemoteStorage by remote {
                override val atOnce = 6

                override suspend fun list() = remote.list().map { it.copy(size = size) }

                override suspend fun get(file: RemoteFile, limit: Int): ByteArray? {
                    seen.accumulateAndGet(now.incrementAndGet()) { a, b -> maxOf(a, b) }
                    delay(50)
                    return remote.get(file, limit).also { now.decrementAndGet() }
                }
            }
            val device = Device(name, storage)
            device.sync()
            assertEquals(12, device.store.listNotes().size)
            assertEquals(most, seen.get(), "$size bytes each")
        }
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
        assertEquals(SyncReport(0, 0, SkippedFiles(), heardAll = true), phone.sync())
        assertEquals(SyncReport(0, 0, SkippedFiles(), heardAll = true), laptop.sync())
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
    fun aCopiedDataFolderBecomesADeviceOfItsOwn() = runBlocking {
        val note = phone.notes.importMarkdown("# Shared")
        phone.notes.createFolder("Work")
        assertSame(phone, laptop)
        // The same folder on another computer: the same notes, and the same name on the remote.
        val folder = Files.createTempDirectory("sheaf-copy").toFile()
        phone.directory.copyRecursively(folder, overwrite = true)
        val copy = Device("phone", remote, folder)
        assertEquals(phone.id, copy.id)

        phone.write(note, "from the phone")
        phone.notes.createFolder("Phone")
        val onlyThere = phone.notes.importMarkdown("# Only on the phone")
        phone.sync()
        copy.write(note, "from the copy")
        copy.notes.createFolder("Copy")
        copy.sync()
        assertEquals(1, copy.renamed)
        assertEquals(0, phone.renamed)
        assertSame(phone, copy, laptop)
        for (device in listOf(phone, copy, laptop)) {
            val text = device.store.exportMarkdown(note)
            assertContains(text, "from the phone")
            assertContains(text, "from the copy")
            assertNotNull(device.store.note(onlyThere))
            assertEquals(setOf("Work", "Phone", "Copy"), device.store.listFolders().map { it.name }.toSet())
        }
        remote.log.clear()
        listOf(phone, copy, laptop).forEach { it.sync() }
        assertEquals(emptyList(), remote.transfers())
    }

    @Test
    fun aDataFolderFromABackupGetsBackWhatCameAfterIt() = runBlocking {
        val note = phone.notes.importMarkdown("# Shared")
        phone.sync()
        val folder = Files.createTempDirectory("sheaf-backup").toFile()
        phone.directory.copyRecursively(folder, overwrite = true)
        phone.write(note, "after the backup")
        val later = phone.notes.importMarkdown("# Made after")
        phone.sync()

        val restored = Device("phone", remote, folder)
        restored.write(note, "after the restore")
        restored.sync()
        assertContains(restored.store.exportMarkdown(note), "after the backup")
        assertNotNull(restored.store.note(later))
        assertSame(restored, laptop)
        assertContains(laptop.store.exportMarkdown(note), "after the restore")
    }

    @Test
    fun aFileOfItsOwnCutShortIsWrittenAgain() = runBlocking {
        val note = phone.notes.importMarkdown("# Whole")
        phone.notes.createFolder("Work")
        phone.sync()
        // Inside its header, and near its end.
        for (left in listOf(9, -5)) {
            for (path in remote.files.keys.toList()) remote.files.getValue(path).first.let { remote.plant(path, it.copyOf(if (left > 0) left else it.size + left)) }
            assertEquals(SkippedFiles(), phone.sync().skipped)
            assertEquals(0, phone.renamed)
        }
        laptop.sync()
        assertContains(laptop.store.exportMarkdown(note), "Whole")
        assertEquals(1, laptop.store.listFolders().size)
    }

    @Test
    fun whatIsTooBigForTheServerStaysAndTheRestGoes() = runBlocking {
        val pictures = (1..6).map { n -> phone.notes.putAttachment(picture + ByteArray(20_000) { (it * n).toByte() }, "image/png") }
        val album = phone.notes.importMarkdown("# Album")
        phone.notes.open(album).run {
            edit { pictures.forEach { insertBlock(null, 0, BlockKind.Image(it)) } }
            close()
        }
        val long = phone.notes.importMarkdown("# Long\n\n" + (1..4000).joinToString(" ") { "${it * 7919}" })
        val short = phone.notes.importMarkdown("# Short")
        remote.takes = 10_000
        assertEquals(SkippedFiles(refused = 7), phone.sync().skipped)
        laptop.sync()
        assertNotNull(laptop.store.note(album))
        assertNotNull(laptop.store.note(short))
        assertNull(laptop.store.note(long))
        // Said again each time, but sent again only when the person asks or the note changes.
        assertFalse(phone.engine.pending())
        remote.log.clear()
        assertEquals(SkippedFiles(refused = 7), phone.sync().skipped)
        assertEquals(emptyList(), remote.transfers())
        phone.write(long, "more")
        assertTrue(phone.engine.pending())
        remote.takes = Int.MAX_VALUE
        assertEquals(SkippedFiles(), phone.sync(retry = true).skipped)
        assertSame(phone, laptop)
    }

    @Test
    fun aFailedUploadAfterAClearedFolderIsNoReasonForANewName() = runBlocking {
        val ids = (1..2).map { phone.notes.importMarkdown("# Note $it") }
        phone.sync()
        // One of its files went, so everything is looked at anew.
        remote.files.remove(RemoteName.Note(ids[0], phone.id).path)
        phone.sync()
        phone.write(ids[1], "more")
        remote.cursed += RemoteName.Note(ids[1], phone.id).path
        assertFailsWith<SyncException> { phone.sync() }
        remote.cursed.clear()
        phone.sync()
        assertEquals(0, phone.renamed)
        assertSame(phone, laptop)
    }

    @Test
    fun aLibraryTooBigForTheServerDoesNotKeepTheNotesBack() = runBlocking {
        repeat(40) { phone.notes.createFolder("Folder $it") }
        val note = phone.notes.importMarkdown("# Short")
        remote.takes = 2_000
        assertEquals(SkippedFiles(refused = 1), phone.sync().skipped)
        assertFalse(phone.engine.pending())
        // A deletion nobody can be told of leaves the note's file there.
        phone.notes.deleteForever(note)
        phone.sync()
        assertTrue(RemoteName.Note(note, phone.id).path in remote.files)
        remote.takes = Int.MAX_VALUE
        phone.sync(retry = true)
        assertFalse(RemoteName.Note(note, phone.id).path in remote.files)
        assertSame(phone, laptop)
    }

    @Test
    fun picturesTheServerFailsForDoNotKeepTheNotesBack() = runBlocking {
        val pictures = (1..6).map { n -> phone.notes.putAttachment(picture + n.toByte(), "image/png") }
        val album = phone.notes.importMarkdown("# Album")
        phone.notes.open(album).run {
            edit { pictures.forEach { insertBlock(null, 0, BlockKind.Image(it)) } }
            close()
        }
        val more = (1..3).map { phone.notes.importMarkdown("# More $it") }
        // A note it fails for as well: the others still go.
        remote.cursed += pictures.map { RemoteName.Attachment(it).path } + RemoteName.Note(more[2], phone.id).path
        assertEquals(SyncProblem.ServerTrouble, assertFailsWith<SyncException> { phone.sync() }.problem)
        laptop.sync()
        assertNotNull(laptop.store.note(album))
        assertNotNull(laptop.store.note(more[0]))
        assertNotNull(laptop.store.note(more[1]))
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
