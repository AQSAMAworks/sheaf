// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import kotlin.math.abs

/**
 * A drag that sets off up or down. By touch, one that goes sideways first is left alone until the finger lifts: it is
 * on its way somewhere else, such as Android's Back, which begins at the same edge of the screen.
 */
internal suspend fun PointerInputScope.detectUprightDrag(
    onStart: (Offset) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
    onMove: (PointerInputChange) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val mouse = down.type == PointerType.Mouse
    val slop = if (mouse) 1f else viewConfiguration.touchSlop
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
        if (!change.pressed || change.isConsumed) return@awaitEachGesture
        val moved = change.position - down.position
        if (moved.getDistance() < slop) continue
        if (!mouse && abs(moved.x) > abs(moved.y)) return@awaitEachGesture
        onStart(down.position)
        onMove(change)
        break
    }
    if (drag(down.id, onMove)) onEnd() else onCancel()
}
