// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Sheaf's semantic color roles. Components read these, never raw hex values, so light and dark
 * stay one design. The layout follows the grouped style of the classic notes apps: a grey ground with
 * white cards in light, true black with dark grey cards in dark, hairline separators and one warm gold
 * accent. Every text color passes 4.5:1 on both ground and card; icons and controls pass 3:1.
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
    /** Swipe actions on a note row: pin, move to a folder, delete. White icons sit on them. */
    val swipePin: Color,
    val swipeMove: Color,
    val swipeDelete: Color,
    val isDark: Boolean,
)

val LightSheafColors = SheafColors(
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFE5E5EA),
    ink = Color(0xFF1C1C1E),
    inkSecondary = Color(0xFF48484A),
    inkMuted = Color(0xFF636366),
    border = Color(0xFFE5E5EA),
    divider = Color(0xFFD8D8DC),
    control = Color(0xFF8E8E93),
    accent = Color(0xFF966A00),
    onAccent = Color(0xFFFFFFFF),
    accentText = Color(0xFF8A6200),
    accentSoft = Color(0xFFFFF4D6),
    selected = Color(0xFF1C1C1E),
    onSelected = Color(0xFFFFFFFF),
    track = Color(0xFFE5E5EA),
    mark = Color(0xFFFFE58A),
    swipePin = Color(0xFFC2410C),
    swipeMove = Color(0xFF6D28D9),
    swipeDelete = Color(0xFFDC2626),
    isDark = false,
)

val DarkSheafColors = SheafColors(
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceRaised = Color(0xFF2C2C2E),
    ink = Color(0xFFF2F2F7),
    inkSecondary = Color(0xFFC7C7CC),
    inkMuted = Color(0xFF98989F),
    border = Color(0xFF2C2C2E),
    divider = Color(0xFF38383A),
    control = Color(0xFF8E8E93),
    accent = Color(0xFFFFD60A),
    onAccent = Color(0xFF1C1C1E),
    accentText = Color(0xFFFFD60A),
    accentSoft = Color(0xFF3A3000),
    selected = Color(0xFFF2F2F7),
    onSelected = Color(0xFF000000),
    track = Color(0xFF2C2C2E),
    mark = Color(0xFF5C4A00),
    swipePin = Color(0xFFC2410C),
    swipeMove = Color(0xFF6D28D9),
    swipeDelete = Color(0xFFDC2626),
    isDark = true,
)
