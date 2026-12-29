// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asComposeShader
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

internal actual val shadersRun: Boolean get() = true

internal actual fun glassProgram(source: String): GlassProgram = SkiaProgram(source)

private class SkiaProgram(source: String) : GlassProgram {
    private val builder = RuntimeShaderBuilder(RuntimeEffect.makeForShader(source))

    override fun set(name: String, x: Float) = builder.uniform(name, x)

    override fun set(name: String, x: Float, y: Float) = builder.uniform(name, x, y)

    override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = builder.uniform(name, x, y, z, w)

    override fun effect(): RenderEffect = ImageFilter.makeRuntimeShader(builder, "content", null).asComposeRenderEffect()

    override fun shader(): Shader = builder.makeShader().asComposeShader()
}
