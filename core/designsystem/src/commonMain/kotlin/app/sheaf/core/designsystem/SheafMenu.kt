// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties

/**
 * A menu under the control that opened it: Material's, with the round corners the app's cards and the menus at the
 * caret have, on a surface that stands off a note's page and off a card, in light and in dark. Glass where there is glass.
 */
@Composable
fun SheafMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    offset: DpOffset = DpOffset.Zero,
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    val window = LocalGlassWindow.current.takeIf { glassChosen }
    KeepGlassRecording(window, active = expanded && window != null)
    val shape = MaterialTheme.shapes.large
    val solid = SheafTheme.extras.menu
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        properties = properties,
        modifier = if (window != null) Modifier.glass(shape, solid, GlassDepth.Card, scene = window) else Modifier,
        shape = shape,
        containerColor = if (window != null) Color.Transparent else solid,
        shadowElevation = if (window != null) 0.dp else MenuDefaults.ShadowElevation,
        content = content,
    )
}
