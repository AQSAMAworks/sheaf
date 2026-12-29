// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import app.sheaf.core.model.PictureLayout
import app.sheaf.core.model.CaptionStyle
import kotlin.time.Clock
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.NoteDocument
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.PictureSide
import app.sheaf.core.model.Caret
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.InkOnBlock
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.Stroke
import app.sheaf.core.model.TextStyle
import app.sheaf.core.model.tickedPlace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How many steps the drawing canvas can undo ([done]) and redo ([undone]) since it opened. */
data class CanvasHistory(val done: Int = 0, val undone: Int = 0) {
    val canUndo: Boolean get() = done > 0
    val canRedo: Boolean get() = undone > 0
}

/**
 * The editing rules of a note, kept apart from Compose so they can be tested on their own.
 *
 * Text fields report what they now hold; the controller turns that into the smallest engine edit (so sync and
 * history see real insertions and deletions, not whole-block rewrites), and handles Enter, Backspace at the
 * start of a block, Markdown shortcuts, indenting and styles. The engine stays the only copy of the note: the
 * UI redraws from [content] after every edit and moves the caret to [focus].
 */
class EditorController(
    private val session: NoteRepository.NoteSession,
    /** How a note opened right after it was made starts, or null for a note that already existed. */
    private val newNote: NewNoteStyle? = null,
    /** Opened only to be read (a note in the trash, or one whose state hasn't loaded yet): see [readOnly]. */
    readOnly: Boolean = false,
    /** The device's clock, for the date a to-do is done on. */
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    val content: StateFlow<NoteRepository.NoteContent> get() = session.content

    private val _focus = MutableStateFlow<Caret?>(null)

    /** Where the caret should go after the last structural edit, or null to leave it where it is. */
    val focus: StateFlow<Caret?> = _focus.asStateFlow()

    private val _titleFocus = MutableStateFlow(false)

    /** Whether the title field should take the caret (a new note that starts with its title). */
    val titleFocus: StateFlow<Boolean> = _titleFocus.asStateFlow()

    private val _selection = MutableStateFlow<Selection?>(null)

    /** The block being typed in and its selection, or null when no block has focus. The format bar acts on it. */
    val selection: StateFlow<Selection?> = _selection.asStateFlow()

    private val _pending = MutableStateFlow<PendingStyles?>(null)

    private val _slash = MutableStateFlow<SlashQuery?>(null)

    /**
     * The menu at the caret: the "/" block menu, open while the caret follows a "/" typed at the start of a line or
     * after a space, or the notes to link to, open while it follows a "[[" ([SlashQuery.mark] says which).
     */
    val slash: StateFlow<SlashQuery?> = _slash.asStateFlow()

    /** A menu that was closed with Escape: it stays closed until its "/" or "[[" is gone. */
    private var slashDismissed: SlashQuery? = null

    private val _sum = MutableStateFlow<SumResult?>(null)

    /** The result of the sum just typed, offered while the caret is right after its "=". */
    val sum: StateFlow<SumResult?> = _sum.asStateFlow()

    /** Whether [sum] is offered: the "Work out sums as you type" setting. */
    var workOutSums: Boolean = true

    /**
     * Inline styles turned on or off with only a caret (B with nothing selected), for the text typed next at that
     * caret. Cleared once the caret moves elsewhere.
     */
    val pending: StateFlow<PendingStyles?> = _pending.asStateFlow()

    /**
     * The note is only read, as one in the trash is: every edit, undo, pin and move is refused, so nothing a key, a
     * tap or a shortcut does can change it. Set by the screen from the note's state, and always true once the note
     * is [gone] or let go ([isOpen] false), whatever the screen set: work that finishes after the note was closed (a
     * drop still being read, a picker) changes nothing. An empty note gets its first line only once it may be
     * edited, so opening an empty note in the trash never writes to it.
     */
    var readOnly: Boolean = readOnly
        get() = field || released || session.gone.value
        set(value) {
            field = value
            if (!value) begin()
        }

    private var begun = false

    /** The note was deleted for good while open: there is nothing left to save to, so every edit is refused. */
    val gone: StateFlow<Boolean> get() = session.gone

    /** The block that last had the caret, kept while a picker or menu holds focus, so inserts land there. */
    private var lastFocused: BlockId? = null

    private val _drawing = MutableStateFlow<BlockId?>(null)

    /** The drawing open on the canvas, or null. Set by [insertDrawing] and [openDrawing]. */
    val drawing: StateFlow<BlockId?> = _drawing.asStateFlow()

    /** A drawing added since it was opened: closed with nothing ever kept on it, it goes rather than stay empty. */
    private var freshDrawing: BlockId? = null

    private val _canvasHistory = MutableStateFlow(CanvasHistory())

    /** What the open canvas can undo and redo: only what was drawn on it since it opened, never the note under it. */
    val canvasHistory: StateFlow<CanvasHistory> = _canvasHistory.asStateFlow()

    private val _undoFloor = MutableStateFlow(false)

    /**
     * True when the only step left to undo is the empty first line this controller made, which undo keeps (a
     * note always shows one block). The undo button reads `canUndo && !undoFloor`.
     */
    val undoFloor: StateFlow<Boolean> = _undoFloor.asStateFlow()

    /** Typing and moving about in tables, and changes to their rows and columns. */
    val tables = TableController(this)

    /** What is selected across the note's lines, when that is more than one line's own field can hold. */
    val range = RangeController(this)

    init {
        begin()
    }

    /**
     * The note may be edited: as it opens, or a moment later, once it is known not to be in the trash. Whatever a new
     * note starts with has to wait for that too, or its caret comes only when the answer happens to be the quicker one.
     */
    private fun begin() {
        ensureFirstLine()
        if (readOnly || begun) return
        begun = true
        // A new checklist comes with its first to-do, and asked for to-dos: the caret starts in it, whatever the setting.
        content.value.blocks.singleOrNull()?.let { if (newNote != null && it.kind is BlockKind.Todo && it.text.isEmpty()) _focus.value = Caret(it.id, 0) }
    }

    /** A note always shows one block to type in: an empty note that may be edited gets an empty first line. */
    private fun ensureFirstLine() {
        if (readOnly || session.content.value.blocks.isNotEmpty()) return
        val kind = if (newNote == NewNoteStyle.Heading) BlockKind.Heading(2) else BlockKind.Paragraph
        val id = edit { insertBlock(null, 0, kind) }
        // The first line is a step of its own, so undoing what is typed next never takes it away.
        session.newUndoStep()
        _undoFloor.value = true
        if (newNote == NewNoteStyle.Title) _titleFocus.value = true else _focus.value = Caret(id, 0)
    }

    /** Whether the undo button has something to do. */
    fun canUndo(content: NoteRepository.NoteContent = this.content.value): Boolean = content.canUndo && !_undoFloor.value

    /**
     * Reverts the latest undo step (typing undoes in word-sized chunks; Enter, pastes and format changes are
     * steps of their own). The caret stays in its block when that block is still there. Returns false when there
     * was nothing to undo.
     */
    fun undo(): Boolean {
        if (readOnly || !canUndo()) return false
        val before = _selection.value
        val keepCell = tables.cellKeeper()
        if (!session.undo()) return false
        if (content.value.blocks.isEmpty()) {
            // That was the first line this controller made; keep it.
            session.redo()
            _undoFloor.value = true
            return false
        }
        keepCaret(before)
        keepCell()
        return true
    }

    /** Applies again what [undo] reverted. Returns false when there was nothing to redo. */
    fun redo(): Boolean {
        if (readOnly) return false
        val before = _selection.value
        val keepCell = tables.cellKeeper()
        if (!session.redo()) return false
        _undoFloor.value = false
        keepCaret(before)
        keepCell()
        return true
    }

    private fun keepCaret(before: Selection?) {
        val block = before?.let { block(it.block) } ?: return
        if (block.kind.hasText) _focus.value = Caret(block.id, minOf(before.end, block.text.length))
    }

    /** The title field took the caret [titleFocus] asked for. */
    fun titleFocusConsumed() {
        _titleFocus.value = false
    }

    /** Saves now, before something reads the stored note (a duplicate, the info sheet). */
    suspend fun flush() = session.flush()

    /** The whole note as Markdown. */
    fun markdown(): String = session.markdown()

    fun setTitle(title: String) {
        if (!readOnly && title != content.value.title) edit { setTitle(title) }
    }

    /** Asks the UI to put the caret at [offset] in [id]. */
    fun requestFocus(id: BlockId, offset: Int = 0) {
        _focus.value = Caret(id, offset)
    }

    /** A tap below the last block: the caret goes to its end, or into a new line after a divider or picture. */
    fun focusEnd() {
        if (readOnly) return
        val last = content.value.blocks.lastOrNull()
        if (last != null && last.kind.hasText) requestFocus(last.id, last.text.length) else addBlockAfter(null)
    }

    /** Saves what is left and closes the note, after the screen has gone. A note left empty is deleted. */
    private var released = false

    /** Whether the note is still open here: false once [release] or [trash] let it go, or it was deleted. */
    val isOpen: Boolean get() = !released && !session.gone.value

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

    // Pins and folders organize the note rather than edit it; undo skips them, so they leave the floor alone.
    fun setPinned(pinned: Boolean) {
        if (readOnly) return
        session.edit { setPinned(pinned) }
    }

    fun moveTo(folder: FolderId?) {
        if (readOnly) return
        session.edit { setFolder(folder) }
    }

    /** The field of [id] has focus, with the selection from [start] to [end] (UTF-16, either order). */
    fun onSelection(id: BlockId, start: Int, end: Int) {
        _selection.value = Selection(id, minOf(start, end), maxOf(start, end))
        // The menu follows the caret; it closes once the caret leaves what is typed after the "/".
        val open = _slash.value
        if (open != null && (open.block != id || start != end || start <= open.start || start > open.end)) _slash.value = null
        val sum = _sum.value
        if (sum != null && (sum.block != id || start != end || start != sum.at)) _sum.value = null
        lastFocused = id
        if (start != end || _pending.value?.at != Caret(id, start)) _pending.value = null
    }

    /** The field of [id] lost focus. Another block may already have taken it. */
    fun onBlur(id: BlockId) {
        if (_selection.value?.block == id) {
            _selection.value = null
            // Without a field to type into there is nothing for the selection to belong to.
            range.clear()
        }
        if (_slash.value?.block == id) _slash.value = null
        if (_sum.value?.block == id) _sum.value = null
        if (_pending.value?.at?.block == id) _pending.value = null
    }

    /** The format bar's kind buttons: [kind] for the focused block, or back to a paragraph when it already is one. */
    fun toggleKind(kind: BlockKind) {
        if (readOnly) return
        if (range.isActive) return range.setKind(kind, toggle = true)
        val id = _selection.value?.block ?: lastFocused ?: return
        val block = block(id)?.takeIf { it.kind.hasText } ?: return
        val same = when (kind) {
            is BlockKind.Todo -> block.kind is BlockKind.Todo
            is BlockKind.Code -> block.kind is BlockKind.Code
            is BlockKind.Numbered -> block.kind is BlockKind.Numbered
            else -> block.kind == kind
        }
        step { setKind(id, if (same) BlockKind.Paragraph else kind) }
        _focus.value = Caret(id, _selection.value?.end ?: block.text.length)
    }

    /**
     * Makes the focused block (or the one that last had the caret) a [kind], as the paragraph styles and the
     * Ctrl+1, 2, 3 and 0 shortcuts do. Unlike [toggleKind] a second press leaves it as it is.
     */
    fun applyKind(kind: BlockKind) {
        if (readOnly) return
        if (range.isActive) return range.setKind(kind, toggle = false)
        val id = _selection.value?.block ?: lastFocused ?: return
        val block = block(id) ?: return
        if (!block.kind.hasText || block.kind == kind) return
        step { setKind(id, kind) }
        _focus.value = Caret(id, _selection.value?.end ?: block.text.length)
    }

    /**
     * The format bar's style buttons (and Ctrl+B, I, U, E) act on the selected text of the focused block; with only
     * a caret they turn [style] on or off for the text typed next there.
     */
    fun toggleStyle(style: TextStyle) {
        if (readOnly) return
        if (range.isActive) return range.toggleStyle(style)
        val selected = _selection.value ?: return
        if (!selected.collapsed) {
            toggleStyle(selected.block, selected.start, selected.end, style)
            return
        }
        val block = block(selected.block) ?: return
        if (!block.kind.hasText) return
        val at = Caret(block.id, selected.start)
        val now = _pending.value?.takeIf { it.at == at } ?: PendingStyles(at)
        _pending.value = if (style in typingStyles(block, at.offset, now)) {
            now.copy(on = now.on - style, off = now.off + style)
        } else {
            now.copy(on = now.on + style, off = now.off - style)
        }
    }

    /** The styles text typed at the caret of [selection] would get, for the format bar to show as on. */
    fun typingStyles(content: NoteRepository.NoteContent, selection: Selection): Set<TextStyle> {
        val block = content.blocks.firstOrNull { it.id == selection.block } ?: return emptySet()
        return typingStyles(block, selection.start, _pending.value)
    }

    /** The UI moved the caret where [focus] asked; stop asking. */
    fun focusConsumed() {
        _focus.value = null
    }

    /**
     * The text field of [id] now holds [text] with the caret at [caret] (UTF-16). Returns false when the change
     * was refused (the block is gone, or the note is [readOnly]), so the field can redraw from [content].
     * [slashMatches] says whether the open menu ([slash]) lists anything: when it lists nothing, Enter closes it and breaks
     * the line as usual rather than being kept for a choice. [shown] is the text the field held before this change: when
     * another device's edit has reached the note since, the change is made to that text and the field redraws.
     */
    fun onTextChange(id: BlockId, text: String, caret: Int, slashMatches: Boolean = true, shown: String? = null): Boolean {
        val block = block(id) ?: return false
        val old = block.text
        if (shown != null && shown != old) {
            if (text == shown) return false
            val meant = rebase(shown, text, caret, old) ?: return false
            _focus.value = null
            if (onTextChange(id, meant.text, meant.caret, slashMatches) && _focus.value == null) requestFocus(id, meant.caret)
            return false
        }
        // Moving the caret or the selection is fine in a note only being read; changing its text isn't.
        if (text == old) return true
        if (readOnly) return false
        val change = diff(old, text, caret)
        if (change.inserted.hasLoneSurrogate()) return false

        // With more than this line selected, what is typed takes its place, and a deletion (the soft keyboard's
        // Backspace, which can only say that a letter went) takes it away.
        if (range.isActive) {
            if (change.inserted.length > PASTE_LENGTH) range.paste(change.inserted) else range.replace(change.inserted)
            return false
        }
        // What was copied out of a note goes back in as the lines it was.
        val clip = if (change.inserted.length > PASTE_LENGTH || '\n' in change.inserted) NoteClipboard.match(change.inserted) else null
        if (clip != null && block.kind !is BlockKind.Code) {
            val end = step {
                if (change.removed > 0) deleteText(id, change.start, change.removed)
                paste(Caret(id, change.start), clip)
            }
            _focus.value = end
            return false
        }

        // Enter while a menu is open (a soft keyboard sends it as a new line) chooses in the menu instead, and while a
        // sum's result is offered it takes the result.
        if (change.inserted == "\n" && change.removed == 0 && _sum.value?.let { it.block == id && it.at == change.start } == true) {
            applySum()
            return false
        }
        val menu = _slash.value
        if (menu != null && menu.block == id && change.inserted == "\n" && change.removed == 0) {
            if (slashMatches) {
                _slash.value = menu.copy(enter = menu.enter + 1)
                return false
            }
            dismissSlash()
        }
        if ('\n' in change.inserted) {
            onLineBreaks(block, change)
            return true
        }
        // A paste is an undo step of its own; typing groups by time in the engine.
        val pasted = change.inserted.length > PASTE_LENGTH
        val pending = _pending.value?.takeIf { it.at == Caret(id, change.start) && change.inserted.isNotEmpty() }
        val end = change.start + change.inserted.length
        if (pasted) session.newUndoStep()
        editText(id) {
            if (change.removed > 0) deleteText(id, change.start, change.removed)
            if (change.inserted.isNotEmpty()) insertText(id, change.start, change.inserted)
            // Styles chosen with only a caret go on what was just typed, in the same edit (one undo, one sync).
            pending?.on?.forEach { addStyle(id, change.start, end, it) }
            pending?.off?.forEach { removeStyle(id, change.start, end, it) }
        }
        if (pending != null) _pending.value = pending.copy(at = Caret(id, end))
        if (pasted) session.newUndoStep()
        if (change.inserted.isNotEmpty()) applyShortcut(id, change.start + change.inserted.length)
        followSlash(id, caret)
        followSum(id, caret)
        return true
    }

    /** Opens, narrows or closes the "/" and "[[" menus for the text of [id] with the caret at [caret]. */
    private fun followSlash(id: BlockId, caret: Int) {
        val block = block(id)
        if (block == null || !block.kind.hasText || block.kind is BlockKind.Code) {
            _slash.value = null
            return
        }
        val text = block.text
        val at = caret.coerceIn(0, text.length)
        slashDismissed?.let { if (it.block == id && !text.startsWith(it.mark, it.start)) slashDismissed = null }
        fun dismissed(menu: SlashQuery) = slashDismissed?.let { it.block == id && it.start == menu.start && it.mark == menu.mark } == true
        val open = noteLinkQuery(id, text, at)?.takeUnless(::dismissed) ?: slashQuery(id, text, at)?.takeUnless(::dismissed)
        val now = _slash.value
        val same = open != null && now != null && now.block == id && now.start == open.start && now.mark == open.mark
        _slash.value = if (same) open.copy(enter = now.enter) else open
    }

    /** The "/" [at] follows, and what was typed after it. */
    private fun slashQuery(id: BlockId, text: String, at: Int): SlashQuery? {
        var start = at - 1
        while (start >= 0 && text[start] != '/' && !text[start].isWhitespace() && at - start <= SLASH_QUERY_MAX) start--
        val opens = start >= 0 && text[start] == '/' && (start == 0 || text[start - 1].isWhitespace())
        return if (opens) SlashQuery(id, start, text.substring(start + 1, at)) else null
    }

    /** Escape in the menu: it closes, and the "/" or "[[" stays as typed. */
    fun dismissSlash() {
        slashDismissed = _slash.value ?: return
        _slash.value = null
    }

    /** "Link to a note" in the "/" menu: a "[[" takes the place of the "/" and its query, and opens the notes to link to. */
    fun startNoteLink() {
        val open = _slash.value ?: return
        _slash.value = null
        if (readOnly || block(open.block) == null) return
        step {
            deleteText(open.block, open.start, open.end - open.start)
            insertText(open.block, open.start, NOTE_LINK_MARK)
        }
        val menu = SlashQuery(open.block, open.start, "", mark = NOTE_LINK_MARK)
        _focus.value = Caret(open.block, menu.end)
        _slash.value = menu
    }

    /** "Link to a note" in the format panel: a "[[" at the caret, or after the selected text, opens the notes to link to. */
    fun startNoteLinkAtCaret() {
        val at = _selection.value ?: return
        val block = block(at.block) ?: return
        if (readOnly || !block.kind.hasText || block.kind is BlockKind.Code) return
        val start = maxOf(at.start, at.end).coerceIn(0, block.text.length)
        slashDismissed = null
        step { insertText(at.block, start, NOTE_LINK_MARK) }
        val menu = SlashQuery(at.block, start, "", mark = NOTE_LINK_MARK)
        _focus.value = Caret(at.block, menu.end)
        _slash.value = menu
    }

    /**
     * Puts a link to [note], reading [title], in place of the "[[" and query of [open], in one undo step, with a space
     * after it at the end of the line. [open] may have closed meanwhile (the note was made first), so the "[[" is
     * looked for where it is now; nothing happens when it has gone.
     */
    fun applyNoteLink(open: SlashQuery, note: NoteId, title: String) {
        if (_slash.value?.let { it.block == open.block && it.start == open.start } == true) _slash.value = null
        if (readOnly) return
        val text = block(open.block)?.text ?: return
        val typed = open.mark + open.query
        val start = if (text.startsWith(typed, open.start)) open.start else text.indexOf(typed)
        val label = title.trim().replace(WHITESPACE, " ")
        if (start < 0 || label.isEmpty()) return
        val space = if (start + typed.length == text.length) " " else ""
        step {
            deleteText(open.block, start, typed.length)
            insertText(open.block, start, label + space)
            addStyle(open.block, start, start + label.length, TextStyle.Link(noteLinkUrl(note)))
        }
        _focus.value = Caret(open.block, start + label.length + space.length)
    }

    /** Offers the result of the sum the caret at [caret] in [id] has just closed with "=", if it is one. */
    private fun followSum(id: BlockId, caret: Int) {
        _sum.value = null
        if (!workOutSums || _slash.value != null) return
        val blocks = content.value.blocks
        val index = blocks.indexOfFirst { it.id == id }
        val block = blocks.getOrNull(index) ?: return
        val text = block.text
        if (text.getOrNull(caret - 1) != '=' || block.kind is BlockKind.Code || text.getOrNull(caret)?.isLetterOrDigit() == true) return
        if (block.stylesAt(caret - 1).any { it == TextStyle.Code || it is TextStyle.Link }) return
        val above = blocks.subList(0, index).filter { it.kind.hasText && it.kind !is BlockKind.Code }.map { it.text }
        val result = sumBefore(text.substring(0, caret), namedValues(above)) ?: return
        // As the "=" is spaced: "2 + 3 =" goes on with a space, "2+3=" without one.
        val space = if (text.getOrNull(caret - 2)?.isWhitespace() == true) " " else ""
        _sum.value = SumResult(id, caret, result, space + isolatedMinus(result, text))
    }

    /** Writes the offered result after its "=", in one undo step. */
    fun applySum() {
        val sum = _sum.value ?: return
        _sum.value = null
        if (readOnly || block(sum.block) == null) return
        step { insertText(sum.block, sum.at, sum.insert) }
        _focus.value = Caret(sum.block, sum.at + sum.insert.length)
    }

    /** Escape while a result is offered: it goes, and the line stays as typed. */
    fun dismissSum() {
        _sum.value = null
    }

    /**
     * Chooses [kind] in the "/" menu: the "/" and what was typed after it go, and the line becomes [kind], in one
     * change and one undo step. A divider, a drawing or a table goes in where the line is when it is left empty (the
     * empty line stays below for writing on) or after it otherwise; a drawing then opens on the canvas, and a table
     * takes the caret in its first cell.
     */
    fun applySlash(kind: BlockKind) {
        val open = _slash.value ?: return
        _slash.value = null
        if (readOnly) return
        val block = block(open.block) ?: return
        val length = (open.end - open.start).coerceAtMost(block.text.length - open.start)
        if (kind.hasText) {
            step {
                deleteText(block.id, open.start, length)
                if (block.kind != kind) setKind(block.id, kind)
            }
            _focus.value = Caret(block.id, open.start)
            return
        }
        val empty = block.text.length == length && block.kind == BlockKind.Paragraph
        val siblings = content.value.blocks.filter { it.parent == block.parent }
        val at = siblings.indexOfFirst { it.id == block.id }
        val inserted = step {
            deleteText(block.id, open.start, length)
            insertBlock(block.parent, if (empty) at else at + 1, kind)
        }
        if (kind is BlockKind.Table) {
            tables.enter(inserted)
            return
        }
        _focus.value = Caret(block.id, open.start)
        if (kind is BlockKind.Drawing) {
            openCanvas(inserted, fresh = true)
        }
    }

    /** Takes the "/" and its query out of the line (one undo step), for a choice the screen finishes, like a picture. */
    fun clearSlash() {
        val open = _slash.value ?: return
        _slash.value = null
        if (readOnly) return
        val block = block(open.block) ?: return
        val length = (open.end - open.start).coerceAtMost(block.text.length - open.start)
        step { deleteText(block.id, open.start, length) }
        _focus.value = Caret(block.id, open.start)
    }

    /** Backspace with the caret at the very start of [id]. */
    fun onBackspaceAtStart(id: BlockId) {
        if (readOnly) return
        val block = block(id) ?: return
        when {
            // First undo the block's kind, as Markdown editors do; a second Backspace merges.
            block.kind != BlockKind.Paragraph && block.kind.hasText -> {
                step { setKind(id, BlockKind.Paragraph) }
                _focus.value = Caret(id, 0)
            }
            block.depth > 0 -> outdent(id)
            tables.enterFromBelow(id) -> Unit
            else -> step { mergeIntoPrevious(id) }?.let { _focus.value = it }
        }
    }

    /** Tab: nest [id] under the block above it at the same level. */
    fun indent(id: BlockId) {
        if (readOnly) return
        val blocks = content.value.blocks
        val block = blocks.find { it.id == id } ?: return
        val siblings = blocks.filter { it.parent == block.parent }
        val index = siblings.indexOfFirst { it.id == id }
        if (index <= 0) return
        // A line of text takes others under it, and a picture beside it; a table has nowhere to show that it does.
        val newParent = siblings[index - 1].takeIf { it.kind.hasText || it.kind is BlockKind.Image } ?: return
        val children = blocks.count { it.parent == newParent.id }
        step(moved = id) { moveBlock(id, newParent.id, children) }
        _focus.value = Caret(id, caretFor(id))
    }

    /** Shift+Tab: move [id] out of its parent, just after it. */
    fun outdent(id: BlockId) {
        if (readOnly) return
        val blocks = content.value.blocks
        val block = blocks.find { it.id == id } ?: return
        val parent = blocks.find { it.id == block.parent } ?: return
        val index = blocks.filter { it.parent == parent.parent }.indexOfFirst { it.id == parent.id }
        step(moved = id) { moveBlock(id, parent.parent, index + 1) }
        _focus.value = Caret(id, 0)
    }

    /**
     * Ticks or unticks a to-do. With [toBottom] (the "checked items move to the bottom" setting) a ticked item
     * also moves to the end of its run of to-dos, and an unticked one back up to just after the last item still
     * open, in the same edit, so one undo puts both back.
     */
    fun setChecked(id: BlockId, checked: Boolean, toBottom: Boolean = false) = setChecked(listOf(id), checked, toBottom)

    /** Ticks or unticks several to-dos in one change and one undo step, as sliding over their boxes does. */
    fun setChecked(ids: List<BlockId>, checked: Boolean, toBottom: Boolean = false) {
        if (readOnly) return
        var blocks = content.value.blocks
        // From the top down, so those that go to the bottom keep their order.
        val chosen = blocks.filter { it.id in ids && it.kind is BlockKind.Todo }
        if (chosen.isEmpty()) return
        val now = clock()
        step {
            for (block in chosen) {
                val target = if (toBottom) blocks.tickedPlace(block, checked) else null
                tick(block.id, checked, now)
                if (target != null) moveBlock(block.id, block.parent, target)
                if (block === chosen.last()) break
                // The next one finds its place among the others as they are now.
                val (siblings, rest) = blocks.partition { it.parent == block.parent }
                val others = siblings.filter { it.id != block.id }
                val at = target ?: siblings.indexOfFirst { it.id == block.id }
                blocks = rest + others.take(at) + block.copy(kind = BlockKind.Todo(checked)) + others.drop(at)
            }
        }
    }

    /** Every date to-do [id] was ticked on, oldest first: a box ticked twice by mistake was done on one of them. */
    fun doneDates(id: BlockId): List<Long> = session.tickDates(id)

    /** Says when to-do [id] was done, or, with null, nothing about it. */
    fun setDoneDate(id: BlockId, at: Long?) {
        if (readOnly || (block(id)?.kind as? BlockKind.Todo)?.checked != true) return
        step { setDoneAt(id, at) }
    }

    fun setKind(id: BlockId, kind: BlockKind) {
        if (readOnly) return
        step { setKind(id, kind) }
    }

    /** Adds [style] to the range, or removes it when the whole range already has it. */
    fun toggleStyle(id: BlockId, start: Int, end: Int, style: TextStyle) {
        if (readOnly || start >= end) return
        val block = block(id) ?: return
        if (block.hasStyle(start, end, style)) {
            step { removeStyle(id, start, end, style) }
        } else {
            step { addStyle(id, start, end, style) }
        }
    }

    /**
     * The toolbar's checklist button: an empty last line becomes a checklist item, otherwise a new one is added
     * at the end of the note. Either way the caret goes into it.
     */
    fun addChecklistAtEnd() {
        if (readOnly) return
        val last = content.value.blocks.lastOrNull()
        if (last != null && last.kind.hasText && last.text.isEmpty() && last.parent == null) {
            if (last.kind !is BlockKind.Todo) step { setKind(last.id, BlockKind.Todo(false)) }
            _focus.value = Caret(last.id, 0)
            return
        }
        val index = content.value.blocks.count { it.parent == null }
        val id = step { insertBlock(null, index, BlockKind.Todo(false)) }
        _focus.value = Caret(id, 0)
    }

    /** A new empty paragraph after [id] (after the last block when null), with the caret in it. */
    fun addBlockAfter(id: BlockId?) {
        if (readOnly) return
        val blocks = content.value.blocks
        val anchor = id?.let { a -> blocks.find { it.id == a } } ?: blocks.lastOrNull()
        val parent = anchor?.parent
        val index = if (anchor == null) 0 else blocks.filter { it.parent == parent }.indexOfFirst { it.id == anchor.id } + 1
        val newId = step { insertBlock(parent, index, BlockKind.Paragraph) }
        _focus.value = Caret(newId, 0)
    }

    /** Deletes [id] alone: anything nested under it stays, one level up in its place. */
    fun delete(id: BlockId) {
        if (readOnly) return
        val block = block(id) ?: return
        step { deleteAlone(block) }
        if (content.value.blocks.isEmpty()) addBlockAfter(null)
    }

    /** Whether [duplicate] can copy [id]: what holds more than its text (a drawing, a table) it leaves alone. */
    fun canDuplicate(id: BlockId): Boolean = block(id)?.kind.let { it != null && it !is BlockKind.Drawing && it !is BlockKind.Table }

    /** Puts a copy of [id], with its styles and everything nested in it, just under it, as one undo step. */
    fun duplicate(id: BlockId): Boolean {
        if (readOnly || !canDuplicate(id)) return false
        val blocks = content.value.blocks
        val block = blocks.find { it.id == id } ?: return false
        fun NoteDocument.copy(from: Block, parent: BlockId?, index: Int): BlockId {
            // A copy counts on from what it copies, whatever number that was given.
            val kind = if (from.id == id && from.kind is BlockKind.Numbered) BlockKind.Numbered() else from.kind
            val made = insertBlock(parent, index, kind, from.text)
            var at = 0
            for (span in from.spans) {
                for (style in span.styles) addStyle(made, at, at + span.text.length, style)
                at += span.text.length
            }
            blocks.filter { it.parent == from.id && canDuplicate(it.id) }.forEachIndexed { i, child -> copy(child, made, i) }
            return made
        }
        val at = blocks.filter { it.parent == block.parent }.indexOfFirst { it.id == id }
        val made = step { copy(block, block.parent, at + 1) }
        if (block.kind.hasText) _focus.value = Caret(made, block.text.length)
        return true
    }

    /** Within a step: takes [block] out and leaves what was nested under it where it stood. */
    internal fun NoteDocument.deleteAlone(block: Block) {
        val blocks = content.value.blocks
        val index = blocks.filter { it.parent == block.parent }.indexOfFirst { it.id == block.id }
        blocks.filter { it.parent == block.id }.forEachIndexed { n, child -> moveBlock(child.id, block.parent, index + n) }
        deleteBlock(block.id)
    }

    /**
     * Pictures, stored already as [attachments], go after the block that has (or last had) the caret, or in place of it
     * when that line is empty, so the empty line stays below for writing on. Without a caret they go at the end. The
     * caret moves to the text line after them, which is made when there is none. One undo step takes them all back.
     */
    fun insertImages(attachments: List<String>) {
        insertAfterCaret(attachments.map { BlockKind.Image(it) })
    }

    fun insertImage(attachment: String) = insertImages(listOf(attachment))

    /** A finished recording, stored already, where the caret is. */
    fun insertRecording(kind: BlockKind.Audio) {
        insertAfterCaret(listOf(kind))
    }

    /** A place called [name], where the caret is. */
    fun insertPlace(kind: BlockKind.Place, name: String) {
        insertAfterCaret(listOf(kind), name.replace('\n', ' '))
    }

    /** Moves the place [id] to where [kind] says; it takes [name] with it unless that is blank. One undo step. */
    fun changePlace(id: BlockId, kind: BlockKind.Place, name: String) {
        val block = block(id)?.takeIf { it.kind is BlockKind.Place } ?: return
        if (readOnly) return
        step {
            setKind(id, kind)
            if (name.isNotBlank() && name != block.text) {
                deleteText(id, 0, block.text.length)
                insertText(id, 0, name.replace('\n', ' '))
            }
        }
    }

    /** Gives the place [id] the [map] it was added without, unless it has moved from [at] meanwhile. */
    fun keepMap(id: BlockId, at: BlockKind.Place, map: String) {
        val now = block(id)?.kind
        if (readOnly || now != at || at.map.isNotEmpty()) return
        edit { setKind(id, at.copy(map = map)) }
    }

    /** Makes [text] the caption of a picture, or the name of a place or a recording. Typing it undoes like any text. */
    fun rename(id: BlockId, text: String) {
        val block = block(id)?.takeIf { it.kind.isNamed } ?: return
        if (readOnly || block.text == text) return
        val change = diff(block.text, text, text.length)
        editText(id) {
            if (change.removed > 0) deleteText(id, change.start, change.removed)
            if (change.inserted.isNotEmpty()) insertText(id, change.start, change.inserted)
        }
    }

    /** A divider where [insertImage] would put a picture. */
    fun insertDivider() {
        insertAfterCaret(BlockKind.Divider)
    }

    /** An empty drawing where [insertImage] would put a picture, opened on the canvas. */
    fun insertDrawing() {
        val id = insertAfterCaret(BlockKind.Drawing()) ?: return
        openCanvas(id, fresh = true)
    }

    /** A blank table where [insertImage] would put a picture, with the caret in its first header cell. */
    fun insertTable() {
        val id = insertAfterCaret(BlockKind.Table()) ?: return
        _focus.value = null
        tables.enter(id)
    }

    private fun openCanvas(id: BlockId, fresh: Boolean) {
        freshDrawing = if (fresh) id else null
        _canvasHistory.value = CanvasHistory()
        _drawing.value = id
    }

    /** Opens drawing [id] on the canvas. A note only being read can't be drawn on. */
    fun openDrawing(id: BlockId) {
        if (readOnly || block(id)?.kind !is BlockKind.Drawing) return
        openCanvas(id, fresh = false)
    }

    /** Undoes the last thing done on the open canvas; the steps before it opened are out of its reach. */
    fun undoDrawing(): Boolean {
        val history = _canvasHistory.value
        if (!history.canUndo || !undo()) return false
        _canvasHistory.value = CanvasHistory(history.done - 1, history.undone + 1)
        return true
    }

    /** Applies again what [undoDrawing] reverted. */
    fun redoDrawing(): Boolean {
        val history = _canvasHistory.value
        if (!history.canRedo || !redo()) return false
        _canvasHistory.value = CanvasHistory(history.done + 1, history.undone - 1)
        return true
    }

    /**
     * Closes the canvas. A drawing just added and left empty, or emptied again by undoing every stroke, is taken back
     * out, as if it had never been added.
     */
    fun closeDrawing() {
        val id = _drawing.value ?: return
        _drawing.value = null
        val fresh = freshDrawing == id
        freshDrawing = null
        val kind = block(id)?.kind as? BlockKind.Drawing ?: return
        if (fresh && kind.strokes.isEmpty() && !_canvasHistory.value.canUndo && !readOnly) undo()
    }

    /** [change] on drawing [id]'s ink: one change, one step the canvas can undo. */
    private fun <R> ink(id: BlockId, change: NoteDocument.() -> R): R {
        val result = editText(id, change)
        _canvasHistory.value = CanvasHistory(done = _canvasHistory.value.done + 1)
        return result
    }

    /** Adds [stroke] to drawing [id]: one change and one undo step. Returns the stroke's id, or null when refused. */
    fun addStroke(id: BlockId, stroke: Stroke): String? {
        if (readOnly || block(id)?.kind !is BlockKind.Drawing) return null
        return ink(id) { addStroke(id, stroke) }
    }

    /** Erases the [strokes] of drawing [id], all in one change. */
    fun eraseStrokes(id: BlockId, strokes: Collection<String>) {
        if (readOnly || strokes.isEmpty() || block(id)?.kind !is BlockKind.Drawing) return
        ink(id) { eraseStrokes(id, strokes) }
    }

    /** Changes drawing [id]'s strokes, all in one step: see [NoteDocument.changeStrokes]. Returns the ids of [put]. */
    fun changeStrokes(id: BlockId, gone: Collection<String>, put: List<Stroke>): List<String> {
        if (readOnly || gone.isEmpty() && put.isEmpty() || block(id)?.kind !is BlockKind.Drawing) return emptyList()
        return ink(id) { changeStrokes(id, gone, put) }
    }

    /** Erases the whole drawing [id] in one undoable change. */
    fun clearDrawing(id: BlockId) {
        if (readOnly || block(id)?.kind !is BlockKind.Drawing) return
        ink(id) { clearDrawing(id) }
    }

    /** Writes [stroke] over block [id]: one change and one undo step. Returns the stroke's id, or null when refused. */
    fun addInk(id: BlockId, stroke: Stroke): String? {
        if (readOnly || block(id) == null) return null
        return editText(id) { addInk(id, stroke) }
    }

    /** Erases strokes over any of the note's blocks, all in one change. */
    fun eraseInk(ink: List<InkOnBlock>) {
        if (!readOnly && ink.isNotEmpty()) edit { eraseInk(ink) }
    }

    /** Erases everything written over the note, in one undoable change. */
    fun clearInk() {
        if (!readOnly) edit { clearInk() }
    }

    /** Changes how the note looks, its day, its lock or its reminder. Like a pin, undo leaves these alone. */
    fun changeDetails(change: (NoteDetails) -> NoteDetails) {
        if (!readOnly) session.edit { setDetails(change(details)) }
    }

    /**
     * Moves [id], with everything nested in it, to just before [before] as its sibling, or to the end of the note
     * when [before] is null: what dropping a dragged block does. One change and one undo step. A block can't go
     * inside itself, so a drop onto its own children does nothing. With a [kind] it becomes that too. [under] a block it goes last
     * of what is nested there: beside a picture. Returns whether anything changed.
     */
    fun moveBlockBefore(id: BlockId, before: BlockId?, kind: BlockKind? = null, under: BlockId? = null): Boolean {
        if (readOnly) return false
        val blocks = content.value.blocks
        val block = blocks.find { it.id == id } ?: return false
        val changes = kind != null && kind != block.kind
        if (id == before) {
            if (changes) step { setKind(id, kind) }
            return changes
        }
        val (parent, index) = if (under != null) {
            if (under == id || isInside(blocks, under, id)) return false
            under to blocks.count { it.parent == under && it.id != id }
        } else if (before == null) {
            null to blocks.count { it.parent == null && it.id != id }
        } else {
            val anchor = blocks.find { it.id == before } ?: return false
            if (isInside(blocks, anchor.id, id)) return false
            anchor.parent to blocks.filter { it.parent == anchor.parent && it.id != id }.indexOfFirst { it.id == anchor.id }
        }
        val now = blocks.filter { it.parent == block.parent }.indexOfFirst { it.id == id }
        if (parent == block.parent && index == now) {
            if (changes) step { setKind(id, kind) }
            return changes
        }
        step(moved = id) {
            moveBlock(id, parent, index)
            if (changes) setKind(id, kind)
        }
        return true
    }

    /** Makes the picture [id] [width] hundredths of the page wide, 0 for as its shape asks, and puts it on [side]. One undo step. */
    fun placePicture(id: BlockId, width: Int, side: PictureSide) {
        val kind = block(id)?.kind as? BlockKind.Image ?: return
        val placed = kind.copy(width = if (width == 0) 0 else width.coerceIn(BlockKind.Image.WIDTHS), side = side)
        if (placed != kind) setKind(id, placed)
    }

    /** Lays the pictures [ids], which stand together, out as [layout]. Each of them says so, whichever comes to be the first. */
    fun layOutPictures(ids: List<BlockId>, layout: PictureLayout) {
        if (readOnly) return
        val change = ids.mapNotNull { id -> (block(id)?.kind as? BlockKind.Image)?.takeIf { it.layout != layout }?.let { id to it.copy(layout = layout) } }
        if (change.isNotEmpty()) step { for ((id, kind) in change) setKind(id, kind) }
    }

    /** How the caption of the picture [id] looks and where it stands. */
    fun styleCaption(id: BlockId, style: CaptionStyle) {
        val kind = block(id)?.kind as? BlockKind.Image ?: return
        if (kind.caption != style) setKind(id, kind.copy(caption = style))
    }

    /**
     * Gives the picture [id] what was made of it, in one step: [attachment] is the new picture, or null when only what is drawn
     * on it changed, and [ink] what is left and new of the strokes [known], its y counted from the picture's top. The picture as it
     * first came is remembered.
     */
    internal fun editPicture(id: BlockId, attachment: String?, ink: List<Stroke>, known: Set<String>, cut: PictureCut? = null) {
        val block = block(id) ?: return
        val kind = block.kind as? BlockKind.Image ?: return
        if (readOnly) return
        val put = ink.map { s -> s.mapped { it + Offset(0f, INK_ABOVE_PICTURE) }.let { if (it.id.startsWith(PictureEditing.NEW)) it.copy(id = "") else it } }
        val were = block.ink.filter { it.id in known }.associateBy { it.id }
        val left = put.mapTo(HashSet()) { it.id }
        val gone = were.keys.filter { it !in left }
        // Those that stay in their old order only change; put behind or before each other, all are laid down again.
        val sameOrder = put.map { it.id }.filter { it in were } == were.keys.filter { it in left } && put.dropWhile { it.id in were }.none { it.id in were }
        val changed = if (sameOrder) put.filter { were[it.id] != it } else put
        if (attachment == null && gone.isEmpty() && changed.isEmpty()) return
        val new = if (attachment == null || attachment == kind.attachment) kind else kind.copy(
            attachment = attachment,
            original = kind.original.ifEmpty { kind.attachment },
            // Back to the picture as it first came, through every time it was cut since.
            cut = cut?.let { now -> PictureCut.decode(kind.cut)?.let { now.copy(way = now.way.then(it.way)) } ?: now }?.encode() ?: kind.cut,
        )
        step { changeWithInk(id, new, if (sameOrder) gone else were.keys, changed) }
    }

    /** Brings back the picture [id] as it first came. What is drawn on it stays on what it was drawn on. */
    fun restorePicture(id: BlockId) {
        val block = block(id) ?: return
        val kind = block.kind as? BlockKind.Image ?: return
        if (readOnly || kind.original.isEmpty()) return
        val cut = PictureCut.decode(kind.cut)
        val onIt = if (cut == null) emptyList() else block.ink.filter { s -> trimmed(listOf(s.mapped { it - Offset(0f, INK_ABOVE_PICTURE) }), cut.tall).isNotEmpty() }
        val back = cut?.way?.carry(onIt.map { s -> s.mapped { it - Offset(0f, INK_ABOVE_PICTURE) } }).orEmpty().map { s -> s.mapped { it + Offset(0f, INK_ABOVE_PICTURE) } }
        step { changeWithInk(id, kind.copy(attachment = kind.original, original = "", cut = ""), emptyList(), back) }
    }

    /** Goes on writing next to the picture [id]. The first line there moves it to [side], which gives the words the room; it stays put for those after. */
    fun writeBeside(id: BlockId, side: PictureSide) {
        val kind = block(id)?.kind as? BlockKind.Image ?: return
        if (readOnly) return
        val beside = content.value.blocks.filter { it.parent == id }
        val last = beside.lastOrNull()?.takeIf { it.kind == BlockKind.Paragraph && it.text.isEmpty() }
        val line = step {
            if (beside.isEmpty() && kind.side != side) setKind(id, kind.copy(side = side))
            last?.id ?: insertBlock(id, beside.size, BlockKind.Paragraph)
        }
        _focus.value = Caret(line, 0)
    }

    /**
     * Moves [ids] with what is nested in them to just before [before] (to the end of the note when null), keeping their
     * order: several lines and pictures selected together. One undo step. Returns whether anything changed.
     */
    fun moveBlocks(ids: Collection<BlockId>, before: BlockId?): Boolean {
        val blocks = content.value.blocks
        val anchor = blocks.find { it.id == before }
        if (before != null && anchor == null) return false
        return place(ids, anchor?.parent, before)
    }

    /** Moves what is selected, or the line with the caret, past its neighbour: a line at a time however many they are. */
    fun moveChosen(up: Boolean): Boolean {
        val chosen = range.lines()?.blocks.orEmpty()
        if (chosen.size < 2) return (chosen.singleOrNull()?.id ?: _selection.value?.block)?.let { if (up) moveUp(it) else moveDown(it) } == true
        val blocks = content.value.blocks
        val roots = roots(blocks, chosen.map { it.id })
        val end = blocks.first { it.id == if (up) roots.first() else roots.last() }
        val around = blocks.filter { it.parent == end.parent && (it.id !in roots || it.id == end.id) }.map { it.id }
        val at = around.indexOf(end.id)
        val parent = blocks.find { it.id == end.parent }
        return when {
            up && at > 0 -> place(roots, end.parent, around[at - 1])
            up -> parent != null && place(roots, parent.parent, parent.id)
            at < around.lastIndex -> place(roots, end.parent, around.getOrNull(at + 2))
            else -> parent != null && place(roots, parent.parent, blocks.filter { it.parent == parent.parent }.map { it.id }.let { it.getOrNull(it.indexOf(parent.id) + 1) })
        }
    }

    /** The ones of [ids] that aren't inside another of them, in the note's order. */
    private fun roots(blocks: List<Block>, ids: Collection<BlockId>): List<BlockId> {
        val all = ids.toSet()
        return blocks.filter { b -> b.id in all && all.none { it != b.id && isInside(blocks, b.id, it) } }.map { it.id }
    }

    /** Puts [ids] under [parent], before the child [before] of it or last. */
    private fun place(ids: Collection<BlockId>, parent: BlockId?, before: BlockId?): Boolean {
        if (readOnly) return false
        val blocks = content.value.blocks
        val roots = roots(blocks, ids)
        if (roots.isEmpty() || roots.any { root -> listOfNotNull(parent, before).any { isInside(blocks, it, root) } }) return false
        val there = blocks.filter { it.parent == parent }.mapTo(ArrayList()) { it.id }
        val was = there.toList()
        val moves = roots.map { root ->
            there.remove(root)
            val at = there.indexOf(before).let { if (it < 0) there.size else it }
            there.add(at, root)
            root to at
        }
        if (there == was) return false
        step { for ((root, at) in moves) moveBlock(root, parent, at) }
        return true
    }

    /** Moves [id] above the block before it at its level, or out of its parent to just above it. */
    fun moveUp(id: BlockId): Boolean {
        if (readOnly) return false
        val blocks = content.value.blocks
        val block = blocks.find { it.id == id } ?: return false
        val at = blocks.filter { it.parent == block.parent }.indexOfFirst { it.id == id }
        val parent = blocks.find { it.id == block.parent }
        when {
            at > 0 -> step(moved = id) { moveBlock(id, block.parent, at - 1) }
            parent != null -> {
                val index = blocks.filter { it.parent == parent.parent }.indexOfFirst { it.id == parent.id }
                step(moved = id) { moveBlock(id, parent.parent, index) }
            }
            else -> return false
        }
        return true
    }

    /** Moves [id] below the block after it at its level, or out of its parent to just below it. */
    fun moveDown(id: BlockId): Boolean {
        if (readOnly) return false
        val blocks = content.value.blocks
        val block = blocks.find { it.id == id } ?: return false
        val siblings = blocks.filter { it.parent == block.parent }
        val at = siblings.indexOfFirst { it.id == id }
        val parent = blocks.find { it.id == block.parent }
        when {
            at < siblings.lastIndex -> step(moved = id) { moveBlock(id, block.parent, at + 1) }
            parent != null -> {
                val index = blocks.filter { it.parent == parent.parent }.indexOfFirst { it.id == parent.id }
                step(moved = id) { moveBlock(id, parent.parent, index + 1) }
            }
            else -> return false
        }
        return true
    }

    /**
     * Text or Markdown dropped into the note: its blocks go after the block with the caret (or that last had it), or
     * at the end, in one change and one undo step. The caret goes to the end of what came in. As with an import, a
     * leading `# Title` names a note that has no title yet.
     */
    fun insertMarkdown(markdown: String) {
        if (readOnly || markdown.isBlank()) return
        val anchor = (_selection.value?.block ?: lastFocused)?.let { block(it) }
        val last = step {
            val before = blocks().count { it.parent == null }
            appendMarkdown(markdown)
            val added = blocks().filter { it.parent == null }.drop(before)
            if (anchor != null && added.isNotEmpty()) {
                val parent = anchor.parent
                var index = blocks().filter { it.parent == parent }.indexOfFirst { it.id == anchor.id } + 1
                for (b in added) moveBlock(b.id, parent, index++)
            }
            added.lastOrNull()?.id
        }
        val end = last?.let { block(it) }
        if (end != null && end.kind.hasText) _focus.value = Caret(end.id, end.text.length)
    }

    private fun insertAfterCaret(kind: BlockKind): BlockId? = insertAfterCaret(listOf(kind))

    private fun insertAfterCaret(kinds: List<BlockKind>, name: String = ""): BlockId? {
        if (readOnly) return null
        val blocks = content.value.blocks
        val anchor = (_selection.value?.block ?: lastFocused)?.let { block(it) } ?: blocks.lastOrNull()
        val parent = anchor?.parent
        val siblings = blocks.filter { it.parent == parent }
        val at = anchor?.let { a -> siblings.indexOfFirst { it.id == a.id } } ?: -1
        val emptyLine = anchor != null && anchor.kind == BlockKind.Paragraph && anchor.text.isEmpty() &&
            blocks.none { it.parent == anchor.id }
        var inserted: BlockId? = null
        val caret = step {
            val from = if (emptyLine) at else at + 1
            kinds.forEachIndexed { i, kind -> insertBlock(parent, from + i, kind, name).let { if (i == 0) inserted = it } }
            if (emptyLine) {
                anchor.id
            } else {
                val next = siblings.getOrNull(at + 1)
                if (next != null && next.kind.hasText && next.text.isEmpty()) next.id else insertBlock(parent, from + kinds.size, BlockKind.Paragraph)
            }
        }
        _focus.value = Caret(caret, 0)
        return inserted
    }

    private fun onLineBreaks(block: Block, change: TextEdit) {
        val lines = change.inserted.split('\n')
        // Enter in an empty list item ends the list instead of adding another item.
        if (change.inserted == "\n" && block.text.isEmpty() && block.kind.continues) {
            step { setKind(block.id, BlockKind.Paragraph) }
            _focus.value = Caret(block.id, 0)
            return
        }
        // Beside a picture an empty last line is the way out from there, to under it.
        if (change.inserted == "\n" && block.text.isEmpty() && block(block.parent ?: BlockId(""))?.kind is BlockKind.Image) {
            val beside = content.value.blocks.filter { it.parent == block.parent }
            if (beside.size > 1 && beside.last().id == block.id) return outdent(block.id)
        }
        if (change.inserted == "\n" && change.removed == 0) {
            session.newUndoStep()
            _focus.value = session.split(block.id, change.start)
            _undoFloor.value = false
            session.newUndoStep()
            return
        }
        val caret = step {
            if (change.removed > 0) deleteText(block.id, change.start, change.removed)
            var at = Caret(block.id, change.start)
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

    /** Gives the numbered line [id] the number [number]; the lines under it count on from there. One undo step. */
    fun setNumber(id: BlockId, number: Int) {
        val block = block(id) ?: return
        if (readOnly || block.kind !is BlockKind.Numbered || number !in 0..BlockKind.Numbered.MAX) return
        val kind = numbering(content.value.blocks, id, number)
        if (kind != block.kind) step { setKind(id, kind) }
    }

    private fun applyShortcut(id: BlockId, caret: Int) {
        val block = block(id) ?: return
        val text = block.text
        // "7. " numbers a line, and gives one that is numbered already that number instead.
        val typed = typedNumber(text, caret)
        if (typed != null && (block.kind == BlockKind.Paragraph || block.kind is BlockKind.Numbered)) {
            val kind = numbering(content.value.blocks, id, typed.number)
            step {
                deleteText(id, 0, typed.length)
                if (kind != block.kind) setKind(id, kind)
            }
            _focus.value = Caret(id, 0)
            return
        }
        if (block.kind != BlockKind.Paragraph) return
        if (text == DIVIDER) {
            step { deleteText(id, 0, text.length); setKind(id, BlockKind.Divider) }
            addBlockAfter(id)
            return
        }
        val shortcut = SHORTCUTS.firstOrNull { (prefix, _) -> caret == prefix.length && text.startsWith(prefix) }
            ?: return
        // Only right after typing the space, so deleting back to "# x" doesn't turn a line into a heading.
        if (text[caret - 1] != ' ') return
        step {
            deleteText(id, 0, shortcut.first.length)
            setKind(id, shortcut.second)
        }
        _focus.value = Caret(id, 0)
    }


    /** Every change goes through here, so the undo floor lifts once something real has changed. */
    private fun <R> edit(change: NoteDocument.() -> R): R {
        val result = session.edit(change)
        _undoFloor.value = false
        return result
    }

    /** [edit] for typing in [id]: only that block's text and styles change, so only it is read back. */
    internal fun <R> editText(id: BlockId, change: NoteDocument.() -> R): R {
        val result = session.editText(id, change)
        _undoFloor.value = false
        return result
    }

    /** [change] as an undo step of its own: Enter, a paste, a style or a kind. [moved] is the line it moves, if it does. */
    internal fun <R> step(moved: BlockId? = null, change: NoteDocument.() -> R): R {
        session.newUndoStep()
        val before = content.value.blocks
        val result = edit { counting(before, moved, change) }
        session.newUndoStep()
        return result
    }

    private fun caretFor(id: BlockId) = block(id)?.text?.length ?: 0

    /** Whether [id] is [ancestor] or nested somewhere inside it. */
    private fun isInside(blocks: List<Block>, id: BlockId, ancestor: BlockId): Boolean {
        val parents = blocks.associate { it.id to it.parent }
        var at: BlockId? = id
        while (at != null) {
            if (at == ancestor) return true
            at = parents[at]
        }
        return false
    }

    internal fun block(id: BlockId): Block? = content.value.blocks.find { it.id == id }

    internal companion object {
        const val DIVIDER = "---"

        /** Text arriving in one change longer than this is a paste (or dictation), and undoes on its own. */
        const val PASTE_LENGTH = 8

        /** Typed at the start of a paragraph, followed by a space. Longest first. */
        val SHORTCUTS: List<Pair<String, BlockKind>> = listOf(
            "[ ] " to BlockKind.Todo(false),
            "[x] " to BlockKind.Todo(true),
            "### " to BlockKind.Heading(3),
            "``` " to BlockKind.Code(),
            "## " to BlockKind.Heading(2),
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
    get() = this == BlockKind.Bullet || this is BlockKind.Numbered || this is BlockKind.Todo || this == BlockKind.Quote

/** Inline styles that typing right after styled text continues (the engine's expand-after styles). */
private val CONTINUING = setOf(TextStyle.Bold, TextStyle.Italic, TextStyle.Underline, TextStyle.Strikethrough, TextStyle.Highlight)

/**
 * The styles text typed at [offset] in [block] gets: those of the letter before it that continue, changed by
 * [pending] when it was set at that caret.
 */
internal fun typingStyles(block: Block, offset: Int, pending: PendingStyles?): Set<TextStyle> {
    var inherited: Set<TextStyle> = emptySet()
    if (offset > 0) {
        var at = 0
        for (span in block.spans) {
            val end = at + span.text.length
            if (offset in (at + 1)..end) {
                inherited = span.styles intersect CONTINUING
                break
            }
            at = end
        }
    }
    val here = pending?.takeIf { it.at == Caret(block.id, offset) } ?: return inherited
    return inherited - here.off + here.on
}

/** Styles to turn [on] and [off] for the text typed next at [at]. */
data class PendingStyles(val at: Caret, val on: Set<TextStyle> = emptySet(), val off: Set<TextStyle> = emptySet())

private fun Block.hasStyle(start: Int, end: Int, style: TextStyle): Boolean {
    var at = 0
    for (span in spans) {
        val spanEnd = at + span.text.length
        if (spanEnd > start && at < end && style !in span.styles) return false
        at = spanEnd
    }
    return true
}

internal fun String.hasLoneSurrogate(): Boolean {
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

/**
 * The menu open at the caret: in [block], its [mark] ("/", or "[[" for a link to a note) at [start] and the [query]
 * typed after it. [enter] counts Enter presses that reached the note as text (a soft keyboard's), for the menu to
 * choose with.
 */
data class SlashQuery(val block: BlockId, val start: Int, val query: String, val enter: Int = 0, val mark: String = "/") {
    /** Where the query ends, which is as far as the caret can go with the menu open. */
    val end: Int get() = start + mark.length + query.length
}

/** How far after a "/" the menu keeps following what is typed. */
private const val SLASH_QUERY_MAX = 24
