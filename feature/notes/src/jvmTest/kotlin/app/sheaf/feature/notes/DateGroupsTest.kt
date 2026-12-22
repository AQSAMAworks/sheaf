// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.DateGroup
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.Stamp
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class DateGroupsTest {
    private val baghdad = TimeZone.of("Asia/Baghdad")

    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        LocalDateTime(year, month, day, hour, minute).toInstant(baghdad).toEpochMilliseconds()

    private val now = at(2026, 12, 11, 22, 30)

    @Test
    fun groupsFollowTheCalendarNotTwentyFourHourSpans() {
        val times = listOf(
            at(2026, 12, 11, 0, 5), // today, just after midnight
            at(2026, 12, 10, 23, 55), // a few minutes earlier, but yesterday
            at(2026, 12, 6), // 5 days back
            at(2026, 11, 20), // 21 days back
            at(2026, 10, 2),
            at(2026, 3, 9),
            at(2025, 12, 30),
            at(2024, 1, 1),
        )
        val groups = groupByDate(times, now, baghdad) { it }.map { it.first }
        assertEquals(
            listOf(
                DateGroup.Today,
                DateGroup.Yesterday,
                DateGroup.Previous7Days,
                DateGroup.Previous30Days,
                DateGroup.Month(2026, 10),
                DateGroup.Month(2026, 3),
                DateGroup.Year(2025),
                DateGroup.Year(2024),
            ),
            groups,
        )
    }

    @Test
    fun itemsStayTogetherInOrder() {
        val times = listOf(at(2026, 12, 11, 20), at(2026, 12, 11, 9), at(2026, 12, 9), at(2026, 12, 8))
        val groups = groupByDate(times, now, baghdad) { it }
        assertEquals(listOf(2, 2), groups.map { it.second.size })
        assertEquals(times.take(2), groups.first().second)
    }

    @Test
    fun theFutureCountsAsToday() {
        assertEquals(DateGroup.Today, groupByDate(listOf(at(2027, 1, 5)), now, baghdad) { it }.single().first)
    }

    @Test
    fun stampsShowTimeThenWeekdayThenDate() {
        assertEquals(Stamp.Time(14, 5), stamp(at(2026, 12, 11, 14, 5), now, baghdad))
        assertEquals(Stamp.Yesterday, stamp(at(2026, 12, 10, 8), now, baghdad))
        assertEquals(Stamp.Weekday(1), stamp(at(2026, 12, 7), now, baghdad)) // a Monday
        assertEquals(Stamp.Date(1, 11, 2026, thisYear = true), stamp(at(2026, 11, 1), now, baghdad))
        assertEquals(Stamp.Date(30, 12, 2025), stamp(at(2025, 12, 30), now, baghdad))
    }

    @Test
    fun bothLanguagesSayIt() {
        assertEquals("2:05 PM", EnglishStrings.stamp(Stamp.Time(14, 5)))
        assertEquals("12:00 AM", EnglishStrings.stamp(Stamp.Time(0, 0)))
        assertEquals("Nov 1", EnglishStrings.stamp(Stamp.Date(1, 11, 2026, thisYear = true)))
        assertEquals("Nov 1, 2026", EnglishStrings.stamp(Stamp.Date(1, 11, 2026)))
        assertEquals("2:05 م", ArabicStrings.stamp(Stamp.Time(14, 5)))
        assertEquals("1/11/2026", ArabicStrings.stamp(Stamp.Date(1, 11, 2026)))
        assertEquals("الاثنين", ArabicStrings.stamp(Stamp.Weekday(1)))
        assertEquals("تشرين الأول", ArabicStrings.dateGroup(DateGroup.Month(2026, 10)))
        assertEquals("Previous 7 days", EnglishStrings.dateGroup(DateGroup.Previous7Days))
        assertEquals("ملاحظتان", ArabicStrings.noteCount(2))
        assertEquals("11 ملاحظة", ArabicStrings.noteCount(11))
        assertEquals("1 note", EnglishStrings.noteCount(1))
    }

    @Test
    fun aSearchPeriodCountsCalendarDays() {
        fun periods(time: Long) = SearchPeriod.entries.filter { inPeriod(time, it, now, baghdad) }
        val recent = listOf(SearchPeriod.Last7Days, SearchPeriod.Last30Days, SearchPeriod.ThisYear)
        assertEquals(listOf(SearchPeriod.Today) + recent, periods(at(2026, 12, 11, 0, 5)))
        assertEquals(listOf(SearchPeriod.Today) + recent, periods(at(2026, 12, 12, 1)), "an edit from a clock ahead is today's")
        assertEquals(recent, periods(at(2026, 12, 10, 23, 55)), "minutes ago, but yesterday")
        assertEquals(recent, periods(at(2026, 12, 5)))
        assertEquals(recent.drop(1), periods(at(2026, 12, 4)))
        assertEquals(recent.drop(1), periods(at(2026, 11, 12)))
        assertEquals(listOf(SearchPeriod.ThisYear), periods(at(2026, 11, 11)))
        assertEquals(listOf(SearchPeriod.ThisYear), periods(at(2026, 1, 1, 0, 0)))
        assertEquals(listOf(SearchPeriod.Older), periods(at(2025, 12, 31, 23, 59)))
    }
}
