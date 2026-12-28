// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.jvm.JvmInline

/** A block's id. Stable across edits, moves and devices. */
@JvmInline
value class BlockId(val value: String) {
    override fun toString(): String = value
}

/** What a block is. A block's text lives in [Block.spans]; these are the kind's own properties. */
sealed interface BlockKind {
    data object Paragraph : BlockKind

    /** [level] is 1, 2 or 3. */
    data class Heading(val level: Int) : BlockKind {
        init {
            require(level in 1..3) { "heading level must be 1, 2 or 3, was $level" }
        }
    }

    data object Bullet : BlockKind

    /**
     * An item of a numbered list. It counts on from the numbered item right before it, or begins at 1. [start] gives it a
     * number of its own instead; the items after it then count on from that. With [goesOn] it counts on from the last
     * numbered item above it at its level, whatever stands between them.
     */
    data class Numbered(val start: Int? = null, val goesOn: Boolean = false) : BlockKind {
        companion object {
            /** The highest number a list can be given. */
            const val MAX = 999_999_999
        }
    }

    /** [doneAt] is when it was ticked, in milliseconds, or null while it is open or where that isn't known. */
    data class Todo(val checked: Boolean, val doneAt: Long? = null) : BlockKind

    data object Quote : BlockKind

    data class Code(val language: String = "") : BlockKind

    data object Toggle : BlockKind

    data object Callout : BlockKind

    data object Divider : BlockKind

    /**
     * A picture. [attachment] is the content hash of the file in the attachment store, and the block's text its caption.
     * [width] is how much of the note's width it takes, in hundredths, or 0 to leave that to the note; [side] is where it
     * stands when it takes less. [layout] is how it lies with the pictures right after it (the first of them decides for
     * all), and [caption] how its caption is written. What is nested in a picture stands beside it. [original] is the
     * picture before it was cropped, turned or otherwise edited, or blank, and [cut] how this one was cut from it, as the
     * editor of pictures writes it.
     */
    data class Image(
        val attachment: String,
        val width: Int = 0,
        val side: PictureSide = PictureSide.Center,
        val layout: PictureLayout = PictureLayout.Grid,
        val caption: CaptionStyle = CaptionStyle(),
        val original: String = "",
        val cut: String = "",
    ) : BlockKind {
        /** Whether someone gave it a size or a side of its own; it then stands in a row by itself. */
        val isPlaced: Boolean get() = width != 0 || side != PictureSide.Center

        companion object {
            /** The widths a picture can be given, in hundredths of the note's. */
            val WIDTHS = 15..100
        }
    }

    /** A sketch, its [strokes] in drawing order. Strokes are added and erased one at a time through the note. */
    data class Drawing(val strokes: List<Stroke> = emptyList()) : BlockKind

    /**
     * A grid of plain-text cells, its first row the header. [columns] are the columns' ids and every row has a cell
     * for each. `Table()`, with neither, makes a new blank table (or brings back the one the block held before it
     * was turned into another kind). Cells, rows and columns change one at a time through the note.
     */
    data class Table(val columns: List<String> = emptyList(), val rows: List<TableRow> = emptyList()) : BlockKind {
        /** Whether no cell has a word in it. */
        val isBlank: Boolean get() = rows.all { row -> row.cells.all { it.isBlank() } }

        /** The text of [row] in [column] (their ids), or null when the table has no such cell. */
        fun cell(row: String, column: String): String? = rows.find { it.id == row }?.cells?.getOrNull(columns.indexOf(column))

        companion object {
            /** The engine's limits: past them it refuses another row or column. */
            const val MAX_ROWS = 200
            const val MAX_COLUMNS = 20
        }
    }

    /**
     * A place on the map, called by the block's text. [latitude] and [longitude] are in millionths of a degree, and
     * [map] is the content hash of a picture of the map there, or blank while there is none.
     */
    data class Place(val latitude: Int, val longitude: Int, val zoom: Int = 16, val address: String = "", val map: String = "") : BlockKind

    /**
     * A sound recording, called by the block's text. [levels] draws how loud it is along its length, one character from
     * `0` (silence) to `z` for each part.
     */
    data class Audio(val attachment: String, val durationMs: Long, val levels: String = "") : BlockKind

    /** Whether the block is a line of text. A table's words are in its cells, and a picture's or a place's only name it. */
    val hasText: Boolean get() = this != Divider && this !is Drawing && this !is Table && !isNamed

