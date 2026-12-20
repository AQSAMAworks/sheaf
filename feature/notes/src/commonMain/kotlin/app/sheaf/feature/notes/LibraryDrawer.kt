// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
 * Every way into the notes, for a navigation drawer: the smart views with their counts, the folder tree (each
 * folder with a menu to rename it, make one inside it or delete it), the hashtags in use, the trash and settings.
 * Put it in a `ModalDrawerSheet` or a `PermanentDrawerSheet`. With [onNewNote], new-note buttons lead.
 *
 * [current] is the view the list shows; null while settings are open.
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

    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Text(
            strings.appName,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
        )
        if (onNewNote != null) {
            Row(
                Modifier.padding(start = 4.dp, end = 4.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { onNewNote(false) },
                    icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    text = { Text(strings.newNote) },
                    elevation = FloatingActionButtonDefaults.loweredElevation(),
                )
                SmallFloatingActionButton(
                    onClick = { onNewNote(true) },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    elevation = FloatingActionButtonDefaults.loweredElevation(),
                ) {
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
            Box(Modifier.padding(start = (depth * 16).dp)) {
                NavigationDrawerItem(
                    label = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder, contentDescription = null) },
                    badge = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(folder.noteCount.toString(), style = MaterialTheme.typography.labelLarge)
                            FolderMenuButton(folder, onAction = { dialog = it })
                        }
                    },
                    selected = selected,
                    onClick = { onSelect(NoteView.InFolder(folder.id)) },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).height(52.dp),
                )
            }
        }
        if (tree.isEmpty()) {
            Text(
                strings.foldersEmpty,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (tags.isNotEmpty()) {
            DrawerSection(strings.tags)
            tags.forEach { tag ->
                DrawerItem(Icons.Outlined.Tag, tag.label, tag.noteCount, current is NoteView.Tagged && current.tag.equals(tag.label, ignoreCase = true)) {
                    onSelect(NoteView.Tagged(tag.label))
                }
            }
        }

        HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        DrawerItem(Icons.Outlined.Delete, strings.recentlyDeleted, counts.trash, current == NoteView.Trash) { onSelect(NoteView.Trash) }
        DrawerItem(Icons.Outlined.Settings, strings.settings, null, current == null) { onSettings() }
        Spacer(Modifier.height(24.dp))
    }

    FolderDialogs(notes, dialog, onDone = { dialog = null }, onDeleted = { id ->
        if (current == NoteView.InFolder(id)) onSelect(NoteView.All)
    })
}

@Composable
private fun DrawerItem(icon: ImageVector, label: String, count: Int?, selected: Boolean, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        icon = { Icon(icon, contentDescription = null) },
        badge = count?.takeIf { it > 0 }?.let { { Text(it.toString(), style = MaterialTheme.typography.labelLarge) } },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
    )
}

@Composable
private fun DrawerSection(title: String, action: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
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
