// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

/**
 * A file name for each exported note, in order: the title made safe for every file system (no path separators,
 * reserved characters or trailing dots), [untitled] for a note without one, at most 80 characters, and unique
 * ignoring case, with " (2)", " (3)" and so on after repeats. Every name ends in `.md`.
 */
fun exportFileNames(titles: List<String>, untitled: String): List<String> {
    val taken = HashSet<String>()
    return titles.map { title ->
        val base = title
            .map { if (it.code < 32 || it in "/\\:*?\"<>|") '-' else it }
            .joinToString("")
            .trim()
            .trimEnd('.', ' ')
            .take(80)
            .trim()
            .ifEmpty { untitled }
        var name = base
        var n = 1
        while (!taken.add(name.lowercase())) name = "$base (${++n})"
        "$name.md"
    }
}
