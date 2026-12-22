// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** A short label on one line in a fixed place: it gets a little smaller, down to [smallest], before it loses letters. */
@Composable
fun FittedLabel(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, smallest: TextUnit = 11.sp) {
    Text(
        text,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = smallest, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        modifier = modifier,
    )
}

/**
 * Leaves a label out, with its padding, where it would get less than [least] of what it needs: an icon alone in the
 * middle reads better than an icon and two letters. What it labels must keep its name for a screen reader.
 */
fun Modifier.onlyWithRoom(least: Dp = Dp.Infinity): Modifier = layout { measurable, constraints ->
    val wanted = measurable.maxIntrinsicWidth(constraints.maxHeight)
    if (constraints.maxWidth < (if (least == Dp.Infinity) wanted else minOf(wanted, least.roundToPx()))) {
        layout(0, 0) {}
    } else {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}
