// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.Elapsed
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Inbox
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.List
import com.composables.icons.lucide.ListTodo
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch

/**
 * The first screen: every way into the notes as grouped cards. All notes, pinned and to-dos; the folder tree
 * (a long press renames a folder, makes one inside it or deletes it, and its notes move up a level); the hashtags
 * in use; then import and the trash. The toolbar makes a folder or a note.
 */
@Composable
fun FoldersScreen(
    notes: NoteRepository,
    onOpenView: (NoteView) -> Unit,
    onTrash: () -> Unit,
    onSearch: () -> Unit,
    onNew: () -> Unit,
    onImported: (NoteId) -> Unit = {},
) {
    val strings = SheafTheme.strings
    val all by notes.notes.collectAsState(initial = emptyList())
    val trash by notes.trash.collectAsState(initial = emptyList())
    val folders by notes.folders.collectAsState(initial = emptyList())
    val tags by notes.tags.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<FolderDialog?>(null) }

    val listState = rememberLazyListState()
    val collapsed by rememberScrolledPast(listState, titleIndex = 0)
    var more by remember { mutableStateOf(false) }

    // One card holds everything on this phone, as in a classic notes app: the smart views, the folder tree and
    // the recently deleted notes. A row knows its place so only the card's first and last rows are rounded.
    val tree = folderTree(folders)
    val pinned = all.count { it.pinned }
    val withTodos = all.count { it.openTodos > 0 }
    val rows = buildList<LibraryRow> {
        add(LibraryRow.View(NoteView.All, Lucide.Folder, strings.allNotes, all.size))
        if (pinned > 0) add(LibraryRow.View(NoteView.Pinned, Lucide.Pin, strings.pinnedSection, pinned))
        if (withTodos > 0) add(LibraryRow.View(NoteView.Todos, Lucide.ListTodo, strings.todos, withTodos))
        if (tree.isNotEmpty()) add(LibraryRow.View(NoteView.Unfiled, Lucide.Inbox, strings.notInFolder, all.count { it.folder == null }))
        tree.forEach { add(LibraryRow.InFolder(it.folder, it.depth)) }
        add(LibraryRow.Deleted(trash.size))
    }

    Column(Modifier.fillMaxSize().background(SheafTheme.colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        TopBar(
            title = strings.folders,
            collapsed = collapsed,
            trailing = {
                Box {
                    ToolbarIcon(Lucide.Ellipsis, strings.moreActions) { more = true }
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        DropdownMenuItem(
                            text = { Text(strings.newFolder) },
                            leadingIcon = { Icon(Lucide.FolderPlus, contentDescription = null) },
                            onClick = {
                                more = false
                                dialog = FolderDialog.Create(parent = null)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(strings.importMarkdown) },
                            leadingIcon = { Icon(Lucide.FileDown, contentDescription = null) },
                            onClick = {
                                more = false
                                dialog = FolderDialog.Import
                            },
                        )
                    }
                }
            },
        )
        LazyColumn(Modifier.weight(1f), state = listState) {
            item(key = "title") { LargeTitle(strings.folders) }
            item(key = "search") { SearchField(onSearch) }
            item(key = "section") { GroupHeader(strings.onThisPhone) }
            itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
                Column(Modifier.cardSegment(first = index == 0, last = index == rows.lastIndex)) {
                    if (index > 0) RowDivider(inset = 54.dp + ((row as? LibraryRow.InFolder)?.depth ?: 0).times(18).dp)
                    when (row) {
                        is LibraryRow.View -> NavRow(row.icon, row.label, row.count.toString()) { onOpenView(row.view) }
                        is LibraryRow.Deleted -> NavRow(Lucide.Trash2, strings.recentlyDeleted, row.count.toString(), onClick = onTrash)
                        is LibraryRow.InFolder -> {
                            val folder = row.folder
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                NavRow(
                                    icon = Lucide.Folder,
                                    label = folder.name,
                                    count = folder.noteCount.toString(),
                                    depth = row.depth,
                                    onLongClick = { menu = true },
                                    onClick = { onOpenView(NoteView.InFolder(folder.id)) },
                                )
                                FolderMenu(
                                    folder = folder,
                                    expanded = menu,
                                    onDismiss = { menu = false },
                                    onRename = {
                                        menu = false
                                        dialog = FolderDialog.Rename(folder)
                                    },
                                    onNewInside = {
                                        menu = false
                                        dialog = FolderDialog.Create(parent = folder.id)
                                    },
                                    onDelete = {
                                        menu = false
                                        dialog = FolderDialog.Delete(folder)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (tags.isNotEmpty()) {
                item(key = "tags") { GroupHeader(strings.tags) }
                item(key = "tag-chips") {
                    TagChips(tags.map { it.label to strings.tag(it.label) }) { onOpenView(NoteView.Tagged(it)) }
                }
            }
            item(key = "end") { Spacer(Modifier.height(32.dp)) }
        }
        BottomToolbar(
            center = null,
            onNew = onNew,
            start = { ToolbarIcon(Lucide.FolderPlus, strings.newFolder) { dialog = FolderDialog.Create(parent = null) } },
        )
    }

    when (val open = dialog) {
        null -> Unit
        FolderDialog.Import -> ImportMarkdownDialog(
            onImport = { markdown ->
                dialog = null
                scope.launch { onImported(notes.importMarkdown(markdown)) }
            },
            onDismiss = { dialog = null },
        )
        is FolderDialog.Create -> FolderNameDialog(
            title = strings.newFolder,
            confirmLabel = strings.create,
            onConfirm = { name ->
                dialog = null
                scope.launch { notes.createFolder(name, open.parent) }
            },
            onDismiss = { dialog = null },
        )
        is FolderDialog.Rename -> FolderNameDialog(
            title = strings.renameFolder,
            confirmLabel = strings.rename,
            initial = open.folder.name,
            onConfirm = { name ->
                dialog = null
                scope.launch { notes.renameFolder(open.folder.id, name) }
            },
            onDismiss = { dialog = null },
        )
        is FolderDialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(strings.deleteNamedQuestion(open.folder.name)) },
            text = { Text(strings.deleteFolderBody) },
            confirmButton = {
                TextAction(strings.delete, onClick = {
                    dialog = null
                    scope.launch { notes.deleteFolder(open.folder.id) }
                })
            },
            dismissButton = { TextAction(strings.keep, onClick = { dialog = null }) },
            containerColor = SheafTheme.colors.surface,
            titleContentColor = SheafTheme.colors.ink,
            textContentColor = SheafTheme.colors.inkSecondary,
        )
    }
}

/** A row of the folders card. */
private sealed interface LibraryRow {
    val key: String

    data class View(val view: NoteView, val icon: ImageVector, val label: String, val count: Int) : LibraryRow {
        override val key = "view:$view"
    }

    data class InFolder(val folder: Folder, val depth: Int) : LibraryRow {
        override val key = "folder:" + folder.id.value
    }

    data class Deleted(val count: Int) : LibraryRow {
        override val key = "deleted"
    }
}

private sealed interface FolderDialog {
    data class Create(val parent: FolderId?) : FolderDialog
    data class Rename(val folder: Folder) : FolderDialog
    data class Delete(val folder: Folder) : FolderDialog
    data object Import : FolderDialog
}

/** A box to paste Markdown into. The note it makes opens straight away. */
@Composable
private fun ImportMarkdownDialog(onImport: (String) -> Unit, onDismiss: () -> Unit) {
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
        confirmButton = { TextAction(strings.importAction, onClick = { onImport(text) }, enabled = text.isNotBlank()) },
        dismissButton = { TextAction(strings.cancel, onClick = onDismiss) },
        containerColor = SheafTheme.colors.surface,
        titleContentColor = SheafTheme.colors.ink,
        textContentColor = SheafTheme.colors.inkSecondary,
    )
}

/**
 * The notes of one view (all notes, a folder, a tag, the pinned ones, the ones with to-dos or the unfiled ones):
 * a large title, search, then the notes under date headings. A new note made here lands in this folder.
 */
@Composable
fun NoteListScreen(
    notes: NoteRepository,
    view: NoteView,
    onOpen: (NoteId) -> Unit,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onNew: () -> Unit,
) {
    val strings = SheafTheme.strings
    val list by remember(view) { notes.view(view) }.collectAsState(initial = null)
    val folders by notes.folders.collectAsState(initial = emptyList())
    val title = when (view) {
        NoteView.All -> strings.allNotes
        NoteView.Pinned -> strings.pinnedSection
        NoteView.Todos -> strings.todos
        NoteView.Unfiled -> strings.notInFolder
        NoteView.Trash -> strings.recentlyDeleted
        is NoteView.InFolder -> folders.firstOrNull { it.id == view.id }?.name ?: strings.folder
        is NoteView.Tagged -> strings.tag(view.tag)
    }
    val listState = rememberLazyListState()
    val collapsed by rememberScrolledPast(listState, titleIndex = 0)
    var gallery by rememberSaveable { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(SheafTheme.colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        TopBar(
            title = title,
            collapsed = collapsed,
            leading = { BackButton(strings.folders, onBack) },
            trailing = {
                Box {
                    ToolbarIcon(Lucide.Ellipsis, strings.moreActions) { more = true }
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        DropdownMenuItem(
                            text = { Text(if (gallery) strings.viewAsList else strings.viewAsGallery) },
                            leadingIcon = { Icon(if (gallery) Lucide.List else Lucide.LayoutGrid, contentDescription = null) },
                            onClick = {
                                more = false
                                gallery = !gallery
                            },
                        )
                    }
                }
            },
        )
        val current = list
        Box(Modifier.weight(1f)) {
            NoteList(
                notes = notes,
                list = current.orEmpty(),
                onOpen = onOpen,
                pinnedFirst = view != NoteView.Pinned,
                gallery = gallery,
                state = listState,
            ) {
                item(key = "title") { LargeTitle(title) }
                item(key = "search") { SearchField(onSearch) }
                if (current != null && current.isEmpty()) {
                    item(key = "empty") {
                        EmptyMessage(
                            when (view) {
                                NoteView.All -> strings.homeEmpty
                                NoteView.Todos -> strings.noTodosLeft
                                is NoteView.InFolder -> strings.folderEmpty
                                else -> strings.noNotesHere
                            },
                        )
                    }
                }
            }
        }
        BottomToolbar(center = current?.let { strings.noteCount(it.size) }, onNew = onNew)
    }
}

/** Notes moved to the trash: restore them, delete one for good, or empty the trash. Deleting asks first. */
@Composable
fun TrashScreen(notes: NoteRepository, onBack: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val list by notes.trash.collectAsState(initial = null)
    val now by rememberNow()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    Column(Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        BackBar(strings.folders, onBack) {
            TextAction(strings.emptyTrashAction, onClick = { confirm = Confirm.EmptyTrash }, enabled = !list.isNullOrEmpty())
        }
        val current = list.orEmpty()
        LazyColumn(Modifier.fillMaxSize()) {
            item { LargeTitle(strings.recentlyDeleted) }
            if (list != null && current.isEmpty()) item { EmptyMessage(strings.trashEmpty) }
            itemsIndexed(current, key = { _, note -> note.id.value }) { index, note ->
                Column(Modifier.cardSegment(first = index == 0, last = index == current.lastIndex)) {
                    if (index > 0) RowDivider()
                    TrashRow(
                        note = note,
                        now = now,
                        onRestore = { scope.launch { notes.restore(note.id) } },
                        onDelete = { confirm = Confirm.DeleteOne(note.id, note.title) },
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    confirm?.let { asking ->
        val (title, text) = when (asking) {
            Confirm.EmptyTrash -> strings.emptyTrashTitle to strings.emptyTrashBody
            is Confirm.DeleteOne -> strings.deleteNamedQuestion(asking.title.ifBlank { strings.untitled }) to
                strings.deleteNoteBody
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = {
                TextAction(strings.delete, onClick = {
                    confirm = null
                    scope.launch {
                        when (asking) {
                            Confirm.EmptyTrash -> notes.emptyTrash()
                            is Confirm.DeleteOne -> notes.deleteForever(asking.id)
                        }
                    }
                })
            },
            dismissButton = { TextAction(strings.keep, onClick = { confirm = null }) },
            containerColor = colors.surface,
            titleContentColor = colors.ink,
            textContentColor = colors.inkSecondary,
        )
    }
}

private sealed interface Confirm {
    data object EmptyTrash : Confirm

    data class DeleteOne(val id: NoteId, val title: String) : Confirm
}

@Composable
private fun TrashRow(note: NoteSummary, now: Long, onRestore: () -> Unit, onDelete: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = SheafDimens.screenPadding, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 11.dp)) {
            Text(
                note.title.ifBlank { strings.untitled },
                style = SheafTheme.typography.itemTitle,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(strings.edited(Elapsed.between(note.updatedAt, now)), style = SheafTheme.typography.preview, color = colors.inkMuted)
        }
        TextAction(strings.restore, onRestore)
        TextAction(strings.delete, onDelete)
    }
}
