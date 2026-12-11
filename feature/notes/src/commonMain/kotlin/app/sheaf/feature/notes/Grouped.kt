// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.SquarePen
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/*
 * The grouped list style: a large title, a search field under it, rounded white cards on a grey ground with
 * hairlines between rows, and a toolbar at the bottom with the new-note button at the trailing end.
 */

/** A top bar with a back button that names where it goes, like "‹ Folders". */
@Composable
internal fun BackBar(label: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(SheafDimens.minTouch).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(label, onBack)
        Box(Modifier.weight(1f))
        actions()
    }
}

/** "‹ Folders": a chevron and the name of the screen it goes back to. */
@Composable
internal fun BackButton(label: String, onBack: () -> Unit) {
    val colors = SheafTheme.colors
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    run {
        Row(
            Modifier
                .heightIn(min = SheafDimens.minTouch)
                .clip(SheafTheme.shapes.pill)
                .clickable(role = Role.Button, onClick = onBack)
                .padding(start = 6.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Lucide.ChevronLeft,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(26.dp).graphicsLayer { if (mirrored) scaleX = -1f },
            )
            Text(label, style = SheafTheme.typography.control, color = colors.accentText, maxLines = 1)
        }
    }
}

/** The screen's name, large, at the top of its list. */
@Composable
internal fun LargeTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = SheafTheme.typography.title,
        color = SheafTheme.colors.ink,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = SheafDimens.screenPadding, end = SheafDimens.screenPadding, top = 4.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

/** A search field that opens search when tapped. */
@Composable
internal fun SearchField(onClick: () -> Unit) {
    val colors = SheafTheme.colors
    val strings = SheafTheme.strings
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SheafDimens.screenPadding, vertical = 4.dp)
            .height(38.dp)
            .clip(SheafTheme.shapes.field)
            .background(colors.surfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Lucide.Search, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(18.dp))
        Text(strings.search, style = SheafTheme.typography.control, color = colors.inkMuted)
    }
}

/** A group heading above a card. */
@Composable
internal fun GroupHeader(text: String, action: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = SheafDimens.screenPadding, end = 8.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = SheafTheme.typography.section,
            color = SheafTheme.colors.ink,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        action?.invoke()
    }
}

/** A rounded card holding rows. */
@Composable
internal fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = SheafDimens.screenPadding)
            .clip(SheafTheme.shapes.card)
            .background(SheafTheme.colors.surface),
        content = content,
    )
}

/** The hairline between two rows of a card, starting under the text rather than at the card's edge. */
@Composable
internal fun RowDivider(inset: Dp = SheafDimens.screenPadding) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = inset)
            .height(SheafDimens.hairline)
            .background(SheafTheme.colors.divider),
    )
}

/** A row of a card: icon, label, an optional count and a chevron. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NavRow(
    icon: ImageVector,
    label: String,
    count: String? = null,
    depth: Int = 0,
    tint: Color = SheafTheme.colors.accent,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = SheafTheme.colors
    val strings = SheafTheme.strings
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = SheafDimens.row)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = strings.folderActions)
            .padding(start = SheafDimens.screenPadding + (depth * 18).dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            label,
            style = SheafTheme.typography.control,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) Text(count, style = SheafTheme.typography.control, color = colors.inkMuted)
        Icon(
            Lucide.ChevronRight,
            contentDescription = null,
            tint = colors.control,
            modifier = Modifier.size(18.dp).graphicsLayer { if (mirrored) scaleX = -1f },
        )
    }
}

/** The bottom toolbar: a start action, a quiet line in the middle and the new-note button at the end. */
@Composable
internal fun BottomToolbar(
    center: String?,
    onNew: () -> Unit,
    start: @Composable () -> Unit = { Spacer(Modifier.width(SheafDimens.minTouch)) },
) {
    val colors = SheafTheme.colors
    val strings = SheafTheme.strings
    Column(Modifier.fillMaxWidth().background(colors.background)) {
        Box(Modifier.fillMaxWidth().height(SheafDimens.hairline).background(colors.divider))
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            start()
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (center != null) {
                    Text(center, style = SheafTheme.typography.label, color = colors.inkSecondary, maxLines = 1)
                }
            }
            Box(
                Modifier
                    .size(SheafDimens.minTouch)
                    .clip(SheafTheme.shapes.pill)
                    .clickable(role = Role.Button, onClick = onNew)
                    .semantics { contentDescription = strings.newNote },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.SquarePen, contentDescription = null, tint = colors.accent, modifier = Modifier.size(26.dp))
            }
        }
    }
}

