// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.sheaf.core.model.GlassLook
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The colour of a pane of glass, as arithmetic. Behind a pane under dark ink nothing may be too dark for the ink, and
 * under light ink nothing too light. So the light coming through is bent along a curve that leaves the page as it is
 * wherever the ink reads on it, and never passes the point where it would stop reading: over white paper the glass is
 * clear, and over a black photograph just as light as it has to be. [cover] of the [pane]'s colour then lies over it.
 *
 * It takes the place of one denser tint for everything, which has to be as thick as the worst photograph asks for
 * and is that thick over plain paper too.
 */
@Immutable
internal data class GlassTone(
    val pane: Color,
    val cover: Float,
    /** How far from the white (when it [lifts]) or from black the light behind may be, as a share of all light. */
    val room: Float,
    /** Dark ink: what is behind is made lighter where it must be. Otherwise it is made darker. */
    val lifts: Boolean,
    val vivid: Float,
    /** The colour is the point of this pane, as on the button that creates. */
    val colored: Boolean = false,
    /** The page around it is dark, whatever the pane's own colour. */
    val dark: Boolean = false,
) {
    /** The colour seen where [behind] lies under the glass. The same sums the shader does (`toned` in [GlassShaders]). */
    fun over(behind: Color): Color {
        val from = floatArrayOf(behind.red, behind.green, behind.blue).map { it * it }
        val grey = light(from)
        val rich = from.map { max(grey + (it - grey) * vivid, 0f) }
        val y = light(rich)
        val far = (if (lifts) max(1f - y, 0f) else y) / room
        val kept = 1f / sqrt(1f + far * far)
        val curved = rich.map { if (lifts) 1f + (it - 1f) * kept else it * kept }
        val own = floatArrayOf(pane.red, pane.green, pane.blue)
        val (r, g, b) = curved.mapIndexed { i, it -> sqrt((min(it, 1f) * (1f - cover) + own[i] * own[i] * cover).coerceIn(0f, 1f)) }
        return Color(r, g, b)
    }

    /** The least contrast [ink] has on this glass, whatever lies behind it. */
    fun worstContrast(ink: Color): Double = Extremes.minOf { contrastRatio(ink, over(it)) }

    private fun light(c: List<Float>) = 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2]
}

/** The corners of the colour cube and the greys between: nothing on a screen is darker, lighter or more vivid. */
private val Extremes = buildList {
    for (r in 0..1) for (g in 0..1) for (b in 0..1) add(Color(r.toFloat(), g.toFloat(), b.toFloat()))
    for (grey in 1..7) add(Color(grey / 8f, grey / 8f, grey / 8f))
}

/** Text on glass keeps the contrast text has anywhere else in the app. */
internal const val GlassInkContrast = 4.5

/**
 * The tone of [look]'s glass in the colour [pane], under [ink]. It is as clear as the look asks for, and gives what is
 * behind it all the room that [ink] and [quiet] (a second, softer ink, as captions in a menu have) can be read over.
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
    val clear = look == GlassLook.Clear
    val lifts = ink.luminance() < pane.luminance()
    var tone = GlassTone(
        pane = pane.copy(alpha = 1f),
        cover = if (colored) 0.88f else if (clear) (if (calm) 0.46f else 0.22f) else (if (calm) 0.72f else 0.55f),
        // Under words, not only the contrast but the unrest of what shows through counts.
        room = if (calm) 0.3f else 0.6f,
        lifts = lifts,
        vivid = if (clear) 1.5f else 1.7f,
        colored = colored,
        dark = dark,
    )
    fun reads() = min(tone.worstContrast(ink), tone.worstContrast(quiet)) >= GlassInkContrast
    while (tone.room > 0.012f && !reads()) tone = tone.copy(room = tone.room * 0.94f)
    // Only for an ink that is weak on the pane's own colour does the pane have to be denser.
    while (tone.cover < 1f && !reads()) tone = tone.copy(cover = (tone.cover + 0.02f).coerceAtMost(1f))
    return tone
}

/**
 * How much of [fill] a coloured lens keeps over [under] glass so that [ink] reads on it: the pill behind the current
 * item, which lets the glass through where it can.
 */
internal fun lensCover(fill: Color, ink: Color, under: GlassTone, least: Float): Float {
    val seen = Extremes.map(under::over)
    var cover = least
    while (cover < 1f && seen.any { contrastRatio(ink, mix(it, fill, cover)) < GlassInkContrast }) cover = (cover + 0.02f).coerceAtMost(1f)
    return cover
}

private fun mix(from: Color, to: Color, share: Float) = Color(
    from.red + (to.red - from.red) * share,
    from.green + (to.green - from.green) * share,
    from.blue + (to.blue - from.blue) * share,
)
