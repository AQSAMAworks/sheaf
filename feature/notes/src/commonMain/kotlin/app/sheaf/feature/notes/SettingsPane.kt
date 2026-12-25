// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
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
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.animateDpAsState
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.elastic
import app.sheaf.core.designsystem.motion.expandHorizontally
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkHorizontally
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.scrollEdge
import app.sheaf.core.designsystem.windowGround

/**
 * A page of settings: its name (and optional [icon]) beside the way back, [above] staying put, and [content] scrolling
 * under both. As the page scrolls, the top bar condenses and hides the header icon so the content gets maximum space.
 */
@Composable
internal fun BarredPage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    position: ScrollState = rememberScrollState(),
    above: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (glassChosen) {
        GlassPage(title, onBack, modifier, icon, position, above, content)
    } else {
        SolidPage(title, onBack, modifier, icon, position, above, content)
    }
}

/** The widest a page's column gets, and its margins. */
private val PageColumn = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = Gutter)

/** Scroll distance after which a settings page header condenses and hides its leading icon. */
private val CondenseAfter = 28.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SolidPage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier,
    icon: ImageVector?,
    position: ScrollState,
    above: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val condensePx = with(LocalDensity.current) { CondenseAfter.roundToPx() }
    val condensed by remember(position, condensePx) { derivedStateOf { position.value > condensePx } }
    val barHeight by animateDpAsState(if (condensed) 42.dp else 56.dp, label = "bar height")
    val titleScale by animateFloatAsState(if (condensed) 0.88f else 1f, label = "bar title")
    val barFill by animateColorAsState(
        if (condensed && above == null) MaterialTheme.colorScheme.surfaceContainerHigh else onWindowGround,
        label = "bar fill",
    )
    Scaffold(
        modifier = modifier.windowGround(),
        containerColor = onWindowGround,
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
        topBar = {
            Box(
                Modifier.fillMaxWidth().background(barFill).statusBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .heightIn(min = barHeight)
                        .padding(horizontal = if (onBack != null) 4.dp else Gutter, vertical = if (condensed) 2.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.size(if (condensed) 40.dp else 48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = SheafTheme.strings.back)
                        }
                    }
                    AnimatedVisibility(
                        visible = icon != null && !condensed,
                        enter = fadeIn() + expandHorizontally(),
                        exit = fadeOut() + shrinkHorizontally(),
                    ) {
                        if (icon != null) {
                            Surface(
                                Modifier.size(32.dp),
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    FittedLabel(
                        title,
                        MaterialTheme.typography.titleLarge,
                        MaterialTheme.colorScheme.onSurface,
                        Modifier
                            .weight(1f)
                            .graphicsLayer {
                                scaleX = titleScale
                                scaleY = titleScale
                            }
                            .semantics { heading() },
                        smallest = 16.sp,
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (above != null) Box(PageColumn) { above() }
            // The scroll takes the whole width, so the wheel works beside the column too.
            Column(Modifier.weight(1f).fillMaxWidth().elastic().verticalScroll(position), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(PageColumn.padding(bottom = 32.dp), content = content)
            }
        }
    }
}

@Composable
private fun GlassPage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier,
    icon: ImageVector?,
    position: ScrollState,
    above: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val page = rememberGlassScene()
    val density = LocalDensity.current
    val alone = with(density) { LocalWindowInfo.current.containerSize.width.toDp() } < 600.dp
    val condensePx = with(density) { CondenseAfter.roundToPx() }
    val condensed by remember(position, condensePx) { derivedStateOf { position.value > condensePx } }
    val pillHeight by animateDpAsState(if (condensed) 36.dp else 48.dp, label = "glass pill")
    val topGap by animateDpAsState(if (condensed) 2.dp else 8.dp, label = "glass top")
    val bottomGap by animateDpAsState(if (condensed) 4.dp else 12.dp, label = "glass bottom")
    val titleScale by animateFloatAsState(if (condensed) 0.88f else 1f, label = "glass title")
    // Anchor the scroll column's top inset to the uncollapsed header height so collapsing header/preview never causes a scroll jump.
    var restingInset by remember(title, above != null) { mutableIntStateOf(0) }

    val top: @Composable () -> Unit = {
        CompositionLocalProvider(LocalGlassScene provides page) {
            Box(Modifier.fillMaxWidth().semantics { isTraversalGroup = true; traversalIndex = -1f }, contentAlignment = Alignment.TopCenter) {
                Box(Modifier.matchParentSize().scrollEdge(SheafTheme.extras.ground, veil = alone))
                Column(
                    PageColumn.statusBarsPadding().padding(top = topGap, bottom = bottomGap),
                    verticalArrangement = Arrangement.spacedBy(if (condensed) 6.dp else 8.dp),
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = pillHeight), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onBack != null) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, SheafTheme.strings.back, onBack)
                        GlassSurface(CircleShape, SheafTheme.extras.searchBar, Modifier.weight(1f, fill = false).heightIn(min = pillHeight), GlassDepth.Button, contentAlignment = Alignment.Center) {
                            Row(
                                Modifier.padding(
                                    horizontal = if (condensed) 14.dp else 18.dp,
                                    vertical = if (condensed) 4.dp else 8.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AnimatedVisibility(
                                    visible = icon != null && !condensed,
                                    enter = fadeIn() + expandHorizontally(),
                                    exit = fadeOut() + shrinkHorizontally(),
                                ) {
                                    if (icon != null) {
                                        Icon(
                                            icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                FittedLabel(
                                    title,
                                    MaterialTheme.typography.titleLarge,
                                    LocalContentColor.current,
                                    Modifier
                                        .graphicsLayer {
                                            scaleX = titleScale
                                            scaleY = titleScale
                                        }
                                        .semantics { heading() },
                                    smallest = 16.sp,
                                )
                            }
                        }
                    }
                    above?.invoke()
                }
            }
        }
    }
    // What floats is measured first, so the page can begin under it and still run up behind it.
    SubcomposeLayout(modifier.fillMaxSize().windowGround()) { room ->
        val floating = subcompose("top", top).map { it.measure(room.copy(minHeight = 0)) }
        val under = floating.maxOfOrNull { it.height } ?: 0
        if (restingInset == 0 || (!condensed && under > restingInset)) restingInset = under
        val topInset = restingInset.coerceAtLeast(under)
        val lying = subcompose("page") {
            Column(
                Modifier.fillMaxSize().glassScene(page).windowGround().imePadding().elastic().verticalScroll(position),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(PageColumn.padding(top = topInset.toDp(), bottom = 32.dp).navigationBarsPadding(), content = content)
            }
        }.map { it.measure(Constraints.fixed(room.maxWidth, room.maxHeight)) }
        layout(room.maxWidth, room.maxHeight) {
            lying.forEach { it.place(0, 0) }
            floating.forEach { it.place(0, 0) }
        }
    }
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
