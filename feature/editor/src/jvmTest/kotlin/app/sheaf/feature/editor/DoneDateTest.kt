// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** When a to-do was done, as the editor writes it down. */
class DoneDateTest {
    private var now = 1_800_000_000_000L
    private val minute = 60_000L

    private suspend fun TestScope.editor(): EditorController {
        val notes = NoteRepository(noteEngine().openStore(Files.createTempDirectory("sheaf-done").toString()), scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        return EditorController(notes.open(notes.importMarkdown("- [ ] Milk\n- [ ] Bread")), clock = { now })
    }

    private fun EditorController.todo(text: String) = content.value.blocks.first { it.text == text }
    private fun EditorController.doneAt(text: String) = (todo(text).kind as BlockKind.Todo).doneAt

    @Test
    fun aSlipOfTheFingerKeepsTheDate() = runTest {
        val editor = editor()
        val id = editor.todo("Milk").id
        editor.setChecked(id, true, toBottom = true)
        assertEquals(now, editor.doneAt("Milk"))
        val first = now
        now += 90 * minute
        editor.setChecked(id, false)
        assertEquals(null, editor.doneAt("Milk"))
        now += minute
        editor.setChecked(id, true)
        assertEquals(first, editor.doneAt("Milk"), "put right at once, it was done when it was done")
    }

    @Test
    fun doneAgainItHasBothDatesToChooseFrom() = runTest {
        val editor = editor()
        val id = editor.todo("Milk").id
        editor.setChecked(id, true)
        val first = now
        now += 600 * minute
        editor.setChecked(id, false)
        now += 600 * minute
        editor.setChecked(id, true)
        val second = now
        assertEquals(second, editor.doneAt("Milk"))
        assertEquals(listOf(first, second), editor.doneDates(id))
        editor.setDoneDate(id, first)
        assertEquals(first, editor.doneAt("Milk"))
        editor.setDoneDate(id, null)
        assertEquals(BlockKind.Todo(true), editor.todo("Milk").kind)
        editor.undo()
        assertEquals(first, editor.doneAt("Milk"))
        // An open one has no date to change.
        editor.setDoneDate(editor.todo("Bread").id, now)
        assertEquals(null, editor.doneAt("Bread"))
    }
}
