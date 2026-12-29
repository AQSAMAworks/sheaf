// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.engine

import app.sheaf.core.model.InkOnBlock
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.PlacedLink
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.Stroke
import app.sheaf.core.model.TextStyle

/**
 * One open note, backed by the Rust core. Each call that changes the note is one change in its history and
 * one unit of sync. Text offsets count UTF-16 units, like [String.length].
 *
 * Calls fail with [EngineException] on bad input (an unknown block, an offset past the end or inside an
 * emoji); the note is unchanged when they do.
 *
 * A note opened for editing keeps an undo history of this session's own edits. Changes merged in from other
 * copies are never undone, edits close together in time undo as one step, and pins and folders are not part
 * of it.
 */
interface NoteDocument : AutoCloseable {
    val title: String

    fun setTitle(title: String)

    /** Whether the note is pinned to the top of the library. */
    val pinned: Boolean

    fun setPinned(pinned: Boolean)

    /** The folder holding the note, or null. */
    val folder: FolderId?

    fun setFolder(folder: FolderId?)

    /** The note's look, date, lock and reminder. */
    val details: NoteDetails

    /** Writes what differs from the note's details. Like a pin, not undoable. */
    fun setDetails(details: NoteDetails)

    /** Whether [undo] has a step to revert. */
    val canUndo: Boolean

    /** Whether [redo] has a step to apply again. */
    val canRedo: Boolean

    /** Reverts this session's latest undo step. Returns false when there was nothing to undo. */
    fun undo(): Boolean

    /** Applies again what the last [undo] reverted. Returns false when there was nothing to redo. */
    fun redo(): Boolean

    /** Makes the next edit an undo step of its own, even if it follows quickly (after Enter or a paste, say). */
    fun newUndoStep()

    /** Hashtags written in the title and text (not in code), each once, as first written, without the `#`. */
    fun tags(): List<String>

    /** Every block in reading order. Asking again costs what changed since, and a block that didn't is the same instance. */
    fun blocks(): List<Block>

    fun block(id: BlockId): Block

    fun insertBlock(parent: BlockId?, index: Int, kind: BlockKind, text: String = ""): BlockId

    /** Deletes the block and everything nested in it. */
    fun deleteBlock(id: BlockId)

    /** Moves the block, with its children, under [parent] at [index]. */
    fun moveBlock(id: BlockId, parent: BlockId?, index: Int)

    fun setKind(id: BlockId, kind: BlockKind)

    /**
     * Ticks or unticks to-do [id] at [now] and gives it its date. A box put right within ten minutes of being touched keeps
     * the date it had, and one done again later gets the new one; see `todo.rs`.
     */
    fun tick(id: BlockId, checked: Boolean, now: Long)

    /** Gives the ticked to-do [id] the date [at] instead of its own, or none. */
    fun setDoneAt(id: BlockId, at: Long?)

    /** Every date to-do [id] was ticked on that is still known, oldest first. */
    fun tickDates(id: BlockId): List<Long>

    /**
     * Adds [stroke] on top of drawing [id] and returns its id (a new one when the stroke's is empty). Each stroke is
     * an undo step of its own.
     */
    fun addStroke(id: BlockId, stroke: Stroke): String

    /** Erases the strokes of drawing [id] with these [strokes] ids, in one change; returns how many it held. */
    fun eraseStrokes(id: BlockId, strokes: Collection<String>): Int

    /**
     * Changes drawing [id] in one undo step: [gone] go, and each of [put] takes the place of the stroke with its id, or lies
     * on top of all when there is none or it is among [gone]. Returns the ids of [put].
     */
    fun changeStrokes(id: BlockId, gone: Collection<String>, put: List<Stroke>): List<String>

    /** [changeStrokes] for the ink over block [id]. */
    fun changeInk(id: BlockId, gone: Collection<String>, put: List<Stroke>): List<String>

    /** [setKind] and [changeInk] in one undo step. */
    fun changeWithInk(id: BlockId, kind: BlockKind, gone: Collection<String>, put: List<Stroke>): List<String>

    /** Erases every stroke of drawing [id], in one undoable change. */
    fun clearDrawing(id: BlockId)

    /** Adds [stroke] over block [id], of any kind, and returns its id. An undo step of its own. */
    fun addInk(id: BlockId, stroke: Stroke): String

    /** Erases strokes over any number of blocks in one undo step; returns how many there were. */
    fun eraseInk(ink: List<InkOnBlock>): Int

