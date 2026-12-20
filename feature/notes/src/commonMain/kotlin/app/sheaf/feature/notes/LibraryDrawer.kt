// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRail
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.NoteView
import kotlinx.coroutines.launch

/**
 * Every way into the notes, for a navigation drawer: the smart views with their counts, the folder tree, the
 * hashtags in use (folded to the first few when there are many), and, pinned at the foot so they never scroll
 * away, the trash and settings. Put it in a `ModalDrawerSheet` or a `PermanentDrawerSheet`. With [onNewNote],
 * new-note buttons lead. A folder's own menu (rename, new folder inside, delete) sits in its list's header; here
 * it is offered to screen readers as actions on the folder, so every count lines up in one column.
 *
 * [current] is the view the list shows; null while settings are open, which marks Settings instead.
 */
@Composable
fun LibraryDrawerContent(
    notes: NoteRepository,
    current: NoteView?,
    onSelect: (NoteView) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onNewNote: ((checklist: Boolean) -> Unit)? = null,
) {
    val strings = SheafTheme.strings
    val counts by notes.counts.collectAsState(initial = LibraryCounts())
    val folders by notes.folders.collectAsState(initial = emptyList())
    val tags by notes.tags.collectAsState(initial = emptyList())
    val tree = remember(folders) { folderTree(folders) }
    var dialog by remember { mutableStateOf<FolderDialog?>(null) }
    var allTags by rememberSaveable { mutableStateOf(false) }

    // Trash and settings stay at the foot, always in reach. While the views, folders and tags above run on under
    // them, a fade and a divider say so; at rest, with everything in view, there is neither.
    val scroll = rememberScrollState()
    val below = scroll.canScrollForward
    Column(modifier.fillMaxHeight()) {
        // Items keep Material's own 12dp from the sheet's edges; headings line up with their text at 28dp.
        Column(Modifier.weight(1f).fadingBottom(below).verticalScroll(scroll)) {
            Text(
                strings.appName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 12.dp).semantics { heading() },
            )
            if (onNewNote != null) {
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExtendedFloatingActionButton(
                        onClick = { onNewNote(false) },
                        icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        text = { Text(strings.newNote) },
                        elevation = FloatingActionButtonDefaults.loweredElevation(),
                    )
                    FilledTonalIconButton(onClick = { onNewNote(true) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Checklist, contentDescription = strings.newChecklist)
                    }
                }
            }

            DrawerItem(Icons.AutoMirrored.Outlined.Notes, strings.allNotes, counts.all, current == NoteView.All) { onSelect(NoteView.All) }
            DrawerItem(
                if (current == NoteView.Pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                strings.pinnedSection,
                counts.pinned,
                current == NoteView.Pinned,
            ) { onSelect(NoteView.Pinned) }
            DrawerItem(Icons.Outlined.Checklist, strings.todos, counts.todos, current == NoteView.Todos) { onSelect(NoteView.Todos) }
            if (folders.isNotEmpty()) {
                DrawerItem(Icons.Outlined.Inbox, strings.notInFolder, counts.unfiled, current == NoteView.Unfiled) { onSelect(NoteView.Unfiled) }
            }

            DrawerSection(strings.folders) {
                IconButton(onClick = { dialog = FolderDialog.Create(parent = null) }) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = strings.newFolder)
                }
            }
            tree.forEach { (folder, depth) ->
                val selected = current == NoteView.InFolder(folder.id)
                DrawerItem(
                    icon = if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder,
                    label = folder.name,
                    count = folder.noteCount,
                    selected = selected,
                    indent = (depth * 16).dp,
                    actions = listOf(
                        CustomAccessibilityAction(strings.rename) { dialog = FolderDialog.Rename(folder); true },
                        CustomAccessibilityAction(strings.newFolderInside) { dialog = FolderDialog.Create(parent = folder.id); true },
                        CustomAccessibilityAction(strings.deleteNamed(folder.name)) { dialog = FolderDialog.Delete(folder); true },
                    ),
                ) { onSelect(NoteView.InFolder(folder.id)) }
            }
            if (tree.isEmpty()) {
                Text(
                    strings.foldersEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
                )
            }

            if (tags.isNotEmpty()) {
                val folds = tags.size > TAGS_FOLDED + 1
                DrawerSection(strings.tags) {
                    if (folds) {
                        TextButton(onClick = { allTags = !allTags }) { Text(if (allTags) strings.showFewer else strings.showAll) }
                    }
                }
                (if (folds && !allTags) tags.take(TAGS_FOLDED) else tags).forEach { tag ->
                    DrawerItem(Icons.Outlined.Tag, tag.label, tag.noteCount, current is NoteView.Tagged && current.tag.equals(tag.label, ignoreCase = true)) {
                        onSelect(NoteView.Tagged(tag.label))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        HorizontalDivider(
            Modifier.padding(horizontal = 28.dp),
            color = if (below) MaterialTheme.colorScheme.outlineVariant else Color.Transparent,
        )
        Column(Modifier.padding(vertical = 8.dp)) {
            DrawerItem(Icons.Outlined.Delete, strings.trash, counts.trash, current == NoteView.Trash) { onSelect(NoteView.Trash) }
            DrawerItem(if (current == null) Icons.Rounded.Settings else Icons.Outlined.Settings, strings.settings, null, current == null) { onSettings() }
        }
    }

    FolderDialogs(notes, dialog, onDone = { dialog = null }, onDeleted = { id ->
        if (current == NoteView.InFolder(id)) onSelect(NoteView.All)
    })
}

/** Fades the content's last [height] out when [on], so a row cut by the edge reads as more to scroll to. */
private fun Modifier.fadingBottom(on: Boolean, height: Dp = 40.dp): Modifier = if (!on) {
    this
} else {
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        val h = height.toPx()
        drawRect(
            Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - h, endY = size.height),
            topLeft = Offset(0f, size.height - h),
            size = Size(size.width, h),
            blendMode = BlendMode.DstIn,
        )
    }
}

