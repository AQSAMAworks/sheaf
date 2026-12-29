// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.motion.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.NoteView
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.CoroutineScope
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.motion.elastic

/**
 * The actions of a folder for screen readers and keyboards, the same as its menu: rename, colour and icon, a new
 * folder inside, move up, move down, move into another, back up, delete.
 */
internal fun folderAccessibilityActions(folder: Folder, folders: List<Folder>, strings: SheafStrings, onBackUp: ((FolderId) -> Unit)? = null, onAction: (FolderDialog) -> Unit): List<CustomAccessibilityAction> =
    buildList {
        add(CustomAccessibilityAction(strings.rename) { onAction(FolderDialog.Rename(folder)); true })
        add(CustomAccessibilityAction(strings.folderLook) { onAction(FolderDialog.Look(folder)); true })
        add(CustomAccessibilityAction(strings.newFolderInside) { onAction(FolderDialog.Create(parent = folder.id)); true })
        if (folderStep(folders, folder.id, up = true) != null) add(CustomAccessibilityAction(strings.moveUp) { onAction(FolderDialog.Step(folder, up = true)); true })
        if (folderStep(folders, folder.id, up = false) != null) add(CustomAccessibilityAction(strings.moveDown) { onAction(FolderDialog.Step(folder, up = false)); true })
        add(CustomAccessibilityAction(strings.moveInto) { onAction(FolderDialog.MoveInto(folder)); true })
        if (onBackUp != null) add(CustomAccessibilityAction(strings.backUpFolderEllipsis) { onBackUp(folder.id); true })
        add(CustomAccessibilityAction(strings.deleteNamed(folder.name)) { onAction(FolderDialog.Delete(folder)); true })
    }