/** An icon button in the accent color, for toolbars. */
@Composable
internal fun ToolbarIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(SheafDimens.minTouch)
            .clip(SheafTheme.shapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = SheafTheme.colors.accent, modifier = Modifier.size(24.dp))
    }
}

/** True once the list has scrolled the large title (item [titleIndex]) mostly out of sight. */
@Composable
internal fun rememberScrolledPast(state: LazyListState, titleIndex: Int): State<Boolean> = remember(state, titleIndex) {
    derivedStateOf {
        state.firstVisibleItemIndex > titleIndex ||
            (state.firstVisibleItemIndex == titleIndex && state.firstVisibleItemScrollOffset > 24)
    }
}

/**
 * The bar at the top of a list screen. Its small centred title fades in, with a hairline under the bar, once the
 * large title has scrolled away.
 */
@Composable
internal fun TopBar(
    title: String,
    collapsed: Boolean,
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
) {
    val colors = SheafTheme.colors
    val shown by animateFloatAsState(if (collapsed) 1f else 0f, tween(160), label = "top bar title")
    Box(Modifier.fillMaxWidth().background(colors.background)) {
        Row(
            Modifier.fillMaxWidth().height(SheafDimens.minTouch).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            Box(Modifier.weight(1f))
            trailing()
        }
        Text(
            title,
            style = SheafTheme.typography.control.copy(fontWeight = FontWeight.SemiBold),
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp).graphicsLayer { alpha = shown },
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(SheafDimens.hairline)
                .graphicsLayer { alpha = shown }
                .background(colors.divider),
        )
    }
}

/** One button behind a swiped row. */
internal class SwipeAction(val icon: ImageVector, val label: String, val color: Color, val onClick: () -> Unit)

/**
 * A row that slides sideways to show buttons: [start] actions behind its start edge (swipe towards the end), [end]
 * actions behind its end edge. It snaps open past half way and closes again when a button is pressed. The long
 * press menu stays as the way in for people who don't swipe.
 */
@Composable
internal fun SwipeRow(
    start: List<SwipeAction>,
    end: List<SwipeAction>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val button = with(density) { 76.dp.toPx() }
    val maxStart = button * start.size
    val maxEnd = button * end.size
    // Positive moves the row towards its end edge, whatever the layout direction.
    val offset = remember { Animatable(0f) }
    fun settle(target: Float) {
        scope.launch { offset.animateTo(target, spring(dampingRatio = 0.85f, stiffness = 500f)) }
    }
    Box(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        val shownStart = offset.value.coerceAtLeast(0f)
        val shownEnd = (-offset.value).coerceAtLeast(0f)
        if (shownStart > 0f) {
            Row(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(with(density) { shownStart.toDp() })) {
                start.forEach { action ->
                    SwipeButton(action, Modifier.weight(1f)) {
                        settle(0f)
                        action.onClick()
                    }
                }
            }
        }
        if (shownEnd > 0f) {
            Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(with(density) { shownEnd.toDp() })) {
                end.forEach { action ->
                    SwipeButton(action, Modifier.weight(1f)) {
                        settle(0f)
                        action.onClick()
                    }
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(((if (rtl) -1f else 1f) * offset.value).roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val towardsEnd = if (rtl) -delta else delta
                        val next = (offset.value + towardsEnd).coerceIn(-maxEnd * 1.2f, maxStart * 1.2f)
                        scope.launch { offset.snapTo(next) }
                    },
                    onDragStopped = { velocity ->
                        val fling = if (rtl) -velocity else velocity
                        val target = when {
                            offset.value > 0f && (offset.value > maxStart / 2 || fling > 1200f) -> maxStart
                            offset.value < 0f && (-offset.value > maxEnd / 2 || fling < -1200f) -> -maxEnd
                            else -> 0f
                        }
                        if (target != 0f) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        offset.animateTo(target, spring(dampingRatio = 0.85f, stiffness = 500f))
                    },
                )
                .background(SheafTheme.colors.surface),
        ) {
            content()
        }
    }
}

@Composable
private fun SwipeButton(action: SwipeAction, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .fillMaxHeight()
            .background(action.color)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(action.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(action.label, style = SheafTheme.typography.label, color = Color.White, maxLines = 1)
    }
}

/** Hashtags as rounded chips that wrap onto as many lines as they need. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagChips(tags: List<Pair<String, String>>, onOpen: (String) -> Unit) {
    val colors = SheafTheme.colors
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = SheafDimens.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { (tag, label) ->
            Text(
                label,
                style = SheafTheme.typography.control,
                color = colors.ink,
                maxLines = 1,
                modifier = Modifier
                    .clip(SheafTheme.shapes.pill)
                    .background(colors.surface)
                    .clickable(role = Role.Button) { onOpen(tag) }
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}
