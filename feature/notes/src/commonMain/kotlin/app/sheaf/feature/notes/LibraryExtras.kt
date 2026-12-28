// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.motion.squish
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.FolderColor
import app.sheaf.core.designsystem.SelectedInk
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.clock
import app.sheaf.core.designsystem.folderWash
import app.sheaf.core.designsystem.noteWash
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary

/**
 * The pinned notes on a phone, as a Material carousel across the top of All notes: cards that keep the first two
 * pinned notes in full view and the next one peeking, so a glance shows what matters and a flick reaches the rest.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PinnedCarousel(
    pinned: List<NoteSummary>,
    notes: NoteRepository,
    ticks: TodoTicks,
    folders: Map<FolderId, Folder>,
    state: NotesPaneState,
    onOpen: (NoteId) -> Unit,
    /** How one of them, or all that are picked, is dragged to a folder; null where nothing is dragged. */
    drag: ((NoteSummary) -> NoteDragCallbacks)?,
    modifier: Modifier = Modifier,
) {
    val carousel = rememberCarouselState { pinned.size }
    val selecting = state.selecting
    val selection = state.selection
    val latest by rememberUpdatedState(pinned)
    val places = remember { HashMap<NoteId, LayoutCoordinates>() }
    val box = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val sweep = remember(carousel, rtl) {
        SweepRoom(
            order = { latest.map { it.id } },
            noteAt = { at ->
                val here = box[0]?.takeIf { it.isAttached }
                // The cards share a row, so the finger may stray above or under them, and past the last.
                if (here == null) null else latest.mapNotNull { note ->
                    places[note.id]?.takeIf { it.isAttached }?.let { here.localBoundingBoxOf(it) }?.takeIf { it.width > 0f }?.let { note.id to maxOf(it.left - at.x, at.x - it.right, 0f) }
                }.minByOrNull { it.second }?.first
            },
            along = { at -> (box[0]?.size?.width?.toFloat() ?: 0f).let { width -> (if (rtl) width - at.x else at.x) to width } },
            scrollBy = { carousel.scrollBy(it) },
        )
    }
    val sweeps = Modifier.onGloballyPositioned { box[0] = it }.sweepsNotes(state, sweep)
    val room = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } - Gutter * 2
    val height = PinnedCardTodos + PinnedCardWords * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    val least = MinPinnedWidth * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val shape = MaterialTheme.shapes.extraLarge
    val picked = BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
    val card: @Composable (NoteSummary, () -> Float, Modifier) -> Unit = { note, words, mod ->
        // Off the page, its place is used for another note.
        DisposableEffect(note.id) { onDispose { places.remove(note.id) } }
        PinnedCard(
            words = words,
            note = note,
            notes = notes,
            ticks = ticks,
            folder = note.folder?.let(folders::get),
            selecting = selecting,
            selected = note.id in selection,
            onClick = { if (selecting) state.toggle(note.id) else onOpen(note.id) },
            onLongClick = { state.hold(note.id) },
            modifier = Modifier.noteContainer(note.id, pinnedWash(note, note.folder?.let(folders::get)), 28.dp)
                .onGloballyPositioned { places[note.id] = it }
                .then(mod)
                .then(drag?.let { Modifier.noteDragSource(enabled = true, callbacks = it(note)) } ?: Modifier),
        )
    }
    // One note takes the whole width and two share it, with nothing to scroll; from three on, two show whole and the
    // third peeks in.
    if (pinned.size == 1 || (pinned.size == 2 && (room - CardGap) / 2 >= least)) {
        // Words alone take the height they need, up to the full card's: a pinned one-liner is a line, not a poster.
        val tall = pinned.any { it.thumbnail != null || it.openTodos > 0 }
        val frameHeight = if (tall) Modifier.height(height) else Modifier.height(IntrinsicSize.Min)
        Row(modifier.fillMaxWidth().then(sweeps).then(frameHeight).padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(CardGap)) {
            pinned.forEach { note ->
                val frame = if (note.id in selection) Modifier.border(picked, shape) else Modifier
                card(note, { 1f }, Modifier.weight(1f).fillMaxHeight().clip(shape).then(frame))
            }
        }
        return
    }
    HorizontalUncontainedCarousel(
        state = carousel,
        itemWidth = ((room - CardGap * 2 - PeekWidth) / 2).let { if (it >= least) it else room - CardGap - PeekWidth },
        itemSpacing = CardGap,
        contentPadding = PaddingValues(horizontal = Gutter),
        modifier = modifier.fillMaxWidth().then(sweeps).height(height),
    ) { index ->
        val note = pinned[index]
        // A card squeezed to a sliver at the edge shows its colour or picture, not words cut through the middle.
        val info = carouselItemDrawInfo
        val words = { if (info.maxSize <= 0f) 1f else ((info.size / info.maxSize - .55f) / .3f).coerceIn(0f, 1f) }
        // The outline follows the mask, so it stays whole while the card is squeezed at the edge.
        val frame = if (note.id in selection) Modifier.maskBorder(picked, shape) else Modifier
        card(note, words, Modifier.maskClip(shape).then(frame))
    }
}

/** A pinned card's colour: the note's own before its folder's; one that asked for the app's own keeps a plain card. */
@Composable
private fun pinnedWash(note: NoteSummary, folder: Folder?): Color = when {
    note.details.color != null -> noteWash(washColor(note))
    else -> FolderColor.of(folder?.color)?.let { MaterialTheme.colorScheme.folderWash(it) } ?: SheafTheme.extras.listContainer
}

