// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** Sending a note from its share button, and a new note that opens on its canvas. */
@OptIn(ExperimentalTestApi::class)
class ShareAndSketchTest {
    private val strings = EnglishStrings
    private val notes = NoteRepository(
        noteEngine().openStore(Files.createTempDirectory("sheaf-share-ui").toString()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        io = Dispatchers.IO,
    )

    private object Delivery : ExportDelivery {
        override val canShare = true

        override suspend fun share(file: ExportedFile) = Unit

        override suspend fun save(file: ExportedFile) = true
    }

    private fun ComposeUiTest.settle() = repeat(5) {
        awaitQuietBackground(checks = 3, everyMillis = 15, atMostMillis = 2000)
        waitForIdle()
    }

    @Test
    fun theShareButtonOffersTextBesideTheFilesAndSendsItAtOnce() {
        val id = runBlocking { notes.importMarkdown("# Plan\n\nPack\n") }
        val sent = mutableListOf<Pair<String, String>>()
        runDesktopComposeUiTest(width = 800, height = 900) {
            setContent {
                CompositionLocalProvider(LocalExportDelivery provides Delivery) {
                    SheafTheme(strings = strings) { NoteEditorScreen(notes, id, onBack = {}, onShare = { title, text -> sent += title to text }) }
                }
            }
            settle()
            onNodeWithContentDescription(strings.moreActions).performClick()
            settle()
            onNodeWithText(strings.share).performClick()
            settle()
            onNodeWithText(strings.exportPdf).assertExists()
            onNodeWithText(strings.shareText).performClick()
            settle()
            onAllNodesWithText(strings.exportPdf).fetchSemanticsNodes().let { assertEquals(0, it.size, "the sheet closed") }
        }
        assertEquals(listOf("Plan" to "# Plan\n\nPack\n"), sent)
    }

    @Test
    fun aSketchOpensOnOneCanvasAndLeavesNothingBehindWhenItStaysEmpty() {
        val id = runBlocking { notes.createNote() }
        runDesktopComposeUiTest(width = 800, height = 900) {
            var sketch by mutableStateOf(true)
            setContent {
                SheafTheme(strings = strings) {
                    NoteEditorScreen(notes, id, onBack = {}, isNew = true, startDrawing = sketch, onDrawingStarted = { sketch = false })
                }
            }
            settle()
            assertEquals(false, sketch)
            onNodeWithContentDescription(strings.drawingCanvas, substring = true).assertExists()
            onNodeWithText(strings.doneDrawing).performClick()
            settle()
            onNodeWithContentDescription(strings.drawingCanvas, substring = true).assertDoesNotExist()
        }
        val session = runBlocking { notes.open(id) }
        assertEquals(0, session.content.value.blocks.count { it.kind is BlockKind.Drawing })
        runBlocking { session.close() }
    }

    /** On a slow phone the note opens before its state is known, and is only read until then. */
    @Test
    fun aSketchWaitsForANoteWhoseStateLoadsLate() {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-slow-ui").toString())
        val slow = object : NoteStore by store {
            override fun note(id: NoteId): NoteSummary? {
                Thread.sleep(700)
                return store.note(id)
            }
        }
        val late = NoteRepository(slow, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val id = runBlocking { late.createNote() }
        runDesktopComposeUiTest(width = 800, height = 900) {
            var sketch by mutableStateOf(true)
            setContent {
                SheafTheme(strings = strings) {
                    NoteEditorScreen(late, id, onBack = {}, isNew = true, startDrawing = sketch, onDrawingStarted = { sketch = false })
                }
            }
            waitUntil(timeoutMillis = 10_000) { !sketch }
            settle()
            onNodeWithContentDescription(strings.drawingCanvas, substring = true).assertExists()
        }
    }
}