/** Tags shown before the list folds, when there are more than one past it. */
private const val TAGS_FOLDED = 5

/**
 * The destinations of a medium window's navigation rail: new note and new checklist at the top, then Notes (all of
 * them), Pinned, To-dos, Folders & tags (which opens the drawer that holds both), the trash and settings. Labels are
 * the rail's own short names, and may take two lines, so none is cut in either language.
 * [current] is the list's view; [settingsOpen] marks Settings.
 */
@Composable
fun LibraryRail(
    current: NoteView,
    settingsOpen: Boolean,
    onSelect: (NoteView) -> Unit,
    onFolders: () -> Unit,
    onSettings: () -> Unit,
    onNewNote: (checklist: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = SheafTheme.strings
    NavigationRail(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        header = {
            Column(
                Modifier.padding(top = 12.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FloatingActionButton(onClick = { onNewNote(false) }, elevation = FloatingActionButtonDefaults.loweredElevation()) {
                    Icon(Icons.Rounded.Edit, contentDescription = strings.newNote)
                }
                FilledTonalIconButton(onClick = { onNewNote(true) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Checklist, contentDescription = strings.newChecklist)
                }
            }
        },
    ) {
        val list = !settingsOpen
        val folders = current is NoteView.InFolder || current is NoteView.Tagged || current == NoteView.Unfiled
        RailItem(Icons.AutoMirrored.Outlined.Notes, Icons.AutoMirrored.Rounded.Notes, strings.railNotes, list && current == NoteView.All) { onSelect(NoteView.All) }
        RailItem(Icons.Outlined.PushPin, Icons.Rounded.PushPin, strings.pinnedSection, list && current == NoteView.Pinned) { onSelect(NoteView.Pinned) }
        RailItem(Icons.Outlined.Checklist, Icons.Rounded.Checklist, strings.todos, list && current == NoteView.Todos) { onSelect(NoteView.Todos) }
        RailItem(Icons.Outlined.Folder, Icons.Rounded.Folder, strings.railFoldersAndTags, list && folders, onFolders)
        RailItem(Icons.Outlined.Delete, Icons.Rounded.Delete, strings.trash, list && current == NoteView.Trash) { onSelect(NoteView.Trash) }
        RailItem(Icons.Outlined.Settings, Icons.Rounded.Settings, strings.settings, settingsOpen, onSettings)
    }
}

@Composable
private fun RailItem(icon: ImageVector, selectedIcon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(if (selected) selectedIcon else icon, contentDescription = null) },
        // The label wraps within the rail's 80dp (less its inset) rather than running past its edges.
        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 68.dp)) },
        modifier = Modifier.padding(vertical = 2.dp),
    )
}

