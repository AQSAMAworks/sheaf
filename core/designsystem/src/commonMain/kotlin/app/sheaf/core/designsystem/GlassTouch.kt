// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Glass gives a little when it is pressed: it swells towards the finger as a drop would and springs back past its size.
 * The swelling is the same few dp whatever the pane's size, so a wide bar doesn't lurch.
 */
@Composable
fun Modifier.glassPress(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val swell = animateFloatAsState(if (pressed) 1f else 0f, spring(if (pressed) 0.6f else 0.42f, Spring.StiffnessMediumLow), label = "glass press")
    return graphicsLayer {
        val by = Swell.toPx() * swell.value
        if (size.width > 0f && size.height > 0f) {
            scaleX = 1f + by / size.width
            scaleY = 1f + by / size.height
        }
    }
}

private val Swell = 5.dp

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
