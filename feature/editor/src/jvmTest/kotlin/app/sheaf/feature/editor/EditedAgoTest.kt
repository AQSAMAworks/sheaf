// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.Elapsed
import app.sheaf.core.designsystem.EnglishStrings
import kotlin.test.Test
import kotlin.test.assertEquals

/** The editor says when a note was edited in full words, with Arabic's own number forms. */
class EditedAgoTest {
    @Test
    fun englishCountsInFullWords() {
        assertEquals("Edited 1 minute ago", EnglishStrings.editedAgo(Elapsed.Minutes(1)))
        assertEquals("Edited 5 minutes ago", EnglishStrings.editedAgo(Elapsed.Minutes(5)))
        assertEquals("Edited 1 hour ago", EnglishStrings.editedAgo(Elapsed.Hours(1)))
        assertEquals("Edited yesterday", EnglishStrings.editedAgo(Elapsed.Yesterday))
    }

    @Test
    fun arabicUsesItsPluralForms() {
        assertEquals("عُدّلت قبل دقيقة", ArabicStrings.editedAgo(Elapsed.Minutes(1)))
        assertEquals("عُدّلت قبل دقيقتين", ArabicStrings.editedAgo(Elapsed.Minutes(2)))
        assertEquals("عُدّلت قبل 3 دقائق", ArabicStrings.editedAgo(Elapsed.Minutes(3)))
        assertEquals("عُدّلت قبل 11 دقيقة", ArabicStrings.editedAgo(Elapsed.Minutes(11)))
        assertEquals("عُدّلت قبل ساعتين", ArabicStrings.editedAgo(Elapsed.Hours(2)))
        assertEquals("عُدّلت الآن", ArabicStrings.editedAgo(Elapsed.JustNow))
    }
}
