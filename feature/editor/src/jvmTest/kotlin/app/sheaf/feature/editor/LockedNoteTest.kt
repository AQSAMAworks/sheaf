// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LockedNoteTest {
    private class Lock : DeviceLock {
        var shown = 0
        var passes = false
        override val available = true

        override suspend fun unlock(reason: String) = passes

        override fun showsLocked(shown: Boolean) {
            this.shown += if (shown) 1 else -1
        }
    }

    @Test
    fun theDeviceIsToldWhileALockedNoteIsOpenOnTheScreen() {
        val notes = NoteRepository(
            noteEngine().openStore(Files.createTempDirectory("sheaf-locked").toString()),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            io = Dispatchers.IO,
        )
        val id = runBlocking { notes.importMarkdown("# Diary\n\nsecret words\n").also { id -> notes.changeDetails(id) { it.copy(locked = true) } } }
        val lock = Lock()
        var open by mutableStateOf(true)
        runDesktopComposeUiTest(width = 800, height = 900) {
            setContent {
                CompositionLocalProvider(LocalDeviceLock provides lock) {
                    SheafTheme(strings = EnglishStrings) { if (open) NoteEditorScreen(notes, id, onBack = {}) }
                }
            }
            settle()
            onAllNodesWithText("secret words").assertCountEquals(0)
            assertEquals(0, lock.shown)
            lock.passes = true
            onNodeWithText(EnglishStrings.openLocked).performClick()
            settle()
            onNodeWithText("secret words").assertExists()
            assertEquals(1, lock.shown)
            open = false
            settle()
            assertEquals(0, lock.shown)
        }
    }

    private fun ComposeUiTest.settle() = repeat(5) {
        awaitQuietBackground(checks = 3, everyMillis = 15, atMostMillis = 2000)
        waitForIdle()
    }
}
