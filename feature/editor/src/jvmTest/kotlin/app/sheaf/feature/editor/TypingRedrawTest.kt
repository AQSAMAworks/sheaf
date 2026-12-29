// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** What is drawn again as someone writes: how fast typing feels on a phone hangs on it being one line. */
@OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class)
class TypingRedrawTest {
    private fun withNote(test: ComposeUiTest.(EditorController) -> Unit) {
        val editor = runBlocking {
            val store = noteEngine().openStore(Files.createTempDirectory("sheaf-typing").toString())
            val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
            EditorController(notes.open(notes.importMarkdown("# Plan\n\none\n\n- two\n\n- [ ] three\n\nfour\n\nfive"))).also { it.focusConsumed() }
        }
        runDesktopComposeUiTest(width = 360, height = 700) {
            setContent { SheafTheme(strings = EnglishStrings) { NoteEditor(editor) } }
            onNode(hasText("one") and hasSetTextAction()).requestFocus()
            waitForIdle()
            test(editor)
        }
    }

    /** How often each of the editor's own composables runs in [block]. */
    private fun ComposeUiTest.runs(block: () -> Unit): Map<String, Int> {
        val runs = HashMap<String, Int>()
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                if (info.startsWith("app.sheaf.feature.editor.")) runs.merge(info.substringAfterLast("editor.").substringBefore(" "), 1, Int::plus)
            }

            override fun traceEventEnd() = Unit

            override fun isTraceInProgress() = true
        })
        try {
            block()
            waitForIdle()
        } finally {
            Composer.setTracer(null)
        }
        return runs
    }

    @Test
    fun aLetterDrawsAgainOnlyTheLineItIsIn() = withNote { editor ->
        val runs = runs { onNode(isFocused()).performTextInput("!") }
        assertEquals("one!", editor.content.value.blocks.first().text)
        onNode(hasText("one!")).assertExists()
        assertEquals(1, runs["BlockRow"], "$runs")
        assertEquals(null, runs["DraggableBlock"], "$runs")
        assertEquals(null, runs["NoteEditor"], "$runs")
    }

    @Test
    fun enterLeavesTheLinesAroundItAlone() = withNote { editor ->
        val runs = runs { onNode(isFocused()).performTextInput("\n") }
        assertEquals(6, editor.content.value.blocks.size)
        assertEquals(listOf("one", "", "two"), editor.content.value.blocks.take(3).map { it.text })
        // The new line, as it comes and once it has the caret; the four that only moved are left as they were drawn.
        assertEquals(2, runs["BlockRow"], "$runs")
    }

    @Test
    fun aTickDrawsAgainOnlyItsLine() = withNote { editor ->
        val todo = editor.content.value.blocks.first { it.kind is BlockKind.Todo }
        val runs = runs { editor.setChecked(todo.id, true) }
        assertEquals(true, (editor.content.value.blocks.first { it.id == todo.id }.kind as BlockKind.Todo).checked)
        assertEquals(1, runs["NoteLine"], "$runs")
        assertEquals(1, runs["BlockRow"], "$runs")
    }

    @Test
    fun theCaretGoingToAnotherLineDrawsAgainThoseTwo() = withNote { _ ->
        val runs = runs { onNode(hasText("five") and hasSetTextAction()).requestFocus() }
        assertEquals(2, runs["NoteLine"], "$runs")
    }

    @Test
    fun linesNobodyIsAtHaveNoHandlesAndNoMenus() = runDesktopComposeUiTest(width = 360, height = 700) {
        val editor = runBlocking {
            val store = noteEngine().openStore(Files.createTempDirectory("sheaf-idle").toString())
            val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
            EditorController(notes.open(notes.importMarkdown("# Plan\n\none\n\n- two\n\n- [ ] three"))).also { it.focusConsumed() }
        }
        val runs = runs {
            setContent { SheafTheme(strings = EnglishStrings) { NoteEditor(editor) } }
            waitForIdle()
        }
        onNode(hasText("three")).assertExists()
        assertEquals(emptyList(), listOf("Grip", "BlockMenu", "GroupMenu", "PictureMenu", "rememberCaretMenu").filter { it in runs }, "$runs")
    }

    @Test
    fun picturesAndRecordingsAreLeftAsTheyAreWhileSomeoneWrites() = withNote { editor ->
        val media = listOf("MosaicRow", "SoundRow")
        val drawn = runs {
            editor.insertImages(listOf("a", "b"))
            editor.insertRecording(BlockKind.Audio("c", 4_000, ""))
        }
        assertEquals(emptyList(), media.filter { it !in drawn }, "$drawn")
        onNode(hasText("one") and hasSetTextAction()).requestFocus()
        waitForIdle()
        for (typed in listOf("!", "\n")) {
            val runs = runs { onNode(isFocused()).performTextInput(typed) }
            assertEquals(emptyList(), media.filter { it in runs }, "$runs")
        }
    }
}
