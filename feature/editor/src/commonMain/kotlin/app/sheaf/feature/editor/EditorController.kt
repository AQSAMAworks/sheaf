// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.TextStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The editing rules of a note, kept apart from Compose so they can be tested on their own.
 *
 * Text fields report what they now hold; the controller turns that into the smallest engine edit (so sync and
 * history see real insertions and deletions, not whole-block rewrites), and handles Enter, Backspace at the
 * start of a block, Markdown shortcuts, indenting and styles. The engine stays the only copy of the note: the
 * UI redraws from [content] after every edit and moves the caret to [focus].
 */
class EditorController(private val session: NoteRepository.NoteSession) {
    val content: StateFlow<NoteRepository.NoteContent> get() = session.content

    private val _focus = MutableStateFlow<Caret?>(null)

    /** Where the caret should go after the last structural edit, or null to leave it where it is. */
    val focus: StateFlow<Caret?> = _focus.asStateFlow()

    private val _selection = MutableStateFlow<Selection?>(null)

    /** The block being typed in and its selection, or null when no block has focus. The format bar acts on it. */
    val selection: StateFlow<Selection?> = _selection.asStateFlow()

    init {
        if (session.content.value.blocks.isEmpty()) {
            val id = session.edit { insertBlock(null, 0, BlockKind.Paragraph) }
            _focus.value = Caret(id, 0)
        }
    }

    /** The whole note as Markdown. */
    fun markdown(): String = session.markdown()

    fun setTitle(title: String) {
        if (title != content.value.title) session.edit { setTitle(title) }
    }

    /** Asks the UI to put the caret at [offset] in [id]. */
    fun requestFocus(id: BlockId, offset: Int = 0) {
        _focus.value = Caret(id, offset)
    }

    /** A tap below the last block: the caret goes to its end, or into a new line after a divider or picture. */
    fun focusEnd() {
        val last = content.value.blocks.lastOrNull()
        if (last != null && last.kind.hasText) requestFocus(last.id, last.text.length) else addBlockAfter(null)
    }

    /** Saves what is left and closes the note, after the screen has gone. A note left empty is deleted. */
    private var released = false

    /** Saves and closes the note; an empty one is deleted. Safe to call more than once. */
    fun release() {
        if (released) return
        released = true
        session.release(discardIfEmpty = true)
    }

    /** Saves, closes and moves the note to the trash (an empty one is simply deleted). */
    fun trash() {
        if (released) return
        released = true
        session.release(discardIfEmpty = true, thenTrash = true)
    }

    fun setPinned(pinned: Boolean) {
        session.edit { setPinned(pinned) }
    }

    fun moveTo(folder: FolderId?) {
        session.edit { setFolder(folder) }
    }

    /** The field of [id] has focus, with the selection from [start] to [end] (UTF-16, either order). */
    fun onSelection(id: BlockId, start: Int, end: Int) {
        _selection.value = Selection(id, minOf(start, end), maxOf(start, end))
    }

    /** The field of [id] lost focus. Another block may already have taken it. */
    fun onBlur(id: BlockId) {
        if (_selection.value?.block == id) _selection.value = null
    }

    /** The format bar's kind buttons: [kind] for the focused block, or back to a paragraph when it already is one. */
    fun toggleKind(kind: BlockKind) {
        val id = _selection.value?.block ?: return
        val block = block(id) ?: return
        val same = when (kind) {
            is BlockKind.Todo -> block.kind is BlockKind.Todo
            is BlockKind.Code -> block.kind is BlockKind.Code
            else -> block.kind == kind
        }
        session.edit { setKind(id, if (same) BlockKind.Paragraph else kind) }
        _focus.value = Caret(id, _selection.value?.end ?: block.text.length)
    }

    /** The format bar's style buttons act on the selected text of the focused block. */
    fun toggleStyle(style: TextStyle) {
        val selected = _selection.value ?: return
        toggleStyle(selected.block, selected.start, selected.end, style)
    }

    /** The UI moved the caret where [focus] asked; stop asking. */
    fun focusConsumed() {
        _focus.value = null
    }

    /**
     * The text field of [id] now holds [text] with the caret at [caret] (UTF-16). Returns false when the change
     * was refused (the block is gone), so the field can redraw from [content].
     */
    fun onTextChange(id: BlockId, text: String, caret: Int): Boolean {
        val block = block(id) ?: return false
        val old = block.text
        if (text == old) return true
        val edit = diff(old, text, caret)
        if (edit.inserted.hasLoneSurrogate()) return false

        if ('\n' in edit.inserted) {
            onLineBreaks(block, edit)
            return true
        }
        session.edit {
            if (edit.removed > 0) deleteText(id, edit.start, edit.removed)
            if (edit.inserted.isNotEmpty()) insertText(id, edit.start, edit.inserted)
        }
        if (edit.inserted.isNotEmpty()) applyShortcut(id, edit.start + edit.inserted.length)
        return true
    }

