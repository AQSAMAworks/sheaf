// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.data.Backup
import app.sheaf.core.data.BackupFiles
import app.sheaf.core.data.BackupRequest
import app.sheaf.core.data.BackupWritten
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.Reminders
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** The settings' first screen: what it says about the notes, what its search can do, and putting a page back. */
@OptIn(ExperimentalTestApi::class)
class SettingsHubTest {
    private val s = EnglishStrings
    private val hub = ShellStart(ShellRoute(detail = DetailKey.Settings))
    private fun page(name: String) = ShellStart(ShellRoute(detail = DetailKey.Settings, settingsPage = name))

    private object Files : BackupFiles {
        override suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit) = BackupWritten(notes = 1, leftOut = 0)

        override suspend fun open(notes: NoteRepository): Backup? = null
    }

    /** A device whose screen lock was taken off. */
    private object Unlocked : DeviceLock {
        override val available = false

        override suspend fun unlock(reason: String) = false
    }

    private class Bell : Reminders {
        override val available = true
        override var allowed = false

        override suspend fun allow(): Boolean {
            allowed = true
            return true
        }

        override fun openSettings() = Unit
    }

    private fun ComposeUiTest.search(words: String) {
        onNode(hasSetTextAction()).performTextInput(words)
        settleUi()
    }

    @Test
    fun theRowOfTheBackupsSaysHowTheyAreGoing() {
        val app = AppHarness(Files)
        // With nothing to lose there is nothing to say.
        app.run(start = hub) { onNodeWithText(s.noBackupYet).assertDoesNotExist() }
        app.note("# One")
        app.run(start = hub) {
            onNodeWithText(s.noBackupYet).assertIsDisplayed().performClick()
            settleUi()
            onNodeWithText(s.backUpEllipsis).performClick()
            settleUi()
            onNodeWithText(s.saveBackup).performClick()
            waitUntil(timeoutMillis = 5_000) { app.settings.settings.value.lastBackup != null }
        }
        app.run(start = hub) {
            onNodeWithText(s.lastBackup("").trim(), substring = true).assertIsDisplayed()
            app.note("# Two")
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(s.changedSince(1)).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test
    fun backupsAreMadeOnASchedule() {
        val app = AppHarness(Files, autoBackups = AutoBackupPlace.Downloads)
        app.note("# One")
        app.run(height = 1600, start = page("Saving")) {
            // What only means something once they are made is not asked before.
            onNodeWithText(s.autoBackupAbout).assertExists()
            onNodeWithText(s.backupKeep).assertDoesNotExist()
            onNodeWithText(s.backupEvery).performClick()
            settleUi()
            onNodeWithText(s.backupWeekly).performClick()
            settleUi()
            assertEquals(BackupRhythm.Weekly, app.settings.settings.value.backups.every)
            onNodeWithText(s.backupKeep).assertExists()
            onNodeWithText(s.backupOwnFolder).assertExists()
            onNodeWithText(s.backupAt).performClick()
            settleUi()
            onNodeWithText(s.done).performClick()
            settleUi()
            onNodeWithText(s.backupAfter).performClick()
            settleUi()
            onNodeWithText(s.backupAfterCount(25)).performClick()
            settleUi()
            assertEquals(BackupPlan(BackupRhythm.Weekly, afterChanges = 25), app.settings.settings.value.backups)
        }
    }

    @Test
    fun aBackupThatFailedIsTriedAgainByHand() {
        var tried = 0
        lateinit var app: AppHarness
        app = AppHarness(Files, autoBackups = AutoBackupPlace.Downloads, backUpNow = {
            tried++
            app.settings.update { it.copy(lastBackup = System.currentTimeMillis(), backups = it.backups.copy(failed = false)) }
        }) { copy(backups = BackupPlan(BackupRhythm.Weekly, failed = true)) }
        app.note("# One")
        app.run(height = 1600, start = page("Saving")) {
            onNodeWithText(s.autoBackupFailedHint).assertExists()
            onNodeWithText(s.backUpNow).performClick()
            settleUi()
            assertEquals(1, tried)
            onNodeWithText(s.autoBackupFailedHint).assertDoesNotExist()
            onNodeWithText(s.nextBackup("", "").substringBefore(' '), substring = true).assertExists()
        }
    }

    /** Where a device lets an app write only to a folder it was shown, that comes first, and backing out changes nothing. */
    @Test
    fun aDeviceWithoutAPlaceForThemAsksForOneFirst() {
        var picked: String? = null
        val app = AppHarness(Files, autoBackups = AutoBackupPlace.ChosenOnly, pickFolder = { picked })
        fun ComposeUiTest.daily() {
            onNodeWithText(s.backupEvery).performClick()
            settleUi()
            onNodeWithText(s.backupDaily).performClick()
            settleUi()
        }
        app.run(height = 1600, start = page("Saving")) {
            daily()
            assertFalse(app.settings.settings.value.backups.on)
            picked = "/home/sara/Copies"
            daily()
            assertEquals(BackupPlan(BackupRhythm.Daily, folder = "/home/sara/Copies"), app.settings.settings.value.backups)
        }
    }

    @Test
    fun whatDoesNotWorkIsSaidOnlyWhenItMatters() {
        val bell = Bell()
        val app = AppHarness(Files, Unlocked, bell)
        val id = app.note("# Call the clinic")
        app.run(start = hub) {
            // Nobody asked to be reminded, or for a lock.
            onNodeWithText(s.remindersOffHint).assertDoesNotExist()
            onNodeWithText(s.appLockNeedsScreenLock).assertDoesNotExist()
        }
        runBlocking {
            app.notes.changeDetails(id) { NoteDetails(remindAt = System.currentTimeMillis() + 3_600_000) }
            app.settings.update { it.copy(appLock = true) }
        }
        app.run(start = hub) {
            onNodeWithText(s.appLockNeedsScreenLock).assertIsDisplayed()
            onNodeWithText(s.remindersOffHint).assertIsDisplayed().performClick()
            settleUi()
            assertTrue(bell.allowed)
            onNodeWithText(s.remindersOffHint).assertDoesNotExist()
        }
    }

    @Test
    fun aSwitchIsTurnedWhereTheSearchFoundIt() {
        val app = AppHarness(Files) { copy(textSize = TextSize.Large) }
        app.run(start = hub) {
            search("preview")
            onNode(isToggleable() and hasContentDescription(s.showPreviews)).performClick()
            settleUi()
            assertFalse(app.settings.settings.value.showPreviews)
            // Still at the search, for the next one.
            onNode(isToggleable() and hasContentDescription(s.showPreviews)).assertIsDisplayed()
            onNodeWithContentDescription(s.clear).performClick()
            settleUi()
            search("text size")
            onNodeWithText("${s.appearance} · ${s.textSizeNames[TextSize.Large.ordinal]}").assertIsDisplayed()
            onNodeWithContentDescription(s.clear).performClick()
            settleUi()
            search("zip")
            onNodeWithText(s.backUpEllipsis).performClick()
            settleUi()
            onNodeWithText(s.backUpAbout).assertIsDisplayed()
        }
    }

    @Test
    fun aPageGoesBackToHowItCameAndReturns() {
        val mine: AppSettings.() -> AppSettings = { copy(sort = NoteSort.Title, showPreviews = false, theme = ThemeMode.Dark) }
        val app = AppHarness(Files, change = mine)
        app.run(start = page("Notes")) {
            onNodeWithText(s.groupByDateUnused).assertExists()
            onNodeWithText(s.resetPage).performScrollTo().performClick()
            settleUi()
            app.settings.settings.value.let {
                assertEquals(AppSettings().sort, it.sort)
                assertTrue(it.showPreviews)
                assertEquals(ThemeMode.Dark, it.theme, "another page's")
            }
            onNodeWithText(s.pageWasReset).assertExists()
            onNodeWithText(s.undoAction).performScrollTo().performClick()
            settleUi()
            app.settings.settings.value.let {
                assertEquals(NoteSort.Title, it.sort)
                assertFalse(it.showPreviews)
            }
            onNodeWithText(s.resetPage).assertExists()
        }
        // Nothing to put back, nothing offered.
        AppHarness(Files).run(start = page("Notes")) { onNodeWithText(s.resetPage).assertDoesNotExist() }
    }

    @Test
    fun captures() {
        fun shots(strings: SheafStrings, dark: Boolean, tag: String) {
            val bell = Bell()
            val app = AppHarness(Files, Unlocked, bell) { if (strings.rightToLeft) arabic(dark) else this }
            repeat(4) { app.note("# Note $it") }
            app.run(density = 2f, start = hub) {
                keepShot("hub-never-$tag")
                search(if (strings.rightToLeft) "تاريخ" else "date")
                keepShot("hub-search-$tag")
            }
            runBlocking {
                app.settings.update { it.copy(lastBackup = System.currentTimeMillis() - 60_000, appLock = true, sort = NoteSort.Title) }
                app.notes.changeDetails(app.all().first().id) { NoteDetails(remindAt = System.currentTimeMillis() + 3_600_000) }
            }
            app.run(density = 2f, start = hub) { keepShot("hub-needs-$tag") }
            runBlocking { app.settings.update { it.copy(lastBackup = System.currentTimeMillis() + 1, appLock = false) } }
            app.run(density = 2f, start = hub) { keepShot("hub-kept-$tag") }
            app.run(density = 2f, start = page("Notes")) {
                onNode(hasText(strings.resetPage)).performScrollTo()
                settleUi()
                keepShot("hub-reset-$tag")
                onNode(hasText(strings.resetPage)).performClick()
                settleUi()
                keepShot("hub-was-reset-$tag")
            }
        }
        shots(ArabicStrings, dark = false, "ar-light")
        shots(ArabicStrings, dark = true, "ar-dark")
        shots(EnglishStrings, dark = false, "en-light")
    }
}
