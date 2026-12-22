// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

/**
 * What separates the lines of a note (list items, paragraphs) when a row shows them on one line. The space before the
 * dot doesn't break, so a line never starts with one.
 */
internal const val PREVIEW_SEPARATOR = "\u00A0· "

/**
 * The start of a note's text as a row shows it: its lines joined by " · ", so a checklist reads "Milk · Bread"
 * rather than "Milk Bread", and without the hashtags at its end that the row already shows as tags ([shownTags],
 * matched without regard to case).
 */
internal fun rowPreview(preview: String, shownTags: Collection<String>): String {
    val lines = preview.lineSequence()
        .map { line -> line.trim().split(WHITESPACE).filter(String::isNotEmpty).joinToString(" ") }
        .filter { it.isNotEmpty() }
        .toMutableList()
    while (lines.isNotEmpty()) {
        val last = lines.last()
        val cut = last.lastIndexOf(' ')
        val word = last.substring(cut + 1)
        val shown = word.length > 1 && word[0] == '#' && shownTags.any { it.equals(word.substring(1), ignoreCase = true) }
        if (!shown) break
        if (cut < 0) lines.removeAt(lines.lastIndex) else lines[lines.lastIndex] = last.substring(0, cut).trimEnd()
    }
    return lines.joinToString(PREVIEW_SEPARATOR)
}

/**
 * How much of a search [snippet] to show: all but the hashtags at its end that the row shows as tags anyway
 * ([shownTags]). One holding a match ([highlights]) stays, since it is why the note was found.
 */
internal fun snippetEnd(snippet: String, highlights: List<IntRange>, shownTags: Collection<String>): Int {
    val matched = highlights.maxOfOrNull { it.last } ?: -1
    var end = snippet.trimEnd().length
    while (end > 0) {
        val start = snippet.lastIndexOfAny(charArrayOf(' ', '\n'), end - 1) + 1
        val word = snippet.substring(start, end)
        val shown = word.length > 1 && word[0] == '#' && shownTags.any { it.equals(word.substring(1), ignoreCase = true) }
        if (!shown || start <= matched) break
        end = snippet.substring(0, start).trimEnd().length
    }
    return end
}

private val WHITESPACE = Regex("\\s+")
