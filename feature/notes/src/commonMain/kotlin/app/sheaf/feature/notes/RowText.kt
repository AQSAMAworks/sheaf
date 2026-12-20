// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

/** What separates the lines of a note (list items, paragraphs) when a row shows them on one line. */
internal const val PREVIEW_SEPARATOR = " · "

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

private val WHITESPACE = Regex("\\s+")
