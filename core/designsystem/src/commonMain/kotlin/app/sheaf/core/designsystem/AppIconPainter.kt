// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import app.sheaf.core.designsystem.resources.Res
import app.sheaf.core.designsystem.resources.*
import app.sheaf.core.model.AppIcon
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** Separated adaptive layers of an [AppIcon], so callers can animate or tint them independently. */
@Immutable
data class AppIconLayers(
    val ground: Painter,
    val art: Painter,
    val mono: Painter,
)

/** Preview mask and appearance modes in the icon picker. */
enum class AppIconMask {
    Squircle,
    Circle,
    RoundedSquare,
    Monochrome,
    ;

    fun shape(): Shape = when (this) {
        Squircle -> RoundedCornerShape(30)
        Circle -> CircleShape
        RoundedSquare -> RoundedCornerShape(22)
        Monochrome -> CircleShape
    }
}

private data class IconDrawables(
    val ground: DrawableResource,
    val art: DrawableResource,
    val mono: DrawableResource,
)

private fun AppIcon.drawables(): IconDrawables = when (this) {
    // Classic (10)
    AppIcon.Sheaf -> IconDrawables(Res.drawable.icon_sheaf_ground, Res.drawable.icon_sheaf_art, Res.drawable.icon_sheaf_mono)
    AppIcon.Harvest -> IconDrawables(Res.drawable.icon_harvest_ground, Res.drawable.icon_harvest_art, Res.drawable.icon_harvest_mono)
    AppIcon.Nun -> IconDrawables(Res.drawable.icon_nun_ground, Res.drawable.icon_nun_art, Res.drawable.icon_nun_mono)
    AppIcon.Moons -> IconDrawables(Res.drawable.icon_moons_ground, Res.drawable.icon_moons_art, Res.drawable.icon_moons_mono)
    AppIcon.Bird -> IconDrawables(Res.drawable.icon_bird_ground, Res.drawable.icon_bird_art, Res.drawable.icon_bird_mono)
    AppIcon.Khatam -> IconDrawables(Res.drawable.icon_khatam_ground, Res.drawable.icon_khatam_art, Res.drawable.icon_khatam_mono)
    AppIcon.Dunes -> IconDrawables(Res.drawable.icon_dunes_ground, Res.drawable.icon_dunes_art, Res.drawable.icon_dunes_mono)
    AppIcon.Caret -> IconDrawables(Res.drawable.icon_caret_ground, Res.drawable.icon_caret_art, Res.drawable.icon_caret_mono)
    AppIcon.Pixel -> IconDrawables(Res.drawable.icon_pixel_ground, Res.drawable.icon_pixel_art, Res.drawable.icon_pixel_mono)
    AppIcon.Waraqa -> IconDrawables(Res.drawable.icon_waraqa_ground, Res.drawable.icon_waraqa_art, Res.drawable.icon_waraqa_mono)
    // Pure Creativity — Signature (10)
    AppIcon.Pulse -> IconDrawables(Res.drawable.icon_pulse_ground, Res.drawable.icon_pulse_art, Res.drawable.icon_pulse_mono)
    AppIcon.WaxSeal -> IconDrawables(Res.drawable.icon_waxseal_ground, Res.drawable.icon_waxseal_art, Res.drawable.icon_waxseal_mono)
    AppIcon.Inkwell -> IconDrawables(Res.drawable.icon_inkwell_ground, Res.drawable.icon_inkwell_art, Res.drawable.icon_inkwell_mono)
    AppIcon.Lantern -> IconDrawables(Res.drawable.icon_lantern_ground, Res.drawable.icon_lantern_art, Res.drawable.icon_lantern_mono)
    AppIcon.Prism -> IconDrawables(Res.drawable.icon_prism_ground, Res.drawable.icon_prism_art, Res.drawable.icon_prism_mono)
    AppIcon.Keycap -> IconDrawables(Res.drawable.icon_keycap_ground, Res.drawable.icon_keycap_art, Res.drawable.icon_keycap_mono)
    AppIcon.Firefly -> IconDrawables(Res.drawable.icon_firefly_ground, Res.drawable.icon_firefly_art, Res.drawable.icon_firefly_mono)
    AppIcon.Compass -> IconDrawables(Res.drawable.icon_compass_ground, Res.drawable.icon_compass_art, Res.drawable.icon_compass_mono)
    AppIcon.Fold -> IconDrawables(Res.drawable.icon_fold_ground, Res.drawable.icon_fold_art, Res.drawable.icon_fold_mono)
    AppIcon.Amulet -> IconDrawables(Res.drawable.icon_amulet_ground, Res.drawable.icon_amulet_art, Res.drawable.icon_amulet_mono)
    // Skill Studio (20)
    AppIcon.Monogram -> IconDrawables(Res.drawable.icon_monogram_ground, Res.drawable.icon_monogram_art, Res.drawable.icon_monogram_mono)
    AppIcon.Nib -> IconDrawables(Res.drawable.icon_nib_ground, Res.drawable.icon_nib_art, Res.drawable.icon_nib_mono)
    AppIcon.Bind -> IconDrawables(Res.drawable.icon_bind_ground, Res.drawable.icon_bind_art, Res.drawable.icon_bind_mono)
    AppIcon.Quill -> IconDrawables(Res.drawable.icon_quill_ground, Res.drawable.icon_quill_art, Res.drawable.icon_quill_mono)
    AppIcon.Ledger -> IconDrawables(Res.drawable.icon_ledger_ground, Res.drawable.icon_ledger_art, Res.drawable.icon_ledger_mono)
    AppIcon.Spark -> IconDrawables(Res.drawable.icon_spark_ground, Res.drawable.icon_spark_art, Res.drawable.icon_spark_mono)
    AppIcon.Stack -> IconDrawables(Res.drawable.icon_stack_ground, Res.drawable.icon_stack_art, Res.drawable.icon_stack_mono)
    AppIcon.Bookmark -> IconDrawables(Res.drawable.icon_bookmark_ground, Res.drawable.icon_bookmark_art, Res.drawable.icon_bookmark_mono)
    AppIcon.Monolith -> IconDrawables(Res.drawable.icon_monolith_ground, Res.drawable.icon_monolith_art, Res.drawable.icon_monolith_mono)
    AppIcon.Aperture -> IconDrawables(Res.drawable.icon_aperture_ground, Res.drawable.icon_aperture_art, Res.drawable.icon_aperture_mono)
    AppIcon.Hourglass -> IconDrawables(Res.drawable.icon_hourglass_ground, Res.drawable.icon_hourglass_art, Res.drawable.icon_hourglass_mono)
    AppIcon.Echo -> IconDrawables(Res.drawable.icon_echo_ground, Res.drawable.icon_echo_art, Res.drawable.icon_echo_mono)
    AppIcon.Journal -> IconDrawables(Res.drawable.icon_journal_ground, Res.drawable.icon_journal_art, Res.drawable.icon_journal_mono)
    AppIcon.Glass -> IconDrawables(Res.drawable.icon_glass_ground, Res.drawable.icon_glass_art, Res.drawable.icon_glass_mono)
    AppIcon.Typewriter -> IconDrawables(Res.drawable.icon_typewriter_ground, Res.drawable.icon_typewriter_art, Res.drawable.icon_typewriter_mono)
    AppIcon.Brass -> IconDrawables(Res.drawable.icon_brass_ground, Res.drawable.icon_brass_art, Res.drawable.icon_brass_mono)
    AppIcon.Owl -> IconDrawables(Res.drawable.icon_owl_ground, Res.drawable.icon_owl_art, Res.drawable.icon_owl_mono)
    AppIcon.Sprout -> IconDrawables(Res.drawable.icon_sprout_ground, Res.drawable.icon_sprout_art, Res.drawable.icon_sprout_mono)
    AppIcon.Rocket -> IconDrawables(Res.drawable.icon_rocket_ground, Res.drawable.icon_rocket_art, Res.drawable.icon_rocket_mono)
    AppIcon.Ghost -> IconDrawables(Res.drawable.icon_ghost_ground, Res.drawable.icon_ghost_art, Res.drawable.icon_ghost_mono)
}

