// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.engine

import app.sheaf.core.model.BlockKind
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteStoreTest {
    private val dir = Files.createTempDirectory("sheaf-store").toString()

    @Test
    fun notesSurviveReopeningTheStore() {
        val id = noteEngine().openStore(dir).use { store ->
            val id = store.createNote()
            store.openNote(id).use { doc ->
                doc.setTitle("مذكرة")
                doc.insertBlock(null, 0, BlockKind.Paragraph, "كَتَبَ أحمدُ 🙂")
                assertTrue(store.saveNote(id, doc))
                assertFalse(store.saveNote(id, doc))
            }
            id
        }
        noteEngine().openStore(dir).use { store ->
            store.openNote(id).use { doc -> assertEquals("كَتَبَ أحمدُ 🙂", doc.blocks().single().text) }
            assertEquals("مذكرة", store.listNotes().single().title)
        }
    }

    @Test
    fun searchHighlightsMapToTheOriginalText() = noteEngine().openStore(dir).use { store ->
        val id = store.createNote()
        store.openNote(id).use { doc ->
            doc.setTitle("Pharmacology")
            doc.insertBlock(null, 0, BlockKind.Paragraph, "كَتَبَ أحمدُ الدرسَ")
            store.saveNote(id, doc)
        }
        val hit = store.search("احمد").single()
        assertEquals(id, hit.id)
        assertEquals(listOf("أحمدُ"), hit.snippetHighlights.map { hit.snippet.substring(it.first, it.last + 1) })
        assertEquals(listOf(0 until 6), store.search("pharma").single().titleHighlights)
    }

    @Test
    fun trashAndAttachments() = noteEngine().openStore(dir).use { store ->
        val id = store.createNote()
        store.trashNote(id)
        assertTrue(store.listNotes().isEmpty())
        assertEquals(id, store.listNotes(trashed = true).single().id)
        store.deleteNote(id)
        assertNull(store.note(id))

        val hash = store.putAttachment(byteArrayOf(1, 2, 3), "image/png")
        assertNotNull(store.attachmentPath(hash))
        assertNull(store.attachmentPath("not-a-hash"))
    }

    @Test
    fun foldersPinsTagsAndTodos() {
        noteEngine().openStore(dir).use { store ->
            val id = store.createNote()
            store.openNote(id).use { doc ->
                doc.setTitle("#Ideas")
                doc.insertBlock(null, 0, BlockKind.Todo(checked = false), "call #مها")
                doc.setPinned(true)
                assertEquals(listOf("Ideas", "مها"), doc.tags())
                store.saveNote(id, doc)
            }
            val summary = assertNotNull(store.note(id))
            assertTrue(summary.pinned)
            assertEquals(1, summary.openTodos)
            assertEquals(listOf("Ideas", "مها"), summary.tags)

            val parent = store.createFolder("Work")
            val child = store.createFolder("Q1", parent)
            store.moveNote(id, child)
            assertEquals(child, store.note(id)?.folder)
            assertEquals(listOf("Q1", "Work"), store.listFolders().map { it.name })
            assertEquals(1, store.listView(app.sheaf.core.model.NoteView.Todos).size)
            assertEquals(2, store.listTags().size)

            store.deleteFolder(child)
            assertEquals(parent, store.note(id)?.folder)
            assertFailsWith<EngineException> { store.createFolder(" ") }
        }
    }
}
