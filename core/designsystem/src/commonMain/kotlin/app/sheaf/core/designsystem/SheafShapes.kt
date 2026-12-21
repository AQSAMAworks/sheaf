// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive's corner scale as Sheaf uses it: chips 8, thumbnails 12, cards 20 (the expressive step up
 * from 16, so a card reads softer than the list groups), sheets and dialogs 28, and the increased steps for hero
 * cards and illustrations; the search bar is fully round.
 */
val SheafMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
    largeIncreased = RoundedCornerShape(24.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

/** The older shape names, kept on the Material scale while screens move to `MaterialTheme.shapes`. */
@Immutable
data class SheafShapes(
    val card: RoundedCornerShape = RoundedCornerShape(12.dp),
    val field: RoundedCornerShape = RoundedCornerShape(percent = 50),
    val pill: RoundedCornerShape = RoundedCornerShape(percent = 50),
    val fab: RoundedCornerShape = RoundedCornerShape(16.dp),
    val checkbox: RoundedCornerShape = RoundedCornerShape(4.dp),
    val tag: RoundedCornerShape = RoundedCornerShape(8.dp),
    val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
)

/** Spacing and touch targets. Every interactive element is at least [minTouch]. */
object SheafDimens {
    val screenPadding: Dp = 16.dp
    val row: Dp = 56.dp
    val gap: Dp = 8.dp
    val minTouch: Dp = 48.dp
    val fab: Dp = 56.dp
    val dockControl: Dp = 48.dp
    val pillHeight: Dp = 32.dp
    val hairline: Dp = 1.dp

    /** The widest a note's text runs, so long lines stay readable on wide windows. */
    val textColumn: Dp = 720.dp
}