/** Separated ground, foreground art, and monochrome painters for [icon]. */
@Composable
fun rememberAppIconLayers(icon: AppIcon): AppIconLayers {
    val res = icon.drawables()
    val ground = painterResource(res.ground)
    val art = painterResource(res.art)
    val mono = painterResource(res.mono)
    return remember(ground, art, mono) { AppIconLayers(ground, art, mono) }
}

/**
 * [icon] as a launcher shows it: its art over its ground, cropped to the middle two thirds as Android crops an
 * adaptive icon. [corner] rounds the square by a share of its side; at 0 the caller clips it.
 *
 * The layers are Android vector drawables in `composeResources/drawable`, which the Android app also builds its
 * launcher icons from, so each icon is drawn in one place.
 */
@Composable
fun rememberAppIconPainter(icon: AppIcon, corner: Float = 0f): Painter {
    val layers = rememberAppIconLayers(icon)
    return remember(layers.ground, layers.art, corner) { AppIconPainter(layers.ground, layers.art, corner) }
}

/**
 * Draws [icon] clipped to [mask], supporting Android 13+ themed monochrome previews and subtle adaptive parallax
 * between the foreground art and background ground.
 */
@Composable
fun AppIconArtwork(
    icon: AppIcon,
    modifier: Modifier = Modifier,
    mask: AppIconMask = AppIconMask.Squircle,
    parallax: Offset = Offset.Zero,
    shape: Shape = mask.shape(),
) {
    val layers = rememberAppIconLayers(icon)
    val monoGround = MaterialTheme.colorScheme.primaryContainer
    val monoInk = MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        modifier
            .clip(shape)
            .background(if (mask == AppIconMask.Monochrome) monoGround else Color.Transparent),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val fullSize = size * 1.5f
            val baseX = -size.width / 4f
            val baseY = -size.height / 4f
            if (mask == AppIconMask.Monochrome) {
                translate(baseX + parallax.x, baseY + parallax.y) {
                    with(layers.mono) {
                        draw(fullSize, colorFilter = ColorFilter.tint(monoInk))
                    }
                }
            } else {
                translate(baseX - parallax.x * 0.35f, baseY - parallax.y * 0.35f) {
                    with(layers.ground) { draw(fullSize) }
                }
                translate(baseX + parallax.x, baseY + parallax.y) {
                    with(layers.art) { draw(fullSize) }
                }
            }
        }
    }
}

private class AppIconPainter(private val ground: Painter, private val art: Painter, private val corner: Float) : Painter() {
    override val intrinsicSize = Size(256f, 256f)

    override fun DrawScope.onDraw() {
        val tile = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(size.minDimension * corner))) }
        clipPath(tile) {
            // A 108dp layer behind a 72dp window: half as large again, with a quarter of the window past each edge.
            translate(-size.width / 4, -size.height / 4) {
                for (layer in listOf(ground, art)) with(layer) { draw(size * 1.5f) }
            }
        }
    }
}
