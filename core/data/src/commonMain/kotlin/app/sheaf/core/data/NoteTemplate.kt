// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId

/** One block a template starts its note with: its kind, and its text (empty for a line to fill in). */
data class TemplateBlock(val kind: BlockKind, val text: String = "")

/**
 * What a note made from a template starts with: a [title] and [blocks]. A template is only a starting point: the
 * note it makes is an ordinary note, with no link back to the template.
 */
data class NoteTemplate(val title: String, val blocks: List<TemplateBlock>)

/**
 * Makes a new note from [template] and saves it: the title, then the blocks in order, in place of the empty line a
 * new note starts with. The whole template is one edit, so a single undo in the editor takes it back.
 */
suspend fun NoteRepository.createFromTemplate(template: NoteTemplate, counted: Boolean = true): NoteId {
    val id = createNote(counted)
    val session = open(id)
    try {
        session.edit {
            val before = blocks().map { it.id }
            setTitle(template.title)
            template.blocks.forEachIndexed { index, block -> insertBlock(null, index, block.kind, block.text) }
            before.forEach(::deleteBlock)
        }
    } finally {
        session.close()
    }
    return id
}
