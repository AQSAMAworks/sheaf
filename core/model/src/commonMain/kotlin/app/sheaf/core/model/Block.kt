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

    data object Numbered : BlockKind

    data class Todo(val checked: Boolean) : BlockKind

    data object Quote : BlockKind

    data class Code(val language: String = "") : BlockKind

    data object Toggle : BlockKind

    data object Callout : BlockKind

    data object Divider : BlockKind

    /** [attachment] is the content hash of the file in the attachment store. */
    data class Image(val attachment: String) : BlockKind

    /** A sketch, its [strokes] in drawing order. Strokes are added and erased one at a time through the note. */
    data class Drawing(val strokes: List<Stroke> = emptyList()) : BlockKind

    /** Whether the block shows editable text. */
    val hasText: Boolean get() = this != Divider && this !is Image && this !is Drawing
}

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
) {
    val text: String get() = spans.joinToString(separator = "") { it.text }
}

/** Where the caret goes after an edit. [offset] counts UTF-16 units, like [String.length]. */
data class Caret(val block: BlockId, val offset: Int)
