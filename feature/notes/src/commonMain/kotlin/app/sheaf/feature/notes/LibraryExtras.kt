// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary

/**
 * The pinned notes on a phone, as a Material carousel across the top of All notes: large cards that keep the first
 * pinned notes in full view and the next ones peeking, so a glance shows what matters and a flick reaches the rest.
 * A card shows its picture as a backdrop, or its checklist's progress, or the start of its text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PinnedCarousel(
    pinned: List<NoteSummary>,
    notes: NoteRepository,
    folders: Map<FolderId, Folder>,
    selecting: Boolean,
    selection: Set<NoteId>,
    onOpen: (NoteId) -> Unit,
    onToggle: (NoteId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberCarouselState { pinned.size }
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = 220.dp,
        itemSpacing = 8.dp,
        minSmallItemWidth = 48.dp,
        maxSmallItemWidth = 96.dp,
        contentPadding = PaddingValues(horizontal = Gutter),
        modifier = modifier.fillMaxWidth().height(168.dp),
    ) { index ->
        val note = pinned[index]
        // A card squeezed to a sliver at the edge shows its colour or picture, not words cut through the middle.
        val info = carouselItemDrawInfo
        val words = { if (info.maxSize <= 0f) 1f else ((info.size / info.maxSize - .55f) / .3f).coerceIn(0f, 1f) }
        PinnedCard(
            words = words,
            note = note,
            notes = notes,
            folder = note.folder?.let(folders::get),
            selecting = selecting,
            selected = note.id in selection,
            onClick = { if (selecting) onToggle(note.id) else onOpen(note.id) },
            onLongClick = { onToggle(note.id) },
            modifier = Modifier.maskClip(MaterialTheme.shapes.extraLarge),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PinnedCard(
    note: NoteSummary,
    notes: NoteRepository,
    folder: Folder?,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    words: () -> Float = { 1f },
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val picture = note.thumbnail
    val ground = if (selected) colors.secondaryContainer else SheafTheme.extras.pinnedContainer
    Box(
        modifier
            .fillMaxSize()
            .background(ground)
            .then(if (selected) Modifier.border(BorderStroke(3.dp, colors.primary), MaterialTheme.shapes.extraLarge) else Modifier)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = strings.noteActions)
            .semantics(mergeDescendants = true) {
                if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
            },
    ) {
        if (picture != null) {
            NoteThumbnail(notes, picture, size = null, modifier = Modifier.fillMaxSize())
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
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = words() }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (selecting) SelectionMark(selected, Modifier.size(20.dp)) else Icon(Icons.Rounded.PushPin, contentDescription = strings.pinned, tint = if (picture != null) Color.White else colors.primary, modifier = Modifier.size(16.dp))
                if (folder != null) {
                    FolderGlyph(folder, size = 16.dp, plain = quiet)
                    Text(folder.name, style = MaterialTheme.typography.labelMedium, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                note.title.ifBlank { strings.untitled },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val total = note.openTodos + note.doneTodos
            when {
                total > 0 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.CheckBox, contentDescription = null, tint = if (picture != null) Color.White else colors.primary, modifier = Modifier.size(16.dp))
                        Text(strings.todoProgress(note.doneTodos, total), style = MaterialTheme.typography.labelMedium, color = quiet)
                    }
                    LinearWavyProgressIndicator(
                        progress = { note.doneTodos.toFloat() / total },
                        modifier = Modifier.fillMaxWidth().semantics { stateDescription = strings.todosDone(note.doneTodos, total) },
                    )
                }
                picture == null && note.preview.isNotBlank() -> Text(
                    rowPreview(note.preview, note.tags),
                    style = MaterialTheme.typography.bodySmall,
                    color = quiet,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                else -> Unit
            }
        }
    }
}

/**
 * The three notes edited last, side by side over a long list on a phone, to pick up where one left off without
 * scrolling for it. [onDismiss] hides it until the app starts again.
 */
@Composable
internal fun JumpBackIn(recent: List<NoteSummary>, time: (NoteSummary) -> String, onOpen: (NoteId) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(horizontal = Gutter)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
            Text(
                strings.jumpBackIn,
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
            )
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = strings.hideJumpBackIn, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp)) }
        }
        // Three side by side where a title has room for a word or two a line; two on a small phone or with large text.
        val room = LocalWindowInfo.current.containerSize.width / LocalDensity.current.density / LocalDensity.current.fontScale.coerceAtLeast(1f)
        val shown = if (room < WIDE_ENOUGH_FOR_THREE) recent.take(2) else recent
        // The cards share one height, the tallest title's, and the times line up along their foot.
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.forEach { note ->
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 76.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(SheafTheme.extras.listContainer)
                        .combinedClickable(role = Role.Button, onClick = { onOpen(note.id) })
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        note.title.ifBlank { strings.untitled },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(time(note), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

/** The window width, in dp at the default font size, from which Jump back in shows three notes rather than two. */
private const val WIDE_ENOUGH_FOR_THREE = 360f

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
