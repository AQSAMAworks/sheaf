// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.GlassLook
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Whatever lies under the glass, and whatever the palette, the words on it can be read. */
class GlassToneTest {
    private class Case(val name: String, val scheme: ColorScheme, val dark: Boolean)

    private val cases = AccentSeed.entries.flatMap { accent ->
        val seed = Color(accent.argb)
        listOf(
            Case("$accent light", sheafColorScheme(seed, dark = false), false),
            Case("$accent dark", sheafColorScheme(seed, dark = true), true),
            Case("$accent black", sheafColorScheme(seed, dark = true).pureBlack(), true),
        )
    }

    @Test
    fun wordsReadOnEveryPaneOverAnything() {
        for (case in cases) for (look in GlassLook.entries) with(case.scheme) {
            val extras = sheafExtras()
            for (calm in listOf(false, true)) for (pane in listOf(extras.paperFloat, extras.menu, extras.searchBar, surfaceContainerLow)) {
                val quiet = if (calm) onSurfaceVariant else onSurface
                val tone = glassTone(look, pane, onSurface, calm = calm, dark = case.dark, quiet = quiet)
                for (ink in listOf(onSurface, quiet)) assertTrue(tone.worstContrast(ink) >= GlassInkContrast, "${case.name} $look calm=$calm")
                assertTrue(tone.cover < 1f, "${case.name} $look: glass, not a solid pane")
            }
            val button = glassTone(look, primaryContainer, onPrimaryContainer, colored = true, dark = case.dark)
            assertTrue(button.worstContrast(onPrimaryContainer) >= GlassInkContrast, "${case.name} $look coloured")
        }
    }

    @Test
    fun theCurrentItemReadsOnItsPill() {
        for (case in cases) for (look in GlassLook.entries) with(case.scheme) {
            val under = glassTone(look, sheafExtras().paperFloat, onSurface, dark = case.dark)
            val cover = lensCover(secondaryContainer, onSecondaryContainer, under, least = 0.6f)
            for (behind in listOf(Color.Black, Color.White, Color.Red, Color.Blue, Color.Yellow)) {
                val seen = secondaryContainer.copy(alpha = cover).compositeOver(under.over(behind))
                assertTrue(contrastRatio(onSecondaryContainer, seen) >= GlassInkContrast - 0.05, "${case.name} $look over $behind")
            }
        }
    }

    @Test
    fun frostedGlassHidesMoreThanClear() {
        for (case in cases) {
            fun cover(look: GlassLook) = glassTone(look, case.scheme.sheafExtras().paperFloat, case.scheme.onSurface).cover
            assertTrue(cover(GlassLook.Frosted) > cover(GlassLook.Clear), case.name)
        }
    }

    @Test
    fun titlesReadWhereTheColoursOfTheGroundMeet() {
        for (case in cases) with(case.scheme) {
            val ground = sheafExtras().ground
            for (pool in auroraPools(ground)) {
                val seen = pool.color.compositeOver(pool.color.compositeOver(ground))
                for (ink in listOf(onSurface, onSurfaceVariant, primary)) assertTrue(contrastRatio(ink, seen) >= GlassInkContrast, case.name)
            }
        }
        assertEquals(0, cases.first { it.dark }.scheme.pureBlack().auroraPools(Color.Black).size, "a black ground stays black")
    }

    @Test
    fun theLightFollowsTheHandAndRestsOnATable() {
        val light = TiltLight()
        repeat(200) { light.feel(0f, 9.8f) }
        assertEquals(RestingLight, light.angle, 0.01f, "upright, the light is where it rests")

        repeat(200) { light.feel(7f, 7f) }
        assertTrue(abs(light.angle - (RestingLight + 45f)) < 2f, "turned 45 degrees: ${light.angle}")
        assertFalse(light.feel(7f, 7f), "a still hand redraws nothing")

        repeat(200) { light.feel(0.2f, 0.1f) }
        assertTrue(abs(light.angle - RestingLight) < 2f, "flat on a table: ${light.angle}")
    }
}
