// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.sheaf.core.model.GlassLook

/**
 * The colour of a pane of glass, as arithmetic: what lies behind is made a little more vivid, squeezed towards the
 * pane's own lightness, and then covered by [cover] of the [pane] colour. The squeeze is what keeps ink readable: over
 * a black photograph a light pane is still light, without being opaque over everything else.
 */
@Immutable
internal data class GlassTone(
    val pane: Color,
    val cover: Float,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    /** The colour is the point of this pane, as on the button that creates. */
    val colored: Boolean = false,
    /** The page around it is dark, whatever the pane's own colour. */
    val dark: Boolean = false,
) {
    /** The colour seen where [behind] lies under the glass. The same sums the colour filter does on the device. */
    fun over(behind: Color): Color {
        val grey = 0.213f * behind.red + 0.715f * behind.green + 0.072f * behind.blue
        fun seen(channel: Float, own: Float): Float {
            val vivid = grey + (channel - grey) * saturation
            val squeezed = ((vivid - 0.5f) * contrast + 0.5f + brightness).coerceIn(0f, 1f)
            return own * cover + squeezed * (1f - cover)
        }
        return Color(seen(behind.red, pane.red), seen(behind.green, pane.green), seen(behind.blue, pane.blue))
    }

    /** The least contrast [ink] has on this glass, whatever lies behind it. */
    fun worstContrast(ink: Color): Double = Extremes.minOf { contrastRatio(ink, over(it)) }
}

/** The corners of the colour cube: nothing on a screen is darker, lighter or more vivid than these. */
private val Extremes = buildList {
    for (r in 0..1) for (g in 0..1) for (b in 0..1) add(Color(r.toFloat(), g.toFloat(), b.toFloat()))
}

/** Text on glass keeps the contrast text has anywhere else in the app. */
internal const val GlassInkContrast = 4.5

/**
 * The tone of [look]'s glass in the colour [pane], under [ink]. It starts as clear as the look asks for and is covered
 * only as far as [ink] needs to be read over anything at all, so a wallpaper palette with weak ink gets a denser glass
 * rather than unreadable words. [quiet] is a second, softer ink that has to read as well, as captions in a menu do.
 * [calm] is for a pane full of words; [colored] for one whose colour is the point.
 */
internal fun glassTone(
    look: GlassLook,
    pane: Color,
    ink: Color,
    calm: Boolean = false,
    colored: Boolean = false,
    dark: Boolean = false,
    quiet: Color = ink,
): GlassTone {
    val light = pane.luminance() > 0.35f
    val clear = look == GlassLook.Clear
    var tone = GlassTone(
        pane = pane.copy(alpha = 1f),
        cover = if (colored) 0.72f else if (clear) (if (calm) 0.5f else 0.26f) else (if (calm) 0.74f else 0.6f),
        brightness = if (light) 0.12f else -0.24f,
        contrast = if (light) 0.66f else 0.52f,
        saturation = if (clear) 1.7f else 1.9f,
        colored = colored,
        dark = dark,
    )
    while (tone.cover < 1f && minOf(tone.worstContrast(ink), tone.worstContrast(quiet)) < GlassInkContrast) tone = tone.copy(cover = (tone.cover + 0.02f).coerceAtMost(1f))
    return tone
}

/**
 * How much of [fill] a coloured lens keeps over [under] glass so that [ink] reads on it: the pill behind the current
 * item, which lets the glass through where it can.
 */
internal fun lensCover(fill: Color, ink: Color, under: GlassTone, least: Float): Float {
    var cover = least
    while (cover < 1f && Extremes.any { contrastRatio(ink, mix(under.over(it), fill, cover)) < GlassInkContrast }) cover = (cover + 0.02f).coerceAtMost(1f)
    return cover
}

private fun mix(from: Color, to: Color, share: Float) = Color(
    from.red + (to.red - from.red) * share,
    from.green + (to.green - from.green) * share,
    from.blue + (to.blue - from.blue) * share,
)
