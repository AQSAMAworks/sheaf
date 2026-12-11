// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import com.composables.icons.lucide.PinOff
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * Notes in rounded cards: pinned ones first when [pinnedFirst] is set, the rest under date headings (Today,
 * Yesterday, Previous 7 days, months, years). A long press offers pin, move and trash. [header] goes above the
 * cards inside the same scrolling list.
 */
@Composable
internal fun NoteList(
    notes: NoteRepository,
    list: List<NoteSummary>,
    onOpen: (NoteId) -> Unit,
    modifier: Modifier = Modifier,
    pinnedFirst: Boolean = true,
    gallery: Boolean = false,
    state: LazyListState = rememberLazyListState(),
    header: LazyListScope.() -> Unit = {},
) {
    val strings = SheafTheme.strings
    val now by rememberNow()
    val zone = remember { TimeZone.currentSystemDefault() }
    val scope = rememberCoroutineScope()
    var moving by remember { mutableStateOf<NoteSummary?>(null) }
    val (pinned, rest) = if (pinnedFirst) list.partition { it.pinned } else emptyList<NoteSummary>() to list
    val groups = remember(rest, now / DAY, zone) { groupByDate(rest, now, zone) { it.updatedAt } }

    LazyColumn(modifier.fillMaxSize(), state = state) {
        header()
        fun section(key: String, title: String, rows: List<NoteSummary>) {
            item(key = "label:$key") { GroupHeader(title) }
            if (gallery) {
                val pairs = rows.chunked(2)
                itemsIndexed(pairs, key = { _, pair -> "pair:" + pair.first().id.value }) { _, pair ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = SheafDimens.screenPadding, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        pair.forEach { note ->
                            GalleryCard(note, now, zone, Modifier.weight(1f)) { onOpen(note.id) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                return
            }
            itemsIndexed(rows, key = { _, note -> note.id.value }) { index, note ->
                Column(Modifier.cardSegment(first = index == 0, last = index == rows.lastIndex)) {
                    if (index > 0) RowDivider()
                    ActionableNoteRow(
                        note = note,
                        now = now,
                        zone = zone,
                        onOpen = onOpen,
                        onMove = { moving = note },
                        scope = { scope.launch { it() } },
                        notes = notes,
                    )
                }
            }
        }
        if (pinned.isNotEmpty()) section("pinned", strings.pinnedSection, pinned)
        groups.forEach { (group, rows) -> section(group.toString(), strings.dateGroup(group), rows) }
        item(key = "end") { Spacer(Modifier.height(24.dp)) }
    }

    moving?.let { note ->
        FolderPickerDialog(
            notes = notes,
            current = note.folder,
            onPick = { folder ->
                moving = null
                scope.launch { notes.moveNote(note.id, folder) }
            },
            onDismiss = { moving = null },
        )
    }
}

private const val DAY = 86_400_000L

/** One row's share of a card: rounded at the card's top and bottom only. */
@Composable
internal fun Modifier.cardSegment(first: Boolean, last: Boolean): Modifier {
    val corner = 12.dp
    val shape = RoundedCornerShape(
        topStart = if (first) corner else 0.dp,
        topEnd = if (first) corner else 0.dp,
        bottomStart = if (last) corner else 0.dp,
        bottomEnd = if (last) corner else 0.dp,
    )
    return fillMaxWidth()
        .padding(horizontal = SheafDimens.screenPadding)
        .clip(shape)
        .background(SheafTheme.colors.surface)
}

@Composable
private fun ActionableNoteRow(
    note: NoteSummary,
    now: Long,
    zone: TimeZone,
    onOpen: (NoteId) -> Unit,
    onMove: () -> Unit,
    scope: (suspend () -> Unit) -> Unit,
    notes: NoteRepository,
) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    Box {
        SwipeRow(
            start = listOf(
                SwipeAction(if (note.pinned) Lucide.PinOff else Lucide.Pin, if (note.pinned) strings.unpin else strings.pin, colors.swipePin) {
                    scope { notes.setPinned(note.id, !note.pinned) }
                },
            ),
            end = listOf(
                SwipeAction(Lucide.FolderInput, strings.move, colors.swipeMove, onMove),
                SwipeAction(Lucide.Trash2, strings.delete, colors.swipeDelete) { scope { notes.trash(note.id) } },
            ),
        ) {
            NoteRow(
                note,
                now,
                zone,
                onClick = { onOpen(note.id) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu = true
                },
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (note.pinned) strings.unpin else strings.pin) },
                leadingIcon = { Icon(if (note.pinned) Lucide.PinOff else Lucide.Pin, contentDescription = null) },
                onClick = {
                    menu = false
                    scope { notes.setPinned(note.id, !note.pinned) }
                },
            )
            DropdownMenuItem(
                text = { Text(strings.moveToFolder) },
                leadingIcon = { Icon(Lucide.FolderInput, contentDescription = null) },
                onClick = {
                    menu = false
                    onMove()
                },
            )
            DropdownMenuItem(
                text = { Text(strings.moveToTrash) },
                leadingIcon = { Icon(Lucide.Trash2, contentDescription = null) },
                onClick = {
                    menu = false
                    scope { notes.trash(note.id) }
                },
            )
        }
    }
}

