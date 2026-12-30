// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.model.GlassLook

// Sheaf's one idea about materials: notes are paper, and what floats over them is glass. Paper is never glass, so words
// always lie on something solid; and glass never lies on glass, so there are only ever the two.

/** The glass that was asked for, where the device can draw it; null for plain surfaces. */
internal val LocalGlassLook = staticCompositionLocalOf<GlassLook?> { null }

/** Glass needs the device to run its shaders (Android 13 and later, and every desktop). Without them everything is solid. */
val glassAvailable: Boolean get() = shadersRun

/** Whether glass was asked for and can be drawn, for a page that is about to be looked at through it. */
val glassChosen: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalGlassLook.current != null

/** Whether what floats over this place is glass just now, for what draws differently on glass than on a surface. */
val onGlass: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalGlassLook.current != null && LocalGlassScene.current != null

/** How thick a pane is: a bigger one is curved further in from its rim, shows the page less sharply and stands higher. */
enum class GlassDepth(internal val band: Dp, internal val haze: Haze, internal val shadow: Dp) {
    /** A round button or a name. */
    Button(band = 15.dp, haze = Haze.Soft, shadow = 13.dp),

    /** A dock or a toolbar. */
    Bar(band = 20.dp, haze = Haze.Soft, shadow = 20.dp),

    /** A card or a menu with words in it, which needs a calmer pane. */
    Card(band = 26.dp, haze = Haze.Deep, shadow = 30.dp),

    /** A sheet that covers much of the page. */
    Sheet(band = 30.dp, haze = Haze.Deep, shadow = 32.dp),
}

/**
 * Makes this a pane of glass over [LocalGlassScene]. [solid] is what it is without glass, and the glass's own tint;
 * [ink] is what is written on it, which the tint always keeps readable. [elevation] is the solid surface's shadow.
 *
 * With [colored] the pane is of that colour, and still lets light through: the button that creates.
 *
 * Glass that comes and goes says with [form] how far it has come, 0 to 1: it bends and colours the page more and more,
 * and doesn't fade in like a picture of glass. A solid surface takes no notice.
 */
@Composable
fun Modifier.glass(
    shape: CornerBasedShape,
    solid: Color,
    depth: GlassDepth = GlassDepth.Bar,
    elevation: Dp = 3.dp,
    outline: Color = Color.Unspecified,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    colored: Boolean = false,
    scene: GlassScene? = LocalGlassScene.current,
    form: () -> Float = Formed,
): Modifier {
    val look = LocalGlassLook.current
    if (look == null || scene == null) {
        return shadow(elevation, shape)
            .background(solid, shape)
            .then(if (outline.isSpecified) Modifier.border(1.dp, outline, shape) else Modifier)
            .clip(shape)
    }
    // A card of words is always calmer than a button, whichever glass was chosen.
    val calm = depth == GlassDepth.Card || depth == GlassDepth.Sheet
    val dark = LocalSchemeMode.current.dark
    val scheme = MaterialTheme.colorScheme
    val quiet = if (calm && ink == scheme.onSurface) scheme.onSurfaceVariant else ink
    val tone = remember(look, solid, ink, quiet, calm, colored, dark) { glassTone(look, solid, ink, calm, colored, dark, quiet) }
    val cut = remember(look, depth, tone) { glassCut(look, depth, tone) }
    val moment: DrawScope.() -> GlassMoment? = remember(shape, tone) { { GlassMoment(GlassOutline(Rect(Offset.Zero, size), cornersOf(shape), tone)) } }
    return glassPane(rememberSights(scene, depth.haze), cut, LocalGlassLight.current, form, moment).clip(shape)
}

private val Formed: () -> Float = { 1f }

/** How [look]'s glass of this [tone] is cut at [depth]. */
internal fun glassCut(look: GlassLook, depth: GlassDepth, tone: GlassTone): GlassCut {
    val bright = tone.pane.luminance() > 0.35f
    return GlassCut(
        band = depth.band,
        // Only through clear glass is there enough to see for its colours to part.
        split = if (look == GlassLook.Clear && !tone.colored) 0.09f else 0f,
        glint = if (tone.colored) 0.5f else if (tone.dark) 0.62f else 1f,
        shade = if (bright) 0.13f else 0.3f,
        shadow = depth.shadow,
        shadowDark = if (tone.dark) 0.34f else 0.11f,
    )
}

/** How opaque a [fill] lying in a bar of glass is, so that [ink] reads on it; see [lensCover]. */
@Composable
internal fun rememberLens(solid: Color, barInk: Color, fill: Color, ink: Color): Float {
    val look = LocalGlassLook.current ?: return 1f
    val dark = LocalSchemeMode.current.dark
    return remember(look, solid, barInk, fill, ink, dark) { lensCover(fill, ink, glassTone(look, solid, barInk, dark = dark), least = if (look == GlassLook.Clear) 0.62f else 0.8f) }
}

/**
 * A surface floating over a page: glass where there is glass, and otherwise the plain [solid] surface it stands for.
 * With [onClick] it is a button that swells a little under the finger and lights up where it is touched.
 */
@Composable
fun GlassSurface(
    shape: CornerBasedShape,
    solid: Color,
    modifier: Modifier = Modifier,
    depth: GlassDepth = GlassDepth.Bar,
    elevation: Dp = 3.dp,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    colored: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val glassy = onGlass
    val source = remember { MutableInteractionSource() }
    CompositionLocalProvider(LocalContentColor provides ink) {
        Box(
            modifier
                .then(if (onClick == null) Modifier else if (glassy) Modifier.glassPress(source) else Modifier.squish(enabled = enabled))
                .glass(shape, solid, depth, elevation, ink = ink, colored = colored)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(source, if (glassy) GlassGlow(ink) else ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
                    } else {
                        // Touches on the pane don't fall through to the page under it.
                        Modifier.semantics { isTraversalGroup = true }.pointerInput(Unit) {}
                    },
                ),
            contentAlignment = contentAlignment,
            propagateMinConstraints = false,
            content = content,
        )
    }
}