    /** Whether the block's text names what it shows (a caption, a place's name) instead of being what it shows. */
    val isNamed: Boolean get() = this is Image || this is Place || this is Audio
}

/**
 * Where a picture narrower than the note stands, in hundredths of the room it leaves: from the left of the page to its right,
 * whichever way the note reads.
 */
@JvmInline
value class PictureSide(val at: Int) {
    companion object {
        val Left = PictureSide(0)
        val Center = PictureSide(50)
        val Right = PictureSide(100)
    }
}

/** How pictures that follow each other lie together. */
enum class PictureLayout {
    /** In rows, as their shapes fit. */
    Grid,

    /** All in one row, which slides when they need more room than there is. */
    Row,

    /** One under another. */
    Column,

    /** On top of each other, turned over like cards. */
    Stack,
}

/** Where a picture's caption is written. */
enum class CaptionPlace {
    Below, Above, Beside,

    /** On the picture, along its top, across its middle or along its bottom. */
    Top, Middle, Bottom;

    val isOnPicture: Boolean get() = this >= Top
}

/** What sets a caption off from what is behind it. */
enum class CaptionLook {
    Plain,

    /** A soft light around the letters. */
    Halo,
    Shadow,

    /** A band of colour behind them. */
    Band,
}

/**
 * How a picture's caption is written. On a picture [InkColor.Ink] is black and [InkColor.Paper] white, whatever the theme
 * is; elsewhere they are the note's own. [size] is 0 for a caption, 1 for larger letters and 2 for a title's.
 */
data class CaptionStyle(
    val place: CaptionPlace = CaptionPlace.Below,
    val look: CaptionLook = CaptionLook.Plain,
    val color: InkColor = InkColor.Ink,
    val size: Int = 0,
)

/** One row of a [BlockKind.Table]: its [id], stable across devices, and the text of each cell in column order. */
data class TableRow(val id: String, val cells: List<String>)

/** An inline style on a run of text. */
sealed interface TextStyle {
    data object Bold : TextStyle

    data object Italic : TextStyle

    data object Underline : TextStyle

    data object Strikethrough : TextStyle

    data object Code : TextStyle

    data object Highlight : TextStyle

    data class Link(val url: String) : TextStyle
}

/** A run of text that shares one set of styles. */
data class Span(val text: String, val styles: Set<TextStyle> = emptySet())

/** One block, as the editor shows it. Blocks come in reading order; [depth] is how far it is nested. */
data class Block(
    val id: BlockId,
    val parent: BlockId?,
    val depth: Int,
    val kind: BlockKind,
    val spans: List<Span>,
    /**
     * What was drawn over the block, y counting from its top. Over a picture or a drawing the block is
     * [DrawingCanvas.WIDTH] units wide; over anything else 5 units are one dp at the default text size, and x counts
     * from the page's left edge or, when negative, from its right edge.
     */
    val ink: List<Stroke> = emptyList(),
) {
    /** What it says. A block in one style throughout, as most are, hands out its text as it is. */
    val text: String get() = if (spans.size == 1) spans[0].text else spans.joinToString(separator = "") { it.text }
}

/**
 * Where the to-do [block] goes among its siblings once ticked ([checked]) or unticked, when checked items move to the
 * bottom: the index to move it to, counted without the block itself, or null to stay. A ticked item goes to the end
 * of its run of to-dos, and an unticked one to just after the last item still open. Nothing outside the run moves.
 */
fun List<Block>.tickedPlace(block: Block, checked: Boolean): Int? {
    val siblings = filter { it.parent == block.parent }
    val at = siblings.indexOfFirst { it.id == block.id }
    if (at < 0) return null
    var first = at
    while (first > 0 && siblings[first - 1].kind is BlockKind.Todo) first--
    var last = at
    while (last < siblings.lastIndex && siblings[last + 1].kind is BlockKind.Todo) last++
    val others = (first..last).filter { it != at }
    if (others.isEmpty()) return null
    val target = if (checked) {
        last // the end of the run, counted without the block
    } else {
        val open = others.lastOrNull { !(siblings[it].kind as BlockKind.Todo).checked }
        // Just after the last open item, or the start of the run when none is open.
        if (open == null) first else if (open < at) open + 1 else open
    }
    return target.takeIf { it != at }
}

/** Where the caret goes after an edit. [offset] counts UTF-16 units, like [String.length]. */
data class Caret(val block: BlockId, val offset: Int)
