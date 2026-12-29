// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import app.sheaf.core.data.Backup
import app.sheaf.core.data.BackupException
import app.sheaf.core.data.BackupFiles
import app.sheaf.core.data.BackupProblem
import app.sheaf.core.data.BackupRequest
import app.sheaf.core.data.BackupSummary
import app.sheaf.core.data.BackupWritten
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.openBackup
import app.sheaf.core.data.writeBackup
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Backups made and taken back through the app's own screens, in real files. */
@OptIn(ExperimentalTestApi::class)
class BackupFlowTest {
    private val s = EnglishStrings
    private val dir = Files.createTempDirectory("sheaf-backups").toFile()
    private val saving = ShellStart(ShellRoute(detail = DetailKey.Settings, settingsPage = "Saving"))

    /** Saves into [dir] under the name the app gives, and opens the last file saved. */
    private open inner class Folder : BackupFiles {
        var last: File? = null
        val names = ArrayList<String>()

        override suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit): BackupWritten? {
            names += name
            return File(dir, name).let { file ->
                last = file
                notes.writeBackup(file.outputStream(), request, progress = progress)
            }
        }

        override suspend fun open(notes: NoteRepository): Backup? = last?.let { notes.openBackup(it) }
    }

    private class Unlock(val passes: Boolean) : DeviceLock {
        var asked = 0
        override val available = true

        override suspend fun unlock(reason: String): Boolean {
            asked++
            return passes
        }
    }

    private fun ComposeUiTest.waitForText(text: String) {
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aFolderIsBackedUpAndComesBackAfterItIsDeletedForGood() {
        val files = Folder()
        val app = AppHarness(files)
        val work = runBlocking { app.notes.createFolder("Work") }
        val ids = listOf(app.note("# Plan\n\nWords"), app.note("# Budget\n\nNumbers"))
        app.note("# Loose")
        runBlocking { app.notes.moveNotes(ids, work) }
        app.run(start = ShellStart(ShellRoute(view = ViewKey.Folder(work.value)))) {
            onNodeWithContentDescription(s.folderOptions).performClick()
            settleUi()
            onNodeWithText(s.backUpFolderEllipsis).performClick()
            waitForText(s.backupHolds(2, 1, 0))
            onNodeWithText(s.saveBackup).performClick()
            waitForText(s.backedUp(2))
        }
        assertTrue(files.names.single().startsWith("Sheaf Work 20"), "${files.names}")
        assertEquals(null, app.settings.settings.value.lastBackup, "one folder isn't everything")
        runBlocking {
            ids.forEach {
                app.notes.trash(it)
                app.notes.deleteForever(it)
            }
            app.notes.deleteFolder(work)
        }
        app.run(start = saving) {
            onNodeWithText(s.restoreBackupEllipsis).performClick()
            waitForText(s.backupBrings(2, 2))
            onNodeWithText(s.backupOfFolder("Work")).assertIsDisplayed()
            assertEquals(1, app.all().size, "nothing comes before it is asked for")
            onNodeWithText(s.restoreAction).performClick()
            waitForText(s.restored(2, 0, 0))
        }
        assertEquals(setOf("Plan", "Budget", "Loose"), app.all().map { it.title }.toSet())
    }

    @Test
    fun everythingIsBackedUpFromSettingsWhichSayWhen() {
        val files = Folder()
        val app = AppHarness(files)
        runBlocking { app.notes.moveNote(app.note("# Plan"), app.notes.createFolder("Work")) }
        app.note("# Loose")
        app.run(start = saving) {
            onNodeWithText(s.lastBackup(null)).assertIsDisplayed()
            onNodeWithText(s.backUpEllipsis).performClick()
            waitForText(s.backupHolds(2, 1, 0))
            onAllNodes(hasText("Work") and isSelectable()).onLast().performClick()
            waitForText(s.backupHolds(1, 1, 0))
            onNodeWithText(s.everything).performClick()
            waitForText(s.backupHolds(2, 1, 0))
            onNodeWithText(s.saveBackup).performClick()
            waitForText(s.backedUp(2))
            onNodeWithText(s.lastBackup(null)).assertDoesNotExist()
        }
        assertNotNull(app.settings.settings.value.lastBackup)
    }

    @Test
    fun lockedNotesGoOnlyPastTheLock() {
        for (passes in listOf(true, false)) {
            val files = Folder()
            val lock = Unlock(passes)
            val app = AppHarness(files, lock)
            runBlocking { app.notes.changeDetails(app.note("# Secret")) { it.copy(locked = true) } }
            app.note("# Open")
            app.run(start = saving) {
                onNodeWithText(s.backUpEllipsis).performClick()
                waitForText(s.lockedGoAlong(1))
                onNodeWithText(s.saveBackup).performClick()
                if (passes) waitForText(s.backedUp(2)) else settleUi()
            }
            assertEquals(1, lock.asked)
            assertEquals(if (passes) 1 else 0, files.names.size)
        }
    }

    @Test
    fun workUnderWayCanBeStoppedAndWhatFailsIsSaid() {
        val started = CompletableDeferred<Unit>()
        var stopped = false
        val slow = object : Folder() {
            override suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit): BackupWritten? {
                if (started.isCompleted) throw IOException("the disk is full")
                progress(.4f)
                started.complete(Unit)
                try {
                    CompletableDeferred<Unit>().await()
                } finally {
                    stopped = true
                }
                return null
            }

            override suspend fun open(notes: NoteRepository): Backup? = throw BackupException(BackupProblem.Newer)
        }
        val app = AppHarness(slow)
        app.note("# One")
        app.run(start = saving) {
            onNodeWithText(s.backUpEllipsis).performClick()
            waitForText(s.backupHolds(1, 0, 0))
            onNodeWithText(s.saveBackup).performClick()
            waitForText(s.makingBackup)
            // A tap beside the sheet doesn't stop it; Cancel does.
            onAllNodes(isRoot()).onLast().performTouchInput { down(center.copy(y = 40f)); up() }
            settleUi()
            onNodeWithText(s.makingBackup).assertIsDisplayed()
            onNodeWithText(s.cancel).performClick()
            settleUi()
            assertTrue(stopped)
            onNodeWithText(s.makingBackup).assertDoesNotExist()

            onNodeWithText(s.backUpEllipsis).performClick()
            waitForText(s.backupHolds(1, 0, 0))
            onNodeWithText(s.saveBackup).performClick()
            waitForText(s.backupFailed)
            onNodeWithText(s.restoreBackupEllipsis).performClick()
            waitForText(s.newerBackup)
        }
        assertEquals(null, app.settings.settings.value.lastBackup)
    }

    @Test
    fun aScreenMadeAgainFindsTheWorkStillGoing() {
        val go = CompletableDeferred<Unit>()
        val files = object : Folder() {
            override suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit): BackupWritten? {
                progress(.4f)
                go.await()
                return super.save(notes, name, request, progress)
            }
        }
        val app = AppHarness(files)
        app.note("# One")
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        var turned by mutableStateOf(0)
        runDesktopComposeUiTest(390, 844) {
            setContent {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    key(turned) { SheafRoot(notes = app.notes, settings = app.settings, start = saving, slots = SettingsSlots(backups = files)) }
                }
            }
            settleUi()
            onNodeWithText(s.backUpEllipsis).performClick()
            waitForText(s.backupHolds(1, 0, 0))
            onNodeWithText(s.saveBackup).performClick()
            waitForText(s.makingBackup)
            turned++
            settleUi()
            onNodeWithText(s.makingBackup).assertIsDisplayed()
            go.complete(Unit)
            waitForText(s.backedUp(1))
        }
        assertTrue(assertNotNull(files.last).length() > 0)
    }

    @Test
    fun withoutAPlaceForThemBackupsAreNotOffered() {
        val app = AppHarness()
        val work = runBlocking { app.notes.createFolder("Work") }
        app.run(start = saving) {
            onNodeWithText(s.backUpEllipsis).assertDoesNotExist()
            onNodeWithText(s.restoreBackupEllipsis).assertDoesNotExist()
        }
        app.run(start = ShellStart(ShellRoute(view = ViewKey.Folder(work.value)))) {
            onNodeWithContentDescription(s.folderOptions).performClick()
            settleUi()
            onNodeWithText(s.backUpFolderEllipsis).assertDoesNotExist()
        }
    }

    @Test
    fun aBackupIsNamedAfterItsFolderAndItsDay() {
        assertEquals("Sheaf 2026-12-23.zip", backupName(null, 1_798_000_000_000, TimeZone.UTC))
        assertEquals("Sheaf a-b 2026-12-23.zip", backupName("a/b", 1_798_000_000_000, TimeZone.UTC))
    }

    /** A backup that only says what is in it. */
    private class Said(override val summary: BackupSummary) : Backup {
        override suspend fun restore(progress: (Float) -> Unit) = error("not here")

        override fun close() = Unit
    }

    @Test
    fun captures() {
        fun shots(strings: SheafStrings, dark: Boolean, tag: String) {
            val files = object : Folder() {
                override suspend fun open(notes: NoteRepository) = Said(BackupSummary(1_797_000_000_000, null, 48, 6, 12, 8))

                override suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit): BackupWritten? {
                    progress(.4f)
                    CompletableDeferred<Unit>().await()
                    return null
                }
            }
            val app = AppHarness(files, Unlock(true)) { if (strings.rightToLeft) arabic(dark) else this }
            runBlocking {
                val names = if (strings.rightToLeft) listOf("العمل", "البيت", "السفر", "وصفات") else listOf("Work", "Home", "Travel", "Recipes")
                names.forEachIndexed { i, name -> app.notes.moveNote(app.note("# $name $i"), app.notes.createFolder(name)) }
                app.notes.changeDetails(app.note("# Secret")) { it.copy(locked = true) }
            }
            app.run(density = 2f, start = saving) {
                keepShot("backup-page-$tag")
                onNodeWithText(strings.backUpEllipsis).performClick()
                waitForText(strings.lockedGoAlong(1))
                keepShot("backup-make-$tag")
                onNodeWithText(strings.saveBackup).performClick()
                waitForText(strings.makingBackup)
                keepShot("backup-making-$tag")
                onNodeWithText(strings.cancel).performClick()
                settleUi()
                onNodeWithText(strings.restoreBackupEllipsis).performClick()
                waitForText(strings.restoreKeeps)
                keepShot("backup-restore-$tag")
            }
        }
        shots(ArabicStrings, dark = false, "ar-light")
        shots(ArabicStrings, dark = true, "ar-dark")
        shots(EnglishStrings, dark = false, "en-light")
    }
}
