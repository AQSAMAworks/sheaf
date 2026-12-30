// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** How a pane is cut: what its edge does to the page and to the light, and how far it stands off the page. */
@Immutable
internal data class GlassCut(
    /** How far in from the edge the glass is curved. */
    val band: Dp,
    /** How far the very edge reaches in for what it shows, as a share of [band]. */
    val bend: Float = 0.62f,
    /** How far red and blue part where it bends most, as a share of the way it bends. */
    val split: Float = 0f,
    /** The strength and the thickness of the light along the edge. */
    val glint: Float = 0.9f,
    val line: Dp = 0.9.dp,
    val shade: Float = 0.1f,
    val shadow: Dp = 14.dp,
    val shadowDark: Float = 0.1f,
)

/** One outline in the pane's own coordinates, with its corners clockwise from the top left. */
internal class GlassOutline(val at: Rect, val corners: FloatArray, val tone: GlassTone)

/** What a pane looks like at this moment; read as it is drawn, so whatever it is made from redraws the pane alone. */
internal class GlassMoment(val first: GlassOutline, val second: GlassOutline? = null, /** How far apart two outlines still run together, in pixels. */ val fuse: Float = 0f)

/** Something a pane shows: [view]'s page as far out of focus as [haze], and [zoom] times its size about the middle. */
@Immutable
internal class GlassSight(val view: GlassView, val haze: Haze, val zoom: () -> Float = { 1f })

/** Draws a pane of glass here, under this place's own content. [moment] says its outline and colours, or null for none. */
internal fun Modifier.glassPane(
    sights: List<GlassSight>,
    cut: GlassCut,
    light: State<Float>,
    /** How far the pane has come out of the page, 0 to 1: it forms as glass and doesn't fade in as a picture. */
    form: () -> Float = { 1f },
    moment: DrawScope.() -> GlassMoment?,
): Modifier = this then GlassPaneElement(sights, cut, light, form, moment)

/** The corners of [shape] on a pane of [size], clockwise from the top left whatever way the text runs. */
internal fun DrawScope.cornersOf(shape: CornerBasedShape, size: Size = this.size): FloatArray {
    val most = size.minDimension / 2f
    val start = shape.topStart.toPx(size, this) to shape.bottomStart.toPx(size, this)
    val end = shape.topEnd.toPx(size, this) to shape.bottomEnd.toPx(size, this)
    val (left, right) = if (layoutDirection == LayoutDirection.Ltr) start to end else end to start
    return floatArrayOf(left.first, right.first, right.second, left.second).also { for (i in it.indices) it[i] = it[i].coerceIn(0f, most) }
}

private data class GlassPaneElement(
    val sights: List<GlassSight>,
    val cut: GlassCut,
    val light: State<Float>,
    val form: () -> Float,
    val moment: DrawScope.() -> GlassMoment?,
) : ModifierNodeElement<GlassPaneNode>() {
    override fun create() = GlassPaneNode(this)

    override fun update(node: GlassPaneNode) = node.become(this)

    override fun InspectorInfo.inspectableProperties() {
        name = "glassPane"
    }
}

/** Something drawn from the pages under it: it tells its views where it is, and has the picture that its effect goes over. */
internal abstract class LookingNode(private var sights: List<GlassSight>) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var layer: GraphicsLayer? = null
    private var place: LayoutCoordinates? = null

    override fun onAttach() = sights.forEach { it.view.scene.views += it.view }

    override fun onDetach() {
        leave()
        place = null
        layer?.let(requireGraphicsContext()::releaseGraphicsLayer)
        layer = null
    }

    private fun leave() = sights.forEach {
        it.view.scene.views -= it.view
        it.view.pane = null
    }

    protected fun see(now: List<GlassSight>) {
        if (now == sights) return
        leave()
        sights = now
        onAttach()
        place?.let(::onGloballyPositioned)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        place = coordinates
        sights.forEach { it.view.pane = coordinates }
    }

    /** What is seen from here, put through [effect]: a picture [by] times smaller than its place, for one that is all soft. */
    protected fun DrawScope.drawSights(effect: RenderEffect, by: Float = 1f) {
        val into = layer ?: requireGraphicsContext().createGraphicsLayer().also { layer = it }
        into.renderEffect = effect
        into.record(smaller(by)) {
            scale(1f / by, Offset.Zero) { for (sight in sights) scale(sight.zoom(), center * by) { with(sight.view) { show(sight.haze) } } }
        }
        // Such an effect may colour what is clear, so where nothing cuts it off Skia works it out for the whole window.
        clipRect { scale(by, Offset.Zero) { drawLayer(into) } }
    }
}

private fun DrawScope.smaller(by: Float) = IntSize(ceil(size.width / by).toInt(), ceil(size.height / by).toInt())

private class GlassPaneNode(private var pane: GlassPaneElement) : LookingNode(pane.sights) {
    /** The numbers the effect was last made with. Under a list that moves they stay, and so does the effect. */
    private var numbers = FloatArray(0)
    private var effect: RenderEffect? = null
    private var shadow: GraphicsLayer? = null
    private var cast = FloatArray(0)

