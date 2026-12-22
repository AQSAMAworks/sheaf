// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

internal actual fun Modifier.claimsEdge(): Modifier = systemGestureExclusion()

// Android keeps only 200dp of each edge for an app that asks, unless the navigation bar is hidden until it is swiped for.
@Composable
internal actual fun Modifier.claimsPage(): Modifier {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    DisposableEffect(window, view) {
        // With buttons instead of gestures the edges are free already, and the buttons are the way back.
        val sides = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemGestures())
        val byGestures = sides != null && (sides.left > 0 || sides.right > 0)
        val bars = if (window != null && byGestures) WindowCompat.getInsetsController(window, view) else null
        val before = bars?.systemBarsBehavior
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.navigationBars())
        onDispose {
            if (bars != null) {
                bars.show(WindowInsetsCompat.Type.navigationBars())
                if (before != null) bars.systemBarsBehavior = before
            }
        }
    }
    return systemGestureExclusion()
}
