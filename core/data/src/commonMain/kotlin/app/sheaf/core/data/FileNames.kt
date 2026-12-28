// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.model.FileNaming
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

/** How often each name was given on this device, so the next file of it has the next number. */
class FileNumbers(private val given: Map<String, Int> = emptyMap()) {
    fun next(name: String): Int = (given[name] ?: 0) + 1

    /** With [name] given once more. Only the names used last are kept, as those of days gone by won't come again, and the one count of all files. */
    fun counted(name: String): FileNumbers {
        val all = (given - name + (name to next(name))).toList()
        val every = all.filter { it.first == EVERY_FILE }
        return FileNumbers((every + (all - every.toSet()).takeLast(KEPT)).toMap())
    }

    fun encode(): String = given.entries.joinToString("\n") { "${it.value}\t${it.key}" }

    companion object {
        private const val KEPT = 60

        fun decode(stored: String?): FileNumbers = FileNumbers(
            stored.orEmpty().lines().mapNotNull { line -> line.substringBefore('\t').toIntOrNull()?.let { line.substringAfter('\t', "") to it } }.filter { it.first.isNotEmpty() }.toMap(),
        )
    }
}

/** What [FileNaming.Counted] counts under. */
internal const val EVERY_FILE = "Sheaf"

/** A name for a file, and what is counted when it is used; null when nothing is. */
class FileName(val name: String, val counts: String?)

/** The name [naming] gives a file of [title] made at [now], its days those of [zone]. */
fun fileNameOf(naming: FileNaming, title: String, now: Long, numbers: FileNumbers, zone: TimeZone = TimeZone.currentSystemDefault()): FileName {
    val at = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone)
    fun two(n: Int) = n.toString().padStart(2, '0')
    val base = title.replace('\n', ' ').replace('\t', ' ').trim().take(MOST_TITLE).trim()
    val day = "$base ${at.year}-${two(at.month.number)}-${two(at.day)}"
    return when (naming) {
        FileNaming.Numbered -> FileName("$day ${two(numbers.next(day))}", day)
        FileNaming.Timed -> FileName("$day ${two(at.hour)}.${two(at.minute)}", null)
        FileNaming.Counted -> FileName("$EVERY_FILE ${numbers.next(EVERY_FILE).toString().padStart(4, '0')}", EVERY_FILE)
        FileNaming.Title -> FileName(base, null)
    }
}

/** A long title is cut, so the day and the number after it are never what a file system leaves out. */
private const val MOST_TITLE = 60
