// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.TextStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A selection that runs across the note's lines, beside [EditorController]'s caret. Each line is a text field of its own
 * and selects only its own text; this is what is selected when that isn't enough. While it is there the fields show a
 * caret at most, and what is typed, pasted or deleted, and the styles and kinds chosen, go to all of it, in one undo step.
 */
class RangeController internal constructor(private val editor: EditorController) {
    private val _range = MutableStateFlow<NoteRange?>(null)

    /** What is selected, or null when nothing is, across lines at least. */
    val range: StateFlow<NoteRange?> = _range.asStateFlow()

    internal fun lines(): RangeLines? = _range.value?.over(editor.content.value.blocks)

    val isActive: Boolean get() = _range.value != null

    fun select(anchor: Caret, head: Caret) {
        _range.value = NoteRange(anchor, head).takeIf { it.over(editor.content.value.blocks) != null }
    }

    /** Moves the end that moves to [head]. */
    fun extend(head: Caret) {
        val now = _range.value ?: return
        if (now.head != head) select(now.anchor, head)
    }

    /** Everything under the title. */
    fun selectAll() {
        val blocks = editor.content.value.blocks
        val last = blocks.lastOrNull() ?: return
        select(Caret(blocks.first().id, 0), Caret(last.id, last.extent))
    }

    /** Whether [selectAll] would add nothing. */
    fun isAll(): Boolean {
        val lines = lines() ?: return false
        val blocks = editor.content.value.blocks
        return lines.first == Caret(blocks.first().id, 0) && lines.last == Caret(blocks.last().id, blocks.last().extent)
    }

    fun clear() {
        _range.value = null
    }

    /** Lets go of the selection and puts the caret at its end, or its start. */
    fun collapse(toEnd: Boolean) {
        val lines = lines()
        clear()
        val at = (if (toEnd) lines?.last else lines?.first) ?: return
        if (editor.block(at.block)?.kind?.hasText == true) editor.requestFocus(at.block, at.offset)
    }

    /** What is selected, kept so that pasting it into a note brings its lines back as they are. Null when nothing is. */
    internal fun copy(): NoteClip? = lines()?.takeUnless { it.isEmpty }?.clip()?.also { NoteClipboard.last = it }

    fun delete(): Boolean = replace("")

    /** Puts [text] in place of what is selected, in one undo step. False when nothing is, or the note is only read. */
    fun replace(text: String): Boolean = change { at -> writeLines(at, text) }

    /** [text] from the clipboard in place of what is selected; what was copied out of a note keeps its lines' kinds. */
    fun paste(text: String): Boolean = change { at -> NoteClipboard.match(text)?.let { paste(at, it) } ?: writeLines(at, text) }

    private fun change(write: app.sheaf.core.engine.NoteDocument.(Caret) -> Caret): Boolean {
        val lines = lines()
        clear()
        if (lines == null || editor.readOnly) return false
        val caret = editor.step { write(deleteRange(lines)) }
        editor.requestFocus(caret.block, caret.offset)
        return true
    }

    /** The selected text of each line that can be styled. */
    private fun styled() = lines()?.lines.orEmpty().filter { (block, part) -> block.kind !is BlockKind.Code && part.start < part.end }

    /** The styles all of the selected text has. */
    fun styles(): Set<TextStyle> = styled()
        .flatMap { (block, part) -> block.spans.cut(part.start, part.end) }
        .map { it.styles }
        .reduceOrNull { a, b -> a intersect b }
        .orEmpty()

    /** Adds [style] to all of the selected text, or takes it off when all of it has it. */
    fun toggleStyle(style: TextStyle) {
        val all = styled()
        if (editor.readOnly || all.isEmpty()) return
        val on = style in styles()
        editor.step {
            for ((block, part) in all) if (on) removeStyle(block.id, part.start, part.end, style) else addStyle(block.id, part.start, part.end, style)
        }
    }

    /** The kind every selected line has, or null when they differ. */
    fun kind(): BlockKind? {
        val kinds = lines()?.lines.orEmpty().map { (block, _) -> block.kind }
        val first = kinds.firstOrNull() ?: return null
        return first.takeIf { kinds.all { it.isLike(first) } }
    }

    /** Makes every selected line a [kind], or a paragraph again when they all are and [toggle] is set. */
    fun setKind(kind: BlockKind, toggle: Boolean) {
        val lines = lines()?.lines.orEmpty().map { (block, _) -> block }
        if (editor.readOnly || lines.isEmpty()) return
        val target = if (toggle && lines.all { it.kind.isLike(kind) }) BlockKind.Paragraph else kind
        editor.step {
            // A blank line between others stays a gap rather than become an empty bullet.
            for (block in lines) if (!block.kind.isLike(target) && (block.text.isNotBlank() || lines.size == 1)) setKind(block.id, target)
        }
    }

    /** The block at the end that moves. */
    internal val headBlock: BlockId? get() = _range.value?.head?.block
}

/** The same kind of line, whatever a to-do's box or a code block's language says. */
private fun BlockKind.isLike(other: BlockKind) = when (other) {
    is BlockKind.Todo -> this is BlockKind.Todo
    is BlockKind.Code -> this is BlockKind.Code
    is BlockKind.Numbered -> this is BlockKind.Numbered
    else -> this == other
}
