// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppIconAnimation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SheafStringsTest {
    @Test
    fun everyAppIconHasANameAndAnIdea() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            assertEquals(AppIcon.entries.size, strings.appIconNames.size)
            assertEquals(AppIcon.entries.size, strings.appIconNames.toSet().size)
            assertEquals(AppIcon.entries.size, strings.appIconIdeas.size)
            assertEquals(AppIcon.entries.size, strings.appIconIdeas.toSet().size)
            assertEquals(AppIconAnimation.entries.size, strings.appIconAnimationNames.size)
            assertEquals(AppIconAnimation.entries.size, strings.appIconAnimationNames.toSet().size)
        }
    }

    @Test
    fun languageTagsPickTheCatalog() {
        assertSame(ArabicStrings, sheafStrings("ar"))
        assertSame(ArabicStrings, sheafStrings("ar-IQ"))
        assertSame(ArabicStrings, sheafStrings("AR_eg"))
        assertSame(EnglishStrings, sheafStrings("en-GB"))
        assertSame(EnglishStrings, sheafStrings("fr"))
        assertSame(EnglishStrings, sheafStrings(""))
    }

    @Test
    fun arabicPluralCategories() {
        val expected = mapOf(
            0L to ArabicPlural.Zero, 1L to ArabicPlural.One, 2L to ArabicPlural.Two, 3L to ArabicPlural.Few,
            10L to ArabicPlural.Few, 11L to ArabicPlural.Many, 99L to ArabicPlural.Many, 100L to ArabicPlural.Other,
            102L to ArabicPlural.Other, 103L to ArabicPlural.Few, 111L to ArabicPlural.Many,
        )
        expected.forEach { (n, category) -> assertEquals(category, arabicPlural(n), "n = $n") }
    }

    @Test
    fun arabicCountsUseTheRightNounForm() {
        val a = ArabicStrings
        assertEquals("قبل يوم", a.ago(Elapsed.Days(1)))
        assertEquals("قبل يومين", a.ago(Elapsed.Days(2)))
        assertEquals("قبل 5 أيام", a.ago(Elapsed.Days(5)))
        assertEquals("قبل 11 شهرًا", a.ago(Elapsed.Months(11)))
        assertEquals("قبل 100 سنة", a.ago(Elapsed.Years(100)))
        assertEquals("نتيجتان لـ«قهوة»", a.results(2, "قهوة"))
        assertEquals("لا نتائج لـ«x»", a.results(0, "x"))
        assertEquals("عُدّلت قبل أسبوعين", a.edited(Elapsed.Weeks(2)))
        // The library's counts and the trash's countdown.
        assertEquals("تم تحديد 2", a.selectedCount(2))
        assertEquals("نُقلت ملاحظتان إلى المحذوفات", a.movedToTrash(2))
        assertEquals("تُحذف نهائيًا بعد يومين", a.deletesIn(2))
        assertEquals("تُحذف نهائيًا بعد 29 يومًا", a.deletesIn(29))
        assertEquals("100 يوم", a.keepDays(100))
        // The tags a row has no room for, and a search that hit its limit.
        assertEquals("وسم آخر", a.moreTagsDescription(1))
        assertEquals("وسمان آخران", a.moreTagsDescription(2))
        assertEquals("3 وسوم أخرى", a.moreTagsDescription(3))
        assertEquals("11 وسمًا آخر", a.moreTagsDescription(11))
        // Technical tokens in a row's meta line keep their left-to-right order inside Arabic: "+2", "1/4".
        assertEquals("\u2066+2\u2069", a.moreTags(2))
        assertEquals("\u20661/4\u2069", a.todoProgress(1, 4))
        assertEquals("50 نتيجة أو أكثر لـ«خطة»", a.resultsAtLeast(50, "خطة"))
    }

    @Test
    fun cappedCountsSayThereMayBeMore() {
        val e = EnglishStrings
        assertEquals("50+ results for “plan”", e.resultsAtLeast(50, "plan"))
        assertEquals("+2", e.moreTags(2))
        assertEquals("Deleted for good in 29 days", e.deletesIn(29))
        assertEquals("1 more tag", e.moreTagsDescription(1))
        assertEquals("3 more tags", e.moreTagsDescription(3))
    }

    @Test
    fun englishReadsNaturally() {
        val e = EnglishStrings
        assertEquals("1 result for “tea”", e.results(1, "tea"))
        assertEquals("No results for “tea”", e.results(0, "tea"))
        assertEquals("Meeting notes, December 20", e.datedTitle("Meeting notes", 20, 12, 2026))
        assertEquals("يوميات، 20 كانون الأول", ArabicStrings.datedTitle("يوميات", 20, 12, 2026))
        assertEquals("Edited 3 h ago", e.edited(Elapsed.Hours(3)))
        assertEquals("Edited yesterday", e.edited(Elapsed.Yesterday))
    }

    @Test
    fun elapsedPicksTheUnitAPersonWouldSay() {
        val minute = 60_000L
        val day = 24 * 60 * minute
        val now = 1_000 * day
        assertEquals(Elapsed.JustNow, Elapsed.between(now + minute, now))
        assertEquals(Elapsed.Minutes(5), Elapsed.between(now - 5 * minute, now))
        assertEquals(Elapsed.Hours(3), Elapsed.between(now - 180 * minute, now))
        assertEquals(Elapsed.Yesterday, Elapsed.between(now - day - minute, now))
        assertEquals(Elapsed.Days(4), Elapsed.between(now - 4 * day, now))
        assertEquals(Elapsed.Weeks(2), Elapsed.between(now - 14 * day, now))
        assertEquals(Elapsed.Months(3), Elapsed.between(now - 95 * day, now))
        assertEquals(Elapsed.Years(2), Elapsed.between(now - 800 * day, now))
    }

    @Test
    fun aTimeOnTheMapIsShortAndKeepsItsYear() {
        assertEquals("الربع الرابع 2026", ArabicStrings.writtenBetween(10, 2026, 12, 2026))
        assertEquals("النصف الأول 2026", ArabicStrings.writtenBetween(1, 2026, 6, 2026))
        // It breaks between the two and nowhere else.
        for (strings in listOf(EnglishStrings, ArabicStrings)) assertEquals(1, strings.writtenBetween(10, 2025, 3, 2026).count { it == ' ' })
    }
}
