// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.sheaf.core.model.AccentSeed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Guards the seeded schemes Sheaf draws when the wallpaper doesn't give the colours: every accent, light and
 * dark, with and without a pure black ground, keeps text readable (WCAG 2.x AA) and controls visible.
 */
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

    private fun check(label: String, c: ColorScheme) {
        for ((groundName, ground) in listOf(
            "surface" to c.surface,
            "surfaceContainer" to c.surfaceContainer,
            "surfaceContainerHigh" to c.surfaceContainerHigh,
        )) {
            assertReadable("$label onSurface on $groundName", c.onSurface, ground)
            assertReadable("$label onSurfaceVariant on $groundName", c.onSurfaceVariant, ground)
            // Section headings and the date line are small text in the primary colour.
            assertReadable("$label primary on $groundName", c.primary, ground)
        }
        assertReadable("$label onPrimary on primary", c.onPrimary, c.primary)
        assertReadable("$label onPrimaryContainer", c.onPrimaryContainer, c.primaryContainer)
        assertReadable("$label onSecondaryContainer", c.onSecondaryContainer, c.secondaryContainer)
        assertReadable("$label onTertiaryContainer (search mark)", c.onTertiaryContainer, c.tertiaryContainer)
        assertReadable("$label onSurface on the search mark", c.onSurface, c.tertiaryContainer)
        assertReadable("$label onErrorContainer", c.onErrorContainer, c.errorContainer)
        assertReadable("$label outline on surface", c.outline, c.surface, min = 3.0)
    }

    @Test
    fun everySeededSchemeIsReadable() {
        for (seed in AccentSeed.entries) {
            val color = Color(seed.argb)
            check("${seed.name} light", sheafColorScheme(color, dark = false))
            check("${seed.name} dark", sheafColorScheme(color, dark = true))
            check("${seed.name} black", sheafColorScheme(color, dark = true).pureBlack())
        }
    }

    @Test
    fun listRowsStandApartAndTheirMarksShow() {
        for (seed in AccentSeed.entries) {
            val color = Color(seed.argb)
            for ((label, scheme, min) in listOf(
                Triple("${seed.name} light", sheafColorScheme(color, dark = false), 1.1),
                Triple("${seed.name} dark", sheafColorScheme(color, dark = true), 1.25),
                Triple("${seed.name} black", sheafColorScheme(color, dark = true).pureBlack(), 1.2),
            )) {
                val card = scheme.sheafExtras().listContainer
                val ground = scheme.sheafExtras().ground
                assertReadable("$label list row on the ground", card, ground, min = min)
                // A picked row turns secondaryContainer; its check mark is primary and must still read as a control.
                assertReadable("$label selection mark", scheme.primary, scheme.secondaryContainer, min = 3.0)
                assertReadable("$label unpicked mark", scheme.onSurfaceVariant, card, min = 3.0)
                // Hashtags under a note are small text: AA on a card and on a picked card.
                val tag = scheme.sheafExtras().tagText
                assertReadable("$label tag on a card", tag, card)
                assertReadable("$label tag on a picked card", tag, scheme.secondaryContainer)
                // Times, previews and folder names under a note are small variant ink: AA on a card and a picked card.
                assertReadable("$label time on a card", scheme.onSurfaceVariant, card)
                assertReadable("$label time on a picked card", scheme.onSurfaceVariant, scheme.secondaryContainer)
                val bar = scheme.sheafExtras().searchBar
                assertReadable("$label search bar on the ground", bar, ground, min = min)
                assertReadable("$label search placeholder", scheme.onSurfaceVariant, bar)
            }
        }
    }

    @Test
    fun cardsStandApartFromTheLightGround() {
        // A full tonal step more than the first container, so cards don't wash into the page in light.
        for (seed in AccentSeed.entries) {
            val light = sheafColorScheme(Color(seed.argb), dark = false)
            assertReadable("${seed.name} light card on the page", light.sheafExtras().listContainer, light.sheafExtras().ground, min = 1.15)
        }
    }

    @Test
    fun cardsAndDropTargetsKeepTheirTextReadable() {
        for (seed in AccentSeed.entries) {
            for ((label, scheme) in schemes(seed)) {
                val extras = scheme.sheafExtras()
                assertReadable("$label title on a card", scheme.onSurface, extras.listContainer)
                assertReadable("$label time on a card", scheme.onSurfaceVariant, extras.listContainer)
                assertReadable("$label tag on a card", extras.tagText, extras.listContainer)
                assertReadable("$label drop target label", extras.onDropTarget, extras.dropTarget)
            }
        }
    }

    @Test
    fun folderColoursShowOnEveryGround() {
        for (seed in AccentSeed.entries) {
            for ((label, scheme) in schemes(seed)) {
                val extras = scheme.sheafExtras()
                for (color in FolderColor.entries) {
                    val tones = scheme.folderTones(color)
                    val name = "$label ${color.key}"
                    // An icon is a graphic: 3:1 against what it sits on (drawer, rail, card, picked card).
                    assertReadable("$name icon on the surface", tones.accent, scheme.surface, min = 3.0)
                    assertReadable("$name icon in the drawer", tones.accent, extras.ground, min = 3.0)
                    assertReadable("$name icon on a card", tones.accent, extras.listContainer, min = 3.0)
                    assertReadable("$name chip text", tones.onContainer, tones.container)
                    // A pinned card in the folder's colour still reads, its icon included.
                    val wash = scheme.folderWash(color)
                    assertReadable("$name title on its wash", scheme.onSurface, wash)
                    assertReadable("$name time on its wash", scheme.onSurfaceVariant, wash)
                    assertReadable("$name icon on its wash", tones.accent, wash, min = 3.0)
                }
            }
        }
    }

    private fun schemes(seed: AccentSeed): List<Pair<String, ColorScheme>> {
        val color = Color(seed.argb)
        return listOf(
            "${seed.name} light" to sheafColorScheme(color, dark = false),
            "${seed.name} dark" to sheafColorScheme(color, dark = true),
            "${seed.name} black" to sheafColorScheme(color, dark = true).pureBlack(),
        )
    }

    @Test
    fun theDefaultSeedIsVerdigris() {
        assertEquals(Color(AccentSeed.Verdigris.argb), SheafSeed)
    }

    @Test
    fun pureBlackKeepsCardsApartFromTheGround() {
        val black = sheafColorScheme(dark = true).pureBlack()
        assertEquals(Color.Black, black.surface)
        assertEquals(Color.Black, black.background)
        assertTrue(black.surfaceContainer.luminance() > black.surface.luminance())
        assertTrue(black.surfaceContainerHigh.luminance() > black.surfaceContainer.luminance())
    }
}
