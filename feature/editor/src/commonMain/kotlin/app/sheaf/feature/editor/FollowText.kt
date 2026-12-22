// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * The text a field last showed or was given by the keyboard. The note can change under a field (another device's edit
 * arrived), and what the keyboard says next is about this text, not about the note's.
 */
internal class ShownText(var text: String)

/**
 * Keeps [ShownText] for the field of [key], which draws [text]. When the text changed other than by typing in the
 * field, [onMoved] is told how, to keep the caret beside the same words. [now] is what the note holds at this moment:
 * a composition can be a step behind it, and that is no change.
 */
@Composable
internal fun rememberShownText(key: Any, text: String, now: () -> String?, onMoved: (TextEdit) -> Unit): ShownText {
    val shown = remember(key) { ShownText(text) }
    if (shown.text != text && now() == text) {
        onMoved(diff(shown.text, text, text.length))
        shown.text = text
    }
    return shown
}

/** Where the offset [at] is after this edit was made by someone else. Text put right at it goes after it. */
internal fun TextEdit.follow(at: Int): Int = when {
    at <= start -> at
    at >= start + removed -> at + inserted.length - removed
    else -> start
}

/** A text and the caret in it. */
internal data class TextAndCaret(val text: String, val caret: Int)

/**
 * What the keyboard did to [shown], giving [typed] with the caret at [caret], done to [now] instead, which someone else
 * made of [shown] meanwhile. Null when both changed the same words.
 */
internal fun rebase(shown: String, typed: String, caret: Int, now: String): TextAndCaret? {
    val mine = diff(shown, typed, caret)
    val theirs = diff(shown, now, now.length)
    val start = when {
        mine.start + mine.removed <= theirs.start -> mine.start
        mine.start >= theirs.start + theirs.removed -> mine.start + theirs.inserted.length - theirs.removed
        else -> return null
    }
    val text = now.replaceRange(start, start + mine.removed, mine.inserted)
    return TextAndCaret(text, (start + caret - mine.start).coerceIn(0, text.length))
}
