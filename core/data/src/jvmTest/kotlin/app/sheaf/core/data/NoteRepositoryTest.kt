// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class NoteRepositoryTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-repo").toString())

    private fun TestScope.repository() =
        NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler), saveDelay = 400.milliseconds)

    @Test
    fun editsSaveShortlyAfterTheLastOne() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("Draft") }
        session.edit { insertBlock(null, 0, BlockKind.Paragraph, "first line") }
        assertEquals("Draft", session.content.value.title)

        advanceTimeBy(200.milliseconds)
        assertEquals("", notes.notes.first().single().title, "not saved while typing")
        advanceTimeBy(300.milliseconds)
        advanceUntilIdle()
        assertEquals("Draft", notes.notes.first().single().title)
        assertEquals(id, notes.search("first").first().single().id)
        session.close()
    }

    @Test
    fun closingSavesWhatIsLeft() = runTest {
        val notes = repository()
        val id = notes.createNote()
        val session = notes.open(id)
        session.edit { setTitle("Quick note") }
        session.close()
        assertEquals("Quick note", notes.notes.first().single().title)

        val reopened = notes.open(id)
        assertEquals("Quick note", reopened.content.value.title)
        reopened.close()
    }

    @Test
    fun trashRestoreAndEmpty() = runTest {
        val notes = repository()
        val id = notes.createNote()
        notes.trash(id)
        assertTrue(notes.notes.first().isEmpty())
        assertEquals(id, notes.trash.first().single().id)
        notes.restore(id)
        assertTrue(notes.trash.first().isEmpty())
        notes.trash(id)
        notes.emptyTrash()
        assertTrue(notes.trash.first().isEmpty() && notes.notes.first().isEmpty())
    }
}
