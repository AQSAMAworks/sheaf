// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.model.FileNaming
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.TimeZone

class FileNamesTest {
    // The 1st of May 2026, 14:32 in UTC.
    private val now = 1_777_645_920_000

    private fun name(naming: FileNaming, title: String, numbers: FileNumbers = FileNumbers()) = fileNameOf(naming, title, now, numbers, TimeZone.UTC)

    @Test
    fun eachWayOfNaming() {
        assertEquals("Trip 2026-05-01 01", name(FileNaming.Numbered, "Trip").name)
        assertEquals("Trip 2026-05-01 14.32", name(FileNaming.Timed, "Trip").name)
        assertEquals("Sheaf 0001", name(FileNaming.Counted, "Trip").name)
        assertEquals("Trip", name(FileNaming.Title, "Trip").name)
        // However long the title, the day and the number are still there.
        assertTrue(name(FileNaming.Numbered, "word ".repeat(60)).name.let { it.length < 80 && it.endsWith("2026-05-01 01") })
    }

    @Test
    fun theNumberGoesUpForEachTitleAndDay() {
        var numbers = FileNumbers()
        val names = listOf("Trip", "Trip", "Budget", "Trip").map { title ->
            name(FileNaming.Numbered, title, numbers).also { numbers = FileNumbers.decode(numbers.counted(it.counts!!).encode()) }.name
        }
        assertEquals(listOf("Trip 2026-05-01 01", "Trip 2026-05-01 02", "Budget 2026-05-01 01", "Trip 2026-05-01 03"), names)
    }

    @Test
    fun oldNamesAreForgottenButTheCountOfAllFilesIsNot() {
        var numbers = FileNumbers().counted(EVERY_FILE).counted("first")
        repeat(100) { numbers = numbers.counted("name $it") }
        assertEquals(2, numbers.next(EVERY_FILE))
        assertEquals(1, numbers.next("first"))
        assertEquals(2, numbers.next("name 99"))
        assertTrue(numbers.encode().lines().size <= 61)
    }
}
