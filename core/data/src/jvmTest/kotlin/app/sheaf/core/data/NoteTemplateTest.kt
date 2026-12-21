// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class NoteTemplateTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-templates").toString())

    private fun TestScope.repository() =
        NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler), saveDelay = 400.milliseconds)

    private val meeting = NoteTemplate(
        "Meeting notes, December 20",
        listOf(
            TemplateBlock(BlockKind.Heading(2), "Attendees"),
            TemplateBlock(BlockKind.Bullet),
            TemplateBlock(BlockKind.Heading(2), "Action items"),
            TemplateBlock(BlockKind.Todo(checked = false)),
            TemplateBlock(BlockKind.Todo(checked = false), "Send the notes round"),
        ),
    )

    @Test
    fun aTemplateMakesAnOrdinarySavedNoteWithItsBlocksInOrder() = runTest {
        val notes = repository()
        val id = notes.createFromTemplate(meeting)
        advanceUntilIdle()

        // Read back from a fresh session: what was saved, not what an editor holds.
        val session = notes.open(id)
        val content = session.content.value
        session.close()
        assertEquals(meeting.title, content.title)
        assertEquals(meeting.blocks.map { it.kind }, content.blocks.map { it.kind })
        assertEquals(meeting.blocks.map { it.text }, content.blocks.map { it.text })

        val summary = notes.notes.first().single()
        assertEquals(meeting.title, summary.title)
        assertEquals(false, summary.pinned)
        assertEquals(null, summary.folder)
    }

    @Test
    fun aTemplateNoteSurvivesMarkdownExport() = runTest {
        val notes = repository()
        val id = notes.createFromTemplate(meeting)
        advanceUntilIdle()
        val markdown = notes.exportMarkdown(id)
        // The title leads, then every heading and the to-do with text, in the template's order.
        val order = listOf("Meeting notes, December 20", "## Attendees", "## Action items", "- [ ] Send the notes round")
        val at = order.map { markdown.indexOf(it) }
        assertEquals(true, at.all { it >= 0 }, markdown)
        assertEquals(at.sorted(), at, markdown)
        // Imported again, it is the same note.
        val again = notes.importMarkdown(markdown)
        val session = notes.open(again)
        val content = session.content.value
        session.close()
        assertEquals(meeting.title, content.title)
        assertEquals(
            meeting.blocks.filter { it.text.isNotEmpty() }.map { it.kind to it.text },
            content.blocks.filter { it.text.isNotEmpty() }.map { it.kind to it.text },
        )
    }
}
