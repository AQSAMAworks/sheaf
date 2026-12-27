// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.offset
import kotlin.math.roundToInt
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.FittedLabel
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.scrollEdge
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.designsystem.motion.elastic

/**
 * A page of settings: its name beside the way back, and [content] scrolling under them. As it scrolls the name's [icon]
 * goes and the bar draws itself in, finger for finger, so a page being read has the window almost to itself. [above]
 * stays put under the bar; a [sample] there shrinks with it to one line that can be opened again. With glass the bar's
 * parts float over the page as panes of their own; without it they lie on a small bar.
 */
@Composable
internal fun BarredPage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    position: ScrollState = rememberScrollState(),
    above: (@Composable () -> Unit)? = null,
    sample: SampleLook? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glassy = glassChosen
    val page = rememberGlassScene()
    val density = LocalDensity.current
    // The bar's text grows with the system's; the room it is given does too.
    val big = density.fontScale.coerceAtLeast(1f)
    val barFold = BarHeight * big - SmallBarHeight * big.coerceAtMost(1.3f)
    val fold = with(density) { barFold.roundToPx() + if (sample != null) (SampleHeight - SmallSampleHeight).roundToPx() else 0 }
    // How far it has drawn itself in, 0 to 1. Nothing hears of the scroll once it is past that.
    val folded = remember(position, fold) { derivedStateOf { if (fold == 0) 0f else (position.value.toFloat() / fold).coerceIn(0f, 1f) } }
    val opened = rememberOpenedSample(position, folded, fold)
    val top: @Composable () -> Unit = {
        CompositionLocalProvider(LocalGlassScene provides page) {
            FoldingBar(
                folded = folded::value,
                sampleOpen = { opened.open.value },
                tall = BarHeight * big,
                fold = barFold,
                ground = { if (glassy) Box(Modifier.scrollEdge(SheafTheme.extras.ground, veil = pageAlone())) else BarGround(folded::value, tinted = above == null && sample == null) },
                bar = { PageName(title, icon, onBack, folded::value) },
                above = above,
                sample = sample?.let { look -> { LookSample(look, shown = { maxOf(1f - folded.value, opened.open.value) }, onToggle = opened::toggle) } },
            )
        }
    }
    // What floats is measured first, so the page can begin under it and still run up behind it. Its height is always the
    // one it has at rest, so drawing it in measures nothing of the page again.
    SubcomposeLayout(modifier.fillMaxSize().windowGround()) { room ->
        val floating = subcompose("top", top).map { it.measure(room.copy(minHeight = 0)) }
        val under = floating.maxOfOrNull { it.height } ?: 0
        val lying = subcompose("page") {
            Column(
                Modifier.fillMaxSize().then(if (glassy) Modifier.glassScene(page).windowGround() else Modifier).imePadding().elastic().verticalScroll(position),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(PageColumn.padding(top = under.toDp(), bottom = 32.dp).navigationBarsPadding(), content = content)
            }
        }.map { it.measure(Constraints.fixed(room.maxWidth, room.maxHeight)) }
        layout(room.maxWidth, room.maxHeight) {
            lying.forEach { it.place(0, 0) }
            floating.forEach { it.place(0, 0) }
        }
    }
}

/** The bar's height at rest and drawn in, under the status bar and with the gaps around it. */
private val BarHeight = 72.dp
private val SmallBarHeight = 52.dp

/** The gap under what stays below the bar, before the page. */
private val AboveGap = 8.dp

/** The widest a page's column gets, and its margins. */
private val PageColumn = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = Gutter)

/** The page has the window to itself; in a pane beside others the ground they share shows no veil. */
@Composable
private fun pageAlone(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } < 600.dp

/** The bar's own ground without glass: it takes a tint once the page is under it, unless what stays lies between them. */
@Composable
private fun BarGround(folded: () -> Float, tinted: Boolean) {
    val ground = SheafTheme.extras.ground
    val under = if (tinted) MaterialTheme.colorScheme.surfaceContainerHigh else ground
    Box(Modifier.drawBehind { drawRect(lerp(ground, under, folded())) })
}

/**
 * Lays out the bar, what stays under it and the sample, and draws them in together. It always says it is as tall as at
 * rest; what it reads of the scroll moves and sizes only its own few parts.
 */