/**
 * A pinned note on a card in its folder's colour, showing what it is pinned for: a checklist's next to-dos, ticked
 * right on the card; a picture, filling it; or the start of its text.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedCard(
    note: NoteSummary,
    notes: NoteRepository,
    ticks: TodoTicks,
    folder: Folder?,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    words: () -> Float = { 1f },
) {
    SelectedInk(selected) {
        val strings = SheafTheme.strings
        val colors = MaterialTheme.colorScheme
        val picture = note.thumbnail
        val wash = pinnedWash(note, folder)
        Box(
            modifier
                .squish()
                .fillMaxSize()
                .background(if (selected) colors.secondaryContainer else wash)
                .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = strings.noteActions)
                .semantics(mergeDescendants = true) {
                    if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
                },
        ) {
            if (picture != null) {
                NotePicture(notes, note, Modifier.fillMaxSize())
                // A scrim under the words, top and bottom, so the folder and the title read over any picture.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.5f),
                            0.4f to Color.Black.copy(alpha = 0.08f),
                            0.55f to Color.Black.copy(alpha = 0.16f),
                            1f to Color.Black.copy(alpha = 0.68f),
                        ),
                    ),
                )
            }
            val ink = if (picture != null) Color.White else colors.onSurface
            val quiet = if (picture != null) Color.White.copy(alpha = 0.86f) else colors.onSurfaceVariant
            val total = note.openTodos + note.doneTodos
            val title: @Composable (Modifier) -> Unit = { mod ->
                Text(noteName(note, strings), style = rowTitleStyle(), color = ink, maxLines = if (total > 0) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = mod)
            }
            Column(Modifier.fillMaxSize().graphicsLayer { alpha = words() }.padding(16.dp)) {
                Row(Modifier.heightIn(min = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selecting) SelectionMark(selected, Modifier.size(20.dp).then(if (picture != null) Modifier.background(Color.White, CircleShape) else Modifier))
                    if (folder != null) Icon(folderIcon(folder), contentDescription = null, tint = if (picture != null) quiet else folderTint(folder, quiet), modifier = Modifier.size(16.dp))
                    Text(
                        folder?.name ?: strings.pinnedSection,
                        style = MaterialTheme.typography.labelMedium,
                        color = quiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (total > 0) {
                        TodoProgress(note.doneTodos, total, ink = quiet)
                    } else if (note.voiceMs > 0) {
                        MetaLabel(Icons.Rounded.Mic, clock(note.voiceMs), quiet, strings.recording, ink = quiet)
                    }
                }
                if (picture != null) {
                    Spacer(Modifier.weight(1f))
                    title(Modifier)
                } else {
                    title(Modifier.padding(top = 6.dp))
                    if (note.details.locked) {
                        LockedLine(Modifier.padding(top = 4.dp), ink = quiet)
                    } else if (total > 0) {
                        val next = rememberTodos(notes, note, ticks)?.let { all -> remember(all) { ticks.inPlace(note.id, all) } }?.let { ticks.next(it, PINNED_TODOS) }
                        if (next != null && next.isEmpty()) {
                            // To-dos with nothing written in them yet are none to show, but they aren't done either.
                            Text(if (note.openTodos > 0) strings.blankTodos(note.openTodos) else strings.noTodosLeft, style = MaterialTheme.typography.bodyMedium, color = quiet, modifier = Modifier.padding(top = 6.dp))
                        }
                        Column(Modifier.offset(x = (-2).dp)) {
                            next.orEmpty().forEach { item ->
                                TodoLine(item, ticks.done(item), onSet = { ticks.set(note.id, item, it) }, maxLines = 1, enabled = !selecting, gap = 8.dp)
                            }
                        }
                    } else if (note.underHeadline.isNotBlank()) {
                        Text(
                            rowPreview(note.underHeadline, note.tags),
                            style = MaterialTheme.typography.bodyMedium.ownWay(LocalLayoutDirection.current),
                            color = quiet,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Room on a pinned card for two to-dos at full touch size, which larger text still fits in. */
private val PinnedCardTodos = 96.dp

/** Room for its folder's line, its title and the space around them, which grows with the text. */
private val PinnedCardWords = 84.dp

private val CardGap = 8.dp

/** How much of a third pinned card shows past the first two. */
private val PeekWidth = 28.dp

/** The least a pinned card needs for its words at the default text size; with less, one card shows and the next peeks in. */
private val MinPinnedWidth = 140.dp

/** To-dos a pinned card shows. */
private const val PINNED_TODOS = 2

/**
 * A small still life of Material shapes behind an empty view's icon: a soft nine-sided cookie, a sunny burst and a
 * pill, in the scheme's containers, so an empty list has a face of its own without clip-art.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EmptyIllustration(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 132.dp) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size * 0.36f).align(Alignment.TopEnd).offset(x = (-4).dp, y = 6.dp)
                .graphicsLayer { rotationZ = 18f }
                .clip(MaterialShapes.Sunny.toShape()).background(colors.tertiaryContainer),
        )
        Box(
            Modifier.size(size * 0.3f, size * 0.16f).align(Alignment.BottomStart).offset(x = 8.dp, y = (-10).dp)
                .graphicsLayer { rotationZ = -24f }
                .clip(MaterialShapes.Pill.toShape()).background(colors.primaryContainer),
        )
        Box(
            Modifier.size(size * 0.72f).clip(MaterialShapes.Cookie9Sided.toShape()).background(colors.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(size * 0.3f))
        }
    }
}
