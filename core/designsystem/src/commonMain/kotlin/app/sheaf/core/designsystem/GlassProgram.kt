// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader

/** Whether this device can run the glass's own shaders: Android 13 and later, and every desktop. */
internal expect val shadersRun: Boolean

/**
 * A small program for the graphics chip, written in the language Android and Skia share. One is compiled once for the
 * whole app and handed new numbers for each pane: what [effect] and [shader] return keeps the numbers it was made with.
 */
internal interface GlassProgram {
    fun set(name: String, x: Float)

    fun set(name: String, x: Float, y: Float)

    fun set(name: String, x: Float, y: Float, z: Float, w: Float)

    /** The program over a layer, whose picture it reads as `content`. */
    fun effect(): RenderEffect

    /** The program as a paint, for one that reads no picture. */
    fun shader(): Shader
}

/** Compiles [source]. Only where [shadersRun]. */
internal expect fun glassProgram(source: String): GlassProgram
