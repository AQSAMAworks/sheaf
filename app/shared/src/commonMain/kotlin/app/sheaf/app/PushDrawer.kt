// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DismissibleDrawerSheet
import androidx.compose.material3.DismissibleNavigationDrawer
import androidx.compose.material3.DrawerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.windowGround

/**
 * A phone's drawer, which lies under the page and not over it: opening pushes the page aside, and it lifts off as a
 * rounded card with its edge still in view to tap or drag back. The page follows the finger all the way.
 */
@Composable
internal fun PushDrawer(
    drawer: DrawerState,
    width: Dp,
    gesturesEnabled: Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
    page: @Composable () -> Unit,
) {
    val strings = SheafTheme.strings
    val scrim = MaterialTheme.colorScheme.scrim
    val full = with(LocalDensity.current) { width.toPx() }
    // 0 shut, 1 open, read while drawing so a drag doesn't recompose the page.
    val opened = { if (drawer.currentOffset.isNaN()) (if (drawer.isOpen) 1f else 0f) else (1f + drawer.currentOffset / full).coerceIn(0f, 1f) }
    DismissibleNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = gesturesEnabled,
        modifier = Modifier.windowGround(),
        drawerContent = {
            DismissibleDrawerSheet(drawerState = drawer, modifier = Modifier.width(width), drawerContainerColor = onWindowGround) { content() }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        val open = opened()
                        val scale = 1f - 0.06f * open
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin.Center
                        shape = RoundedCornerShape(32.dp.toPx() * open)
                        clip = open > 0f
                        shadowElevation = 16.dp.toPx() * open
                    }
                    .drawWithContent {
                        drawContent()
                        val open = opened()
                        if (open > 0f) drawRect(scrim, alpha = 0.16f * open)
                    },
            ) { page() }
            if (drawer.isOpen) {
                Box(
                    Modifier.fillMaxSize()
                        .semantics {
                            contentDescription = strings.close
                            onClick { onClose(); true }
                        }
                        .pointerInput(onClose) { detectTapGestures { onClose() } },
                )
            }
        }
    }
}
