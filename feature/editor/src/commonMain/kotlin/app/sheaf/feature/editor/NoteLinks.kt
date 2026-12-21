// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.text.style.TextDirection
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.TextStyle

/** Typed in a line to link to another note: it opens the list of notes. */
internal const val NOTE_LINK_MARK = "[["

private const val NOTE_LINK_SCHEME = "sheaf://note/"

/** How long a title is looked for after a "[[" before it is taken for ordinary text. */
private const val NOTE_LINK_QUERY_MAX = 60

internal val WHITESPACE = Regex("\\s+")

/** The address a link to [note] keeps: ordinary link text whose URL only this app reads. */
internal fun noteLinkUrl(note: NoteId): String = NOTE_LINK_SCHEME + note.value

/**
 * The note [target] links to, or null for any other link. Only a well-formed note id counts (32 lowercase hex digits,
 * nothing after them), so a link from an imported or synced note can do nothing but open a note.
 */
internal fun linkedNote(target: String): NoteId? = target.removePrefix(NOTE_LINK_SCHEME)
    .takeIf { target.startsWith(NOTE_LINK_SCHEME) && it.length == 32 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
    ?.let(::NoteId)

/** The "[[" the caret [at] follows, and the title typed after it so far; a bracket or a space right after it ends it. */
internal fun noteLinkQuery(id: BlockId, text: String, at: Int): SlashQuery? {
    val start = if (at < NOTE_LINK_MARK.length) -1 else text.lastIndexOf(NOTE_LINK_MARK, at - NOTE_LINK_MARK.length)
    if (start < 0) return null
    val query = text.substring(start + NOTE_LINK_MARK.length, at)
    val open = query.length <= NOTE_LINK_QUERY_MAX && query.none { it == '[' || it == ']' || it == '\n' } && query.firstOrNull()?.isWhitespace() != true
    return if (open) SlashQuery(id, start, query, mark = NOTE_LINK_MARK) else null
}

/** The result of a sum, offered after the "=" at [at] in [block]: [text] is the number, [insert] what taking it writes. */
data class SumResult(val block: BlockId, val at: Int, val text: String, val insert: String)

/**
 * [result] as it goes into [line]: in a right-to-left line a minus before Western digits would be drawn after them, so
 * an invisible left-to-right mark holds it in front.
 */
internal fun isolatedMinus(result: String, line: String): String {
    val turned = directionOf(line) == TextDirection.Rtl
    return if (turned && result.startsWith('-') && result.last() in '0'..'9') "\u200E$result" else result
}

/** The styles of the character at [offset]. */
internal fun Block.stylesAt(offset: Int): Set<TextStyle> {
    var end = 0
    return spans.firstOrNull { span ->
        end += span.text.length
        offset < end
    }?.styles.orEmpty()
}
