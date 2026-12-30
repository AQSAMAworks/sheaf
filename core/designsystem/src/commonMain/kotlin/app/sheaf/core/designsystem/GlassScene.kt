// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.sheaf.core.model.GlassLook
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/** How far out of focus a pane shows the page: the page itself, as a small pane does, or as one full of words does. */
internal enum class Haze { None, Soft, Deep }

/**
 * What a pane of glass looks through to: a recording of everything drawn under it. Put it on the page with
 * [glassScene] and give it to the controls that float over the page through [LocalGlassScene]. Those controls must not
 * be inside what is recorded, or the glass would be looking at itself.
 *
 * The page is put out of focus once, small, for every pane over it: a blur keeps nothing that a quarter of the points
 * don't show, and seven panes that each drew and blurred the page for themselves were most of what glass cost.
 */
@Stable
class GlassScene internal constructor(internal val layer: GraphicsLayer, private val soft: GraphicsLayer, private val deep: GraphicsLayer, private val clear: Boolean, always: Boolean, private val sharp: Boolean) {
    /** How many look through to it now; with none, and unless it is always looked through, nothing is recorded. */
    internal var watched by mutableIntStateOf(if (always) 1 else 0)

    internal var page: LayoutCoordinates? = null
        set(value) {
            field = value
            views.forEach(GlassView::look)
        }
    internal val views = LinkedHashSet<GlassView>()

    /** By how much the small pictures are smaller than the page. */
    private var softBy = 1f
    private var deepBy = 1f

    /** Points the small pictures at the page just recorded. They are drawn only if a pane shows them. */
    internal fun soften(page: DrawScope): Unit = with(page) {
        if (sharp) return
        val slight = (if (clear) SoftClear else SoftFrosted).toPx()
        val much = (if (clear) DeepClear else DeepFrosted).toPx()
        softBy = (slight / Grain).coerceIn(1f, MostSmaller)
        deepBy = (much / Grain).coerceIn(softBy, softBy * MostSmaller)
        blurred(soft, softBy, slight) { drawLayer(layer) }
        // Out of the small picture and not out of the page: smaller by steps, or its letters would flicker as they pass.
        blurred(deep, deepBy, sqrt(much * much - slight * slight)) { small(soft, softBy) }
    }

    private fun DrawScope.blurred(into: GraphicsLayer, by: Float, sigma: Float, draw: DrawScope.() -> Unit) {
        val radius = (sigma / by - 0.5f) / SigmaPerRadius
        into.renderEffect = effects.getOrPut(radius) { BlurEffect(radius, radius, TileMode.Clamp) }
        into.record(IntSize(ceil(size.width / by).toInt().coerceAtLeast(1), ceil(size.height / by).toInt().coerceAtLeast(1))) { scale(1f / by, Offset.Zero) { draw() } }
    }

    private val effects = HashMap<Float, BlurEffect>()

    private fun DrawScope.small(layer: GraphicsLayer, by: Float) = scale(by, Offset.Zero) { drawLayer(layer) }

    /** The page, from its own corner. */
    internal fun DrawScope.show(haze: Haze) = when (haze) {
        Haze.None -> drawLayer(layer)
        Haze.Soft -> small(soft, softBy)
        Haze.Deep -> small(deep, deepBy)
    }

    private companion object {
        val SoftClear = 3.2.dp
        val SoftFrosted = 8.dp
        val DeepClear = 11.dp
        val DeepFrosted = 18.dp

        /** How many points of a small picture its blur spreads over: with fewer the points themselves would show. */
        const val Grain = 2.4f
        const val MostSmaller = 4f

        /** What Android and Skia make of a blur's radius. */
        const val SigmaPerRadius = 0.57735f
    }
}

/**
 * [scene] as one pane sees it. The pane is drawn again when what lies under it changes or when it moves over the page,
 * and not when both move together, as they do when a drawer pushes the whole screen aside.
 */
@Stable
internal class GlassView(val scene: GlassScene) {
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

    /** What lies under the pane, in the pane's own coordinates. */
    fun DrawScope.show(haze: Haze) {
        val at = from ?: return
        withTransform({ transform(Matrix(at)) }) { with(scene) { show(haze) } }
    }

    private companion object {
        /** What moves less than this hasn't moved: the sums of two floating positions never come out quite the same. */
        const val StillPx = 0.02f
    }
}

/** What a pane sees of [scene], as far out of focus as [haze]. */
@Composable
internal fun rememberSights(scene: GlassScene, haze: Haze): List<GlassSight> = remember(scene, haze) { listOf(GlassSight(GlassView(scene), haze)) }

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

/** A scene to look through to: [always], or only while something says so with [LookThrough]. One that is only ever seen in focus is [sharp]. */
@Composable
fun rememberGlassScene(always: Boolean = true, sharp: Boolean = false): GlassScene {
    val layer = rememberGraphicsLayer()
    val soft = rememberGraphicsLayer()
    val deep = rememberGraphicsLayer()
    val clear = LocalGlassLook.current != GlassLook.Frosted
    return remember(layer, soft, deep, clear, always, sharp) { GlassScene(layer, soft, deep, clear, always, sharp) }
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
        scene.soften(this)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        scene.page = coordinates
    }

    override fun onDetach() {
        scene.page = null
    }
}
