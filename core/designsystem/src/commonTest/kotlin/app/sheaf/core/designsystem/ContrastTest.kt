// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

/** Guards the palette against regressions: every text role must stay readable (WCAG 2.x AA). */
class ContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun assertReadable(name: String, fg: Color, bg: Color, min: Double = 4.5) {
        val ratio = contrast(fg, bg)
        assertTrue(ratio >= min, "$name contrast is $ratio, needs $min")
    }

    private fun checkPalette(label: String, c: SheafColors) {
        for ((groundName, ground) in listOf("background" to c.background, "surface" to c.surface)) {
            assertReadable("$label ink on $groundName", c.ink, ground)
            assertReadable("$label inkSecondary on $groundName", c.inkSecondary, ground)
            assertReadable("$label inkMuted on $groundName", c.inkMuted, ground)
            assertReadable("$label accentText on $groundName", c.accentText, ground)
        }
        assertReadable("$label accentText on accentSoft", c.accentText, c.accentSoft)
        assertReadable("$label onAccent on accent", c.onAccent, c.accent)
        assertReadable("$label ink on mark", c.ink, c.mark)
        assertReadable("$label onSelected on selected", c.onSelected, c.selected)
        // Non-text UI (checkbox outline) needs 3:1.
        assertReadable("$label control on surface", c.control, c.surface, min = 3.0)
    }

    @Test fun lightPaletteIsReadable() = checkPalette("light", LightSheafColors)

    @Test fun darkPaletteIsReadable() = checkPalette("dark", DarkSheafColors)
}