@Composable
private fun FoldingBar(
    folded: () -> Float,
    sampleOpen: () -> Float,
    tall: Dp,
    fold: Dp,
    ground: @Composable () -> Unit,
    bar: @Composable () -> Unit,
    above: (@Composable () -> Unit)?,
    sample: (@Composable () -> Unit)?,
) {
    val insets = WindowInsets.statusBars
    Layout(
        contents = listOf(ground, { Box(PageColumn) { bar() } }, { if (above != null) Box(PageColumn) { above() } }, { if (sample != null) Box(PageColumn) { sample() } }),
        modifier = Modifier.fillMaxWidth().semantics { isTraversalGroup = true; traversalIndex = -1f },
    ) { (grounds, bars, aboves, samples), room ->
        val status = insets.getTop(this)
        val gap = AboveGap.roundToPx()
        val at = folded()
        val barNow = tall.toPx() - fold.toPx() * at
        val wide = room.copy(minWidth = 0, minHeight = 0)
        val barPlaced = bars.map { it.measure(wide.copy(minHeight = barNow.roundToInt(), maxHeight = barNow.roundToInt())) }
        val abovePlaced = aboves.map { it.measure(wide) }
        val aboveHeight = abovePlaced.sumOf { it.height + gap }
        val full = SampleHeight.toPx()
        val small = SmallSampleHeight.toPx()
        val sampleRest = full + (small - full) * at
        val sampleNow = maxOf(sampleRest, small + (full - small) * sampleOpen())
        val samplePlaced = samples.map { it.measure(wide.copy(minHeight = sampleNow.roundToInt(), maxHeight = sampleNow.roundToInt())) }
        val sampleGap = if (samples.isEmpty()) 0 else gap
        // Behind the bar as it is without the sample opened over the page, which has a ground of its own.
        val covered = status + barNow.roundToInt() + aboveHeight + if (samples.isEmpty()) 0 else sampleRest.roundToInt() + sampleGap
        val groundPlaced = grounds.map { it.measure(Constraints.fixed(room.maxWidth, covered)) }
        val rest = status + tall.roundToPx() + aboveHeight + if (samples.isEmpty()) 0 else full.roundToInt() + sampleGap
        fun middle(width: Int) = (room.maxWidth - width) / 2
        layout(room.maxWidth, rest) {
            groundPlaced.forEach { it.place(0, 0) }
            var y = status
            barPlaced.forEach { it.place(middle(it.width), y) }
            y += barNow.roundToInt()
            abovePlaced.forEach {
                it.place(middle(it.width), y)
                y += it.height + gap
            }
            samplePlaced.forEach { it.place(middle(it.width), y) }
        }
    }
}

/** The way back and the page's name, whose icon leaves as the bar draws in while the name gets smaller. */
@Composable
private fun PageName(title: String, icon: ImageVector?, onBack: (() -> Unit)?, folded: () -> Float) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (glassChosen) 8.dp else 4.dp)) {
        val name: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Box(Modifier.shrinking(folded, to = 0f, fade = true).padding(end = 12.dp)) {
                        Box(Modifier.size(40.dp).background(colors.secondaryContainer, MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
                            Icon(icon, contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                FittedLabel(title, MaterialTheme.typography.titleLarge, LocalContentColor.current, Modifier.shrinking(folded, to = 0.82f).semantics { heading() }, smallest = 16.sp)
            }
        }
        if (glassChosen) {
            if (onBack != null) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, SheafTheme.strings.back, onBack, Modifier.sized(folded, 48.dp, 40.dp))
            GlassSurface(CircleShape, SheafTheme.extras.searchBar, Modifier.weight(1f, fill = false).atLeastTall(folded, 56.dp, 40.dp), GlassDepth.Button, contentAlignment = Alignment.Center) {
                Box(Modifier.padding(start = if (icon != null) 8.dp else 20.dp, end = 20.dp).startingMore(folded, if (icon != null) 8.dp else 0.dp)) { name() }
            }
        } else {
            if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.offset(x = (-8).dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = SheafTheme.strings.back) }
            Box(Modifier.weight(1f)) { name() }
        }
    }
}