    /** Backspace with the caret at the very start of [id]. */
    fun onBackspaceAtStart(id: BlockId) {
        val block = block(id) ?: return
        when {
            // First undo the block's kind, as Markdown editors do; a second Backspace merges.
            block.kind != BlockKind.Paragraph && block.kind.hasText -> {
                session.edit { setKind(id, BlockKind.Paragraph) }
                _focus.value = Caret(id, 0)
            }
            block.depth > 0 -> outdent(id)
            else -> session.edit { mergeIntoPrevious(id) }?.let { _focus.value = it }
        }
    }

    /** Tab: nest [id] under the block above it at the same level. */
    fun indent(id: BlockId) {
        val blocks = content.value.blocks
        val block = blocks.find { it.id == id } ?: return
        val siblings = blocks.filter { it.parent == block.parent }
        val index = siblings.indexOfFirst { it.id == id }
        if (index <= 0) return
        val newParent = siblings[index - 1]
        val children = blocks.count { it.parent == newParent.id }
        session.edit { moveBlock(id, newParent.id, children) }
        _focus.value = Caret(id, caretFor(id))
    }

    /** Shift+Tab: move [id] out of its parent, just after it. */
    fun outdent(id: BlockId) {
        val blocks = content.value.blocks
        val block = blocks.find { it.id == id } ?: return
        val parent = blocks.find { it.id == block.parent } ?: return
        val index = blocks.filter { it.parent == parent.parent }.indexOfFirst { it.id == parent.id }
        session.edit { moveBlock(id, parent.parent, index + 1) }
        _focus.value = Caret(id, 0)
    }

    fun setChecked(id: BlockId, checked: Boolean) {
        val block = block(id) ?: return
        if (block.kind is BlockKind.Todo) session.edit { setKind(id, BlockKind.Todo(checked)) }
    }

    fun setKind(id: BlockId, kind: BlockKind) {
        session.edit { setKind(id, kind) }
    }

    /** Adds [style] to the range, or removes it when the whole range already has it. */
    fun toggleStyle(id: BlockId, start: Int, end: Int, style: TextStyle) {
        if (start >= end) return
        val block = block(id) ?: return
        if (block.hasStyle(start, end, style)) {
            session.edit { removeStyle(id, start, end, style) }
        } else {
            session.edit { addStyle(id, start, end, style) }
        }
    }

    /**
     * The toolbar's checklist button: an empty last line becomes a checklist item, otherwise a new one is added
     * at the end of the note. Either way the caret goes into it.
     */
    fun addChecklistAtEnd() {
        val last = content.value.blocks.lastOrNull()
        if (last != null && last.kind.hasText && last.text.isEmpty() && last.parent == null) {
            if (last.kind !is BlockKind.Todo) session.edit { setKind(last.id, BlockKind.Todo(false)) }
            _focus.value = Caret(last.id, 0)
            return
        }
        val index = content.value.blocks.count { it.parent == null }
        val id = session.edit { insertBlock(null, index, BlockKind.Todo(false)) }
        _focus.value = Caret(id, 0)
    }

    /** A new empty paragraph after [id] (after the last block when null), with the caret in it. */
    fun addBlockAfter(id: BlockId?) {
        val blocks = content.value.blocks
        val anchor = id?.let { a -> blocks.find { it.id == a } } ?: blocks.lastOrNull()
        val parent = anchor?.parent
        val index = if (anchor == null) 0 else blocks.filter { it.parent == parent }.indexOfFirst { it.id == anchor.id } + 1
        val newId = session.edit { insertBlock(parent, index, BlockKind.Paragraph) }
        _focus.value = Caret(newId, 0)
    }

    fun delete(id: BlockId) {
        session.edit { deleteBlock(id) }
        if (content.value.blocks.isEmpty()) addBlockAfter(null)
    }