/** One note: its title, then when it was edited beside the start of its text, then to-dos and tags if any. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NoteRow(note: NoteSummary, now: Long, zone: TimeZone, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val type = SheafTheme.typography
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = strings.noteActions)
            .padding(horizontal = SheafDimens.screenPadding, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            note.title.ifBlank { strings.untitled },
            style = type.itemTitle,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(strings.stamp(stamp(note.updatedAt, now, zone)), style = type.preview, color = colors.ink, maxLines = 1)
            Text(
                note.preview.ifBlank { strings.noAdditionalText },
                style = type.preview,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).weight(1f),
            )
        }
        val todos = note.openTodos + note.doneTodos
        if (todos > 0 || note.tags.isNotEmpty()) {
            Row(
                Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (todos > 0) {
                    Badge(
                        text = "${note.doneTodos}/$todos",
                        description = strings.todosDone(note.doneTodos, todos),
                        done = note.openTodos == 0,
                    )
                }
                note.tags.take(3).forEach { Badge(strings.tag(it)) }
                if (note.tags.size > 3) {
                    Text("+${note.tags.size - 3}", style = type.label, color = colors.inkMuted)
                }
            }
        }
    }
}

/** A note in the gallery: a rounded page showing the start of the note, with its title and date under it. */
@Composable
private fun GalleryCard(note: NoteSummary, now: Long, zone: TimeZone, modifier: Modifier, onClick: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val type = SheafTheme.typography
    Column(
        modifier
            .clip(SheafTheme.shapes.card)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.82f)
                .clip(SheafTheme.shapes.card)
                .background(colors.surface)
                .border(SheafDimens.hairline, colors.divider, SheafTheme.shapes.card)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                note.title.ifBlank { strings.untitled },
                style = type.label.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(note.preview, style = type.label, color = colors.inkSecondary, maxLines = 8, overflow = TextOverflow.Ellipsis)
        }
        Text(
            note.title.ifBlank { strings.untitled },
            style = type.label.copy(fontWeight = FontWeight.SemiBold),
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(strings.stamp(stamp(note.updatedAt, now, zone)), style = type.label, color = colors.inkMuted, maxLines = 1)
    }
}

@Composable
private fun Badge(text: String, description: String? = null, done: Boolean = false) {
    val colors = SheafTheme.colors
    Text(
        text,
        style = SheafTheme.typography.label,
        color = if (done) colors.inkMuted else colors.accentText,
        maxLines = 1,
        modifier = Modifier
            .clip(SheafTheme.shapes.tag)
            .background(colors.accentSoft)
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .let { if (description != null) it.semantics { contentDescription = description } else it },
    )
}