@Composable
private fun DrawerItem(
    icon: ImageVector,
    label: String,
    count: Int?,
    selected: Boolean,
    indent: Dp = 0.dp,
    actions: List<CustomAccessibilityAction> = emptyList(),
    onClick: () -> Unit,
) {
    NavigationDrawerItem(
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        // A sub-folder nests by its icon moving in from the start edge (the right in Arabic); the row itself keeps
        // the full width, so its highlight and its count line up with every other row.
        icon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (indent > 0.dp) Spacer(Modifier.width(indent))
                Icon(icon, contentDescription = null)
            }
        },
        // Every count sits in the same end column, an empty one as 0; only Settings has none.
        badge = count?.let { { Text(it.toString(), style = MaterialTheme.typography.labelLarge) } },
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .padding(NavigationDrawerItemDefaults.ItemPadding)
            .semantics { if (actions.isNotEmpty()) customActions = actions },
    )
}

@Composable
private fun DrawerSection(title: String, action: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp, top = 12.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        action?.invoke()
    }
}

/** A folder's overflow: rename, new folder inside, delete. */
@Composable
internal fun FolderMenuButton(folder: Folder, onAction: (FolderDialog) -> Unit) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = strings.folderOptions }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(strings.rename) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = {
                    open = false
                    onAction(FolderDialog.Rename(folder))
                },
            )
            DropdownMenuItem(
                text = { Text(strings.newFolderInside) },
                leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
                onClick = {
                    open = false
                    onAction(FolderDialog.Create(parent = folder.id))
                },
            )
            DropdownMenuItem(
                text = { Text(strings.deleteNamed(folder.name)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
                onClick = {
                    open = false
                    onAction(FolderDialog.Delete(folder))
                },
            )
        }
    }
}

/** A folder change waiting for a name or a confirmation. */
internal sealed interface FolderDialog {
    data class Create(val parent: FolderId?) : FolderDialog
    data class Rename(val folder: Folder) : FolderDialog
    data class Delete(val folder: Folder) : FolderDialog
}

/** Shows [dialog], if any, and applies it. [onDeleted] runs after a folder is deleted. */
@Composable
internal fun FolderDialogs(notes: NoteRepository, dialog: FolderDialog?, onDone: () -> Unit, onDeleted: (FolderId) -> Unit = {}) {
    val strings = SheafTheme.strings
    val scope = rememberCoroutineScope()
    when (dialog) {
        null -> Unit
        is FolderDialog.Create -> FolderNameDialog(
            title = if (dialog.parent == null) strings.newFolder else strings.newFolderInside,
            confirmLabel = strings.create,
            onConfirm = { name ->
                onDone()
                scope.launch { notes.createFolder(name, dialog.parent) }
            },
            onDismiss = onDone,
        )
        is FolderDialog.Rename -> FolderNameDialog(
            title = strings.renameFolder,
            confirmLabel = strings.rename,
            initial = dialog.folder.name,
            onConfirm = { name ->
                onDone()
                scope.launch { notes.renameFolder(dialog.folder.id, name) }
            },
            onDismiss = onDone,
        )
        is FolderDialog.Delete -> ConfirmDialog(
            title = strings.deleteNamedQuestion(dialog.folder.name),
            text = strings.deleteFolderBody,
            confirmLabel = strings.delete,
            onConfirm = {
                onDone()
                scope.launch {
                    notes.deleteFolder(dialog.folder.id)
                    onDeleted(dialog.folder.id)
                }
            },
            onDismiss = onDone,
        )
    }
}
