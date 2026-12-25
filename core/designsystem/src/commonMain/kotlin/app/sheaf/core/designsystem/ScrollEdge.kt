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
    val lowPower = app.sheaf.core.designsystem.motion.LocalLowPower.current
    if (!onGlass || scene == null || lowPower || !isRuntimeShaderSupported()) {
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
            // Single vertical progressive blur pass (5 taps) keeps the glass edge soft at a fraction of 2-pass GPU cost.
            runtimeShaderEffect("scrollEdge", ScrollEdgeShader, "content") {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("bottom", if (bottom) 1f else 0f)
                setFloatUniform("reach", EdgeBlur.toPx())
                setFloatUniform("veil", if (veil) EdgeVeil else 0f)
                setColorUniform("ground", ground)
            }
        }
    }
    return drawPlainBackdrop(scene, { RectangleShape }, effects)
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

private val EdgeBlur = 10.dp

/** How much of the ground lies over the page at the very edge. */
private const val EdgeVeil = 0.62f

/**
 * Single-pass 5-tap vertical progressive blur towards the screen edge, tuned for locked 120fps on mobile GPUs.
 */
private const val ScrollEdgeShader = """
uniform shader content;
uniform float2 size;
uniform float bottom;
uniform float reach;
uniform float veil;
layout(color) uniform half4 ground;

half4 main(float2 coord) {
    float at = coord.y / size.y;
    float near = bottom > 0.5 ? at : 1.0 - at;
    float amount = smoothstep(0.0, 0.8, near);
    half4 page;
    if (amount < 0.02) {
        page = content.eval(clamp(coord, float2(0.5), size - 0.5));
    } else {
        float stepY = reach * amount * 0.5;
        half4 c0 = content.eval(clamp(coord, float2(0.5), size - 0.5));
        half4 c1 = content.eval(clamp(coord + float2(0.0, stepY), float2(0.5), size - 0.5));
        half4 c2 = content.eval(clamp(coord - float2(0.0, stepY), float2(0.5), size - 0.5));
        half4 c3 = content.eval(clamp(coord + float2(0.0, stepY * 2.0), float2(0.5), size - 0.5));
        half4 c4 = content.eval(clamp(coord - float2(0.0, stepY * 2.0), float2(0.5), size - 0.5));
        page = c0 * 0.32 + (c1 + c2) * 0.24 + (c3 + c4) * 0.10;
    }
    float cover = veil * smoothstep(0.1, 1.0, near);
    return half4(mix(page.rgb, ground.rgb, cover), page.a);
}
"""