@Composable
internal fun SectionLabel(text: String, action: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = SheafDimens.screenPadding, end = 8.dp, top = 18.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = SheafTheme.typography.label, color = SheafTheme.colors.inkMuted, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

/** A row of choices that narrows a list; one is selected at a time. */
@Composable
internal fun <T> FilterChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = SheafDimens.screenPadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = { it.second }) { (value, label) ->
            val on = value == selected
            val colors = SheafTheme.colors
            Box(
                Modifier
                    .heightIn(min = SheafDimens.pillHeight)
                    .clip(SheafTheme.shapes.pill)
                    .background(if (on) colors.selected else colors.surface)
                    .border(SheafDimens.hairline, if (on) colors.selected else colors.border, SheafTheme.shapes.pill)
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .semantics { this.selected = on }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = SheafTheme.typography.control, color = if (on) colors.onSelected else colors.inkSecondary, maxLines = 1)
            }
        }
    }
}

/** Picks a folder for a note: no folder, any existing folder, or a new one made on the spot. */
@Composable
fun FolderPickerDialog(notes: NoteRepository, current: FolderId?, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val folders by notes.folders.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }

    if (creating) {
        FolderNameDialog(
            title = strings.newFolder,
            confirmLabel = strings.create,
            onConfirm = { name ->
                creating = false
                scope.launch { onPick(notes.createFolder(name)) }
            },
            onDismiss = { creating = false },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.moveToFolder) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PickerRow(strings.noFolder, depth = 0, chosen = current == null) { onPick(null) }
                folderTree(folders).forEach { (folder, depth) ->
                    PickerRow(folder.name, depth, chosen = folder.id == current) { onPick(folder.id) }
                }
                PickerRow(strings.newFolderEllipsis, depth = 0, chosen = false, icon = true) { creating = true }
            }
        },
        confirmButton = {},
        dismissButton = { TextAction(strings.cancel, onClick = onDismiss) },
        containerColor = SheafTheme.colors.surface,
        titleContentColor = SheafTheme.colors.ink,
        textContentColor = SheafTheme.colors.inkSecondary,
    )
}

@Composable
private fun PickerRow(label: String, depth: Int, chosen: Boolean, icon: Boolean = false, onClick: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = SheafDimens.minTouch)
            .clip(SheafTheme.shapes.tag)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = chosen }
            .padding(start = (8 + depth * 16).dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon) Icon(Lucide.FolderPlus, contentDescription = null, tint = colors.accentText, modifier = Modifier.size(18.dp))
        Text(
            label,
            style = SheafTheme.typography.itemTitle,
            color = if (icon) colors.accentText else colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (chosen) Icon(Lucide.Check, contentDescription = strings.current, tint = colors.accentText, modifier = Modifier.size(18.dp))
    }
}

/** Asks for a folder name. The confirm button stays off until there is one. */
@Composable
internal fun FolderNameDialog(
    title: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
) {
    val strings = SheafTheme.strings
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(100) },
                singleLine = true,
                label = { Text(strings.name) },
            )
        },
        confirmButton = { TextAction(confirmLabel, onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) },
        dismissButton = { TextAction(strings.cancel, onClick = onDismiss) },
        containerColor = SheafTheme.colors.surface,
        titleContentColor = SheafTheme.colors.ink,
        textContentColor = SheafTheme.colors.inkSecondary,
    )
}

/** The folder rows of the library: indented by depth, with a menu to rename, nest or delete. */
@Composable
internal fun FolderMenu(
    folder: Folder,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onNewInside: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = SheafTheme.strings
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text(strings.rename) }, onClick = onRename)
        DropdownMenuItem(text = { Text(strings.newFolderInside) }, onClick = onNewInside)
        DropdownMenuItem(text = { Text(strings.deleteNamed(folder.name)) }, onClick = onDelete)
    }
}
