// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.EditorTool
import app.sheaf.core.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The bar over the keyboard holds the tools someone chose. */
@OptIn(ExperimentalTestApi::class)
class WritingBarTest {
    @Test
    fun itsToolsAreChosenFromTheNoteItself() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val notes = NoteRepository(noteEngine().openStore(Files.createTempDirectory("sheaf-bar").toString()), scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
            val id = runBlocking { notes.importMarkdown("first line\n\nsecond line") }
            var settings by mutableStateOf(AppSettings(theme = if (strings.rightToLeft) ThemeMode.Dark else ThemeMode.Light))
            runDesktopComposeUiTest(width = 780, height = 1688) {
                setContent { CompositionLocalProvider(LocalDensity provides Density(2f)) { SheafTheme(strings = strings, darkTheme = strings.rightToLeft) { NoteEditorScreen(notes, id, onBack = {}, settings = settings, onEditorBar = { settings = settings.copy(editorBar = it) }) } } }
                settleUi()
                onNode(hasText("second line") and hasSetTextAction()).requestFocus()
                settleUi()
                onNodeWithContentDescription(strings.format).performClick()
                settleUi()
                picture("bar-panel-${strings.language}")
                onNodeWithContentDescription(strings.customiseBar).performClick()
                settleUi()
                onNodeWithTag("tool-add:Numbers").performSemanticsAction(SemanticsActions.OnClick)
                settleUi()
                onNodeWithTag("tool-add:Bold").performSemanticsAction(SemanticsActions.OnClick)
                settleUi()
                assertEquals(listOf(EditorTool.Numbers, EditorTool.Bold), settings.editorBar.shown.takeLast(2))
                onNodeWithContentDescription(strings.removeFromBar(strings.numberedList)).performSemanticsAction(SemanticsActions.OnClick)
                settleUi()
                assertTrue(EditorTool.Numbers !in settings.editorBar.shown)
                picture("bar-sheet-${strings.language}")
            }
            runDesktopComposeUiTest(width = 780, height = 1688) {
                setContent { CompositionLocalProvider(LocalDensity provides Density(2f)) { SheafTheme(strings = strings, darkTheme = strings.rightToLeft) { NoteEditorScreen(notes, id, onBack = {}, settings = settings) } } }
                settleUi()
                onNode(hasText("second line") and hasSetTextAction()).requestFocus()
                settleUi()
                // More than fit: the last one is reached by sliding the bar.
                onNodeWithContentDescription(strings.bold).performScrollTo().performClick()
                settleUi()
                picture("bar-full-${strings.language}")
            }
        }
    }

    /** A drawing is found among what can be attached, with the caret in a line, and is there once. */
    @Test
    fun aDrawingIsAmongWhatIsAttached() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) for (media in listOf(TestMedia, NoteMedia())) {
            val notes = NoteRepository(noteEngine().openStore(Files.createTempDirectory("sheaf-bar").toString()), scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
            val id = runBlocking { notes.importMarkdown("first line\n\nsecond line") }
            runDesktopComposeUiTest(width = 780, height = 1688) {
                setContent { CompositionLocalProvider(LocalDensity provides Density(2f)) { SheafTheme(strings = strings, darkTheme = strings.rightToLeft) { NoteEditorScreen(notes, id, onBack = {}, media = media) } } }
                settleUi()
                val menu = media === TestMedia
                // Before anything is written the bar has it in the same place.
                onNodeWithContentDescription(if (menu) strings.attach else strings.insertDrawing).assertExists()
                onNode(hasText("first line") and hasSetTextAction()).requestFocus()
                settleUi()
                if (menu) {
                    onNodeWithContentDescription(strings.insertDrawing).assertDoesNotExist()
                    onNodeWithContentDescription(strings.attach).performClick()
                    settleUi()
                    picture("bar-attach-${strings.language}")
                    onNodeWithText(strings.insertDrawing).performClick()
                } else {
                    onNodeWithContentDescription(strings.insertDrawing).performClick()
                }
                settleUi()
                onNode(hasText(strings.doneDrawing) or hasContentDescription(strings.doneDrawing)).assertExists()
                val session = runBlocking { notes.open(id) }
                assertEquals(listOf(1), session.content.value.blocks.withIndex().filter { it.value.kind is BlockKind.Drawing }.map { it.index })
                session.close()
            }
        }
    }

    private fun ComposeUiTest.picture(name: String) {
        if (System.getProperty("sheaf.shots") == null) return
        val bytes = Image.makeFromBitmap(onAllNodes(isRoot()).onLast().captureToImage().asSkiaBitmap()).encodeToData()!!.bytes
        File("build/hillclimb").apply { mkdirs() }.resolve("$name.png").writeBytes(bytes)
    }
}
