// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect

@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
internal actual val shadersRun: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal actual fun glassProgram(source: String): GlassProgram = AndroidProgram(source)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AndroidProgram(source: String) : GlassProgram {
    private val program = RuntimeShader(source)

    override fun set(name: String, x: Float) = program.setFloatUniform(name, x)

    override fun set(name: String, x: Float, y: Float) = program.setFloatUniform(name, x, y)

    override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = program.setFloatUniform(name, x, y, z, w)

    override fun effect(): RenderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(program, "content").asComposeRenderEffect()

    override fun shader(): Shader = program
}
