// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.sheaf.core.model.GlassLook
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import app.sheaf.core.designsystem.motion.squish

// Sheaf's one idea about materials: notes are paper, and what floats over them is glass. Paper is never glass, so words
// always lie on something solid; and glass never lies on glass, so there are only ever the two.

/** The glass that was asked for, where the device can draw it; null for plain surfaces. */
internal val LocalGlassLook = staticCompositionLocalOf<GlassLook?> { null }

/** Glass needs the system's blur (Android 12 and later; always there on a desktop). Without it everything is solid. */
val glassAvailable: Boolean get() = isRenderEffectSupported()

/** Whether glass was asked for and can be drawn, for a page that is about to be looked at through it. */
val glassChosen: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalGlassLook.current != null

/** Whether what floats over this place is glass just now, for what draws differently on glass than on a surface. */
val onGlass: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalGlassLook.current != null && LocalGlassScene.current != null

/** How thick a pane is: a bigger one bends more at its rim, blurs more and stands higher over the page. */
@Immutable
enum class GlassDepth(internal val rim: Dp, internal val bend: Dp, internal val haze: Float, internal val shadow: Dp) {
    /** A round button or a name. */
    Button(rim = 10.dp, bend = 16.dp, haze = 0.75f, shadow = 8.dp),

    /** A dock or a toolbar. */
    Bar(rim = 14.dp, bend = 26.dp, haze = 1.0f, shadow = 12.dp),

    /** A card or a menu with words in it, which needs a calmer pane. */
    Card(rim = 18.dp, bend = 34.dp, haze = 1.6f, shadow = 16.dp),

    /** A sheet that covers much of the page. */
    Sheet(rim = 22.dp, bend = 40.dp, haze = 2.0f, shadow = 20.dp),
}

/**
 * Makes this a pane of glass over [LocalGlassScene]. [solid] is what it is without glass, and the glass's own tint;
 * [ink] is what is written on it, which the tint always keeps readable. [elevation] is the solid surface's shadow.
 *
 * With [colored] the pane is of that colour, and still lets light through: the button that creates.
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
    val lowPower = app.sheaf.core.designsystem.motion.LocalLowPower.current
    val scheme = MaterialTheme.colorScheme
    val quiet = if (calm && ink == scheme.onSurface) scheme.onSurfaceVariant else ink
    val tone = remember(look, solid, ink, quiet, calm, colored, dark) { glassTone(look, solid, ink, calm, colored, dark, quiet) }
    val light = LocalGlassLight.current
    val pane = remember(look, depth, tone, light, lowPower) { GlassPane(look, depth, tone, light, lowPower) }
    return drawBackdrop(
        backdrop = scene,
        shape = remember(shape) { { shape } },
        effects = pane.effects,
        highlight = pane.highlight,
        shadow = pane.shadow,
        innerShadow = pane.innerShadow,
        onDrawSurface = pane.surface,
    )
}

/** How opaque a [fill] lying in a bar of glass is, so that [ink] reads on it; see [lensCover]. */
@Composable
internal fun rememberLens(solid: Color, barInk: Color, fill: Color, ink: Color): Float {
    val look = LocalGlassLook.current ?: return 1f
    val dark = LocalSchemeMode.current.dark
    return remember(look, solid, barInk, fill, ink, dark) { lensCover(fill, ink, glassTone(look, solid, barInk, dark = dark), least = if (look == GlassLook.Clear) 0.62f else 0.8f) }
}

/** What draws one kind of pane, kept from one composition to the next so that scrolling under it only redraws. */
private class GlassPane(look: GlassLook, depth: GlassDepth, tone: GlassTone, light: State<Float>, lowPower: Boolean) {
    private val bright = tone.pane.luminance() > 0.35f
    private val haze = ((if (look == GlassLook.Clear) ClearHaze else FrostedHaze) * depth.haze).coerceAtMost(MaxHaze)

    val effects: BackdropEffectScope.() -> Unit = {
        colorControls(brightness = tone.brightness, contrast = tone.contrast, saturation = tone.saturation)
        blur(if (lowPower) (haze * 0.6f).toPx() else haze.toPx())
        if (!lowPower) {
            val rim = depth.rim.toPx().coerceAtMost(size.minDimension / 2.2f)
            // Disabling RGB chromatic aberration cuts per-pixel lens texture fetches by 3x at 120Hz while keeping refraction.
            lens(rim, depth.bend.toPx().coerceAtMost(size.minDimension), depthEffect = true, chromaticAberration = false)
        }
    }

    /** The edge catches the light on the side it comes from, and lets it out on the other. */
    private var cachedAngle = Float.NaN
    private var cachedHighlight: Highlight? = null
    val highlight: () -> Highlight? = {
        val angle = light.value
        if (angle != cachedAngle || cachedHighlight == null) {
            cachedAngle = angle
            // Zero blurRadius avoids allocating an extra offscreen Gaussian RenderEffect buffer per glass button.
            cachedHighlight = Highlight(width = if (bright) 0.7.dp else 0.85.dp, blurRadius = 0.dp, alpha = if (bright) 0.92f else 0.58f, style = GlassRim(Color.White, angle))
        }
        cachedHighlight
    }

    private val cast = Shadow(radius = depth.shadow, offset = DpOffset(0.dp, depth.shadow / 3), color = Color.Black.copy(alpha = if (tone.dark) 0.32f else 0.1f))
    val shadow: () -> Shadow? = { if (lowPower) null else cast }

    /** The thickness of the edge, seen as a little shade just inside it. */
    private val edge = InnerShadow(radius = 4.dp, offset = DpOffset(0.dp, 0.dp), color = Color.Black.copy(alpha = if (bright) 0.08f else 0.18f))
    val innerShadow: () -> InnerShadow? = { if (lowPower) null else edge }

    private val sheen = Brush.verticalGradient(0f to Color.White.copy(alpha = if (tone.colored) 0.14f else if (bright) 0.26f else 0.08f), 0.55f to Color.White.copy(alpha = 0f))

    val surface: DrawScope.() -> Unit = {
        drawRect(tone.pane, alpha = tone.cover)
        // Light gathers under the top edge and fades down the pane.
        drawRect(sheen)
    }
}

private val ClearHaze = 4.dp
private val FrostedHaze = 9.dp
private val MaxHaze = 14.dp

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
