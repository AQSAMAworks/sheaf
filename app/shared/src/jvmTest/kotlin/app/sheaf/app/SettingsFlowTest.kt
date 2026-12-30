// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SettingsFlowTest {
    private val s = EnglishStrings
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-settings").toString())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notes = NoteRepository(store, scope, Dispatchers.IO)
    private val settings = SettingsRepository(store, scope, Dispatchers.IO).also { runBlocking { it.update { s -> s.copy(language = AppLanguage.English) } } }

    private class FakeLock(var passes: Boolean) : DeviceLock {
        override val available = true
        val asked = ArrayList<String>()

        override suspend fun unlock(reason: String): Boolean {
            asked += reason
            return passes
        }
    }

    @Test
    fun searchOpensThePageAndBackReturnsByTheHub() = runDesktopComposeUiTest(400, 850) {
        setContent { SheafRoot(notes, settings, start = ShellStart(ShellRoute(detail = DetailKey.Settings))) }
        settle()
        onNode(hasSetTextAction()).performTextInput("preview")
        settle()
        onNode(hasText(s.showPreviews) and hasClickAction()).performClick()
        settle()
        onNode(hasText(s.showPreviews) and isToggleable()).assertIsDisplayed().performClick()
        settle()
        assertFalse(settings.settings.value.showPreviews)
        // The words searched for are still there; Esc takes the page, then the words, then settings.
        onNodeWithContentDescription(s.back).performClick()
        settle()
        onNodeWithText(s.showPreviews).assertIsDisplayed()
        onNodeWithContentDescription(s.clear).performClick()
        settle()
        onNodeWithText(s.pageExperiments).performScrollTo().assertIsDisplayed().performClick()
        settle()
        onNodeWithText(s.experimentsIntro).assertIsDisplayed()
        onRoot().performKeyInput { pressKey(Key.Escape) }
        settle()
        onNodeWithText(s.pageExperiments).performScrollTo().assertIsDisplayed()
        onNodeWithText(s.experimentsIntro).assertDoesNotExist()
        onNodeWithContentDescription(s.back).performClick()
        settle()
        onNodeWithText(s.pageExperiments).assertDoesNotExist()
    }

    @Test
    fun theLockTurnsOnOnlyAfterPassingAndDoesntCloseTheAppAtOnce() = runDesktopComposeUiTest(400, 850) {
        val device = FakeLock(passes = false)
        val lock = AppLock({ 0 })
        setContent {
            CompositionLocalProvider(LocalDeviceLock provides device) {
                SheafRoot(notes, settings, start = ShellStart(ShellRoute(detail = DetailKey.Settings, settingsPage = "Privacy")), lock = lock)
            }
        }
        settle()
        val switch = onNode(hasText(s.appLock) and isToggleable())
        switch.performClick()
        settle()
        assertFalse(settings.settings.value.appLock)
        device.passes = true
        switch.performClick()
        settle()
        assertTrue(settings.settings.value.appLock)
        assertEquals(listOf(s.unlockToTurnOn, s.unlockToTurnOn), device.asked)
        switch.assertIsDisplayed()
    }

    @Test
    fun behindTheLockNothingShowsAndSharedTextWaits() = runDesktopComposeUiTest(400, 850) {
        runBlocking {
            settings.update { it.copy(appLock = true) }
            notes.importMarkdown("# Secret plan\n\nWords")
        }
        val device = FakeLock(passes = false)
        val lock = AppLock({ 0 })
        setContent {
            CompositionLocalProvider(LocalDeviceLock provides device) { SheafRoot(notes, settings, sharedText = "# Shared in\n\nHello", lock = lock) }
        }
        settle()
        onNodeWithText(s.appLocked).assertIsDisplayed()
        onNodeWithText("Secret plan").assertDoesNotExist()
        assertEquals(1, runBlocking { notes.notes.first() }.size)
        assertEquals(1, device.asked.size)
        device.passes = true
        onNodeWithText(s.unlockApp).performClick()
        settle()
        onNodeWithText(s.appLocked).assertDoesNotExist()
        assertEquals(2, runBlocking { notes.notes.first() }.size)
    }

    @Test
    fun remindersFollowTheNotes() = runBlocking {
        class Bell : ReminderBell {
            override val canShow = true
            val shown = ArrayList<String>()
            val withdrawn = ArrayList<NoteId>()
            var wake: Long? = null
            var kept = ""

            override fun show(note: NoteSummary) { shown += note.title }
            override fun withdraw(id: NoteId) { withdrawn += id }
            override fun wakeAt(at: Long?) { wake = at }
            override fun load() = kept
            override fun save(records: String) { kept = records }
        }
        val bell = Bell()
        var clock = 1_000_000_000L
        val reminding = Reminding(notes, bell, { clock }) { throw it }
        val id = notes.importMarkdown("# Call the clinic\n\nToday")
        reminding.check()
        assertEquals(null, bell.wake)
        notes.changeDetails(id) { NoteDetails(remindAt = clock + 500) }
        reminding.check()
        assertEquals(clock + 500, bell.wake)
        notes.trash(id)
        reminding.check()
        assertEquals(null, bell.wake)
        notes.restore(id)
        clock += 500
        // Another start of the app: what it knows is only what was written down.
        repeat(2) { Reminding(notes, bell, { clock }) { throw it }.check() }
        assertEquals(listOf("Call the clinic"), bell.shown)
        notes.deleteForever(id)
        reminding.check()
        assertEquals(listOf(id), bell.withdrawn)
    }

    private fun ComposeUiTest.settle() = repeat(4) {
        awaitQuietBackground(checks = 2, everyMillis = 10, atMostMillis = 800)
        waitForIdle()
    }
}
