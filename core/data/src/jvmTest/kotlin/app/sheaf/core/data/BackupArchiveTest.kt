// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BackupArchiveTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private inner class Device {
        val store: NoteStore = noteEngine().openStore(Files.createTempDirectory("sheaf-backup").toString())
        val notes = NoteRepository(store, scope, Dispatchers.IO)

        suspend fun note(markdown: String, folder: FolderId? = null): NoteId =
            notes.importMarkdown(markdown).also { if (folder != null) notes.moveNote(it, folder) }

        suspend fun titles(sort: NoteSort = NoteSort.Title) = notes.view(NoteView.All, sort).first().map { it.title }

        suspend fun backUp(folder: FolderId? = null, locked: Boolean = true): File =
            File.createTempFile("backup", ".zip").also { file ->
                file.deleteOnExit()
                notes.writeBackup(file.outputStream(), BackupRequest(folder, locked, "Untitled"))
            }

        suspend fun restore(file: File): RestoreOutcome {
            val backup = notes.openBackup(file)
            return try {
                backup.restore()
            } finally {
                backup.close()
            }
        }
    }

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)

    @Test
    fun everythingComesBackOnANewPhone() = runBlocking {
        val old = Device()
        val work = old.notes.createFolder("Work")
        val plans = old.notes.createFolder("Plans / 2027", work)
        old.notes.setFolderLook(work, "teal", "star")
        val trip = old.note("# Trip\n\nTickets for **two** #travel", plans)
        old.note("# List\n\nSee [the trip](sheaf://note/${trip.value})", work)
        val picture = old.notes.putAttachment(png, "image/png")
        val session = old.notes.open(trip)
        session.edit { insertBlock(null, 1, BlockKind.Image(picture)) }
        old.note("")
        old.notes.trash(old.note("# Thrown away"))
        val three = old.notes.view(NoteView.All, NoteSort.Edited).first().map { it.id }
        old.notes.arrange(three[2], after = null, before = three[0])

        // The picture just put in is not saved yet, and is in the backup all the same.
        val file = old.backUp()
        session.close()

        val new = Device()
        val backup = new.notes.openBackup(file)
        assertEquals(BackupSummary(backup.summary.createdAt, null, notes = 3, folders = 2, attachments = 1, coming = 3), backup.summary)
        assertTrue(System.currentTimeMillis() - assertNotNull(backup.summary.createdAt) < 60_000)
        val steps = ArrayList<Float>()
        assertEquals(RestoreOutcome(back = 3), backup.restore { steps += it })
        backup.close()
        assertEquals(steps.sorted(), steps)
        assertEquals(1f, steps.last())

        assertEquals(old.notes.folders.first(), new.notes.folders.first())
        assertEquals(old.notes.notes.first().toSet(), new.notes.notes.first().toSet())
        assertEquals(old.notes.exportMarkdown(trip), new.notes.exportMarkdown(trip))
        assertContentEquals(png, File(assertNotNull(new.notes.attachmentPath(picture))).readBytes())
        assertEquals(old.titles(NoteSort.Manual), new.titles(NoteSort.Manual), "in the same order of one's own")
        assertEquals(emptyList(), new.notes.trash.first())

        assertEquals(RestoreOutcome(same = 3), new.restore(file), "again changes nothing")
        assertEquals(0, new.notes.openBackup(file).also { it.close() }.summary.coming)
    }

    @Test
    fun theReadableCopyWorksWithoutSheaf() = runBlocking {
        val device = Device()
        val work = device.notes.createFolder("Work")
        val inner = device.notes.createFolder("CON", work)
        val trip = device.note("# Trip: to “AlUla”?\n\nWords", inner)
        device.note("# List\n\nSee [the trip](sheaf://note/${trip.value})")
        val picture = device.notes.putAttachment(png, "image/png")
        val session = device.notes.open(trip)
        session.edit { insertBlock(null, 1, BlockKind.Image(picture)) }
        session.close()

        ZipFile(device.backUp()).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            assertTrue("attachments/$picture.png" in names, "$names")
            fun text(name: String) = zip.getInputStream(assertNotNull(zip.getEntry(name), "$name in $names")).readBytes().decodeToString()
            val path = "Markdown/Work/CON-/Trip- to “AlUla”-.md"
            assertTrue("](<../../../attachments/$picture.png>)" in text(path), text(path))
            assertTrue("[the trip](<Work/CON-/Trip- to “AlUla”-.md>)" in text("Markdown/List.md"), text("Markdown/List.md"))
        }
    }

    @Test
    fun oneFolderGoesWithTheFoldersInItAndNothingElse() = runBlocking {
        val device = Device()
        val work = device.notes.createFolder("Work")
        val inner = device.notes.createFolder("Inner", work)
        val home = device.notes.createFolder("Home")
        device.note("# In work", work)
        device.note("# Deeper", inner)
        device.note("# At home", home)
        val picture = device.notes.putAttachment(png, "image/png")
        val other = device.notes.open(device.note("# Loose"))
        other.edit { insertBlock(null, 0, BlockKind.Image(picture)) }
        other.close()

        val file = device.backUp(work)
        val new = Device()
        val backup = new.notes.openBackup(file)
        assertEquals("Work", backup.summary.folder)
        assertEquals(listOf(2, 2, 0), backup.summary.run { listOf(notes, folders, attachments) })
        backup.close()
        new.restore(file)
        assertEquals(listOf("Deeper", "In work"), new.titles())
        assertEquals(setOf("Work", "Inner"), new.notes.folders.first().map { it.name }.toSet())

        // A folder within another comes back to the top where its parent isn't there, and into it where it is.
        val part = device.backUp(inner)
        val third = Device()
        third.restore(part)
        assertEquals(null, third.notes.folders.first().single().parent)
    }

    @Test
    fun whatIsHereIsNeverReplacedAndWhatIsGoneComesBack() = runBlocking {
        val device = Device()
        val folder = device.notes.createFolder("Old")
        val kept = device.note("# Kept\n\nFirst")
        val trashed = device.note("# Trashed\n\nWords", folder)
        val gone = device.note("# Gone\n\nWords", folder)
        val file = device.backUp()
        val session = device.notes.open(kept)
        session.edit { insertBlock(null, 0, BlockKind.Paragraph, "Since then") }
        device.notes.trash(trashed)
        device.notes.trash(gone)
        device.notes.deleteForever(gone)
        device.notes.deleteFolder(folder)

        val backup = device.notes.openBackup(file)
        assertEquals(2, backup.summary.coming)
        assertEquals(RestoreOutcome(back = 2, same = 1), backup.restore())
        backup.close()
        assertEquals(listOf("Gone", "Kept", "Trashed"), device.titles())
        assertEquals(listOf("Since then", "First"), session.content.value.blocks.map { it.text })
        val back = device.notes.notes.first().single { it.title == "Gone" }
        assertEquals("Old", device.notes.folders.first().single { it.id == back.folder }.name)
        session.close()
    }

    @Test
    fun aNoteOpenInTheEditorTakesWhatItLacks() = runBlocking {
        val (a, b) = Device() to Device()
        val id = a.note("# Shared\n\nFirst")
        b.restore(a.backUp())
        val there = b.notes.open(id)
        there.edit { insertBlock(null, 1, BlockKind.Paragraph, "Written there") }
        there.close()
        val here = a.notes.open(id)
        here.edit { insertBlock(null, 0, BlockKind.Paragraph, "Typed here") }
        assertEquals(RestoreOutcome(merged = 1), a.restore(b.backUp()))
        assertEquals(setOf("Typed here", "First", "Written there"), here.content.value.blocks.map { it.text }.toSet())
        here.close()
    }

    @Test
    fun lockedNotesStayOutUnlessUnlocked() = runBlocking {
        val device = Device()
        val secret = device.note("# Secret\n\nWords")
        device.note("# Open")
        device.notes.changeDetails(secret) { it.copy(locked = true) }
        val out = ByteArrayOutputStream()
        assertEquals(BackupWritten(notes = 1, leftOut = 1), device.notes.writeBackup(out, BackupRequest(null, locked = false, "Untitled")))
        assertTrue("Secret" !in out.toByteArray().decodeToString(), "not even its title")
        val new = Device()
        new.restore(device.backUp())
        assertTrue(new.notes.notes.first().single { it.title == "Secret" }.details.locked, "it comes back locked")
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): File = File.createTempFile("zip", ".zip").also { file ->
        file.deleteOnExit()
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    @Test
    fun aZipOfMarkdownBecomesNotesInFolders() = runBlocking {
        val device = Device()
        val file = zip(
            "Journal/2026/May.md" to "# May\n\nRain".encodeToByteArray(),
            "Journal/2026/June.md" to "# June\n\nSun".encodeToByteArray(),
            "Loose.txt" to "\uFEFF# Loose".encodeToByteArray(),
            "blank.md" to "  \n".encodeToByteArray(),
            "photo.jpg" to png,
            "__MACOSX/Journal/._May.md" to png,
            ".obsidian/notes.md" to "# Hidden".encodeToByteArray(),
        )
        val backup = device.notes.openBackup(file)
        assertTrue(backup.summary.markdownOnly)
        assertEquals(4, backup.summary.notes)
        assertEquals(RestoreOutcome(back = 3, same = 1), backup.restore())
        backup.close()
        assertEquals(listOf("June", "Loose", "May"), device.titles())
        val folders = device.notes.folders.first()
        assertEquals(setOf("Journal", "2026"), folders.map { it.name }.toSet())
        assertEquals(2, folders.single { it.name == "2026" }.noteCount)
        assertEquals(RestoreOutcome(same = 4), device.restore(file), "again makes no copies")
        assertEquals(2, device.notes.folders.first().size)
    }

    @Test
    fun googleKeepComesInOnce() = runBlocking {
        val device = Device()
        fun keep(more: String, edited: Long) = """{"userEditedTimestampUsec":$edited,"createdTimestampUsec":1577934245123000,$more}""".encodeToByteArray()
        val file = zip(
            "Takeout/Keep/Labels.txt" to "Home".encodeToByteArray(),
            "Takeout/Keep/shop.json" to keep(""""title":"Shopping","isPinned":true,"color":"TEAL","listContent":[{"text":"Milk","isChecked":true},{"text":"Bread"}],"labels":[{"name":"at home"}]""", 3_000_000),
            "Takeout/Keep/shop.html" to "<html>".encodeToByteArray(),
            "Takeout/Keep/a_b.json" to keep(""""title":"","textContent":"# not *a* heading\nhttps://a_b.example","isArchived":true,"attachments":[{"filePath":"x.jpeg","mimetype":"image/jpeg"}]""", 2_000_000),
            "Takeout/Keep/x.jpg" to png,
            "Takeout/Keep/gone.json" to keep(""""title":"Gone","isTrashed":true""", 1_000_000),
            "Takeout/archive.json" to "{}".encodeToByteArray(),
        )
        val backup = device.notes.openBackup(file, "Old")
        assertTrue(backup.summary.fromKeep)
        assertEquals(2, backup.summary.notes)
        assertEquals(1, backup.summary.attachments)
        assertEquals(RestoreOutcome(back = 2), backup.restore())
        backup.close()
        val notes = device.notes.view(NoteView.All, NoteSort.Edited).first()
        val shopping = notes.single { it.title == "Shopping" }
        assertTrue(shopping.pinned)
        assertEquals("teal", shopping.details.color)
        assertEquals(1577934245123, shopping.details.date)
        assertEquals(listOf("Milk" to true, "Bread" to false), device.notes.todos(shopping.id).map { it.text to it.checked })
        assertEquals(listOf("at_home"), device.notes.tags.first().map { it.label })
        val other = notes.single { it.id != shopping.id }
        assertEquals("Old", device.notes.folders.first().single { it.id == other.folder }.name)
        val blocks = device.notes.open(other.id).run { content.value.blocks.also { close() } }
        assertTrue(blocks[0].kind is BlockKind.Image)
        assertEquals(listOf("# not *a* heading", "https://a_b.example"), blocks.drop(1).map { it.text })
        assertEquals(RestoreOutcome(same = 2), device.restore(file), "again makes no copies")
    }

    @Test
    fun aFileThatIsNoBackupChangesNothing() = runBlocking {
        val device = Device()
        val id = "a".repeat(32)
        suspend fun problem(file: File): BackupProblem {
            var closed = false
            return assertFailsWith<BackupException> { device.notes.openBackup(file) { closed = true } }.problem.also { assertTrue(closed) }
        }
        val text = File.createTempFile("not", ".zip").apply { writeText("not a zip") }
        assertEquals(BackupProblem.NotABackup, problem(text))
        assertEquals(BackupProblem.NotABackup, problem(zip("photo.jpg" to png)))
        assertEquals(BackupProblem.NotABackup, problem(zip("backup.json" to "{".encodeToByteArray())))
        assertEquals(BackupProblem.Newer, problem(zip("backup.json" to """{"format":2,"created":0}""".encodeToByteArray())))

        // Damaged notes, ids that are paths and times that are nonsense hold up nothing else.
        val good = Device().run {
            val note = note("# Good")
            note to assertNotNull(store.outgoingNote(note)).bytes
        }
        val mixed = zip(
            "backup.json" to """{"format":1,"created":-5,"later":true,"notes":[{"id":"../../x"},{"id":"$id"},{"id":"${"b".repeat(32)}"},{"id":"${good.first.value}","updated":${Long.MAX_VALUE}}],
                "folders":[{"id":"../up","name":"Up"},{"id":"$id","name":"  "}],"order":["../x"]}""".encodeToByteArray(),
            "notes/$id.loro" to "garbage".encodeToByteArray(),
            "notes/${good.first.value}.loro" to good.second,
            "attachments/../../evil" to png,
        )
        assertEquals(RestoreOutcome(back = 1, failed = 2), device.restore(mixed))
        assertEquals(listOf("Good"), device.titles())
        assertEquals(emptyList(), device.notes.folders.first())
    }
}
