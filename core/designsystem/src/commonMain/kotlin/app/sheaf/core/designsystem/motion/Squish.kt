// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Gives under the finger: sinks a little as it is pressed and springs back past its size when it is let go, so that a
 * press is felt by the eye as a key is by the hand. It sinks the same few [depth] whatever its size, so a wide row
 * doesn't lurch and a small button isn't left standing.
 *
 * With [tilt] it also leans, that many degrees at most, towards the corner that is pressed, as a card lying on
 * something soft would.
 *
 * It only watches the finger and takes nothing from whatever is being pressed, so it goes on anything, before the
 * modifier that makes it clickable. A press that turns into a scroll or a drag is let go of, and of two that lie in each
 * other only the inner one gives.
 */
fun Modifier.squish(depth: Dp = 3.dp, tilt: Float = 0f, enabled: Boolean = true): Modifier =
    if (enabled) this then SquishElement(depth, tilt) else this

private data class SquishElement(val depth: Dp, val tilt: Float) : ModifierNodeElement<SquishNode>() {
    override fun create() = SquishNode(depth, tilt)

    override fun update(node: SquishNode) {
        node.depth = depth
        node.tilt = tilt
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "squish"
        properties["depth"] = depth
        properties["tilt"] = tilt
    }
}

private class SquishNode(var depth: Dp, var tilt: Float) : DelegatingNode(), LayoutModifierNode {
    private val press = Animatable(0f)
    private var at = Offset.Zero
    private var moving: Job? = null

    init {
        delegate(
            SuspendingPointerInputModifierNode {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    // The innermost hears of it first.
                    if (Pressed.isTaken(down)) return@awaitEachGesture
                    Pressed.take(down)
                    at = Offset(down.position.x / size.width.coerceAtLeast(1), down.position.y / size.height.coerceAtLeast(1))
                    sink()
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id }
                        if (change == null || (change.pressed && change.isConsumed)) {
                            rise(tapped = false)
                            break
                        }
                        if (!change.pressed) {
                            rise(tapped = true)
                            break
                        }
                    }
                }
            },
        )
    }

    private fun sink() {
        if (lowPowerMotion) return
        moving?.cancel()
        moving = coroutineScope.launch {
            // Long enough that a list set moving by a flick doesn't flinch.
            delay(SINK_AFTER_MS)
            press.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 1100f))
        }
    }

    private fun rise(tapped: Boolean) {
        if (lowPowerMotion && press.value == 0f) return
        moving?.cancel()
        moving = coroutineScope.launch {
            if (tapped && !lowPowerMotion) {
                // A quick tap is over before the sinking began, and is the one that most needs to be seen.
                if (press.value < SEEN) press.animateTo(SEEN, tween(70))
                press.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 420f))
            } else {
                press.animateTo(0f, spring(dampingRatio = 1f, stiffness = 700f))
            }
        }
    }

    override fun onDetach() {
        // Whatever was half pressed as it left is whole when it comes back.
        moving = null
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val by = press.value
                if (by == 0f) return@placeWithLayer
                val across = maxOf(size.width, size.height)
                if (across <= 0f) return@placeWithLayer
                val scale = 1f - (2 * depth.toPx() / across).coerceAtMost(MOST) * by
                scaleX = scale
                scaleY = scale
                if (tilt != 0f && !lowPowerMotion) {
                    cameraDistance = 14f * density
                    rotationY = (at.x - 0.5f) * 2f * tilt * by
                    rotationX = (0.5f - at.y) * 2f * tilt * by
                }
            }
        }
    }
}

/** The press that something has already answered. Every finger is heard on the one thread of the screen. */
private object Pressed {
    private var id: PointerId? = null
    private var time = 0L

    fun isTaken(down: PointerInputChange) = down.id == id && down.uptimeMillis == time

    fun take(down: PointerInputChange) {
        id = down.id
        time = down.uptimeMillis
    }
}

private const val SINK_AFTER_MS = 35L

/** How far down a tap goes at least before it comes back. */
private const val SEEN = 0.8f

/** The most of its size anything gives. */
private const val MOST = 0.1f
