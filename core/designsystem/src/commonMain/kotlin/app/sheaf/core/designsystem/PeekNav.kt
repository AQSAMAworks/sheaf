// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.expandHorizontally
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.pop
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.shrinkHorizontally
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import kotlin.math.abs
import kotlin.math.roundToInt

/** One line of a card: something recent to jump to, or the card's action. */
@Immutable
class PeekRow(
    val title: String,
    val supporting: String? = null,
    val icon: ImageVector? = null,
    /** The icon's colour, when it says something (a file type, a status); the row's own colour otherwise. */
    val tint: Color = Color.Unspecified,
    val onOpen: () -> Unit,
)

/** What a hold on an item shows: at most four rows, so the finger never travels far, then the one likely action. */
@Immutable
class PeekCard(val title: String, val rows: List<PeekRow>, val action: PeekRow? = null) {
    internal val size: Int get() = rows.size + if (action != null) 1 else 0
    internal fun at(index: Int): PeekRow? = rows.getOrNull(index) ?: action?.takeIf { index == rows.size }
}

@Immutable
class PeekNavItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    /** What a screen reader says, when [label] alone is too short. */
    val description: String = label,
    /** A short count over the icon, while the item is not the current one (whose screen says it itself). */
    val badge: String? = null,
    val tag: String = "peek-item:$label",
    /** The icon's colour while the item is the current one, when it says something: a folder's own colour. */
    val tint: Color = Color.Unspecified,
    /** The card, made when it is asked for; null when there is nothing to show just now. */
    val peek: () -> PeekCard? = { null },
)

/** The look, given by each app: the grammar is shared, the face is not. */
@Immutable
data class PeekNavStyle(
    val bar: Color,
    val barOutline: Color,
    val content: Color,
    val selectedContent: Color,
    /** The pill behind the current item, and the one that follows the finger. */
    val pill: Color,
    val card: Color,
    val cardOutline: Color,
    val cardContent: Color,
    val cardSecondary: Color,
    val accent: Color,
    /** The row under the finger. */
    val rowHighlight: Color,
    val label: Color,
    val onLabel: Color,
    /** The detached button. */
    val detached: Color,
    val onDetached: Color,
    val scrim: Color,
    val itemStyle: TextStyle,
    val titleStyle: TextStyle,
    val rowStyle: TextStyle,
    val supportingStyle: TextStyle,
    val barShape: CornerBasedShape = CircleShape,
    val cardShape: CornerBasedShape = RoundedCornerShape(28.dp),
    val rowRadius: Dp = 18.dp,
    val detachedShape: CornerBasedShape = RoundedCornerShape(24.dp),
    val barHeight: Dp = 64.dp,
    /** The room each side of an item's icon. */
    val itemPadding: Dp = 16.dp,
    val itemGap: Dp = 4.dp,
)

/**
 * The bar, with everything it opens. Lay it over the whole screen, last: idle, it takes no touches outside the bar.
 * [detached] is a button standing beside the bar, usually the one that creates. It follows the same rules, so a hold
 * on it opens the other ways to create; its index is `items.size`.
 *
 * Give Back to [PeekNavState.dismiss] while [PeekNavState.isOpen].
 */