/**
 * Every folder in one place: drag a row by its handle to reorder it, or onto another folder to put it inside; each
 * row's menu renames it, gives it a colour and icon, moves it up, down or into another folder, or deletes it (asking
 * first). New folders start from the top bar. A move offers Undo in [snackbar], and a refused one says so there;
 * both run in [actionScope], so they outlive the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageFoldersScreen(
    notes: NoteRepository,
    onBack: (() -> Unit)?,
    onOpen: (NoteView) -> Unit,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
    actionScope: CoroutineScope? = null,
) {
    val strings = SheafTheme.strings
    val folders by notes.folders.collectAsState(initial = remember { notes.lastFolders })
    val counts by notes.counts.collectAsState(initial = LibraryCounts())
    val tree = remember(folders) { folderTree(folders) }
    val reorder = rememberFolderReorder()
    SideEffect { reorder.show(tree) }
    val scroll = rememberScrollState()
    val ownScope = rememberCoroutineScope()
    val writes = rememberFolderWrites(notes, snackbar, actionScope ?: ownScope)
    var dialog by remember { mutableStateOf<FolderDialog?>(null) }
    val place: (FolderId, FolderPlace) -> Unit = { id, at -> writes.place(id, at) }
    Scaffold(
        modifier = modifier.fillMaxSize().windowGround(),
        containerColor = onWindowGround,
        topBar = {
            TopAppBar(
                // Large text shrinks the title a step or two rather than cutting it.
                title = {
                    Text(
                        strings.manageFolders,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize),
                    )
                },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back) }
                },
                actions = {
                    IconButton(onClick = { dialog = FolderDialog.Create(parent = null) }) {
                        Icon(Icons.Outlined.CreateNewFolder, contentDescription = strings.newFolder)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = onWindowGround),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).folderReorderViewport(reorder).elastic().verticalScroll(scroll).navigationBarsPadding().padding(bottom = 24.dp)) {
            if (tree.size != 1) {
                Text(
                    if (tree.isEmpty()) strings.foldersEmpty else strings.manageFoldersHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Gutter + 8.dp, vertical = 8.dp),
                )
            }
            Column(Modifier.folderReorderList(reorder, folders, scroll, side = Gutter)) {
                tree.forEachIndexed { index, (folder, depth) ->
                    key(folder.id) {
                        ManagedFolderRow(
                            folder = folder,
                            depth = depth,
                            index = index,
                            count = tree.size,
                            folders = folders,
                            reorder = reorder,
                            onPlace = place,
                            onOpen = { onOpen(NoteView.InFolder(folder.id)) },
                            onAction = { dialog = it },
                        )
                    }
                }
            }
            if (tree.isNotEmpty()) NoFolderRow(counts.unfiled, grips = tree.size > 1) { onOpen(NoteView.Unfiled) }
        }
    }
    FolderDialogs(notes, writes, dialog, onDone = { dialog = null })
}

/** The notes in no folder, under the folders: only to be opened, as there is no folder to move or to change. In line with them, whether they have [grips] or not. */
@Composable
private fun NoFolderRow(count: Int, grips: Boolean, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .padding(horizontal = Gutter)
            .padding(top = 8.dp)
            .fillMaxWidth()
            .squish()
            .clip(segmentCorners(0, 1))
            .background(SheafTheme.extras.listContainer)
            .selectable(selected = false, role = Role.Button, onClick = onOpen)
            .testTag("manage-no-folder")
            .heightIn(min = 64.dp)
            .padding(start = if (grips) 52.dp else 16.dp, end = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(viewIcon(NoteView.Unfiled, null, selected = false), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
        }
        Text(SheafTheme.strings.noFolder, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
        Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun ManagedFolderRow(
    folder: Folder,
    depth: Int,
    index: Int,
    count: Int,
    folders: List<Folder>,
    reorder: FolderReorderState,
    onPlace: (FolderId, FolderPlace) -> Unit,
    onOpen: () -> Unit,
    onAction: (FolderDialog) -> Unit,
) {
    val strings = SheafTheme.strings
    val backUp = LocalFolderBackup.current
    val colors = MaterialTheme.colorScheme
    val inside = reorder.into == folder.id
    val lifted = reorder.held && reorder.carries(folder.id)
    val shape = if (lifted) MaterialTheme.shapes.large else segmentCorners(reorder.indexOf(folder.id) ?: index, count)
    val fill by animateColorAsState(if (inside) SheafTheme.extras.dropTarget else if (lifted) colors.secondaryContainer else SheafTheme.extras.listContainer, label = "folder row")
    val ink = if (inside) SheafTheme.extras.onDropTarget else if (lifted) colors.onSecondaryContainer else colors.onSurface
    Row(
        Modifier
            .padding(horizontal = Gutter)
            .padding(bottom = if (index < count - 1) SegmentGap else 0.dp)
            .fillMaxWidth()
            .folderReorderRow(reorder, folder, folders, onPlace, gesture = count > 1, grip = 52.dp)
            .squish()
            .clip(shape)
            .background(fill)
            .then(if (inside) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .selectable(selected = false, role = Role.Button, onClick = onOpen)
            .heightIn(min = 64.dp)
            .semantics { customActions = folderAccessibilityActions(folder, folders, strings, backUp, onAction) }
            .padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The handle drags at once; anywhere else on the row, after a long press. A folder alone has nowhere to go.
        if (count > 1) {
            Box(
                Modifier
                    .size(48.dp)
                    .semantics { contentDescription = strings.reorderFolder },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = colors.onSurfaceVariant)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Spacer(Modifier.width((depth * 20).dp))
        val tones = folderTones(folder)
        Box(
            Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(tones?.container ?: colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            FolderGlyph(folder, size = 22.dp, plain = colors.onSurfaceVariant)
        }
        Text(
            reorder.nameOf(folder, folders),
            style = MaterialTheme.typography.titleMedium,
            color = ink,
            maxLines = if (lifted) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
        )
        Text(folder.noteCount.toString(), style = MaterialTheme.typography.labelLarge, color = if (inside || lifted) ink else colors.onSurfaceVariant)
        FolderMenuButton(folder, folders, onAction)
    }
}
