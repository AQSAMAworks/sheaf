// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.isRuntimeShaderSupported

/**
 * Where a page runs out under the controls at its top or, with [bottom], at its foot. Under glass the page goes out of
 * focus by degrees the nearer it gets to the edge, keeping its colours for the glass to catch; without glass, or where
 * the device can't blur by degrees (before Android 13), it fades into [ground]. It cuts off whatever is drawn in it, so
 * it goes on a box of its own behind the controls, or their shadows would end in a straight line. A pane that stands
 * beside others takes no [veil] of the ground's colour: the window's ground isn't one colour, so its sides would show.
 */
@Composable
fun Modifier.scrollEdge(ground: Color, bottom: Boolean = false, veil: Boolean = true): Modifier {
    val scene = LocalGlassScene.current
    if (!onGlass || scene == null || !isRuntimeShaderSupported()) {
        val fade = remember(ground, bottom) {
            if (bottom) {
                Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.36f to ground.copy(alpha = 0.94f), 1f to ground)
            } else {
                Brush.verticalGradient(0f to ground, 0.55f to ground.copy(alpha = 0.92f), 1f to ground.copy(alpha = 0f))
            }
        }
        return background(fade)
    }
    val effects: BackdropEffectScope.() -> Unit = remember(ground, bottom, veil) {
        {
            // Across and then down: two narrow passes are one wide blur.
            for (down in 0..1) {
                runtimeShaderEffect("scrollEdge$down", ScrollEdgeShader, "content") {
                    setFloatUniform("size", size.width, size.height)
                    setFloatUniform("along", 1f - down, down.toFloat())
                    setFloatUniform("bottom", if (bottom) 1f else 0f)
                    setFloatUniform("reach", EdgeBlur.toPx())
                    setFloatUniform("veil", if (down == 1 && veil) EdgeVeil else 0f)
                    setColorUniform("ground", ground)
                }
            }
        }
    }
    val view = rememberGlassView(scene)
    return glassView(view).drawPlainBackdrop(view, { RectangleShape }, effects)
}

/**
 * The edge behind controls in the same box, reaching a little past them over the page, so it is under way before the
 * first of them. Nothing without glass, where such controls have a ground of their own.
 */
@Composable
fun BoxScope.GlassEdge(ground: Color, bottom: Boolean = false) {
    if (!onGlass) return
    Box(
        Modifier
            .matchParentSize()
            .layout { measurable, room ->
                val more = EdgeLead.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(room.maxWidth, room.maxHeight + more))
                layout(room.maxWidth, room.maxHeight) { placeable.place(0, if (bottom) -more else 0) }
            }
            .scrollEdge(ground, bottom),
    )
}

private val EdgeLead = 20.dp

private val EdgeBlur = 11.dp

/** How much of the ground lies over the page at the very edge. */
private const val EdgeVeil = 0.62f

/**
 * A blur whose width grows towards the edge. It draws the page again whole rather than laying a see-through copy over
 * it, which would show both at once half way.
 */
private const val ScrollEdgeShader = """
uniform shader content;
uniform float2 size;
uniform float2 along;
uniform float bottom;
uniform float reach;
uniform float veil;
layout(color) uniform half4 ground;

half4 main(float2 coord) {
    float at = coord.y / size.y;
    float near = bottom > 0.5 ? at : 1.0 - at;
    float amount = smoothstep(0.0, 0.8, near);
    half4 page;
    if (reach * amount < 0.5) {
        // Where nothing is blurred yet, which is much of it, the page is read once and not eleven times.
        page = content.eval(coord);
    } else {
        float2 stride = along * (reach * amount / 5.0);
        half4 sum = half4(0.0);
        float total = 0.0;
        for (int i = -5; i <= 5; i++) {
            float weight = exp(-float(i * i) / 10.2);
            sum += content.eval(clamp(coord + stride * float(i), float2(0.5), size - 0.5)) * weight;
            total += weight;
        }
        page = sum / total;
    }
    float cover = veil * smoothstep(0.1, 1.0, near);
    // A little noise, below what an eye can see, keeps the slow fade from breaking into bands.
    float grain = (fract(sin(dot(coord, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    return half4(mix(page.rgb, ground.rgb, cover) + grain * veil, page.a);
}
"""