    private fun onLineBreaks(block: Block, edit: TextEdit) {
        val lines = edit.inserted.split('\n')
        // Enter in an empty list item ends the list instead of adding another item.
        if (edit.inserted == "\n" && block.text.isEmpty() && block.kind.continues) {
            session.edit { setKind(block.id, BlockKind.Paragraph) }
            _focus.value = Caret(block.id, 0)
            return
        }
        val caret = session.edit {
            if (edit.removed > 0) deleteText(block.id, edit.start, edit.removed)
            var at = Caret(block.id, edit.start)
            lines.forEachIndexed { i, line ->
                if (i > 0) at = splitBlock(at.block, at.offset)
                if (line.isNotEmpty()) {
                    insertText(at.block, at.offset, line)
                    at = at.copy(offset = at.offset + line.length)
                }
            }
            at
        }
        _focus.value = caret
    }

    private fun applyShortcut(id: BlockId, caret: Int) {
        val block = block(id) ?: return
        if (block.kind != BlockKind.Paragraph) return
        val text = block.text
        if (text == DIVIDER) {
            session.edit { deleteText(id, 0, text.length); setKind(id, BlockKind.Divider) }
            addBlockAfter(id)
            return
        }
        val shortcut = SHORTCUTS.firstOrNull { (prefix, _) -> caret == prefix.length && text.startsWith(prefix) }
            ?: return
        // Only right after typing the space, so deleting back to "# x" doesn't turn a line into a heading.
        if (text[caret - 1] != ' ') return
        session.edit {
            deleteText(id, 0, shortcut.first.length)
            setKind(id, shortcut.second)
        }
        _focus.value = Caret(id, 0)
    }

    private fun caretFor(id: BlockId) = block(id)?.text?.length ?: 0

    private fun block(id: BlockId): Block? = content.value.blocks.find { it.id == id }

    internal companion object {
        const val DIVIDER = "---"

        /** Typed at the start of a paragraph, followed by a space. Longest first. */
        val SHORTCUTS: List<Pair<String, BlockKind>> = listOf(
            "[ ] " to BlockKind.Todo(false),
            "[x] " to BlockKind.Todo(true),
            "### " to BlockKind.Heading(3),
            "``` " to BlockKind.Code(),
            "## " to BlockKind.Heading(2),
            "1. " to BlockKind.Numbered,
            "[] " to BlockKind.Todo(false),
            "# " to BlockKind.Heading(1),
            "- " to BlockKind.Bullet,
            "* " to BlockKind.Bullet,
            "> " to BlockKind.Quote,
        )
    }
}

/** Kinds that the next line continues (and that an empty line ends). */
private val BlockKind.continues: Boolean
    get() = this == BlockKind.Bullet || this == BlockKind.Numbered || this is BlockKind.Todo || this == BlockKind.Quote

private fun Block.hasStyle(start: Int, end: Int, style: TextStyle): Boolean {
    var at = 0
    for (span in spans) {
        val spanEnd = at + span.text.length
        if (spanEnd > start && at < end && style !in span.styles) return false
        at = spanEnd
    }
    return true
}

private fun String.hasLoneSurrogate(): Boolean {
    var i = 0
    while (i < length) {
        val c = this[i]
        if (c.isHighSurrogate()) {
            if (i + 1 >= length || !this[i + 1].isLowSurrogate()) return true
            i += 2
        } else {
            if (c.isLowSurrogate()) return true
            i++
        }
    }
    return false
}

/** Replace [removed] UTF-16 units at [start] with [inserted]. */
internal data class TextEdit(val start: Int, val removed: Int, val inserted: String)

/**
 * The smallest edit turning [old] into [new]. [caret] (where the caret now is in [new]) breaks ties, so typing
 * a letter next to the same letter inserts where the user typed. Never splits a surrogate pair.
 */
internal fun diff(old: String, new: String, caret: Int): TextEdit {
    val grown = new.length - old.length
    // The change can't end before the caret when text was added there.
    val maxPrefix = minOf(old.length, new.length, if (grown >= 0) (caret - grown).coerceAtLeast(0) else caret.coerceIn(0, new.length))
    var prefix = 0
    while (prefix < maxPrefix && old[prefix] == new[prefix]) prefix++
    if (prefix > 0 && old[prefix - 1].isHighSurrogate()) prefix--

    var suffix = 0
    val maxSuffix = minOf(old.length, new.length) - prefix
    while (suffix < maxSuffix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
    if (suffix > 0 && old.length - suffix < old.length && old[old.length - suffix].isLowSurrogate()) suffix--

    return TextEdit(
        start = prefix,
        removed = old.length - prefix - suffix,
        inserted = new.substring(prefix, new.length - suffix),
    )
}

/** A selection inside one block, [start] at or before [end], in UTF-16 offsets. Equal ends are a caret. */
data class Selection(val block: BlockId, val start: Int, val end: Int) {
    val collapsed: Boolean get() = start == end
}
