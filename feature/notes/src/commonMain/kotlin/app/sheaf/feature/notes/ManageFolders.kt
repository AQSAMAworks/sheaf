// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.motion.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.zIndex
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.CoroutineScope

/**
 * A folder being dragged within the tree (the drawer's or Manage folders'), in the app itself: which one, how far
 * it has moved, and where it would land. Rows report where they are, so the one under the pointer can say whether
 * the folder goes before it, after it or inside it.
 */
@Stable
class FolderReorderState {
    var dragging by mutableStateOf<FolderId?>(null)
        private set

    /** How far the dragged row has moved, vertically, in pixels. */
    var dy by mutableFloatStateOf(0f)
        private set

    var drop by mutableStateOf<FolderDrop?>(null)
        private set

    private val bounds = HashMap<FolderId, Rect>()
    private var startY = 0f

    internal fun place(id: FolderId, rect: Rect) {
        bounds[id] = rect
    }

    internal fun forget(id: FolderId) {
        bounds.remove(id)
    }

    fun start(id: FolderId) {
        dragging = id
        dy = 0f
        drop = null
        startY = bounds[id]?.center?.y ?: 0f
    }

    fun move(delta: Float, folders: List<Folder>) {
        val id = dragging ?: return
        dy += delta
        val y = startY + dy
        val own = bounds[id]
        val rows = bounds.filterKeys { it != id }
        val roots = folders.filter { it.id != id && it.parent == null }
        drop = when {
            // Not out of its own place yet.
            own != null && y >= own.top && y < own.bottom -> null
            // Past either end there is nothing under the finger, but no doubt where the folder should go.
            rows.values.all { y < it.top } -> roots.firstOrNull()?.let { FolderDrop.Before(it.id) }
            rows.values.all { y >= it.bottom } -> roots.lastOrNull()?.let { FolderDrop.After(it.id) }
            // The nearest row, for the finger may be over the gap between two.
            else -> rows.minByOrNull { (_, rect) -> maxOf(rect.top - y, y - rect.bottom, 0f) }
                ?.let { (target, rect) -> folderDrop(folders, id, target, ((y - rect.top) / rect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)) }
        }
    }

    /** Ends the drag; returns where it landed, if anywhere. */
    fun finish(folders: List<Folder>): Pair<FolderId, FolderPlace>? {
        val id = dragging
        val landed = drop
        dragging = null
        dy = 0f
        drop = null
        if (id == null || landed == null) return null
        return folderPlace(folders, id, landed)?.let { id to it }
    }

    fun cancel() {
        dragging = null
        dy = 0f
        drop = null
    }
}

/**
 * A folder row's part in a [reorder]: it reports where it is, follows the pointer while it is the one dragged, and
 * shows where a dragged folder would land on it (a line above or below, or the drop colour for inside). A long press
 * anywhere on it starts the drag, unless [gesture] is off; its [folderReorderGrip], if it has one, does at once.
 */
