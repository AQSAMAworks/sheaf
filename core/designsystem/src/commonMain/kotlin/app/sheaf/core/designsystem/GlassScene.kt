// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import com.kyant.backdrop.Backdrop

/**
 * While this returns true (for example during a drawer drag or note open/close morph), any [GlassScene] that already
 * has a recorded frame reuses its cached GPU layer instead of re-recording the whole page offscreen on every frame.
 * Read only inside draw, so toggling it causes zero recompositions.
 */
val LocalGlassFrozen = staticCompositionLocalOf<() -> Boolean> { { false } }

/**
 * What a pane of glass looks through to: a recording of everything drawn under it. Put it on the page with
 * [glassScene] and give it to the controls that float over the page through [LocalGlassScene]. Those controls must not
 * be inside what is recorded, or the glass would be looking at itself.
 */
@Stable
class GlassScene internal constructor(
    internal val layer: GraphicsLayer,
    /** When false, offscreen recording only runs while at least one consumer reads from it. */
    internal val alwaysRecord: Boolean = true,
) : Backdrop {
    override val isCoordinatesDependent: Boolean get() = true

    internal var page: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())
    internal var consumers by mutableStateOf(0)
    internal var hasRecording: Boolean = false
    private val toPage = Matrix()

    internal val recording: Boolean get() = alwaysRecord || consumers > 0

    override fun DrawScope.drawBackdrop(density: Density, coordinates: LayoutCoordinates?, layerBlock: (GraphicsLayerScope.() -> Unit)?) {
        val glass = coordinates?.takeIf { it.isAttached } ?: return
        val page = page?.takeIf { it.isAttached } ?: return
        if (glass.findRootCoordinates() == page.findRootCoordinates()) {
            // The whole transform and not only the offset, so the picture under a pane that is growing or sliding in
            // stays where it is while the pane moves over it.
            page.transformFrom(glass, toPage)
            toPage.invert()
            withTransform({ transform(toPage) }) { drawLayer(layer) }
        } else {
            // A menu or a sheet has a window of its own, so the two only meet on the screen.
            val apart = glass.positionOnScreen() - page.positionOnScreen()
            if (apart == Offset.Unspecified) return
            withTransform({ translate(-apart.x, -apart.y) }) { drawLayer(layer) }
        }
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
    val scene = rememberGlassScene(alwaysRecord = false)
    // The same boxes either way, so turning glass on or off keeps whatever is open.
    CompositionLocalProvider(LocalGlassWindow provides scene.takeIf { glass }) {
        Box(if (glass) modifier.glassScene(scene).aurora(SheafTheme.extras.ground) else modifier, content = content)
    }
}

/** Keeps an on-demand [scene] recording while [active] is true. */
@Composable
fun KeepGlassRecording(scene: GlassScene?, active: Boolean = true) {
    androidx.compose.runtime.DisposableEffect(scene, active) {
        if (scene != null && active) scene.consumers++
        onDispose { if (scene != null && active) scene.consumers = (scene.consumers - 1).coerceAtLeast(0) }
    }
}

/** [content] of a popup, whose glass looks through to the whole window under it. */
@Composable
fun OverWindow(content: @Composable () -> Unit) {
    val window = LocalGlassWindow.current
    KeepGlassRecording(window, active = window != null)
    CompositionLocalProvider(LocalGlassScene provides window, content = content)
}

@Composable
fun rememberGlassScene(alwaysRecord: Boolean = true): GlassScene {
    val layer = rememberGraphicsLayer()
    return remember(layer, alwaysRecord) { GlassScene(layer, alwaysRecord) }
}

/** Records what this modifier's content draws as [scene], for the glass over it. */
fun Modifier.glassScene(scene: GlassScene): Modifier = this then GlassSceneElement(scene)

private data class GlassSceneElement(val scene: GlassScene) : ModifierNodeElement<GlassSceneNode>() {
    override fun create() = GlassSceneNode(scene)

    override fun update(node: GlassSceneNode) {
        if (node.scene !== scene) {
            node.scene.page = null
            node.scene.hasRecording = false
        }
        node.scene = scene
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassScene"
    }
}

private class GlassSceneNode(var scene: GlassScene) :
    Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {
    override fun ContentDrawScope.draw() {
        if (!scene.recording) {
            scene.hasRecording = false
            drawContent()
            return
        }
        // During drawer slides or note open/close morphs, reuse the cached GPU layer instead of re-recording offscreen.
        if (scene.hasRecording && currentValueOf(LocalGlassFrozen)()) {
            drawLayer(scene.layer)
            return
        }
        val page = this
        scene.layer.record { page.drawContent() }
        scene.hasRecording = true
        drawLayer(scene.layer)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        scene.page = coordinates
    }

    override fun onDetach() {
        scene.page = null
        scene.hasRecording = false
    }
}
