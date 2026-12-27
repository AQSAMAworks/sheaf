// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import kotlin.math.abs
import com.kyant.backdrop.Backdrop

/**
 * What a pane of glass looks through to: a recording of everything drawn under it. Put it on the page with
 * [glassScene] and give it to the controls that float over the page through [LocalGlassScene]. Those controls must not
 * be inside what is recorded, or the glass would be looking at itself.
 */
@Stable
class GlassScene internal constructor(internal val layer: GraphicsLayer, always: Boolean = true) {
    /** How many look through to it now; with none, and unless it is always looked through, nothing is recorded. */
    internal var watched by mutableIntStateOf(if (always) 1 else 0)

    internal var page: LayoutCoordinates? = null
        set(value) {
            field = value
            views.forEach(GlassView::look)
        }
    internal val views = LinkedHashSet<GlassView>()
}

/**
 * [scene] as one pane sees it. The pane is drawn again when what lies under it changes or when it moves over the page,
 * and not when both move together, as they do when a drawer pushes the whole screen aside: a blur, a lens and a rim for
 * every pane in every frame was what made that heavy.
 */
@Stable
internal class GlassView(val scene: GlassScene) : Backdrop {
    override val isCoordinatesDependent: Boolean get() = false

    var pane: LayoutCoordinates? = null
        set(value) {
            field = value
            look()
        }

    /** From the page's coordinates to the pane's. */
    private var from: FloatArray? by mutableStateOf(null, neverEqualPolicy())
    private val next = Matrix()

    fun look() {
        val found = trace()
        val had = from
        if (found && had != null && next.values.indices.all { abs(next.values[it] - had[it]) < StillPx }) return
        if (found || had != null) from = if (found) next.values.copyOf() else null
    }

    private fun trace(): Boolean {
        val glass = pane?.takeIf { it.isAttached } ?: return false
        val page = scene.page?.takeIf { it.isAttached } ?: return false
        next.reset()
        if (glass.findRootCoordinates() == page.findRootCoordinates()) {
            // The whole transform and not only the offset, so the picture under a pane that is growing or sliding in
            // stays where it is while the pane moves over it.
            page.transformFrom(glass, next)
            next.invert()
        } else {
            // A menu or a sheet has a window of its own, so the two only meet on the screen.
            val apart = glass.positionOnScreen() - page.positionOnScreen()
            if (apart == Offset.Unspecified) return false
            next.translate(-apart.x, -apart.y)
        }
        return true
    }

    override fun DrawScope.drawBackdrop(density: Density, coordinates: LayoutCoordinates?, layerBlock: (GraphicsLayerScope.() -> Unit)?) {
        val at = from ?: return
        withTransform({ transform(Matrix(at)) }) { drawLayer(scene.layer) }
    }

    private companion object {
        /** What moves less than this hasn't moved: the sums of two floating positions never come out quite the same. */
        const val StillPx = 0.02f
    }
}

/** What a pane at this modifier's place sees of [scene], and the modifier that keeps it told where the pane is. */
@Composable
internal fun rememberGlassView(scene: GlassScene): GlassView = remember(scene) { GlassView(scene) }

internal fun Modifier.glassView(view: GlassView): Modifier = this then GlassViewElement(view)

private data class GlassViewElement(val view: GlassView) : ModifierNodeElement<GlassViewNode>() {
    override fun create() = GlassViewNode(view)

    override fun update(node: GlassViewNode) = node.see(view)

    override fun InspectorInfo.inspectableProperties() {
        name = "glassView"
    }
}

private class GlassViewNode(private var view: GlassView) : Modifier.Node(), GlobalPositionAwareModifierNode {
    override fun onAttach() {
        view.scene.views += view
    }

    override fun onDetach() {
        view.scene.views -= view
        view.pane = null
    }

    fun see(now: GlassView) {
        if (now === view) return
        val at = view.pane
        onDetach()
        view = now
        onAttach()
        now.pane = at
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        view.pane = coordinates
    }
}

/** The page under what floats over it, or null where there is none: glass is a plain surface then. */
val LocalGlassScene = compositionLocalOf<GlassScene?> { null }

/**
 * The whole window, for what opens over everything in a window of its own (menus and sheets). [LocalGlassScene] won't
 * do for them: it leaves out the controls floating over the page, which a sheet covers too.
 */
val LocalGlassWindow = compositionLocalOf<GlassScene?> { null }

/**
 * The root of a window: what is in it can be seen through the glass of the menus and sheets that open over it, and its
 * ground has the [aurora], under every container filled with [onWindowGround].
 */
@Composable
fun GlassWindow(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val glass = glassChosen
    // A sheet or a menu that opens has it recorded from then on; until one does, there is no second picture of the screen.
    val scene = rememberGlassScene(always = false)
    // The same boxes either way, so turning glass on or off keeps whatever is open.
    CompositionLocalProvider(LocalGlassWindow provides scene.takeIf { glass }) {
        Box(if (glass) modifier.glassScene(scene).aurora(SheafTheme.extras.ground) else modifier, content = content)
    }
}

/** Keeps [scene] recorded while this is on screen, for a scene that isn't looked through to all the time. */
@Composable
internal fun LookThrough(scene: GlassScene?) {
    DisposableEffect(scene) {
        if (scene != null) scene.watched++
        onDispose { if (scene != null) scene.watched-- }
    }
}

/** [content] of a popup, whose glass looks through to the whole window under it. */
@Composable
fun OverWindow(content: @Composable () -> Unit) {
    val window = LocalGlassWindow.current
    LookThrough(window)
    CompositionLocalProvider(LocalGlassScene provides window, content = content)
}

@Composable
fun rememberGlassScene(always: Boolean = true): GlassScene {
    val layer = rememberGraphicsLayer()
    return remember(layer, always) { GlassScene(layer, always) }
}

/** Records what this modifier's content draws as [scene], for the glass over it. */
fun Modifier.glassScene(scene: GlassScene): Modifier = this then GlassSceneElement(scene)

private data class GlassSceneElement(val scene: GlassScene) : ModifierNodeElement<GlassSceneNode>() {
    override fun create() = GlassSceneNode(scene)

    override fun update(node: GlassSceneNode) {
        if (node.scene !== scene) node.scene.page = null
        node.scene = scene
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassScene"
    }
}

private class GlassSceneNode(var scene: GlassScene) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    override fun ContentDrawScope.draw() {
        if (scene.watched == 0) return drawContent()
        val page = this
        scene.layer.record { page.drawContent() }
        drawLayer(scene.layer)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        scene.page = coordinates
    }

    override fun onDetach() {
        scene.page = null
    }
}
