// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** How many surfaces with a pinch of their own are being touched. Written and read only while touches are handed out. */
private var keeping = 0

/** Whether two fingers belong to something inside the page now, and not to the page (see [keepsPinch]). */
val pinchKept: Boolean get() = keeping > 0

/** For a canvas, a map or a picture inside a page: what two fingers do on it is its own, and never the page's. */
fun Modifier.keepsPinch(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        keeping++
        try {
            while (awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }) Unit
        } finally {
            keeping--
        }
    }
}
