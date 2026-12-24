// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.ScrollState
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.scrollEdge
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.designsystem.motion.elastic

/**
 * A page of settings: its name beside the way back, [above] staying put, and [content] scrolling under both. With glass
 * those float over the page as panes of their own; without it they are a small bar.
 */
@Composable
internal fun BarredPage(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    position: ScrollState = rememberScrollState(),
    above: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (glassChosen) GlassPage(title, onBack, modifier, position, above, content) else SolidPage(title, onBack, modifier, position, above, content)
}

/** The widest a page's column gets, and its margins. */
private val PageColumn = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = Gutter)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SolidPage(title: String, onBack: (() -> Unit)?, modifier: Modifier, position: ScrollState, above: (@Composable () -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    Scaffold(
        modifier = modifier.windowGround().nestedScroll(scroll.nestedScrollConnection),
        containerColor = onWindowGround,
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
        topBar = {
            TopAppBar(
                // At the largest text a page's name gets smaller before it loses letters.
                title = { FittedLabel(title, LocalTextStyle.current, LocalContentColor.current, smallest = 16.sp) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = SheafTheme.strings.back) }
                    }
                },
                scrollBehavior = scroll,
                // It tints as the page scrolls under it, unless something that stays lies between them.
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = onWindowGround,
                    scrolledContainerColor = if (above == null) MaterialTheme.colorScheme.surfaceContainerHigh else onWindowGround,
                ),
            )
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
private fun GlassPage(title: String, onBack: (() -> Unit)?, modifier: Modifier, position: ScrollState, above: (@Composable () -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    val page = rememberGlassScene()
    val alone = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } < 600.dp
    val top: @Composable () -> Unit = {
        CompositionLocalProvider(LocalGlassScene provides page) {
            Box(Modifier.fillMaxWidth().semantics { isTraversalGroup = true; traversalIndex = -1f }, contentAlignment = Alignment.TopCenter) {
                Box(Modifier.matchParentSize().scrollEdge(SheafTheme.extras.ground, veil = alone))
                Column(PageColumn.statusBarsPadding().padding(top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onBack != null) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, SheafTheme.strings.back, onBack)
                        GlassSurface(CircleShape, SheafTheme.extras.searchBar, Modifier.weight(1f, fill = false).heightIn(min = 48.dp), GlassDepth.Button, contentAlignment = Alignment.Center) {
                            FittedLabel(title, MaterialTheme.typography.titleLarge, LocalContentColor.current, Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { heading() }, smallest = 16.sp)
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
        val lying = subcompose("page") {
            Column(
                Modifier.fillMaxSize().glassScene(page).windowGround().imePadding().elastic().verticalScroll(position),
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
