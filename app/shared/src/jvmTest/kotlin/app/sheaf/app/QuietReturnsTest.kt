// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.swipe
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.feature.editor.NoteEditorScreen
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** Coming back from drawing or from the lock is no choice made, so the app itself vibrates for neither. */
@OptIn(ExperimentalTestApi::class)
class QuietReturnsTest {
    private val s = EnglishStrings
    private val felt = mutableListOf<HapticFeedbackType>()
    private val hand = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }

    private fun ComposeUiTest.press(name: String) {
        onAllNodes(hasContentDescription(name) or hasText(name))[0].performClick()
        settleUi()
    }

    @Test
    fun leavingADrawing() {
        val notes = NoteRepository(noteEngine().openStore(Files.createTempDirectory("sheaf-quiet").toString()), scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val note = runBlocking { notes.importMarkdown("# Sketch\n\nWords") }
        runDesktopComposeUiTest(width = 390, height = 844) {
            setContent { CompositionLocalProvider(LocalHapticFeedback provides hand) { SheafTheme(strings = s) { NoteEditorScreen(notes, note, onBack = {}) } } }
            settleUi()
            for ((enter, leave) in listOf(s.drawOnNote to s.doneDrawing, s.insertDrawing to s.doneDrawing)) {
                press(enter)
                // A mouse resting on a button has its name in a window of its own.
                onAllNodes(isRoot())[0].performTouchInput { swipe(Offset(100f, 400f), Offset(250f, 460f)) }
                settleUi()
                felt.clear()
                press(leave)
                assertEquals(emptyList(), felt, "leaving $enter")
            }
        }
    }

    @Test
    fun passingTheLock() {
        val lock = AppLock(now = { 0L })
        val device = object : DeviceLock {
            override val available = true
            override suspend fun unlock(reason: String) = true
            override fun showsLocked(shown: Boolean) = Unit
        }
        runDesktopComposeUiTest(width = 390, height = 844) {
            setContent {
                CompositionLocalProvider(LocalHapticFeedback provides hand, LocalDeviceLock provides device) {
                    SheafTheme(strings = s) { AppLockGate(lock, on = true) { Text("Inside") } }
                }
            }
            settleUi()
            press(s.unlockApp.takeIf { onAllNodes(hasText(s.unlockApp)).fetchSemanticsNodes().isNotEmpty() } ?: "Inside")
            onNode(hasText("Inside")).assertExists()
            assertEquals(emptyList(), felt)
        }
    }
}
