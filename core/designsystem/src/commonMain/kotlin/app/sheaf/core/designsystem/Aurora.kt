// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize

/**
 * The ground behind a list while there is glass over it: [ground] with a few wide, soft pools of the palette's own
 * colours in it. Glass is only as beautiful as what lies under it, and a flat ground gives it nothing to bend. It
 * stands still, so it costs nothing while the list moves over it.
 *
 * With [ofWindow] this is the part of the window's own aurora that lies here, so a pane that has to draw its ground
 * itself, for its glass to look through to, shows no edge against the window around it.
 */
@Composable
fun Modifier.aurora(ground: Color, ofWindow: Boolean = false): Modifier {
    val scheme = MaterialTheme.colorScheme
    val pools = remember(scheme, ground) { scheme.auroraPools(ground) }
    var window by remember { mutableStateOf<Rect?>(null) }
    val placed = if (ofWindow) {
        onGloballyPositioned {
            val root = it.findRootCoordinates()
            window = Rect(-it.positionInRoot(), root.size.toSize())
        }
    } else {
        this
    }
    return placed.drawWithCache {
        val page = window?.takeIf { ofWindow } ?: Rect(Offset.Zero, size)
        val brushes = pools.map { pool ->
            val reach = page.minDimension * pool.reach
            Brush.radialGradient(
                0f to pool.color,
                0.35f to pool.color.copy(alpha = pool.color.alpha * 0.72f),
                0.7f to pool.color.copy(alpha = pool.color.alpha * 0.2f),
                1f to pool.color.copy(alpha = 0f),
                center = page.topLeft + Offset(page.width * pool.x, page.height * pool.y),
                radius = reach.coerceAtLeast(1f),
            )
        }
        onDrawBehind {
            drawRect(ground)
            brushes.forEach { drawRect(it) }
        }
    }
}

/**
 * The library's ground under a whole screen, or under a bar that things scroll beneath: solid, and while there is
 * glass the part of the window's [aurora] that lies here, so no screen or pane has an edge of its own.
 */
@Composable
fun Modifier.windowGround(): Modifier {
    val ground = SheafTheme.extras.ground
    return if (glassChosen) aurora(ground, ofWindow = true) else background(ground)
}

/** The fill of a container that lies on the [windowGround]: the plain ground, or nothing where a fill would cover it. */
val onWindowGround: Color
    @Composable @ReadOnlyComposable
    // Not Color.Transparent, which is black on its way to any other colour.
    get() = SheafTheme.extras.ground.let { if (glassChosen) it.copy(alpha = 0f) else it }

/** A pool of [color] centred at [x], [y] of the page, reaching [reach] times its shorter side. */
internal class AuroraPool(val color: Color, val x: Float, val y: Float, val reach: Float)

private data class AuroraKey(
    val ground: Color,
    val primaryContainer: Color,
    val secondaryContainer: Color,
    val tertiaryContainer: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
)

private val auroraCache = LinkedHashMap<AuroraKey, List<AuroraPool>>()

/**
 * The pools for this scheme over [ground]. Each is as strong as it can be while every ink that is written straight on
 * the ground (titles, dates, section names) still reads on it; a true black ground stays black.
 */
internal fun ColorScheme.auroraPools(ground: Color): List<AuroraPool> {
    if (ground == Color.Black) return emptyList()
    val key = AuroraKey(ground, primaryContainer, secondaryContainer, tertiaryContainer, onSurface, onSurfaceVariant, primary)
    auroraCache[key]?.let { return it }
    val dark = ground.luminance() < 0.5f
    val inks = listOf(onSurface, onSurfaceVariant, primary)
    fun safe(color: Color, most: Float): Color {
        var alpha = most
        // Two pools can meet, so each leaves room for the other.
        while (alpha > 0f) {
            val once = color.copy(alpha = alpha).compositeOver(ground)
            val twice = color.copy(alpha = alpha).compositeOver(once)
            if (inks.all { contrastRatio(it, twice) >= GlassInkContrast }) break
            alpha = (alpha - 0.04f).coerceAtLeast(0f)
        }
        return color.copy(alpha = alpha)
    }
    val strong = if (dark) 0.42f else 0.46f
    val pools = listOf(
        AuroraPool(safe(primaryContainer, strong), x = 0.04f, y = 0.02f, reach = 1.15f),
        AuroraPool(safe(tertiaryContainer, strong), x = 1.02f, y = 0.24f, reach = 1.0f),
        AuroraPool(safe(secondaryContainer, strong), x = 0.0f, y = 0.66f, reach = 0.9f),
        AuroraPool(safe(tertiaryContainer, strong * 0.85f), x = 0.2f, y = 1.02f, reach = 0.95f),
        AuroraPool(safe(primaryContainer, strong), x = 0.98f, y = 0.94f, reach = 1.0f),
    ).filter { it.color.alpha > 0f }
    if (auroraCache.size >= 16) auroraCache.remove(auroraCache.keys.first())
    auroraCache[key] = pools
    return pools
}