    /** Erases all the ink over the note's blocks, in one undoable change. */
    fun clearInk()

    /**
     * Makes the cell of table [id] at [row] and [column] (their ids) hold [text], with the smallest edit. Typing in a
     * cell undoes like typing in a block.
     */
    fun setTableCell(id: BlockId, row: String, column: String, text: String)

    /**
     * Puts [values], rows of cells, into table [id] from the cell at [row] and [column] on, over what is there, adding
     * the rows and columns they need, in one undo step. Fails with nothing changed when the table would grow too big.
     */
    fun fillTable(id: BlockId, row: String, column: String, values: List<List<String>>)

    /**
     * Adds a blank row to table [id] at [index] and returns its id. This and the other changes to a table's rows and
     * columns are each one undo step. A table keeps 1 to [BlockKind.Table.MAX_ROWS] rows and
     * [BlockKind.Table.MAX_COLUMNS] columns; an edit past that fails.
     */
    fun insertTableRow(id: BlockId, index: Int): String

    fun deleteTableRow(id: BlockId, row: String)

    /** Moves [row] with its cells so it ends up at [index]. */
    fun moveTableRow(id: BlockId, row: String, index: Int)

    fun insertTableColumn(id: BlockId, index: Int): String

    fun deleteTableColumn(id: BlockId, column: String)

    /** Moves [column] with its cells so it ends up at [index]. */
    fun moveTableColumn(id: BlockId, column: String, index: Int)

    fun insertText(id: BlockId, offset: Int, text: String)

    fun deleteText(id: BlockId, offset: Int, length: Int)

    fun addStyle(id: BlockId, start: Int, end: Int, style: TextStyle)

    fun removeStyle(id: BlockId, start: Int, end: Int, style: TextStyle)

    /**
     * Links this note to [target], called [title]: on the first words here that say it and aren't linked yet, or else on
     * a line of its own at the end. One undo step. Null where it links there already.
     */
    fun linkNote(target: NoteId, title: String): PlacedLink?

    /** Takes back what [linkNote] placed. False when something was written over it since, and it stays. */
    fun unlinkNote(target: NoteId, placed: PlacedLink): Boolean

    /** Enter at [offset]. */
    fun splitBlock(id: BlockId, offset: Int): Caret

    /** Backspace at the start of [id]; `null` when it is the first block. */
    fun mergeIntoPrevious(id: BlockId): Caret?

    /** Title and text, one block per line, for search. */
    fun plainText(): String

    /** The note as Markdown: `# Title`, then its blocks, with task lists, `==highlight==` and `> [!NOTE]` callouts. */
    fun toMarkdown(): String

    /** [toMarkdown] for reading in another app: it doesn't say when each to-do was done. */
    fun toSharedMarkdown(): String

    /** Appends blocks written in Markdown. A leading `# Title` becomes the title when the note has none. */
    fun appendMarkdown(markdown: String)

    /** The whole note, history included. */
    fun exportSnapshot(): ByteArray

    /** Changes made after [since], a value from [version]; empty means all of them. */
    fun exportUpdates(since: ByteArray = ByteArray(0)): ByteArray

    /** An opaque marker of which changes this copy has. */
    fun version(): ByteArray

    /** Merges changes from another copy. Changes it already has are ignored. */
    fun import(bytes: ByteArray)
}

/** Opens notes and stores. */
interface NoteEngine {
    /** A note that lives only in memory until it is exported. */
    fun newNote(): NoteDocument

    fun open(snapshot: ByteArray, updates: List<ByteArray> = emptyList()): NoteDocument

    /** Opens (or creates) the note store in [directory]. */
    fun openStore(directory: String): NoteStore

    /** The 32-byte key [password] gives with [salt] by Argon2id, or null when a device shouldn't pay those costs. */
    fun passwordKey(password: String, salt: ByteArray, memoryKib: Int, rounds: Int): ByteArray?

    /** Breaks inside the core on purpose, to try how that is caught and reported. Always throws an [EngineException]. */
    fun breakOnPurpose()
}

/**
 * @property fault where the core itself broke (`crates/sheaf-core/src/doc.rs:120`), when it did; null for a request that
 * it refused. Safe to report: it says nothing of what a note holds.
 */
class EngineException(message: String, cause: Throwable? = null, val fault: String? = null) : RuntimeException(message, cause)

/** The engine for this platform. */
expect fun noteEngine(): NoteEngine