@Composable
fun PeekNav(
    state: PeekNavState,
    items: List<PeekNavItem>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    style: PeekNavStyle,
    /** Said by a screen reader for a hold, such as "Show recent". */
    holdLabel: String,
    dismissLabel: String,
    modifier: Modifier = Modifier,
    detached: PeekNavItem? = null,
    barModifier: Modifier = Modifier,
) {
    val all = remember(items, detached) { if (detached == null) items else items + detached }
    val geometry = remember { NavGeometry() }
    geometry.items = all
    val density = LocalDensity.current
    geometry.reach = with(density) { 20.dp.toPx() }
    var overlayAt by remember { mutableStateOf(Offset.Zero) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }

    val haptics = LocalHapticFeedback.current

    fun openRow(item: Int, row: Int) {
        val chosen = all.getOrNull(item)?.peek?.invoke()?.at(row) ?: return
        haptics.confirm()
        chosen.onOpen()
    }

    val select by rememberUpdatedState(onSelect)
    // A lambda and not `::openRow`: references to a local function are equal whatever they captured, so the state would
    // keep the first one, with the rows the card had then.
    val openChosen by rememberUpdatedState { item: Int, row: Int -> openRow(item, row) }
    val touch by rememberUpdatedState(haptics)

    Box(
        modifier.fillMaxSize().onGloballyPositioned {
            overlayAt = it.positionInRoot()
            overlaySize = it.size
        },
    ) {
        val dim by animateFloatAsState(if (state.isOpen) 1f else if (state.scrubbing) 0.45f else 0f, tween(180), label = "peek scrim")
        if (dim > 0f || state.isOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(style.scrim, alpha = dim) }
                    .then(
                        if (state.isOpen) {
                            Modifier
                                .semantics {
                                    contentDescription = dismissLabel
                                    onClick { state.dismiss(); true }
                                }
                                .pointerInput(Unit) { detectTapGestures { state.dismiss() } }
                        } else {
                            Modifier
                        },
                    ),
            )
        }

        // Placed by where the finger is on the glass, so not mirrored with the text.
        val corner = Modifier.align(AbsoluteAlignment.TopLeft)
        PeekCardLayer(state, all, geometry, style, overlayAt, overlaySize, corner) { row ->
            val item = state.peeked ?: return@PeekCardLayer
            state.dismiss()
            openRow(item, row)
        }
        ScrubLabel(state, all, geometry, style, overlayAt, overlaySize, corner)

        val glassy = onGlass
        val body = remember { DockBody() }
        // What the bar is made of, for the lens that a finger raises over it.
        val made = if (glassy) rememberGlassScene(always = false, sharp = true) else null
        Box(Modifier.align(Alignment.BottomCenter).then(barModifier)) {
            if (made != null) DockGlass(body, state, made, style)
            Row(
                Modifier
                    .onGloballyPositioned { geometry.bar = it }
                    .pointerInput(geometry) {
                        awaitEachGesture {
                            // The bar reads the finger before its items do, so one gesture can cross them all. The items
                            // keep their own click for keyboards and screen readers.
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (!state.down(geometry.toRoot(down.position), geometry)) return@awaitEachGesture
                            down.consume()
                            var since = down.uptimeMillis
                            var now = since
                            try {
                                while (true) {
                                    val waiting = state.peeked == null && state.target != null
                                    val event = if (waiting) {
                                        val left = viewConfiguration.longPressTimeoutMillis - (now - since)
                                        try {
                                            withTimeout(left.coerceAtLeast(1)) { awaitPointerEvent(PointerEventPass.Initial) }
                                        } catch (_: PointerEventTimeoutCancellationException) {
                                            if (state.rest(geometry) == PeekFeel.Hold) touch.hold()
                                            // Nothing to show here: wait for the finger to move on.
                                            since = Long.MAX_VALUE / 2
                                            continue
                                        }
                                    } else {
                                        awaitPointerEvent(PointerEventPass.Initial)
                                    }
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    now = change.uptimeMillis
                                    val at = geometry.toRoot(change.position)
                                    if (change.changedToUpIgnoreConsumed()) {
                                        change.consume()
                                        when (val result = state.up(at, geometry)) {
                                            is PeekResult.Select -> select(result.item)
                                            is PeekResult.OpenRow -> openChosen(result.item, result.row)
                                            PeekResult.None -> Unit
                                        }
                                        return@awaitEachGesture
                                    }
                                    val before = state.target
                                    if (state.move(at, geometry) == PeekFeel.Tick) touch.tick()
                                    // The rest is timed from when the finger reached the item it is on.
                                    if (state.target != before) since = now
                                    event.changes.forEach { it.consume() }
                                }
                            } finally {
                                state.cancel()
                            }
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavBar(state, items, selected, geometry, style, select, holdLabel, made, Modifier.weight(1f, fill = false).onGloballyPositioned { body.bar = it.boundsInParent() })
                if (detached != null) {
                    DetachedButton(state, detached, items.size, geometry, style, select, holdLabel, body)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavBar(
    state: PeekNavState,
    items: List<PeekNavItem>,
    selected: Int?,
    geometry: NavGeometry,
    style: PeekNavStyle,
    onSelect: (Int) -> Unit,
    holdLabel: String,
    made: GlassScene?,
    modifier: Modifier,
) {
    val slots = remember { mutableStateMapOf<Int, Rect>() }
    val focus = state.peeked ?: state.target
    val lit = (if (state.scrubbing || state.isOpen || state.held) focus?.takeIf { it < items.size } else null) ?: selected
    val glassy = onGlass
    val pressed by animateFloatAsState(if (state.held && !state.scrubbing && !glassy) 0.9f else 1f, spring(0.6f, Spring.StiffnessMediumLow), label = "press")
    // On glass the pill rises off the bar under the finger and becomes a lens of its own.
    val lift = animateFloatAsState(if (glassy && state.held && !state.isOpen) 1f else 0f, spring(0.72f, 380f), label = "lift")
    val bar = rememberGlassScene(always = false, sharp = true)
    // The current item keeps a faint pill while the finger looks elsewhere: the way back stays marked.
    val anchor = selected?.let { slots[it] }
    val aim = lit?.let { slots[it] }
    val away by animateFloatAsState(if (lit != selected) 0.45f else 0f, label = "anchor")
    val shown by animateFloatAsState(if (aim != null) 1f else 0f, label = "pill")
    val pill = rememberStretch(aim)
    val fill = if (glassy) rememberLens(style.bar, style.content, style.pill, style.selectedContent) else 1f
    Box(modifier.height(style.barHeight)) {
        Row(
            // The slots are measured inside the padding, so the pill is drawn inside it too.
            Modifier
                .then(if (glassy) Modifier.glassScene(bar) else Modifier.glass(style.barShape, style.bar, GlassDepth.Bar, elevation = 8.dp, outline = style.barOutline, ink = style.content))
                .fillMaxHeight()
                .padding(BarPadding)
                .drawBehind {
                    if (anchor != null && away > 0f) {
                        drawRoundRect(style.pill, anchor.topLeft, anchor.size, CornerRadius(anchor.height / 2), alpha = away * fill)
                    }
                    val now = pill() ?: return@drawBehind
                    val rest = 1f - lift.value.coerceIn(0f, 1f)
                    val inset = Offset(now.width * (1 - pressed) / 2, now.height * (1 - pressed) / 2)
                    drawRoundRect(
                        style.pill,
                        now.topLeft + inset,
                        Size(now.width * pressed, now.height * pressed),
                        CornerRadius(now.height / 2),
                        alpha = shown * rest * fill,
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(style.itemGap),
        ) {
            items.forEachIndexed { index, item ->
                val on = index == (lit ?: -1)
                val tint by animateColorAsState(if (on) style.selectedContent else style.content, label = "item")
                Box(
                    Modifier
                        .then(if (index == selected) Modifier.weight(1f, fill = false) else Modifier)
                        .fillMaxHeight()
                        .onGloballyPositioned { at ->
                            geometry.slots[index] = at
                            val parent = at.parentLayoutCoordinates ?: return@onGloballyPositioned
                            slots[index] = parent.localBoundingBoxOf(at)
                        }
                        .testTag(item.tag)
                        .navItem(item, index == selected, holdLabel, onClick = { onSelect(index) }, onHold = { state.open(index) }),
                    contentAlignment = Alignment.Center,
                ) {
                    // The current item carries its name beside its icon; the others are icons alone, named by the label
                    // over a sliding finger and to a screen reader.
                    Row(Modifier.padding(horizontal = style.itemPadding), verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            val own = if (item.tint != Color.Unspecified && index == selected) item.tint else tint
                            Icon(if (on) item.selectedIcon else item.icon, contentDescription = null, tint = own, modifier = Modifier.pop(index == selected, most = 1.16f).size(24.dp))
                            item.badge?.takeIf { index != selected }?.let { badge ->
                                SteadyText {
                                    Text(
                                        badge,
                                        style = style.itemStyle.copy(
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp,
                                            textAlign = TextAlign.Center,
                                            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                                        ),
                                        color = style.onDetached,
                                        maxLines = 1,
                                        // A ring of the bar's own colour keeps it apart from the icon it sits on.
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 12.dp, y = (-9).dp)
                                            .background(if (glassy) Color.Transparent else style.bar, CircleShape)
                                            .padding(2.dp)
                                            .background(style.accent, CircleShape)
                                            .defaultMinSize(minWidth = 17.dp)
                                            .padding(horizontal = 4.dp),
                                    )
                                }
                            }
                        }
                        AnimatedVisibility(
                            index == selected,
                            enter = fadeIn(tween(160, delayMillis = 60)) + expandHorizontally(spring(0.85f, Spring.StiffnessMediumLow)),
                            exit = fadeOut(tween(80)) + shrinkHorizontally(spring(1f, Spring.StiffnessMedium)),
                        ) {
                            SteadyText {
                                Text(item.label, style = style.itemStyle, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.onlyWithRoom(48.dp).padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        }
        if (made != null) LiftedLens(made, bar, pill, lift, style)
    }
}

/** The room between the bar's edge and its items. */
private val BarPadding = 6.dp

/** Where the bar and the button beside it lie, for the glass that both are made of. */
@Stable
private class DockBody {
    var bar by mutableStateOf(Rect.Zero)
    var button by mutableStateOf(Rect.Zero)

    /** How much larger than its place the button is just now. */
    var swell: State<Float> = mutableFloatStateOf(1f)
}

/**
 * The glass of the bar and of the button beside it, drawn as one. At rest they are two pieces. While a finger slides
 * along they run together like two drops, so it is seen that one movement reaches them both, and part as it is lifted.
 */
@Composable
private fun BoxScope.DockGlass(body: DockBody, state: PeekNavState, made: GlassScene, style: PeekNavStyle) {
    val scene = LocalGlassScene.current ?: return
    val look = LocalGlassLook.current ?: return
    val dark = LocalSchemeMode.current.dark
    val bar = remember(look, style.bar, style.content, dark) { glassTone(look, style.bar, style.content, dark = dark) }
    val button = remember(look, style.detached, style.onDetached, dark) { glassTone(look, style.detached, style.onDetached, colored = true, dark = dark) }
    val cut = remember(look, bar) { glassCut(look, GlassDepth.Bar, bar) }
    val near = animateFloatAsState(if (state.scrubbing) 1f else 0f, spring(0.62f, 260f), label = "dock fuse")
    val moment: DrawScope.() -> GlassMoment? = remember(body, bar, button, near, style) {
        {
            val room = Offset(DockRoom.toPx(), DockRoom.toPx())
            fun outline(at: Rect, shape: CornerBasedShape, by: Float, tone: GlassTone): GlassOutline? {
                if (at.isEmpty) return null
                val grown = Rect(at.center + room, 0f).let { Rect(it.left - at.width * by / 2, it.top - at.height * by / 2, it.right + at.width * by / 2, it.bottom + at.height * by / 2) }
                return GlassOutline(grown, cornersOf(shape, grown.size), tone)
            }
            outline(body.bar, style.barShape, 1f, bar)?.let { first ->
                GlassMoment(first, outline(body.button, style.detachedShape, body.swell.value, button), fuse = DockFuse.toPx() * near.value.coerceAtLeast(0f))
            }
        }
    }
    Box(Modifier.matchParentSize().glassScene(made)) {
        Box(
            Modifier
                .matchParentSize()
                // With room round it for the button to swell in.
                .layout { measurable, at ->
                    val more = DockRoom.roundToPx()
                    val placeable = measurable.measure(Constraints.fixed(at.maxWidth + 2 * more, at.maxHeight + 2 * more))
                    layout(at.maxWidth, at.maxHeight) { placeable.place(-more, -more) }
                }
                .glassPane(rememberSights(scene, Haze.Soft), cut, LocalGlassLight.current, moment = moment),
        )
    }
}

private val DockRoom = 12.dp

/** Twice the gap that two drops close at once they are this near. */
private val DockFuse = 34.dp

/**
 * The pill while a finger is on the bar: a drop of clear glass standing a little proud of it, which magnifies the item
 * under it and bends the others as they pass its edge. It is there only while it is raised.
 */
@Composable
private fun BoxScope.LiftedLens(made: GlassScene, bar: GlassScene, pill: () -> Rect?, lift: State<Float>, style: PeekNavStyle) {
    val raised by remember { derivedStateOf { lift.value > 0.01f } }
    val scene = LocalGlassScene.current
    if (!raised || scene == null) return
    LookThrough(made)
    LookThrough(bar)
    val sights = remember(scene, made, bar) {
        val zoom = { 1f + 0.16f * lift.value }
        listOf(GlassSight(GlassView(scene), Haze.None), GlassSight(GlassView(made), Haze.None, zoom), GlassSight(GlassView(bar), Haze.None, zoom))
    }
    // Clear: what lies under it is the bar itself, whose glass has seen to its colours already.
    val tone = remember(style.pill) { GlassTone(style.pill, cover = 0.12f, room = 40f, lifts = true, vivid = 1.12f) }
    val moment: DrawScope.() -> GlassMoment? = remember(tone) { { GlassMoment(GlassOutline(Rect(Offset.Zero, size), cornersOf(CircleShape), tone)) } }
    Box(Modifier.matchParentSize()) {
        Box(
            Modifier
                // As wide as the bar: a box of no size would start at the bar's other edge where the text runs right to left.
                .layout { measurable, room ->
                    val at = pill() ?: Rect.Zero
                    val out = (LensGrowth.toPx() * lift.value).roundToInt()
                    val inset = BarPadding.roundToPx()
                    val placeable = measurable.measure(Constraints.fixed((at.width.roundToInt() + out * 2).coerceAtLeast(0), (at.height.roundToInt() + out * 2).coerceAtLeast(0)))
                    layout(room.maxWidth, room.maxHeight) { placeable.place(at.left.roundToInt() + inset - out, at.top.roundToInt() + inset - out) }
                }
                .glassPane(sights, LensCut, LocalGlassLight.current, form = { lift.value }, moment = moment),
        )
    }
}

private val LensCut = GlassCut(band = 17.dp, bend = 0.7f, glint = 1f, line = 1.1.dp, shade = 0.22f, shadow = 14.dp, shadowDark = 0.24f)

private val LensGrowth = 9.dp

@Composable
private fun DetachedButton(
    state: PeekNavState,
    item: PeekNavItem,
    index: Int,
    geometry: NavGeometry,
    style: PeekNavStyle,
    onSelect: (Int) -> Unit,
    holdLabel: String,
    body: DockBody,
) {
    val under = (state.peeked ?: state.target) == index
    // Glass swells under a finger where a plain surface gives way.
    val touched = if (onGlass) 1.1f else 0.92f
    val glassy = onGlass
    val swell = animateFloatAsState(if (under && !state.isOpen) touched else if (under) 1.04f else 1f, spring(0.55f, Spring.StiffnessMediumLow), label = "detached")
    body.swell = swell
    Box(
        Modifier
            .size(style.barHeight)
            .onGloballyPositioned {
                geometry.slots[index] = it
                body.button = it.boundsInParent()
            }
            .graphicsLayer {
                scaleX = swell.value
                scaleY = swell.value
            }
            .then(if (glassy) Modifier else Modifier.glass(style.detachedShape, style.detached, GlassDepth.Bar, elevation = 8.dp, ink = style.onDetached, colored = true))
            .testTag(item.tag)
            .navItem(item, null, holdLabel, onClick = { onSelect(index) }, onHold = { state.open(index) }),
        contentAlignment = Alignment.Center,
    ) { Icon(item.icon, contentDescription = null, tint = style.onDetached, modifier = Modifier.size(26.dp)) }
}

/** The item for a keyboard and a screen reader; the finger is read by the bar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.navItem(item: PeekNavItem, selected: Boolean?, holdLabel: String, onClick: () -> Unit, onHold: () -> Unit): Modifier {
    val more = item.peek() != null
    return this
        .semantics(mergeDescendants = true) {
            contentDescription = item.description
            if (selected != null) this.selected = selected
        }
        .combinedClickable(
            interactionSource = null,
            indication = null,
            role = if (selected != null) Role.Tab else Role.Button,
            onLongClickLabel = holdLabel.takeIf { more },
            onLongClick = if (more) onHold else null,
            onClick = onClick,
        )
}

@Composable
private fun PeekCardLayer(
    state: PeekNavState,
    items: List<PeekNavItem>,
    geometry: NavGeometry,
    style: PeekNavStyle,
    overlayAt: Offset,
    overlay: IntSize,
    modifier: Modifier,
    onRow: (Int) -> Unit,
) {
    // Kept while it fades out, when nothing is open any more.
    var last by remember { mutableStateOf<Int?>(null) }
    state.peeked?.let { last = it }
    val index = state.peeked ?: last ?: return
    val item = items.getOrNull(index) ?: return
    val slot = geometry.boundsOf(index)?.translate(-overlayAt) ?: return
    val bar = geometry.barBounds()?.translate(-overlayAt) ?: return
    val density = LocalDensity.current
    val margin = with(density) { 12.dp.toPx() }
    val gap = with(density) { 10.dp.toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val room = overlay.width - margin - size.width
    val aim = (slot.center.x - size.width / 2f).coerceIn(margin, room.coerceAtLeast(margin))
    // Placed straight away on the first item, then gliding from item to item.
    val x by animateFloatAsState(aim, spring(0.85f, Spring.StiffnessMedium), label = "card x")
    val left = if (state.scrubbing) x else aim
    val pivot = if (size.width > 0) ((slot.center.x - left) / size.width).coerceIn(0f, 1f) else 0.5f
    // Glass forms out of the item that is held, where a plain card fades in over it.
    val glassy = onGlass
    val foot = TransformOrigin(pivot, 1f)
    AnimatedVisibility(
        visible = state.isOpen,
        enter = if (glassy) scaleIn(spring(0.72f, 420f), initialScale = 0.62f, transformOrigin = foot) else fadeIn(tween(90)) + scaleIn(spring(0.78f, Spring.StiffnessMediumLow), initialScale = 0.86f, transformOrigin = foot),
        exit = if (glassy) scaleOut(tween(160), targetScale = 0.8f, transformOrigin = foot) else fadeOut(tween(110)) + scaleOut(tween(140), targetScale = 0.94f, transformOrigin = foot),
        modifier = modifier.absoluteOffset { IntOffset(left.roundToInt(), (bar.top - gap - size.height).roundToInt()) },
    ) {
        val form = if (glassy) transition.animateFloat({ tween(if (targetState == EnterExitState.Visible) 200 else 150) }, label = "card forms") { if (it == EnterExitState.Visible) 1f else 0f } else null
        val card = item.peek() ?: return@AnimatedVisibility
        Column(
            Modifier
                .onSizeChanged { size = it }
                .onGloballyPositioned { geometry.card = it }
                .width(with(density) { minOf(320.dp.toPx(), overlay.width - margin * 2).toDp() })
                .glass(style.cardShape, style.card, GlassDepth.Card, elevation = 16.dp, outline = style.cardOutline, ink = style.cardContent, form = { form?.value ?: 1f })
                .then(if (form == null) Modifier else Modifier.graphicsLayer { alpha = form.value })
                .animateContentSize(spring(0.9f, Spring.StiffnessMedium))
                .padding(8.dp)
                .testTag("peek-card")
                .semantics {
                    paneTitle = card.title
                    isTraversalGroup = true
                },
        ) {
            Text(card.title, style = style.titleStyle, color = style.cardSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp))
            card.rows.forEachIndexed { row, entry -> CardRow(entry, row, state.row == row, false, geometry, style, onRow) }
            card.action?.let { entry ->
                val row = card.rows.size
                if (row > 0) Spacer(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(1.dp).background(style.cardOutline))
                CardRow(entry, row, state.row == row, true, geometry, style, onRow)
            }
        }
        geometry.rowCount = card.size
    }
}

/** A row grows a little under the finger, past the card's own padding, so it is seen around the fingertip. */
@Composable
private fun CardRow(row: PeekRow, index: Int, lit: Boolean, action: Boolean, geometry: NavGeometry, style: PeekNavStyle, onOpen: (Int) -> Unit) {
    val grow by animateFloatAsState(if (lit) 1f else 0f, spring(0.62f, Spring.StiffnessMedium), label = "row")
    val shape = RoundedCornerShape(style.rowRadius)
    Box(Modifier.fillMaxWidth().onGloballyPositioned { geometry.rows[index] = it }) {
        Row(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = 1f + 0.035f * grow
                    scaleY = 1f + 0.06f * grow
                }
                .drawBehind {
                    if (grow > 0f) drawRoundRect(style.rowHighlight, cornerRadius = CornerRadius(style.rowRadius.toPx()), alpha = grow.coerceIn(0f, 1f))
                }
                .clip(shape)
                .clickable(role = Role.Button) { onOpen(index) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Under the finger the row takes the highlight's own ink: the fill can be dark in a light theme.
            val own = if (lit) style.selectedContent else if (action) style.accent else style.cardContent
            val quiet = if (lit) style.selectedContent else style.cardSecondary
            row.icon?.let { Icon(it, contentDescription = null, tint = if (row.tint == Color.Unspecified) (if (action) own else quiet) else row.tint, modifier = Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text(row.title, style = style.rowStyle, color = own, maxLines = 1, overflow = TextOverflow.Ellipsis)
                row.supporting?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = style.supportingStyle, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The name of the item under a sliding finger, clear of the hand. */
@Composable
private fun ScrubLabel(state: PeekNavState, items: List<PeekNavItem>, geometry: NavGeometry, style: PeekNavStyle, overlayAt: Offset, overlay: IntSize, modifier: Modifier) {
    val showing = state.scrubbing && !state.isOpen && state.target != null
    var last by remember { mutableStateOf<Int?>(null) }
    if (showing) last = state.target
    val index = last ?: return
    val slot = geometry.boundsOf(index)?.translate(-overlayAt) ?: return
    val bar = geometry.barBounds()?.translate(-overlayAt) ?: return
    val gap = with(LocalDensity.current) { 14.dp.toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val x by animateFloatAsState(slot.center.x, spring(0.8f, Spring.StiffnessMedium), label = "label x")
    AnimatedVisibility(
        visible = showing,
        enter = fadeIn(tween(80)) + scaleIn(spring(0.6f, Spring.StiffnessMedium), initialScale = 0.7f, transformOrigin = TransformOrigin(0.5f, 1f)),
        exit = fadeOut(tween(90)) + scaleOut(tween(90), targetScale = 0.9f, transformOrigin = TransformOrigin(0.5f, 1f)),
        modifier = modifier.absoluteOffset {
            val left = (x - size.width / 2f).coerceIn(0f, (overlay.width - size.width).coerceAtLeast(0).toFloat())
            IntOffset(left.roundToInt(), (bar.top - gap - size.height).roundToInt())
        },
    ) {
        Text(
            items.getOrNull(index)?.label.orEmpty(),
            style = style.rowStyle,
            color = style.onLabel,
            maxLines = 1,
            modifier = Modifier
                .onSizeChanged { size = it }
                .padding(6.dp)
                .glass(CircleShape, style.label, GlassDepth.Button, elevation = 6.dp, ink = style.onLabel)
                .padding(horizontal = 16.dp, vertical = 9.dp)
                .testTag("peek-label"),
        )
    }
}

/**
 * The pill's edges chase their target at different speeds, the leading one faster, so it stretches towards the finger
 * and settles. Null until the item has been laid out.
 */
@Composable
private fun rememberStretch(aim: Rect?): () -> Rect? {
    var last by remember { mutableStateOf<Rect?>(null) }
    val before = last
    if (aim != null && aim != before) last = aim
    val to = aim ?: before ?: return { null }
    val rightwards = before == null || to.left >= before.left
    val quick = spring<Float>(0.82f, 900f)
    val slow = spring<Float>(0.78f, 420f)
    val left by animateFloatAsState(to.left, if (rightwards) slow else quick, label = "pill left")
    val right by animateFloatAsState(to.right, if (rightwards) quick else slow, label = "pill right")
    return { Rect(minOf(left, right), to.top, maxOf(left, right), to.bottom) }
}

/** Names in the bar grow only a little with the system's text size: the bar's height is fixed, and the label over the finger grows in full. */
@Composable
private fun SteadyText(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.12f)), content = content)
}

/** Reads the layout when asked, so a card still springing open is hit where it is. */
private class NavGeometry : PeekGeometry {
    var items: List<PeekNavItem> = emptyList()
    var bar: LayoutCoordinates? by mutableStateOf(null)
    var card: LayoutCoordinates? = null
    val slots = mutableStateMapOf<Int, LayoutCoordinates>()
    val rows = HashMap<Int, LayoutCoordinates>()
    var rowCount = 0
    var reach = 0f

    fun toRoot(point: Offset): Offset = bar?.takeIf { it.isAttached }?.localToRoot(point) ?: point

    fun boundsOf(item: Int): Rect? = slots[item]?.bounds()

    fun barBounds(): Rect? = bar?.bounds()

    override fun itemAt(point: Offset, strict: Boolean): Int? {
        val bounds = barBounds() ?: return null
        val spare = if (strict) 0f else reach
        if (point.y < bounds.top - spare || point.y > bounds.bottom + reach) return null
        val nearest = items.indices.mapNotNull { i -> boundsOf(i)?.let { i to it } }.minByOrNull { (_, at) -> abs(at.center.x - point.x) } ?: return null
        val (index, at) = nearest
        val limit = if (strict) at.width * 0.35f else at.width / 2 + reach
        return index.takeIf { abs(at.center.x - point.x) <= limit }
    }

    override fun rowAt(point: Offset): Int? = (0 until rowCount).firstOrNull { rows[it]?.bounds()?.contains(point) == true }

    override fun onCard(point: Offset): Boolean = card?.bounds()?.contains(point) == true

    override fun canPeek(item: Int): Boolean = items.getOrNull(item)?.peek?.invoke() != null
}

private fun LayoutCoordinates.bounds(): Rect? {
    if (!isAttached) return null
    val at = positionInRoot()
    return Rect(at, Size(size.width.toFloat(), size.height.toFloat()))
}
