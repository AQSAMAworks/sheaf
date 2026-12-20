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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.fillMaxSize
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
    containerColor = SheafTheme.extras.listContainer,
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
)

/** The gutter every block of a pane starts at: the search bar, the title, chips, headings and the rows' edges. */
internal val Gutter: Dp = 16.dp

/** A picked or unpicked mark, leading a row while notes are being picked. */
@Composable
internal fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    Icon(
        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** The gap between rows of a segmented group. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val SegmentGap: Dp get() = ListItemDefaults.SegmentedGap

/** A list subheader: "Pinned", "Today", "Previous 7 days". */
@Composable
internal fun SectionHeader(text: String, modifier: Modifier = Modifier, inset: Dp = Gutter) {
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
            { SelectionMark(selected) }
        } else {
            null
        },
        trailingContent = note.thumbnail?.let { hash -> { NoteThumbnail(notes, hash, 56.dp) } },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val body = previewText ?: supporting?.let(::AnnotatedString)
                    ?: if (showPreview) {
                        AnnotatedString(if (note.preview.isBlank()) strings.noAdditionalText else rowPreview(note.preview, note.tags))
                    } else {
                        null
                    }
                if (body != null && body.isNotEmpty()) {
                    Text(
                        body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Beside a picture there is no room for the time by the title, so it leads the line under the text.
                NoteMeta(note, folderName, strings, time = time.takeIf { note.thumbnail != null })
            }
        },
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (note.pinned) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = strings.pinned,
                    tint = colors.primary,
                    modifier = Modifier.padding(top = 3.dp).size(16.dp),
                )
            }
            Text(
                titleText ?: AnnotatedString(note.title.ifBlank { strings.untitled }),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (note.thumbnail == null) {
                Text(time, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

/** The most tags a row tries to fit under a note; the rest are counted in "+N". */
internal const val MAX_ROW_TAGS = 4

/**
 * Checklist progress, folder and tags under a note, when it has any. Tags are never cut: as many whole tags as
 * fit follow the folder, then "+N" counts the rest.
 */
@Composable
internal fun NoteMeta(note: NoteSummary, folderName: String?, strings: SheafStrings, time: String? = null) {
    val total = note.openTodos + note.doneTodos
    if (total == 0 && folderName == null && note.tags.isEmpty() && time == null) return
    val colors = MaterialTheme.colorScheme
    val tagStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
    val tagColor = SheafTheme.extras.tagText
    val tags = note.tags.take(MAX_ROW_TAGS)
    val hiddenCounts = (0..tags.size).map { note.tags.size - it }.filter { it > 0 }.distinct()
    Layout(
        contents = listOf(
            {
                if (time != null) Text(time, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
                if (total > 0) {
                    MetaLabel(Icons.Rounded.CheckBox, strings.todoProgress(note.doneTodos, total), colors.primary, strings.todosDone(note.doneTodos, total))
                }
                if (folderName != null) MetaLabel(Icons.Outlined.Folder, folderName, colors.onSurfaceVariant, modifier = Modifier.widthIn(max = 140.dp))
            },
            { tags.forEach { tag -> Text(strings.tag(tag), style = tagStyle, color = tagColor, maxLines = 1, softWrap = false) } },
            {
                hiddenCounts.forEach { n ->
                    Text(
                        strings.moreTags(n),
                        style = tagStyle,
                        color = tagColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = strings.moreTagsDescription(n) },
                    )
                }
            },
        ),
    ) { (leading, tagItems, more), constraints ->
        val gap = 10.dp.roundToPx()
        val max = constraints.maxWidth
        var used = 0
        val first = leading.map { item ->
            val room = (max - used - if (used > 0) gap else 0).coerceAtLeast(0)
            item.measure(Constraints(maxWidth = room)).also { used += it.width + if (used > 0) gap else 0 }
        }
        val tagPlaceables = tagItems.map { it.measure(Constraints()) }
        val morePlaceables = more.map { it.measure(Constraints()) }
        val shown = fittingTags(used, tagPlaceables.map { it.width }, gap, max) { hidden ->
            morePlaceables.getOrNull(hiddenCounts.indexOf(note.tags.size - tags.size + hidden))?.width
        }
        val hidden = note.tags.size - shown
        val counter = if (hidden > 0) morePlaceables.getOrNull(hiddenCounts.indexOf(hidden)) else null
        val row = first + tagPlaceables.take(shown) + listOfNotNull(counter)
        val height = row.maxOfOrNull { it.height } ?: 0
        layout((row.sumOf { it.width } + gap * (row.size - 1).coerceAtLeast(0)).coerceAtMost(max), height) {
            var x = 0
            row.forEach { placeable ->
                placeable.placeRelative(x, (height - placeable.height) / 2)
                x += placeable.width + gap
            }
        }
    }
}

/**
 * How many of the tags (their [widths], in order) fit on a line after [used] pixels of other labels, with a
 * [gap] before each, leaving room for the "+N" label that counts the rest when any are left out. [counterWidth]
 * gives that label's width for a number of left-out candidates (null when none is needed beyond the list).
 * Never fewer than none; the counter alone always shows when tags are left out.
 */
internal fun fittingTags(used: Int, widths: List<Int>, gap: Int, max: Int, counterWidth: (leftOut: Int) -> Int?): Int {
    for (k in widths.size downTo 0) {
        var total = used
        for (i in 0 until k) total += widths[i] + if (total > 0) gap else 0
        val counter = counterWidth(widths.size - k)
        if (counter != null) total += counter + if (total > 0) gap else 0
        if (total <= max) return k
    }
    return 0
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
            containerColor = if (highlighted) colors.secondaryContainer else SheafTheme.extras.listContainer,
            contentColor = if (highlighted) colors.onSecondaryContainer else colors.onSurface,
        ),
    ) {
        // The card takes its cell's whole width, so the badges sit in its corners in either direction.
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                note.thumbnail?.let { NoteThumbnail(notes, it, size = null, modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)) }
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Without a picture the badges sit over the title's line: it keeps clear of them.
                    val overTitle = note.thumbnail == null
                    Text(
                        note.title.ifBlank { strings.untitled },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(
                            start = if (overTitle && selecting) BadgeClearance else 0.dp,
                            end = if (overTitle && note.pinned) BadgeClearance else 0.dp,
                            top = if (overTitle && (selecting || note.pinned)) 6.dp else 0.dp,
                        ),
                    )
                    val preview = rowPreview(note.preview, note.tags)
                    if (preview.isNotBlank()) {
                        Text(
                            preview,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = if (note.thumbnail != null) 3 else 7,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    NoteMeta(note, folderName, strings)
                    Text(time, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            // The pin stays at the top end while notes are picked; the pick mark takes the top start.
            if (note.pinned) {
                CardBadge(Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Rounded.PushPin, contentDescription = strings.pinned, tint = colors.primary, modifier = Modifier.size(18.dp))
                }
            }
            if (selecting) {
                CardBadge(Modifier.align(Alignment.TopStart)) { SelectionMark(selected, Modifier.size(22.dp)) }
            }
        }
    }
}

/** Room a card's title leaves for a corner badge: the badge's 32dp and its 8dp inset, less the card's padding. */
private val BadgeClearance = 28.dp

@Composable
private fun CardBadge(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.padding(8.dp).size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** What a list shows beside a note: the time of its last edit (or of its creation, when sorted that way). */
internal fun noteTime(note: NoteSummary, byCreated: Boolean, now: Long, zone: TimeZone, strings: SheafStrings): String =
    strings.stamp(stamp(if (byCreated) note.createdAt else note.updatedAt, now, zone))

/** The name of a note's folder, for the hint under it; null in that folder's own list. */
internal fun folderLabel(note: NoteSummary, folders: Map<FolderId, Folder>, hideFolder: FolderId?): String? =
    note.folder?.takeIf { it != hideFolder }?.let { folders[it]?.name }
