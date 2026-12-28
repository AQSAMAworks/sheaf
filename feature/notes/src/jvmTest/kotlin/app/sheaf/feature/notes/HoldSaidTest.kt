// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Developer page has words for every way a hold can end. */
class HoldSaidTest {
    @Test
    fun everyEndHasItsWords() {
        for (s in listOf(EnglishStrings, ArabicStrings)) {
            assertEquals(HoldEnd.entries.size, s.holdEnds.distinct().size)
            for (end in HoldEnd.entries) assertTrue(s.holdEnds[end.ordinal] in holdSaid(HoldReport(end, 312, early = true, moved = 9.4f), s))
        }
        assertEquals("Let go in place: it picked the note\n312 ms, moved 9 dp · early, by a firm press", holdSaid(HoldReport(HoldEnd.LetGo, 312, early = true, moved = 9.4f), EnglishStrings))
        assertEquals("Carried within the list\n400 ms, moved 0 dp", holdSaid(HoldReport(HoldEnd.Carried, 400, early = false, moved = 0f), EnglishStrings))
    }
}