    override fun onDetach() {
        super.onDetach()
        shadow?.let(requireGraphicsContext()::releaseGraphicsLayer)
        shadow = null
        cast = FloatArray(0)
    }

    fun become(now: GlassPaneElement) {
        if (now.cut != pane.cut) numbers = FloatArray(0)
        pane = now
        see(now.sights)
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val formed = pane.form().coerceIn(0f, 1f)
        val now = if (formed > 0f && size.minDimension >= 1f) pane.moment(this) else null
        if (now != null) {
            drawShadow(now, formed)
            drawSights(effect(now, formed))
        }
        drawContent()
    }

    /**
     * The shadow keeps a small picture of its own, for it is all soft and hardly ever changes: what moves under the pane
     * is drawn with it as it is.
     */
    private fun DrawScope.drawShadow(now: GlassMoment, formed: Float) {
        val cut = pane.cut
        val soft = cut.shadow.toPx() * 0.5f
        if (soft <= 0f || cut.shadowDark <= 0f) return
        val out = ceil(soft * 4f)
        val by = (soft * 0.16f).coerceIn(1f, 4f)
        val wanted = floatArrayOf(size.width, size.height, now.fuse, formed, soft, cut.shadowDark) + now.first.place() + (now.second?.place() ?: FloatArray(0))
        val into = shadow ?: requireGraphicsContext().createGraphicsLayer().also {
            it.compositingStrategy = CompositingStrategy.Offscreen
            shadow = it
        }
        if (!wanted.contentEquals(cast)) {
            cast = wanted
            val whole = Size(size.width + 2 * out, size.height + 2 * out)
            val draw = shadowOf(now, soft, cut.shadowDark * formed, Offset(-out, -out), whole)
            into.record(IntSize(ceil(whole.width / by).toInt(), ceil(whole.height / by).toInt())) {
                scale(1f / by, Offset.Zero) { translate(out, out) { draw() } }
            }
        }
        translate(-out, -out) { scale(by, Offset.Zero) { drawLayer(into) } }
    }

    private fun DrawScope.effect(now: GlassMoment, formed: Float): RenderEffect {
        val cut = pane.cut
        val turn = pane.light.value * PI.toFloat() / 180f
        val band = cut.band.toPx().coerceAtMost(minOf(now.first.at.minDimension, now.second?.at?.minDimension?.takeIf { it > 0f } ?: Float.MAX_VALUE) * 0.42f).coerceAtLeast(1f)
        val asked = floatArrayOf(size.width, size.height, turn, band, formed, now.fuse) + now.first.numbers() + (now.second?.numbers() ?: FloatArray(0))
        effect?.let { if (asked.contentEquals(numbers)) return it }
        val program = if (now.second == null) GlassShaders.pane else GlassShaders.twin
        program.set("size", size.width, size.height)
        program.set("lens", band, band * cut.bend, cut.split, cut.line.toPx())
        // The light is given by where it goes, and the edge that faces it is on the side it comes from.
        program.set("light", -cos(turn), -sin(turn), cut.glint, cut.shade)
        program.set("form", formed)
        program.outline(now.first, "")
        program.tone(now.first.tone, "")
        if (now.second != null) {
            program.outline(now.second, "2")
            program.tone(now.second.tone, "2")
            program.set("fuse", now.fuse)
        }
        numbers = asked
        return program.effect().also { effect = it }
    }

    private fun GlassOutline.place() = floatArrayOf(at.left, at.top, at.right, at.bottom) + corners

    private fun GlassOutline.numbers() = place() + floatArrayOf(tone.pane.red, tone.pane.green, tone.pane.blue, tone.cover, tone.room, tone.vivid)

    private fun GlassProgram.tone(of: GlassTone, which: String) {
        set("tint$which", of.pane.red * of.pane.red, of.pane.green * of.pane.green, of.pane.blue * of.pane.blue, of.cover)
        set("curve$which", of.room, if (of.lifts) 1f else 0f, of.vivid, 0f)
    }
}

/**
 * Draws the shadow of [now] over [whole] from [from]. Android throws away what a layer has recorded while the app is out
 * of sight, and runs this again when it is back, long after other panes have used the same program: so it gives the
 * program all of its numbers itself, each time.
 */
internal fun shadowOf(now: GlassMoment, soft: Float, dark: Float, from: Offset, whole: Size): DrawScope.() -> Unit = {
    val program = GlassShaders.shadow
    program.outline(now.first, "")
    program.outline(now.second, "2")
    program.set("fuse", now.fuse)
    program.set("fall", soft, soft * 0.62f, dark, dark * 0.5f)
    drawRect(ShaderBrush(program.shader()), from, whole)
}

private fun GlassProgram.outline(of: GlassOutline?, which: String) {
    if (of == null) return set("box$which", 0f, 0f, 0f, 0f)
    set("box$which", of.at.center.x, of.at.center.y, of.at.width / 2f, of.at.height / 2f)
    set("radii$which", of.corners[0], of.corners[1], of.corners[2], of.corners[3])
}
