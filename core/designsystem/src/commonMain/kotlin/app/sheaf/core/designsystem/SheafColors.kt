// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Sheaf's semantic color roles. Components read these, never raw hex values, so light and dark
 * stay one design. Values come from the approved mockups: a near-white paper ground, near-black
 * ink, zinc greys for secondary text, hairline borders instead of shadows, and one cobalt accent.
 */
@Immutable
data class SheafColors(
    /** Screen ground. */
    val background: Color,
    /** Cards, sheets, the search pill. */
    val surface: Color,
    /** A pressed or selected surface. */
    val surfaceRaised: Color,
    /** Primary text and icons. */
    val ink: Color,
    /** Body text one step quieter than [ink]: previews, list subtitles. */
    val inkSecondary: Color,
    /** Labels, timestamps, counts. Still passes 4.5:1 on [background]. */
    val inkMuted: Color,
    /** Hairline around cards. */
    val border: Color,
    /** Hairline between list rows and above the dock. */
    val divider: Color,
    /** Outline of an unchecked checkbox. */
    val control: Color,
    /** The one accent: the new-note button, checked boxes, links, progress. */
    val accent: Color,
    /** Text and icons placed on [accent]. */
    val onAccent: Color,
    /** Accent used as text on [background] (links, counts, tags). */
    val accentText: Color,
    /** Quiet accent wash behind tags and selections. */
    val accentSoft: Color,
    /** Selected filter pill. */
    val selected: Color,
    /** Text on [selected]. */
    val onSelected: Color,
    /** Empty part of a progress bar. */
    val track: Color,
    /** Behind a search match. */
    val mark: Color,
    val isDark: Boolean,
)

val LightSheafColors = SheafColors(
    background = Color(0xFFFAFAF9),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFF2F2F0),
    ink = Color(0xFF18181B),
    inkSecondary = Color(0xFF52525B),
    inkMuted = Color(0xFF71717A),
    border = Color(0xFFE7E7E4),
    divider = Color(0xFFECECE9),
    control = Color(0xFF8E8E96),
    accent = Color(0xFF2563EB),
    onAccent = Color(0xFFFFFFFF),
    accentText = Color(0xFF2563EB),
    accentSoft = Color(0xFFEEF3FE),
    selected = Color(0xFF18181B),
    onSelected = Color(0xFFFFFFFF),
    track = Color(0xFFEEF0F3),
    mark = Color(0xFFFEF3C7),
    isDark = false,
)

val DarkSheafColors = SheafColors(
    background = Color(0xFF0E0F11),
    surface = Color(0xFF17181B),
    surfaceRaised = Color(0xFF1F2024),
    ink = Color(0xFFEDEDEF),
    inkSecondary = Color(0xFFC9C9CF),
    inkMuted = Color(0xFF8E8E98),
    border = Color(0xFF26272B),
    divider = Color(0xFF222327),
    control = Color(0xFF6B6B75),
    accent = Color(0xFF3B6CF0),
    onAccent = Color(0xFFFFFFFF),
    accentText = Color(0xFF86A8FF),
    accentSoft = Color(0xFF1A2440),
    selected = Color(0xFFEDEDEF),
    onSelected = Color(0xFF0E0F11),
    track = Color(0xFF26272B),
    mark = Color(0xFF4A3A10),
    isDark = true,
)
