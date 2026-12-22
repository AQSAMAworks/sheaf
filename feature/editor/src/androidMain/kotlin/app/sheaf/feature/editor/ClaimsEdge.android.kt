// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import android.view.View
import android.view.Window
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
import java.util.WeakHashMap

internal actual fun Modifier.claimsEdge(): Modifier = systemGestureExclusion()

// Android keeps only 200dp of each edge for an app that asks, unless the navigation bar is hidden until it is swiped for.
@Composable
internal actual fun Modifier.claimsPage(): Modifier {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    DisposableEffect(window, view) {
        window?.let { HiddenBar.claim(it, view) }
        onDispose { window?.let { HiddenBar.release(it, view) } }
    }
    return systemGestureExclusion()
}

/** The navigation bar of each window with a page being written on. Two pages can overlap while one fades into the next. */
private object HiddenBar {
    private class Claim(val behavior: Int) {
        var pages = 0
    }

    private val claims = WeakHashMap<Window, Claim>()

    fun claim(window: Window, view: View) {
        val claim = claims.getOrPut(window) {
            // With buttons instead of gestures the edges are free already, and the buttons are the way back.
            val sides = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.systemGestures())
            if (sides == null || sides.left == 0 || sides.right == 0) return
            val bars = WindowCompat.getInsetsController(window, view)
            Claim(bars.systemBarsBehavior).also {
                bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                bars.hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
        claim.pages++
    }

    fun release(window: Window, view: View) {
        val claim = claims[window] ?: return
        if (--claim.pages > 0) return
        claims -= window
        val bars = WindowCompat.getInsetsController(window, view)
        bars.show(WindowInsetsCompat.Type.navigationBars())
        bars.systemBarsBehavior = claim.behavior
    }
}
