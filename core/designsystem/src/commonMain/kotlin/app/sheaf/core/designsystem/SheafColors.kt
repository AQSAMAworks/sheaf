// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme

/** Sheaf's own seed, a deep verdigris, for every place the wallpaper doesn't give the colours. */
val SheafSeed: Color = Color(0xFF3B6B5A)

/**
 * The Material 3 scheme grown from [seed] (tonal spot, the system's own default style), so desktop and older
 * Android look like Material You with Sheaf's colour. Every role pair keeps Material's contrast guarantees.
 */
fun sheafColorScheme(seed: Color = SheafSeed, dark: Boolean): ColorScheme =
    dynamicColorScheme(seedColor = seed, isDark = dark, isAmoled = false, style = PaletteStyle.TonalSpot)

/**
 * The dark scheme on a true black ground: the surface and background go black and each container steps down one
 * tone, so cards still stand out from the ground.
 */
fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = surfaceContainerLowest,
    surfaceContainer = surfaceContainerLow,
    surfaceContainerHigh = surfaceContainer,
    surfaceContainerHighest = surfaceContainerHigh,
)

/** Roles Material 3 has no name for. Read them through `SheafTheme.extras`. */
@Immutable
data class SheafExtras(
    /** Behind a search match, in lists and in a note. */
    val mark: Color,
    /** Text on [mark]. */
    val onMark: Color,
    /** The ruled lines or grid behind a note's text. */
    val paperLine: Color,
    /** A ticked to-do's text. */
    val checkedText: Color,
    /**
     * Rows and cards in a list, on the pane's surface: two container steps up in light, the highest container in
     * dark (where tones sit closer together), so a card reads as a card against the ground in either, and stays
     * apart from the search bar's own tone.
     */
    val listContainer: Color = Color.Unspecified,
    /** The closed search bar and the selection bar over a list: a step past the cards in light as in dark. */
    val searchBar: Color = Color.Unspecified,
    /**
     * A hashtag under a note: the tertiary hue where it reads at 4.5:1 or more on a list card and on a picked
     * (secondary container) card, else the deeper tertiary-container ink, else the plain variant ink.
     */
    val tagText: Color = Color.Unspecified,
    /**
     * Pinned notes' cards: the list card washed with a little primary, so what is pinned reads apart from the
     * recent notes at a glance while keeping every card's text readable (checked in `ContrastTest`).
     */
    val pinnedContainer: Color = Color.Unspecified,
    /** A drop target a dragged note is over: the folder or view lights up in the primary container. */
    val dropTarget: Color = Color.Unspecified,
    val onDropTarget: Color = Color.Unspecified,
)

fun ColorScheme.sheafExtras(): SheafExtras {
    val dark = surface.luminance() < 0.5f
    val card = if (dark) surfaceContainerHighest else surfaceContainerHigh
    val tag = listOf(tertiary, onTertiaryContainer, onSurfaceVariant)
        .firstOrNull { contrastRatio(it, card) >= 4.5 && contrastRatio(it, secondaryContainer) >= 4.5 }
        ?: onSurface
    return SheafExtras(
        mark = tertiaryContainer,
        onMark = onTertiaryContainer,
        paperLine = outlineVariant.copy(alpha = 0.4f),
        checkedText = onSurfaceVariant,
        listContainer = card,
        searchBar = if (dark) surfaceBright else surfaceContainerHighest,
        tagText = tag,
        pinnedContainer = primary.copy(alpha = if (dark) 0.10f else 0.07f).compositeOver(card),
        dropTarget = primaryContainer,
        onDropTarget = onPrimaryContainer,
    )
}

/** The WCAG 2.x contrast ratio between two opaque colours, from 1 to 21. */
fun contrastRatio(a: Color, b: Color): Double {
    val l1 = a.luminance().toDouble()
    val l2 = b.luminance().toDouble()
    return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
}

/**
 * The older names of Sheaf's colour roles, mapped onto the Material 3 scheme. New code reads
 * `MaterialTheme.colorScheme` and [SheafExtras]; these stay so screens can move over one at a time.
 */
@Immutable
data class SheafColors(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val border: Color,
    val divider: Color,
    val control: Color,
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val selected: Color,
    val onSelected: Color,
    val track: Color,
    val mark: Color,
    val swipePin: Color,
    val swipeMove: Color,
    val swipeDelete: Color,
    val isDark: Boolean,
)

fun ColorScheme.toSheafColors(dark: Boolean): SheafColors = SheafColors(
    background = surface,
    surface = surfaceContainer,
    surfaceRaised = surfaceContainerHigh,
    ink = onSurface,
    inkSecondary = onSurfaceVariant,
    inkMuted = onSurfaceVariant,
    border = outlineVariant,
    divider = outlineVariant,
    control = outline,
    accent = primary,
    onAccent = onPrimary,
    accentText = primary,
    accentSoft = primaryContainer,
    selected = secondaryContainer,
    onSelected = onSecondaryContainer,
    track = surfaceContainerHighest,
    mark = tertiaryContainer,
    swipePin = secondaryContainer,
    swipeMove = tertiaryContainer,
    swipeDelete = errorContainer,
    isDark = dark,
)