@Composable
internal fun Modifier.folderReorderRow(
    reorder: FolderReorderState,
    folder: Folder,
    folders: List<Folder>,
    onPlace: (FolderId, FolderPlace) -> Unit,
    gesture: Boolean = true,
): Modifier {
    DisposableEffect(folder.id) { onDispose { reorder.forget(folder.id) } }
    val line = MaterialTheme.colorScheme.primary
    val drop = reorder.drop?.takeIf { it.target == folder.id }
    val lifted = reorder.dragging == folder.id
    val elevation by animateDpAsState(if (lifted) 8.dp else 0.dp, label = "lift")
    return this
        .onGloballyPositioned { if (reorder.dragging != folder.id) reorder.place(folder.id, it.boundsInRoot()) }
        .zIndex(if (lifted) 1f else 0f)
        .graphicsLayer {
            if (lifted) {
                translationY = reorder.dy
                shadowElevation = elevation.toPx()
                scaleX = 1.02f
                scaleY = 1.02f
            }
        }
        .drawWithContent {
            drawContent()
            val stroke = 3.dp.toPx()
            when (drop) {
                is FolderDrop.Before -> drawRect(line, Offset(16.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(size.width - 32.dp.toPx(), stroke))
                is FolderDrop.After -> drawRect(line, Offset(16.dp.toPx(), size.height - stroke), androidx.compose.ui.geometry.Size(size.width - 32.dp.toPx(), stroke))
                else -> Unit
            }
        }
        .then(if (gesture) Modifier.folderReorderDrag(reorder, folder, folders, onPlace, longPress = true) else Modifier)
}

/** The handle on a folder's row, which drags it at once. The row does the moving, and the handle goes with it. */
@Composable
internal fun Modifier.folderReorderGrip(reorder: FolderReorderState, folder: Folder, folders: List<Folder>, onPlace: (FolderId, FolderPlace) -> Unit): Modifier =
    folderReorderDrag(reorder, folder, folders, onPlace, longPress = false)

@Composable
private fun Modifier.folderReorderDrag(
    reorder: FolderReorderState,
    folder: Folder,
    folders: List<Folder>,
    onPlace: (FolderId, FolderPlace) -> Unit,
    longPress: Boolean,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val all by rememberUpdatedState(folders)
    val place by rememberUpdatedState(onPlace)
    return pointerInput(folder.id, longPress) {
        val start = { _: Offset ->
            haptics.threshold()
            reorder.start(folder.id)
        }
        val end = {
            reorder.finish(all)?.let { (id, at) ->
                haptics.confirm()
                place(id, at)
            }
            Unit
        }
        if (longPress) {
            detectDragGesturesAfterLongPress(onDragStart = start, onDragEnd = end, onDragCancel = reorder::cancel) { change, amount ->
                change.consume()
                reorder.move(amount.y, all)
            }
        } else {
            detectDragGestures(onDragStart = start, onDragEnd = end, onDragCancel = reorder::cancel) { change, amount ->
                change.consume()
                reorder.move(amount.y, all)
            }
        }
    }
}

/** Whether a dragged folder would land inside [folder]: its row then takes the drop colour. */
internal fun FolderReorderState.landsInside(folder: FolderId): Boolean = (drop as? FolderDrop.Inside)?.target == folder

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
    onOpenFolder: (FolderId) -> Unit,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier,
    actionScope: CoroutineScope? = null,
) {
    val strings = SheafTheme.strings
    val folders by notes.folders.collectAsState(initial = emptyList())
    val tree = remember(folders) { folderTree(folders) }
    val reorder = remember { FolderReorderState() }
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
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            if (tree.size != 1) {
                Text(
                    if (tree.isEmpty()) strings.foldersEmpty else strings.manageFoldersHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Gutter + 8.dp, vertical = 8.dp),
                )
            }
            tree.forEachIndexed { index, (folder, depth) ->
                ManagedFolderRow(
                    folder = folder,
                    depth = depth,
                    index = index,
                    count = tree.size,
                    folders = folders,
                    reorder = reorder,
                    onPlace = place,
                    onOpen = { onOpenFolder(folder.id) },
                    onAction = { dialog = it },
                )
            }
        }
    }
    FolderDialogs(notes, writes, dialog, onDone = { dialog = null })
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
    val inside = reorder.landsInside(folder.id)
    val shape = segmentCorners(index, count)
    Row(
        Modifier
            .padding(horizontal = Gutter)
            .padding(bottom = if (index < count - 1) SegmentGap else 0.dp)
            .fillMaxWidth()
            .folderReorderRow(reorder, folder, folders, onPlace, gesture = count > 1)
            .clip(shape)
            .background(if (inside) SheafTheme.extras.dropTarget else SheafTheme.extras.listContainer)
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
                    .folderReorderGrip(reorder, folder, folders, onPlace)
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
            folder.name,
            style = MaterialTheme.typography.titleMedium,
            color = if (inside) SheafTheme.extras.onDropTarget else colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
        )
        Text(folder.noteCount.toString(), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        FolderMenuButton(folder, folders, onAction)
    }
}

/**
 * Where to move a folder: the top level, or any folder outside its own branch (so it can never go inside itself).
 * It lands last among the folders there.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveFolderSheet(folder: Folder, folders: List<Folder>, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val targets = remember(folders, folder.id) { folderTargets(folders, folder.id) }
    SheafSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Text(
            strings.moveFolderInto(folder.name),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            item(key = "top") {
                MoveRow(null, strings.topLevel, depth = 0, chosen = folder.parent == null) { onPick(null) }
            }
            items(targets, key = { it.folder.id.value }) { (target, depth) ->
                MoveRow(target, target.name, depth, chosen = folder.parent == target.id) { onPick(target.id) }
            }
            item(key = "end") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MoveRow(folder: Folder?, label: String, depth: Int, chosen: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            if (folder == null) Icon(Icons.Outlined.Inbox, contentDescription = null, tint = colors.onSurfaceVariant) else FolderGlyph(folder)
        },
        colors = ListItemDefaults.colors(containerColor = if (chosen) colors.secondaryContainer else colors.surfaceContainerLow),
        modifier = Modifier
            .padding(start = (depth * 20).dp)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick),
    )
}
