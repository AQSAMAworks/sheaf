// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The table in a note as it is touched, typed in and read out. */
@OptIn(ExperimentalTestApi::class)
class TableBlockTest {
    private val strings = EnglishStrings

    private fun withTable(
        markdown: String = "| Item | Cost |\n| --- | --- |\n| Tent | 120 |\n",
        readOnly: Boolean = false,
        test: ComposeUiTest.(EditorController) -> Unit,
    ) {
        val editor = runBlocking {
            val store = noteEngine().openStore(Files.createTempDirectory("sheaf-table-ui").toString())
            val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
            val session = notes.open(notes.importMarkdown(markdown))
            EditorController(session, readOnly = readOnly).also { it.focusConsumed() }
        }
        runDesktopComposeUiTest(width = 360, height = 700) {
            setContent { SheafTheme(strings = strings) { NoteEditor(editor, readOnly = readOnly) } }
            waitForIdle()
            test(editor)
        }
    }

    private val EditorController.table get() = content.value.blocks.firstNotNullOf { it.kind as? BlockKind.Table }
    private val EditorController.words get() = table.rows.map { it.cells }

    private fun ComposeUiTest.focused(): SemanticsNode = onNode(isFocused()).fetchSemanticsNode()

    private fun SemanticsNode.said() = config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()

    private fun ComposeUiTest.press(key: Key) {
        onNode(isFocused()).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test
    fun aTapPutsTheCaretInTheCellAndTabGoesOnFillingTheTable() = withTable { editor ->
        onNodeWithContentDescription(strings.tableCell("Cost", 2, "120")).performClick()
        waitForIdle()
        onNode(isFocused()).performTextInput("0")
        assertEquals("1200", editor.words[1][1])

        press(Key.Tab)
        assertEquals(3, editor.table.rows.size, "Tab after the last cell adds a row")
        onNode(isFocused()).performTextInput("Stove")
        press(Key.Tab)
        onNode(isFocused()).performTextInput("45")
        assertEquals(listOf(listOf("Item", "Cost"), listOf("Tent", "1200"), listOf("Stove", "45")), editor.words)

        press(Key.Escape)
        assertNull(editor.tables.cell.value, "Escape leaves the table")
    }

    @Test
    fun theHandlesMenuActsOnTheRowAndKeepsTheCaret() = withTable { editor ->
        onNodeWithContentDescription(strings.tableCell("Item", 2, "Tent")).performClick()
        waitForIdle()
        onNodeWithContentDescription(strings.tableRow).performClick()
        waitForIdle()
        assertTrue(editor.tables.cell.value != null, "the menu leaves the caret, and so the keyboard, where it is")
        onNodeWithText(strings.moveRowUp).performClick()
        waitForIdle()
        assertEquals("Tent", editor.words[0][0])
        assertEquals(strings.tableHeader("Tent"), focused().said())

        onNodeWithContentDescription(strings.addColumn).assertDoesNotExist()
        onNodeWithContentDescription(strings.addRow).performClick()
        waitForIdle()
        assertEquals(3, editor.table.rows.size)
        assertEquals(editor.table.rows[2].id, editor.tables.cell.value?.row)
    }

    @Test
    fun aScreenReaderHearsEachCellsPlaceAndGetsTheRowAndColumnActions() = withTable { editor ->
        val cell = onNodeWithContentDescription(strings.tableCell("Cost", 2, "120")).fetchSemanticsNode()
        val place = cell.config[SemanticsProperties.CollectionItemInfo]
        assertEquals(1 to 1, place.rowIndex to place.columnIndex)
        val actions = cell.config[SemanticsActions.CustomActions]
        assertEquals(
            listOf(
                strings.insertRowAbove, strings.insertRowBelow, strings.moveRowUp, strings.deleteRow,
                strings.insertColumnBefore, strings.insertColumnAfter, strings.moveColumnBack, strings.deleteColumn,
                strings.deleteTable,
            ),
            actions.map { it.label },
            "what can't be done here isn't offered",
        )
        runOnIdle { actions.first { it.label == strings.deleteColumn }.action() }
        assertEquals(listOf(listOf("Item"), listOf("Tent")), editor.words)
        onNodeWithContentDescription(strings.tableDescription(2, 1)).assertExists()

        onNodeWithContentDescription(strings.tableCell("Item", 2, "Tent")).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(strings.tableCell("Item", 2, "Tent"), focused().said())
    }

    @Test
    fun aTableInTheTrashOffersNothingToEdit() = withTable(readOnly = true) { editor ->
        val before = editor.content.value
        val cell = onNodeWithContentDescription(strings.tableCell("Cost", 2, "120"))
        cell.performClick()
        waitForIdle()
        assertNull(cell.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions))
        assertNull(cell.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick))
        onAllNodesWithContentDescription(strings.tableRow).assertCountEquals(0)
        assertNull(editor.tables.cell.value)
        assertEquals(before, editor.content.value)
    }

    @Test
    fun aWideTableScrollsSoTheCellWithTheCaretIsInView() {
        val columns = 8
        val row = { word: String -> (1..columns).joinToString(" | ", "| ", " |\n") { "$word$it" } }
        withTable(row("H") + "| --- ".repeat(columns) + "|\n" + row("c")) {
            onNodeWithContentDescription(strings.tableCell("H1", 2, "c1")).performClick()
            waitForIdle()
            repeat(columns) { i ->
                val cell = focused()
                assertEquals(strings.tableCell("H${i + 1}", 2, "c${i + 1}"), cell.said())
                assertEquals(cell.size.width.toFloat(), cell.boundsInRoot.width, 1f, "column ${i + 1} is wholly in view")
                if (i < columns - 1) press(Key.Tab)
            }
        }
    }
}
