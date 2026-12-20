// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteSummary
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import okio.Path.Companion.toPath
import kotlin.time.Clock

/** The time now in milliseconds, refreshed every minute so "5 min" and the trash countdown move on by themselves. */
@Composable
internal fun rememberNow(): State<Long> = produceState(Clock.System.now().toEpochMilliseconds()) {
    while (true) {
        delay(60_000)
        value = Clock.System.now().toEpochMilliseconds()
    }
}

internal const val DAY_MS = 86_400_000L

/** The corners of row [index] of [count] in a segmented group: round at the group's ends, tight between rows. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun segmentShapes(index: Int, count: Int): ListItemShapes = ListItemDefaults.segmentedShapes(index = index, count = count)

/** A row's own corners outside a list item (for the swipe background behind it). */
internal fun segmentCorners(index: Int, count: Int): RoundedCornerShape {
    val outer = 16.dp
    val inner = 4.dp
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** Rows sit on tinted containers against the pane's surface; the open or picked note takes the secondary tone. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rowColors(): ListItemColors = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
)

/** The gap between rows of a segmented group. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val SegmentGap: Dp get() = ListItemDefaults.SegmentedGap

/** A list subheader: "Pinned", "Today", "Previous 7 days". */
@Composable
internal fun SectionHeader(text: String, modifier: Modifier = Modifier, inset: Dp = 28.dp) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.fillMaxWidth().padding(start = inset, end = inset, top = 20.dp, bottom = 8.dp).semantics { heading() },
    )
}

/**
 * One note in a list: title and time, the start of its text, then its checklist progress, folder and tags, with
 * the note's first picture at the end. In selection mode a check mark leads the row.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteRow(
    note: NoteSummary,
    notes: NoteRepository,
    index: Int,
    count: Int,
    time: String,
    folderName: String?,
    showPreview: Boolean,
    selecting: Boolean,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    titleText: AnnotatedString? = null,
    previewText: AnnotatedString? = null,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    SegmentedListItem(
        selected = selected || active,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = strings.noteActions,
        shapes = segmentShapes(index, count),
        colors = rowColors(),
        modifier = modifier.semantics {
            if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
        },
        leadingContent = if (selecting) {
            {
                Icon(
                    if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) colors.primary else colors.onSurfaceVariant,
                )
            }
        } else {
            null
        },
        trailingContent = note.thumbnail?.let { hash -> { NoteThumbnail(notes, hash, 56.dp) } },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val body = previewText ?: supporting?.let(::AnnotatedString)
                    ?: if (showPreview) AnnotatedString(note.preview.ifBlank { strings.noAdditionalText }) else null
                if (body != null) {
                    Text(
                        body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NoteMeta(note, folderName, strings)
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (note.pinned) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = strings.pinned,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                titleText ?: AnnotatedString(note.title.ifBlank { strings.untitled }),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(time, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Checklist progress, folder and tags under a note, when it has any. */
@Composable
internal fun NoteMeta(note: NoteSummary, folderName: String?, strings: SheafStrings, maxTags: Int = 2) {
    val total = note.openTodos + note.doneTodos
    if (total == 0 && folderName == null && note.tags.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (total > 0) {
            MetaLabel(Icons.Rounded.CheckBox, strings.todoProgress(note.doneTodos, total), colors.primary, strings.todosDone(note.doneTodos, total))
        }
        if (folderName != null) MetaLabel(Icons.Outlined.Folder, folderName, colors.onSurfaceVariant, modifier = Modifier.widthIn(max = 140.dp))
        note.tags.take(maxTags).forEach { tag ->
            Text(
                strings.tag(tag),
                style = MaterialTheme.typography.labelMedium,
                color = colors.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 120.dp),
            )
        }
    }
}

@Composable
private fun MetaLabel(icon: ImageVector, text: String, tint: androidx.compose.ui.graphics.Color, description: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A note's first picture, decoded at the size it is shown. */
@Composable
internal fun NoteThumbnail(notes: NoteRepository, hash: String, size: Dp?, modifier: Modifier = Modifier) {
    val path by produceState<String?>(null, hash) { value = runCatching { notes.attachmentPath(hash) }.getOrNull() }
    val context = LocalPlatformContext.current
    val px = with(LocalDensity.current) { (size ?: 240.dp).roundToPx() }
    val request = remember(path, px) {
        path?.let { ImageRequest.Builder(context).data(it.toPath()).size(px).build() }
    }
    val base = if (size != null) modifier.size(size) else modifier
    Box(base.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = SheafTheme.strings.picture,
                contentScale = ContentScale.Crop,
                modifier = if (size != null) Modifier.size(size) else Modifier.fillMaxWidth().aspectRatio(4f / 3f),
            )
        }
    }
}

/** A note in the gallery: its picture if it has one, then the title, the start of its text and when it changed. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GalleryCard(
    note: NoteSummary,
    notes: NoteRepository,
    time: String,
    folderName: String?,
    selecting: Boolean,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val highlighted = selected || active
    Card(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = strings.noteActions,
            )
            .semantics(mergeDescendants = true) {
                if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
            },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) colors.secondaryContainer else colors.surfaceContainer,
            contentColor = if (highlighted) colors.onSecondaryContainer else colors.onSurface,
        ),
    ) {
        Box {
            Column {
                note.thumbnail?.let { NoteThumbnail(notes, it, size = null, modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)) }
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        note.title.ifBlank { strings.untitled },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (note.preview.isNotBlank()) {
                        Text(
                            note.preview,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = if (note.thumbnail != null) 3 else 7,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    NoteMeta(note, folderName, strings, maxTags = 1)
                    Text(time, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            if (selecting || note.pinned) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).clip(CircleShape)
                        .background(colors.surfaceContainerHighest.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when {
                            selecting && selected -> Icons.Rounded.CheckCircle
                            selecting -> Icons.Rounded.RadioButtonUnchecked
                            else -> Icons.Rounded.PushPin
                        },
                        contentDescription = if (!selecting) strings.pinned else null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** What a list shows beside a note: the time of its last edit (or of its creation, when sorted that way). */
internal fun noteTime(note: NoteSummary, byCreated: Boolean, now: Long, zone: TimeZone, strings: SheafStrings): String =
    strings.stamp(stamp(if (byCreated) note.createdAt else note.updatedAt, now, zone))

/** The name of a note's folder, for the hint under it; null in that folder's own list. */
internal fun folderLabel(note: NoteSummary, folders: Map<FolderId, Folder>, hideFolder: FolderId?): String? =
    note.folder?.takeIf { it != hideFolder }?.let { folders[it]?.name }
