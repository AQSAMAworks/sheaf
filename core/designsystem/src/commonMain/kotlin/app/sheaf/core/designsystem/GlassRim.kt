// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.RuntimeShaderCache
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlin.math.PI

/**
 * How the edge of a pane takes the light: sharp where it faces the light, softer where the light leaves on the far
 * side, and only a trace along the rest, so the pane reads as having a thickness and not as having an outline.
 * [angle] is where the light travels to, in degrees. Without shaders (before Android 13) it is an even, fainter line.
 */
@Immutable
internal data class GlassRim(private val light: Color, private val angle: Float) : HighlightStyle {
    override val color: Color get() = if (isRuntimeShaderSupported()) light else light.copy(alpha = light.alpha * 0.5f)
    override val blendMode: BlendMode get() = BlendMode.Plus

    override fun DrawScope.createShader(shape: Shape, runtimeShaderCache: RuntimeShaderCache): RuntimeShader? {
        if (!isRuntimeShaderSupported()) return null
        val turn = angle * PI.toFloat() / 180f
        return runtimeShaderCache.obtainRuntimeShader("glassRim", RimShader).apply {
            setFloatUniform("size", size.width, size.height)
            setFloatUniform("cornerRadii", radii(shape))
            setColorUniform("color", light.copy(alpha = 1f))
            setFloatUniform("angle", turn)
        }
    }

    /** Clockwise from the top left, whatever way the text runs. */
    private fun DrawScope.radii(shape: Shape): FloatArray {
        val most = size.minDimension / 2f
        if (shape !is CornerBasedShape) return FloatArray(4) { most }
        val ltr = layoutDirection == LayoutDirection.Ltr
        val top = shape.topStart.toPx(size, this) to shape.topEnd.toPx(size, this)
        val bottom = shape.bottomStart.toPx(size, this) to shape.bottomEnd.toPx(size, this)
        return (if (ltr) floatArrayOf(top.first, top.second, bottom.second, bottom.first) else floatArrayOf(top.second, top.first, bottom.first, bottom.second))
            .also { for (i in it.indices) it[i] = it[i].coerceAtMost(most) }
    }
}

private const val RimShader = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;

float radiusAt(float2 p) {
    if (p.x >= 0.0) return p.y <= 0.0 ? cornerRadii.y : cornerRadii.z;
    return p.y <= 0.0 ? cornerRadii.x : cornerRadii.w;
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 p = coord - halfSize;
    float radius = max(radiusAt(p), 1.0);
    float2 corner = abs(p) - (halfSize - float2(radius));
    float2 outward;
    if (corner.x > 0.0 && corner.y > 0.0) {
        outward = normalize(corner);
    } else {
        outward = corner.x > corner.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
    }
    outward *= sign(p);
    float facing = dot(outward, float2(cos(angle), sin(angle)));
    float lit = pow(max(-facing, 0.0), 1.6);
    float leaving = pow(max(facing, 0.0), 2.6) * 0.6;
    return color * clamp(0.14 + lit + leaving, 0.0, 1.0);
}
"""
