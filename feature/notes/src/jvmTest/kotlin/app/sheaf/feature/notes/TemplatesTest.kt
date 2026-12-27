// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.BlockKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TemplatesTest {
    private val todo = BlockKind.Todo(checked = false)
    private val h2 = BlockKind.Heading(2)

    @Test
    fun aMeetingHasItsSectionsEachWithALineToFillIn() {
        val note = noteTemplate(NoteTemplateKind.Meeting, EnglishStrings, 20, 12, 2026)
        assertEquals("Meeting notes, December 20", note.title)
        assertEquals(
            listOf(h2 to "Attendees", BlockKind.Bullet to "", h2 to "Agenda", BlockKind.Numbered() to "", h2 to "Decisions", BlockKind.Bullet to "", h2 to "Action items", todo to ""),
            note.blocks.map { it.kind to it.text },
        )
    }

    @Test
    fun aChecklistLeadsWithWhatMustHappen() {
        val note = noteTemplate(NoteTemplateKind.Checklist, EnglishStrings, 1, 3, 2027)
        assertEquals("To do, March 1", note.title)
        assertEquals(listOf(h2, todo, todo, todo, h2, todo), note.blocks.map { it.kind })
        assertEquals(listOf("Must do", "If there’s time"), note.blocks.filter { it.kind == h2 }.map { it.text })
    }

    @Test
    fun shoppingAndRecipesAreTickedOff() {
        val shopping = noteTemplate(NoteTemplateKind.Shopping, EnglishStrings, 20, 12, 2026)
        assertEquals("Shopping list", shopping.title)
        assertEquals(3, shopping.blocks.count { it.kind == todo })
        val recipe = noteTemplate(NoteTemplateKind.Recipe, EnglishStrings, 20, 12, 2026)
        assertEquals("Recipe", recipe.title)
        assertEquals(listOf(h2, todo, h2, BlockKind.Numbered(), h2, BlockKind.Paragraph), recipe.blocks.map { it.kind })
        val journal = noteTemplate(NoteTemplateKind.Journal, EnglishStrings, 20, 12, 2026)
        assertEquals("Journal, December 20", journal.title)
        assertEquals(listOf(h2, BlockKind.Bullet, h2, BlockKind.Paragraph, h2, todo), journal.blocks.map { it.kind })
    }

    @Test
    fun arabicTemplatesHaveTheSameShapeInTheirOwnWords() {
        for (kind in NoteTemplateKind.entries) {
            val english = noteTemplate(kind, EnglishStrings, 20, 12, 2026)
            val arabic = noteTemplate(kind, ArabicStrings, 20, 12, 2026)
            assertEquals(english.blocks.map { it.kind }, arabic.blocks.map { it.kind }, kind.name)
            val headings = arabic.blocks.filter { it.kind == h2 }.map { it.text }
            assertTrue(headings.all { it.isNotBlank() && it.any { c -> c in '\u0600'..'\u06FF' } }, "$kind: $headings")
            assertTrue(arabic.title.any { c -> c in '\u0600'..'\u06FF' }, arabic.title)
        }
        assertEquals("ملاحظات اجتماع، 20 كانون الأول", noteTemplate(NoteTemplateKind.Meeting, ArabicStrings, 20, 12, 2026).title)
        assertEquals(listOf("المكوّنات", "الخطوات", "ملاحظات"), noteTemplate(NoteTemplateKind.Recipe, ArabicStrings, 1, 1, 2027).blocks.filter { it.kind == h2 }.map { it.text })
    }

    @Test
    fun everyTemplateHasANameAndALineInBothLanguages() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val names = NoteTemplateKind.entries.map { it.words(strings).name }
            assertEquals(names.size, names.toSet().size)
            NoteTemplateKind.entries.forEach { assertTrue(it.words(strings).description.isNotBlank()) }
        }
    }
}
