// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import app.sheaf.core.designsystem.resources.Res
import app.sheaf.core.designsystem.resources.icon_bird_art
import app.sheaf.core.designsystem.resources.icon_bird_ground
import app.sheaf.core.designsystem.resources.icon_caret_art
import app.sheaf.core.designsystem.resources.icon_caret_ground
import app.sheaf.core.designsystem.resources.icon_dunes_art
import app.sheaf.core.designsystem.resources.icon_dunes_ground
import app.sheaf.core.designsystem.resources.icon_harvest_art
import app.sheaf.core.designsystem.resources.icon_harvest_ground
import app.sheaf.core.designsystem.resources.icon_khatam_art
import app.sheaf.core.designsystem.resources.icon_khatam_ground
import app.sheaf.core.designsystem.resources.icon_moons_art
import app.sheaf.core.designsystem.resources.icon_moons_ground
import app.sheaf.core.designsystem.resources.icon_nun_art
import app.sheaf.core.designsystem.resources.icon_nun_ground
import app.sheaf.core.designsystem.resources.icon_pixel_art
import app.sheaf.core.designsystem.resources.icon_pixel_ground
import app.sheaf.core.designsystem.resources.icon_sheaf_art
import app.sheaf.core.designsystem.resources.icon_sheaf_ground
import app.sheaf.core.designsystem.resources.icon_waraqa_art
import app.sheaf.core.designsystem.resources.icon_waraqa_ground
import app.sheaf.core.model.AppIcon
import org.jetbrains.compose.resources.painterResource

/**
 * [icon] as a launcher shows it: its art over its ground, cropped to the middle two thirds as Android crops an
 * adaptive icon. [corner] rounds the square by a share of its side; at 0 the caller clips it.
 *
 * The layers are Android vector drawables in `composeResources/drawable`, which the Android app also builds its
 * launcher icons from, so each icon is drawn in one place.
 */
@Composable
fun rememberAppIconPainter(icon: AppIcon, corner: Float = 0f): Painter {
    val (groundLayer, artLayer) = when (icon) {
        AppIcon.Sheaf -> Res.drawable.icon_sheaf_ground to Res.drawable.icon_sheaf_art
        AppIcon.Harvest -> Res.drawable.icon_harvest_ground to Res.drawable.icon_harvest_art
        AppIcon.Nun -> Res.drawable.icon_nun_ground to Res.drawable.icon_nun_art
        AppIcon.Moons -> Res.drawable.icon_moons_ground to Res.drawable.icon_moons_art
        AppIcon.Bird -> Res.drawable.icon_bird_ground to Res.drawable.icon_bird_art
        AppIcon.Khatam -> Res.drawable.icon_khatam_ground to Res.drawable.icon_khatam_art
        AppIcon.Dunes -> Res.drawable.icon_dunes_ground to Res.drawable.icon_dunes_art
        AppIcon.Caret -> Res.drawable.icon_caret_ground to Res.drawable.icon_caret_art
        AppIcon.Pixel -> Res.drawable.icon_pixel_ground to Res.drawable.icon_pixel_art
        AppIcon.Waraqa -> Res.drawable.icon_waraqa_ground to Res.drawable.icon_waraqa_art
    }
    val ground = painterResource(groundLayer)
    val art = painterResource(artLayer)
    return remember(ground, art, corner) { AppIconPainter(ground, art, corner) }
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
