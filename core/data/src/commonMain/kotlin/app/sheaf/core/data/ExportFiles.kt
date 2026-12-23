// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

/**
 * A file name for each exported note, in order: the title made safe for every file system (no path separators,
 * reserved characters or trailing dots, and never a name Windows keeps for a device, such as CON or LPT1, which
 * gets a "-": "CON-"), [untitled] for a note without one, at most 80 characters, and unique ignoring case, with
 * " (2)", " (3)" and so on after repeats. Every name ends in `.md`.
 */
fun exportFileNames(titles: List<String>, untitled: String): List<String> = safeNames(titles, untitled).map { "$it.md" }

/** What [exportFileNames] gives, without an ending: for folders, too. */
internal fun safeNames(titles: List<String>, untitled: String): List<String> {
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
            .let(::notADevice)
        var name = base
        var n = 1
        while (!taken.add(name.lowercase())) name = "$base (${++n})"
        name
    }
}

/** Names Windows keeps for devices, whatever the case and whatever follows a dot ("nul.txt" too). */
private val windowsDevices = setOf("CON", "PRN", "AUX", "NUL") + (1..9).flatMap { listOf("COM$it", "LPT$it") }

/** [name] with a "-" after its first part when that part is a Windows device name: "Con.txt" becomes "Con-.txt". */
private fun notADevice(name: String): String {
    val stem = name.substringBefore('.').trimEnd()
    return if (stem.uppercase() in windowsDevices) stem + "-" + name.substring(stem.length) else name
}
