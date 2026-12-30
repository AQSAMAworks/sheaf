// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import kotlin.math.abs
import kotlin.math.tanh
import kotlinx.coroutines.launch

/**
 * Glass gives a little when it is pressed: it swells towards the finger as a drop would, leans after it as it slides,
 * drawn out that way and thinner across, and springs back past its shape when it is let go. The swelling is the same few
 * dp whatever the pane's size, so a wide bar doesn't lurch, and it never leaves its place by more than a few dp more.
 */
@Composable
fun Modifier.glassPress(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val swell = animateFloatAsState(if (pressed) 1f else 0f, spring(if (pressed) 0.6f else 0.42f, Spring.StiffnessMediumLow), label = "glass press")
    val lean = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    return pointerInput(Unit) {
        awaitEachGesture {
            // Only looked at: the press belongs to what is on the glass, and a drag to whatever scrolls.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed || change.isConsumed) break
                val to = pull(change.position - down.position, PullReach.toPx())
                if (to != lean.targetValue) scope.launch { lean.animateTo(to, spring(0.8f, Spring.StiffnessMedium)) }
            }
            if (lean.targetValue != Offset.Zero) scope.launch { lean.animateTo(Offset.Zero, spring(0.38f, Spring.StiffnessMediumLow)) }
        }
    }.graphicsLayer {
        val by = Swell.toPx() * swell.value
        if (size.width > 0f && size.height > 0f) {
            // Half of the pull moves the pane and the rest draws it out, so its far side stays behind.
            val most = Lean.toPx()
            val dx = lean.value.x * most
            val dy = lean.value.y * most
            translationX = dx * 0.6f
            translationY = dy * 0.6f
            scaleX = 1f + (by + abs(dx) * 0.8f - abs(dy) * 0.4f) / size.width
            scaleY = 1f + (by + abs(dy) * 0.8f - abs(dx) * 0.4f) / size.height
        }
    }
}

/** How far a drag of [by] pulls the glass, as a share of the most it gives: easily at first and then hardly any more. */
internal fun pull(by: Offset, reach: Float): Offset {
    val far = by.getDistance()
    return if (far < 0.5f || reach <= 0f) Offset.Zero else by / far * tanh(far / reach)
}

private val Swell = 5.dp
private val Lean = 9.dp
private val PullReach = 90.dp

/** Light spreading through the glass from where it is touched, and the quieter marks of a pointer and of the keyboard. */
internal data class GlassGlow(val ink: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = GlassGlowNode(interactionSource, ink)
}

private class GlassGlowNode(private val source: InteractionSource, private val ink: Color) : Modifier.Node(), DrawModifierNode {
    private val glow = Animatable(0f)
    private var at by mutableStateOf(Offset.Unspecified)
    private var hovers by mutableIntStateOf(0)
    private var focuses by mutableIntStateOf(0)

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { change ->
                when (change) {
                    is PressInteraction.Press -> {
                        at = change.pressPosition
                        launch { glow.animateTo(1f, tween(110)) }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> launch { glow.animateTo(0f, tween(420)) }
                    is HoverInteraction.Enter -> hovers++
                    is HoverInteraction.Exit -> hovers--
                    is FocusInteraction.Focus -> focuses++
                    is FocusInteraction.Unfocus -> focuses--
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val quiet = (if (focuses > 0) 0.12f else 0f) + (if (hovers > 0) 0.06f else 0f)
        if (quiet > 0f) drawRect(ink, alpha = quiet)
        val now = glow.value
        if (now > 0f && at != Offset.Unspecified) {
            // Over a light pane white can't be seen to brighten, so the ink shades it instead.
            val bright = ink.luminance() < 0.4f
            val color = if (bright) ink.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.24f)
            val reach = maxOf(size.width.coerceAtMost(size.height * 2.4f), size.height) * (0.6f + 0.5f * now)
            drawRect(
                Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center = at, radius = reach),
                alpha = now,
                blendMode = if (bright) BlendMode.SrcOver else BlendMode.Plus,
            )
        }
        drawContent()
    }
}
