// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.NoteDetails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutoBackupsTest {
    private val zone = TimeZone.of("Asia/Riyadh")
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).toEpochMilliseconds()

    @Test
    fun theClockAsksSoManyDaysOnAtItsTimeOfDay() {
        val last = at("2026-12-23T15:10")
        fun next(every: BackupRhythm, last: Long? = this.at("2026-12-23T15:10")) = BackupPlan(every, at = 3 * 60).dueAt(last, at("2026-12-23T16:00"), zone)
        assertNull(next(BackupRhythm.Off))
        assertEquals(at("2026-12-24T03:00"), next(BackupRhythm.Daily))
        assertEquals(at("2026-12-30T03:00"), next(BackupRhythm.Weekly))
        assertEquals(at("2027-01-23T03:00"), next(BackupRhythm.Monthly))
        // The last day of a long month has a day to land on in a short one.
        assertEquals(at("2027-02-28T03:00"), BackupPlan(BackupRhythm.Monthly, at = 180).dueAt(at("2027-01-31T09:00"), at("2027-02-01T09:00"), zone))
        // The first one waits for nothing.
        assertEquals(at("2026-12-23T16:00"), next(BackupRhythm.Weekly, last = null))
        // A backup dated next year, by a clock that was wrong, puts nothing off.
        assertEquals(at("2026-12-24T03:00"), next(BackupRhythm.Daily, last = last + 400L * 24 * 3_600_000))
    }

    @Test
    fun whicheverComesFirstAndNeverTheSameTwice() {
        val now = at("2026-12-23T16:00")
        val yesterday = at("2026-12-22T03:00")
        val daily = BackupPlan(BackupRhythm.Daily, at = 180)
        assertEquals(now, daily.nextAt(yesterday, changed = 1, now, zone))
        assertNull(daily.nextAt(yesterday, changed = 0, now, zone), "nothing to add")
        assertEquals(at("2026-12-24T03:00"), daily.nextAt(at("2026-12-23T03:00"), changed = 0, now, zone))
        val many = BackupPlan(afterChanges = 10)
        assertNull(many.nextAt(yesterday, changed = 9, now, zone))
        assertEquals(now, many.nextAt(yesterday, changed = 10, now, zone))
        assertEquals(now, daily.copy(afterChanges = 10).nextAt(at("2026-12-23T03:00"), changed = 12, now, zone))
        assertNull(BackupPlan().nextAt(null, changed = 99, now, zone))
    }

    @Test
    fun onlyTheOldestOfItsOwnMakeRoom() {
        val names = listOf(
            "Sheaf auto 2026-12-20 0300 a3f9.zip", "Sheaf auto 2026-12-22 0300 a3f9.zip", "Sheaf auto 2026-12-22 0300 a3f9 (1).zip", "Sheaf auto 2026-12-21 0300 a3f9.zip",
            // Another device's, in a folder both keep them in, and what isn't one of these at all.
            "Sheaf auto 2026-12-18 0300 07bc.zip", "Sheaf 2026-01-01.zip", "Sheaf auto 2026-12-19 0300 a3f9.zip.txt", "taxes.zip",
        )
        assertEquals(setOf("Sheaf auto 2026-12-20 0300 a3f9.zip", "Sheaf auto 2026-12-21 0300 a3f9.zip"), outgrown(names, keep = 2, mark = "a3f9").toSet())
        assertEquals(emptyList(), outgrown(names, keep = 0, mark = "a3f9"))
        assertEquals("Sheaf auto 2026-12-23 0905 a3f9.zip", autoBackupName(at("2026-12-23T09:05"), zone, "a3f9"))
    }

    @Test
    fun aDevicesMarkStaysTheSame() {
        val here = Files.createTempDirectory("sheaf-mark").toFile()
        val mark = backupMark(here)
        assertTrue(Regex("[0-9a-f]{4}").matches(mark), mark)
        assertEquals(mark, backupMark(here))
        here.resolve("backup-mark").writeText("../..")
        assertTrue(Regex("[0-9a-f]{4}").matches(backupMark(here)))
    }

    private class Shelf(val dir: File) : BackupShelf {
        var full = false
        override suspend fun put(folder: String?, name: String, write: suspend (OutputStream) -> Unit) {
            if (full) throw IOException("No room")
            write(File(dir, name).outputStream())
        }

        override suspend fun names(folder: String?) = dir.list().orEmpty().toList()

        override suspend fun remove(folder: String?, name: String) {
            File(dir, name).delete()
        }

        override suspend fun mark() = "a3f9"
    }

    @Test
    fun itMakesThemSaysWhenItCannotAndLeavesLockedNotesOut() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-auto").toString())
        val notes = NoteRepository(store, scope, Dispatchers.IO)
        val settings = SettingsRepository(store, scope, Dispatchers.IO)
        val shelf = Shelf(Files.createTempDirectory("sheaf-shelf").toFile())
        var clock = System.currentTimeMillis() + 1_000
        val auto = AutoBackups(notes, settings, shelf, now = { clock }, zone = { zone }) { "Untitled" }
        notes.importMarkdown("# One")
        val secret = notes.importMarkdown("# Diary\n\nnobody reads this")
        notes.changeDetails(secret) { NoteDetails(locked = true) }

        auto.make()
        assertEquals(emptyList(), shelf.names(null), "nobody asked")

        settings.update { it.copy(backups = BackupPlan(BackupRhythm.Daily, at = 180, keep = 2)) }
        auto.make()
        val first = shelf.names(null).single()
        assertEquals(clock, settings.settings.value.lastBackup)
        val open = notes.openBackup(File(shelf.dir, first))
        assertEquals(1, open.summary.notes)
        open.close()

        // The next day nothing is new, however often it looks.
        clock += 48 * 3_600_000L
        assertNull(auto.nextAt())
        auto.make()
        assertEquals(1, shelf.names(null).size)

        fun later() {
            // The notes' own clock is the real one: the last backup is moved back instead.
            clock += 24 * 3_600_000L
            runBlocking { settings.update { it.copy(lastBackup = 1) } }
        }
        later()
        shelf.full = true
        auto.make()
        assertTrue(settings.settings.value.backups.failed)
        assertEquals(1L, settings.settings.value.lastBackup)
        shelf.full = false
        auto.make()
        assertEquals(false, settings.settings.value.backups.failed)
        later()
        auto.make()
        assertEquals(2, shelf.names(null).size)
        assertTrue(first !in shelf.names(null), "the oldest made room")

        // Asked for by hand, it waits for nothing.
        clock += 60_000L
        assertTrue(auto.nextAt()!! > clock)
        auto.make(asked = true)
        assertEquals(clock, settings.settings.value.lastBackup)
    }
}
