// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.FolderId
import kotlinx.coroutines.launch

/**
 * Picks a folder for a note, or for several: no folder, any folder in the tree, or a new one made on the spot.
 * The current folder is marked. Used by the library's Move action and by the editor's folder chip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerSheet(notes: NoteRepository, current: FolderId?, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val folders by notes.folders.collectAsState(initial = emptyList())
    val tree = remember(folders) { folderTree(folders) }
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Text(
            strings.moveToFolder,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            item(key = "none") {
                PickerRow(Icons.Outlined.Inbox, strings.noFolder, depth = 0, chosen = current == null) { onPick(null) }
            }
            items(tree, key = { it.folder.id.value }) { (folder, depth) ->
                PickerRow(Icons.Outlined.Folder, folder.name, depth, chosen = folder.id == current, folder = folder) { onPick(folder.id) }
            }
            item(key = "new") {
                PickerRow(Icons.Outlined.CreateNewFolder, strings.newFolderEllipsis, depth = 0, chosen = false, accent = true) {
                    creating = true
                }
            }
            item(key = "end") { Spacer(Modifier.height(16.dp)) }
        }
    }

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
    }
}

@Composable
internal fun PickerRow(icon: ImageVector, label: String, depth: Int, chosen: Boolean, accent: Boolean = false, folder: app.sheaf.core.model.Folder? = null, onClick: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            if (folder != null) {
                FolderGlyph(folder, selected = chosen, plain = if (chosen) colors.primary else colors.onSurfaceVariant)
            } else {
                Icon(icon, contentDescription = null, tint = if (accent || chosen) colors.primary else colors.onSurfaceVariant)
            }
        },
        trailingContent = if (chosen) {
            { Icon(Icons.Rounded.Check, contentDescription = strings.current, tint = colors.primary) }
        } else {
            null
        },
        colors = ListItemDefaults.colors(
            containerColor = if (chosen) colors.secondaryContainer else colors.surfaceContainerLow,
            headlineColor = if (accent) colors.primary else colors.onSurface,
        ),
        modifier = Modifier
            .padding(start = (depth * 20).dp)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick),
    )
}

/** Asks for a folder name. The confirm button stays off until there is one. */
@Composable
fun FolderNameDialog(
    title: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
) {
    val strings = SheafTheme.strings
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Folder, contentDescription = null) },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(100) },
                singleLine = true,
                label = { Text(strings.name) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    )
}

/** A box to paste Markdown into, for platforms without a file picker. The note it makes opens straight away. */
@Composable
fun ImportMarkdownDialog(onImport: (String) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.importMarkdown) },
        text = {
            Column {
                Text(strings.importMarkdownHint)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(strings.pasteHere) },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onImport(text) }, enabled = text.isNotBlank()) { Text(strings.importAction) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    )
}

/** Confirms deleting something for good. */
@Composable
internal fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.keep) } },
    )
}
