// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteLookTest {
    @Test
    fun aColourIsReadByNameOrByItsNumber() {
        assertEquals(Color(0xFF1188AA), noteSeed("#1188aa"))
        assertEquals("#1188aa", noteColorName(Color(0xFF1188AA)))
        assertTrue(noteSeed("teal") != null)
        for (odd in listOf(null, "", "#12", "#gggggg", "#-12345", "mauve")) assertNull(noteSeed(odd), odd)
    }

    @Test
    fun aNoteWearsItsOwnColourThenItsFoldersThenTheApps() {
        assertEquals("rose", noteColor("rose", "teal"))
        assertEquals("teal", noteColor(null, "teal"))
        assertEquals("teal", noteColor("from the future", "teal"))
        assertNull(noteColor(PLAIN_NOTE, "teal"))
        assertNull(noteColor(null, null))
    }

    @Test
    fun everyWashedCardKeepsItsWordsReadable() {
        val seeds = FolderColor.entries.map { it.key } + listOf("#000000", "#ffffff", "#ff0000", "#00ff00", "#0000ff", "#ffff00")
        for (dark in listOf(false, true)) for (app in listOf(SheafSeed, Color(0xFF9A4A2F))) {
            val scheme = sheafColorScheme(app, dark)
            for (color in seeds) {
                val wash = washOf(sheafColorScheme(noteSeed(color)!!, dark), scheme.sheafExtras().listContainer, dark)
                val inks = listOf("title" to scheme.onSurface, "text" to scheme.onSurfaceVariant, "tag" to scheme.sheafExtras().tagText)
                for ((name, ink) in inks) assertTrue(contrastRatio(ink, wash) >= 4.5, "$name on $color, dark $dark: ${contrastRatio(ink, wash)}")
                assertTrue(contrastRatio(scheme.primary, wash) >= 3.0, "icon on $color, dark $dark")
            }
        }
    }

    @Test
    fun theClockSettingReachesEveryTime() {
        for (base in listOf(EnglishStrings, ArabicStrings)) {
            val clock = ClockStrings(base)
            assertEquals("14:05", clock.stamp(Stamp.Time(14, 5)))
            assertEquals(base.stamp(Stamp.Yesterday), clock.stamp(Stamp.Yesterday))
            assertTrue(clock.editedStamp(3, 4, 2026, 14, 5).endsWith("14:05"))
        }
    }
}
