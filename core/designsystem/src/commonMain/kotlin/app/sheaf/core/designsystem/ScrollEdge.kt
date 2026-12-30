// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * Where a page runs out under the controls at its top or, with [bottom], at its foot. Under glass the page goes out of
 * focus by degrees the nearer it gets to the edge, keeping its colours for the glass to catch; without glass, or where
 * nothing says what lies under it, it fades into [ground]. It cuts off whatever is drawn in it, so
 * it goes on a box of its own behind the controls, or their shadows would end in a straight line. A pane that stands
 * beside others takes no [veil] of the ground's colour: the window's ground isn't one colour, so its sides would show.
 */
@Composable
fun Modifier.scrollEdge(ground: Color, bottom: Boolean = false, veil: Boolean = true): Modifier {
    val scene = LocalGlassScene.current
    if (!onGlass || scene == null) {
        val fade = remember(ground, bottom) {
            if (bottom) {
                Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.36f to ground.copy(alpha = 0.94f), 1f to ground)
            } else {
                Brush.verticalGradient(0f to ground, 0.55f to ground.copy(alpha = 0.92f), 1f to ground.copy(alpha = 0f))
            }
        }
        return background(fade)
    }
    return this then ScrollEdgeElement(rememberSights(scene, Haze.Soft), ground, bottom, veil)
}

private data class ScrollEdgeElement(val sights: List<GlassSight>, val ground: Color, val bottom: Boolean, val veil: Boolean) : ModifierNodeElement<ScrollEdgeNode>() {
    override fun create() = ScrollEdgeNode(this)

    override fun update(node: ScrollEdgeNode) = node.become(this)

    override fun InspectorInfo.inspectableProperties() {
        name = "scrollEdge"
    }
}

private class ScrollEdgeNode(private var edge: ScrollEdgeElement) : LookingNode(edge.sights) {
    private var made: RenderEffect? = null
    private var of = Size.Unspecified

    fun become(now: ScrollEdgeElement) {
        edge = now
        made = null
        see(now.sights)
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        if (size.minDimension >= 1f) drawSights(made.takeIf { of == size } ?: effect(EdgeSmaller), EdgeSmaller)
        drawContent()
    }

    private fun DrawScope.effect(by: Float): RenderEffect = with(GlassShaders.edge) {
        set("size", size.width / by, size.height / by)
        set("bottom", if (edge.bottom) 1f else 0f)
        set("reach", EdgeBlur.toPx() / by)
        set("ground", edge.ground.red, edge.ground.green, edge.ground.blue, if (edge.veil) EdgeVeil else 0f)
        effect()
    }.also {
        made = it
        of = size
    }
}

/**
 * The edge behind controls in the same box, reaching a little past them over the page, so it is under way before the
 * first of them. Nothing without glass, where such controls have a ground of their own.
 */
@Composable
fun BoxScope.GlassEdge(ground: Color, bottom: Boolean = false) {
    if (!onGlass) return
    Box(
        Modifier
            .matchParentSize()
            .layout { measurable, room ->
                val more = EdgeLead.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(room.maxWidth, room.maxHeight + more))
                layout(room.maxWidth, room.maxHeight) { placeable.place(0, if (bottom) -more else 0) }
            }
            .scrollEdge(ground, bottom),
    )
}

private val EdgeLead = 20.dp

/** All of it is out of focus, so half the points across and down say as much. */
private const val EdgeSmaller = 2f

private val EdgeBlur = 11.dp

/** How much of the ground lies over the page at the very edge. */
private const val EdgeVeil = 0.62f
