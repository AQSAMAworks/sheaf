// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.test.performTextReplacement
import app.sheaf.core.model.FileNaming
import app.sheaf.core.model.AppSettings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.GlassWindow
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.GlassLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Saving a table from the table itself, and the message that says where it went. */
@OptIn(ExperimentalTestApi::class)
class TableSaveTest {
    private val s = EnglishStrings
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-table-save").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
    )

    private class Folder : ExportDelivery {
        val kept = ArrayList<ExportedFile>()
        override val canShare = true

        override suspend fun share(file: ExportedFile) = Unit

        override suspend fun save(file: ExportedFile) = true

        override suspend fun keep(file: ExportedFile): Kept {
            kept += file
            return Kept.Saved("Pictures")
        }
    }

    private fun run(markdown: String, glass: GlassLook? = null, settings: AppSettings = AppSettings(), block: ComposeUiTest.(Folder) -> Unit) {
        val id = runBlocking { notes.importMarkdown(markdown) }
        val folder = Folder()
        runDesktopComposeUiTest(width = 390, height = 800) {
            setContent {
                CompositionLocalProvider(LocalExportDelivery provides folder) {
                    SheafTheme(strings = s, glass = glass) { GlassWindow { NoteEditorScreen(notes, id, onBack = {}, media = TestMedia, settings = settings) } }
                }
            }
            settleUi()
            block(folder)
        }
    }

    @Test
    fun aTableIsSavedFromItsOwnCornerAndTheMessageStaysAboveTheTools() = saveATable(glass = null)

    /** The page goes on beneath the tools there, so its foot no longer says where they begin. */
    @Test
    fun theMessageStaysAboveToolsOfGlassToo() = saveATable(GlassLook.Clear)

    private fun saveATable(glass: GlassLook?) = run("# Trip\n\nWords\n\n| Item | Cost |\n| --- | --- |\n| Fuel | 45 |\n", glass) { folder ->
        // There before anything is tapped.
        onNodeWithContentDescription(s.savePart).assertIsDisplayed()
        onNodeWithContentDescription(s.tableCell("Cost", 2, "45")).performClick()
        settleUi()
        onNode(isFocused() and hasSetTextAction()).assertExists()
        // In the table and in the toolbar; both leave the caret where it is.
        onAllNodes(hasContentDescription(s.savePart) and hasClickAction())[0].performClick()
        settleUi()
        onNodeWithText(s.saveAsPicture).performClick()
        settleUi()
        waitUntil(timeoutMillis = 20_000) { folder.kept.isNotEmpty() }
        settleUi()
        assertEquals(1, folder.kept.size)
        assertTrue(Regex("Trip, table \\d{4}-\\d\\d-\\d\\d 01").matches(folder.kept.single().title), folder.kept.single().title)
        onNode(isFocused() and hasSetTextAction()).assertIsFocused()
        val message = onNodeWithText(s.savedTo("Pictures")).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val tools = onNode(hasText(s.tableRow) and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue(message.bottom <= tools.top, "$message is over the toolbar at $tools")
    }

    @Test
    fun aNameIsAskedForWhenTheSettingsSaySo() = run("# Trip\n\n| Item | Cost |\n| --- | --- |\n| Fuel | 45 |\n", settings = AppSettings(askFileName = true, fileNaming = FileNaming.Counted)) { folder ->
        fun save() {
            onAllNodes(hasContentDescription(s.savePart) and hasClickAction())[0].performClick()
            settleUi()
            onNodeWithText(s.saveAsPicture).performClick()
            waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText(s.fileName)).fetchSemanticsNodes().isNotEmpty() }
            settleUi()
        }
        save()
        onNode(hasText("Sheaf 0001") and hasSetTextAction()).performTextReplacement("Costs")
        onNodeWithText(s.saveNote).performClick()
        waitUntil(timeoutMillis = 5_000) { folder.kept.size == 1 }
        // The number wasn't used, so the next file still has it.
        save()
        onNode(hasText("Sheaf 0001") and hasSetTextAction()).assertExists()
        onNodeWithText(s.saveNote).performClick()
        waitUntil(timeoutMillis = 5_000) { folder.kept.size == 2 }
        assertEquals(listOf("Costs", "Sheaf 0001"), folder.kept.map { it.title })
    }

    @Test
    fun anEmptyTableOffersNothingToSave() = run("# Trip\n\nWords\n") {
        onNodeWithContentDescription(s.insertTable).performClick()
        settleUi()
        onAllNodes(hasContentDescription(s.savePart) and hasClickAction()).fetchSemanticsNodes().let { assertEquals(1, it.size, "only the toolbar's") }
    }
}
