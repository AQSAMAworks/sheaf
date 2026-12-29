// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DismissibleDrawerSheet
import androidx.compose.material3.DismissibleNavigationDrawer
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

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
    /** Returns once there is time to put the drawer together; asked for sooner, it is there sooner. */
    awaitCalm: suspend () -> Unit,
    content: @Composable () -> Unit,
    /** What lies over the page and goes aside with it. */
    overPage: @Composable () -> Unit = {},
    page: @Composable () -> Unit,
) {
    val strings = SheafTheme.strings
    val scrim = MaterialTheme.colorScheme.scrim
    val full = with(LocalDensity.current) { width.toPx() }
    // 0 shut, 1 open, read while drawing so a drag doesn't recompose the page.
    val opened = { if (drawer.currentOffset.isNaN()) (if (drawer.isOpen) 1f else 0f) else (1f + drawer.currentOffset / full).coerceIn(0f, 1f) }
    // The first screen doesn't show it, so it isn't part of what that screen waits for.
    var built by remember { mutableStateOf(drawer.isOpen) }
    LaunchedEffect(Unit) {
        val calm = launch { awaitCalm() }
        val asked = launch { snapshotFlow { drawer.targetValue == DrawerValue.Open || opened() > 0f }.first { it } }
        select { calm.onJoin { }; asked.onJoin { } }
        calm.cancel()
        asked.cancel()
        built = true
    }
    DismissibleNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = gesturesEnabled,
        modifier = Modifier.windowGround(),
        drawerContent = {
            DismissibleDrawerSheet(drawerState = drawer, modifier = Modifier.width(width), drawerContainerColor = onWindowGround) { if (built) content() else Spacer(Modifier.fillMaxSize()) }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            // Aside, the page is one picture that the GPU has: a frame of the movement places it, rounds its corners and
            // darkens it, and draws nothing of it again.
            val aside by remember(drawer) { derivedStateOf { opened() > 0f } }
            val outline = remember { Path() }
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer()
                    .drawWithContent {
                        val open = opened()
                        if (open == 0f) return@drawWithContent drawContent()
                        scale(1f - (1f - ASIDE_SCALE) * open) {
                            val corner = AsideCorner.toPx() * open
                            shade(corner, open)
                            outline.rewind()
                            outline.addRoundRect(RoundRect(size.toRect(), CornerRadius(corner)))
                            clipPath(outline) {
                                this@drawWithContent.drawContent()
                                drawRect(scrim, alpha = 0.16f * open)
                            }
                        }
                    }
                    .graphicsLayer { compositingStrategy = if (aside) CompositingStrategy.Offscreen else CompositingStrategy.Auto },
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
            overPage()
        }
    }
}

/**
 * The page's shadow on what it was pushed off, as a few widening outlines: a shadow with a blur is worked out anew for
 * every frame in which the page is another size.
 */
private fun DrawScope.shade(corner: Float, open: Float) {
    for (ring in 1..SHADE_RINGS) {
        val out = ring * 3.dp.toPx() * open
        drawRoundRect(
            Color.Black,
            Offset(-out, -out + 2.dp.toPx() * open),
            Size(size.width + out * 2, size.height + out * 2),
            CornerRadius(corner + out),
            alpha = 0.035f * open,
        )
    }
}

private const val SHADE_RINGS = 5

/** How large the page is, and how round its corners are, while it lies aside. */
internal const val ASIDE_SCALE = 0.94f
internal val AsideCorner = 32.dp
