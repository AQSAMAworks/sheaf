// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.window.PopupProperties

/**
 * A menu under the control that opened it: Material's, with the round corners the app's cards and the menus at the
 * caret have, on a surface that stands off a note's page and off a card, in light and in dark.
 */
@Composable
fun SheafMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    offset: DpOffset = DpOffset.Zero,
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        properties = properties,
        shape = MaterialTheme.shapes.large,
        containerColor = SheafTheme.extras.menu,
        content = content,
    )
}
