// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextRange
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test

/** Following a link through the whole app, on a phone and on a desktop window. */
@OptIn(ExperimentalTestApi::class)
class FollowLinkTest {
    @Test
    fun backReturnsToTheNoteWithTheLink() {
        for (width in listOf(400, 1280)) {
            val store = noteEngine().openStore(Files.createTempDirectory("sheaf-follow").toString())
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val notes = NoteRepository(store, scope = scope, io = Dispatchers.IO)
            val settings = SettingsRepository(store, scope, Dispatchers.IO)
            val from = runBlocking {
                settings.update { it.copy(language = AppLanguage.English) }
                val there = notes.importMarkdown("# There\n\nThe far side\n")
                notes.importMarkdown("# Here\n\nGo [over](sheaf://note/${there.value})\n")
            }
            runDesktopComposeUiTest(width = width, height = 800) {
                setContent { SheafRoot(notes = notes, settings = settings, start = ShellStart(ShellRoute().open(from))) }
                fun line(text: String) = onNode(hasText(text) and hasSetTextAction())
                fun follow() {
                    line("Go over").requestFocus()
                    settle()
                    line("Go over").performTextInputSelection(TextRange(5))
                    settle()
                    onNodeWithText(EnglishStrings.openNote).performClick()
                    settle()
                    line("The far side").assertExists()
                }
                settle()
                follow()
                onNodeWithContentDescription(EnglishStrings.back).performClick()
                settle()
                follow()
                onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(Key.Escape) }
                settle()
                line("Go over").assertExists()
            }
        }
    }

    private fun ComposeUiTest.settle() = repeat(5) {
        awaitQuietBackground(checks = 3, everyMillis = 15, atMostMillis = 2000)
        waitForIdle()
    }
}
