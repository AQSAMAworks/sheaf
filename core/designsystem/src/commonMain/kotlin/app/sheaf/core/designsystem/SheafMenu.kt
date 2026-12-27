// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties

/**
 * A menu under the control that opened it: Material's, with the round corners the app's cards and the menus at the
 * caret have, on a surface that stands off a note's page and off a card, in light and in dark. Glass where there is glass.
 * In a [MenuBox] its [SheafMenuItem]s can be slid over by the finger that opened it.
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
    LookThrough(window.takeIf { expanded })
    val shape = MaterialTheme.shapes.large
    val solid = SheafTheme.extras.menu
    val scroll = rememberScrollState()
    val slide = LocalHoldSlide.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        // Taking the focus would take the finger away from what it holds, so the menu waits for it to be lifted.
        properties = if (slide?.active == true && properties.focusable) PopupProperties(focusable = false) else properties,
        modifier = Modifier
            .onGloballyPositioned { slide?.menu = it }
            .then(if (window != null) Modifier.glass(shape, solid, GlassDepth.Card, scene = window) else Modifier),
        scrollState = scroll,
        shape = shape,
        containerColor = if (window != null) Color.Transparent else solid,
        shadowElevation = if (window != null) 0.dp else MenuDefaults.ShadowElevation,
    ) { SlideMenu(scroll) { content() } }
}