/** Measured once at its full size, and drawn and given room at a size that goes to [to] of it as [by] goes to 1. */
private fun Modifier.shrinking(by: () -> Float, to: Float, fade: Boolean = false): Modifier = layout { measurable, room ->
    val whole = measurable.measure(room)
    val now = 1f + (to - 1f) * by()
    layout((whole.width * now).roundToInt(), (whole.height * now).roundToInt()) {
        whole.placeRelativeWithLayer(0, 0) {
            val still = 1f + (to - 1f) * by()
            scaleX = still
            scaleY = still
            // Gone by the time it is too small to be anything.
            alpha = if (fade) ((still - 0.35f) / 0.65f).coerceIn(0f, 1f) else 1f
            transformOrigin = TransformOrigin(if (layoutDirection == LayoutDirection.Rtl) 1f else 0f, 0f)
        }
    }
}

/** A square going from [from] to [to] as [by] goes to 1. */
private fun Modifier.sized(by: () -> Float, from: Dp, to: Dp): Modifier = layout { measurable, _ ->
    val side = lerp(from, to, by()).roundToPx()
    val square = measurable.measure(Constraints.fixed(side, side))
    layout(side, side) { square.place(0, 0) }
}

private fun Modifier.atLeastTall(by: () -> Float, from: Dp, to: Dp): Modifier = layout { measurable, room ->
    val placeable = measurable.measure(room.copy(minHeight = lerp(from, to, by()).roundToPx().coerceAtMost(room.maxHeight)))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Room at the start that grows to [more] as [by] goes to 1. */
private fun Modifier.startingMore(by: () -> Float, more: Dp): Modifier = layout { measurable, room ->
    val gap = (more.toPx() * by()).roundToInt()
    val placeable = measurable.measure(room.offset(horizontal = -gap))
    layout(placeable.width + gap, placeable.height) { placeable.placeRelative(gap, 0) }
}

/**
 * The colours of a setting's row: a card like a note's or, with glass, a pane that lets the ground's colours through.
 * Nothing moves behind it, so it is a tint and a rim, and costs what a card does. Every ink reads on the ground as it
 * does on the card, and so on any mix of the two.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun paneColors(): ListItemColors {
    val card = rowColors()
    if (!glassChosen) return card
    val clear = if (card.containerColor.luminance() > 0.5f) 0.56f else 0.5f
    return card.copy(containerColor = card.containerColor.copy(alpha = clear))
}

/** A pane keeps its corners when it is pressed: its rim is drawn around them. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun paneShapes(index: Int, count: Int): ListItemShapes {
    if (!glassChosen) return segmentShapes(index, count)
    val shape = segmentCorners(index, count)
    return ListItemDefaults.shapes(shape = shape, selectedShape = shape, pressedShape = shape, focusedShape = shape, hoveredShape = shape)
}

/** The edge of a pane, which catches the light from above; nothing without glass. */
@Composable
internal fun Modifier.paneRim(index: Int, count: Int): Modifier {
    if (!glassChosen) return this
    val shape = segmentCorners(index, count)
    val bright = SheafTheme.extras.ground.luminance() > 0.5f
    return drawWithCache {
        val wide = RimWidth.toPx()
        // Drawn inside the edge, where the row's own clip can't take half of it.
        val outline = shape.createOutline(Size(size.width - wide, size.height - wide), layoutDirection, this)
        val light = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (bright) 0.95f else 0.3f),
            0.5f to Color.White.copy(alpha = if (bright) 0.5f else 0.1f),
            1f to Color.White.copy(alpha = if (bright) 0.7f else 0.16f),
            startY = 0f,
            endY = size.height,
        )
        val gather = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (bright) 0.22f else 0.05f), Color.White.copy(alpha = 0f)),
            startY = 0f,
            endY = GatherDepth.toPx(),
        )
        onDrawWithContent {
            drawContent()
            translate(wide / 2, wide / 2) {
                if (index == 0) drawOutline(outline, gather)
                drawOutline(outline, light, style = Stroke(wide))
            }
        }
    }
}

private val RimWidth: Dp = 1.dp

/** How far down a card the light under its top edge reaches. */
private val GatherDepth: Dp = 36.dp
