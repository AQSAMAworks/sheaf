// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.LibraryLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test

/** A folder opened from the drawer shows its notes and the folders inside it, in every layout of the library. */
@OptIn(ExperimentalTestApi::class)
class OpenFolderTest {
    @Test
    fun onAPhoneAsAList() = open(400, LibraryLayout.List)

    @Test
    fun onAPhoneAsAGallery() = open(400, LibraryLayout.Gallery)

    @Test
    fun onATabletAsAGallery() = open(700, LibraryLayout.Gallery)

    @Test
    fun onADesktopAsAList() = open(1280, LibraryLayout.List)

    private fun open(width: Int, layout: LibraryLayout) {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-folder").toString())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val notes = NoteRepository(store, scope = scope, io = Dispatchers.IO)
        val settings = SettingsRepository(store, scope, Dispatchers.IO)
        runBlocking {
            settings.update { it.copy(language = AppLanguage.English, defaultView = layout) }
            val outer = notes.createFolder("Outer")
            notes.createFolder("Inner", parent = outer)
            val filed = notes.importMarkdown("# Filed\n\nIn the folder\n")
            notes.moveNote(filed, outer)
            notes.setPinned(notes.importMarkdown("# Pinned one\n\nLoose\n"), true)
            repeat(3) { notes.importMarkdown("Loose $it\n\nMore\n") }
        }
        runDesktopComposeUiTest(width = width, height = 800) {
            setContent { SheafRoot(notes = notes, settings = settings, start = ShellStart(drawerOpen = width < 1200)) }
            settle()
            onAllNodes(hasText("Outer") and hasClickAction()).onFirst().performClick()
            settle()
            onNodeWithText("In the folder", substring = true).assertExists()
            if (width < 600) {
                // The drawer, which stays composed off screen, has slid away; it once waited for ever and stayed open.
                onNodeWithText(EnglishStrings.yourWeek).assertIsNotDisplayed()
                onAllNodes(hasText("More", substring = true)).assertCountEquals(0)
            }
        }
    }

    private fun ComposeUiTest.settle() = repeat(5) {
        awaitQuietBackground(checks = 3, everyMillis = 15, atMostMillis = 2000)
        waitForIdle()
    }
}
