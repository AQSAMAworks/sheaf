// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class SheafShapes(
    val card: RoundedCornerShape = RoundedCornerShape(12.dp),
    /** The search field under a large title. */
    val field: RoundedCornerShape = RoundedCornerShape(10.dp),
    val pill: RoundedCornerShape = RoundedCornerShape(percent = 50),
    val fab: RoundedCornerShape = RoundedCornerShape(20.dp),
    val checkbox: RoundedCornerShape = RoundedCornerShape(5.dp),
    val tag: RoundedCornerShape = RoundedCornerShape(6.dp),
    val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
)

/** Spacing and touch targets. Every interactive element is at least [minTouch]. */
object SheafDimens {
    val screenPadding: Dp = 16.dp
    /** Height of a row in a grouped card. */
    val row: Dp = 48.dp
    val gap: Dp = 10.dp
    val minTouch: Dp = 44.dp
    val fab: Dp = 60.dp
    val dockControl: Dp = 52.dp
    val pillHeight: Dp = 36.dp
    val hairline: Dp = 1.dp
}
