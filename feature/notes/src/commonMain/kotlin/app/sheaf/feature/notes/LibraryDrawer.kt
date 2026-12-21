// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Every way into the notes, for a navigation drawer: the smart views with their counts, the folder tree, the
 * hashtags in use (folded to the first few when there are many), and, pinned at the foot so they never scroll
 * away, the trash and settings. Put it in a `ModalDrawerSheet` or a `PermanentDrawerSheet`. With [onNewNote],
 * new-note buttons lead. A folder's own menu (rename, new folder inside, delete) sits in its list's header; here
 * it is offered to screen readers as actions on the folder, so every count lines up in one column.
 *
 * [current] is the view the list shows; null while settings are open, which marks Settings instead. A folder
 * dragged to a new place offers Undo, and a move the store refuses says so, in [snackbar] (or, without one, a
 * snackbar of the drawer's own), from [actionScope]. The folders in [folded] keep the folders inside them out of
 * sight; their arrow, or notes held over them, unfolds them through [onFold].
 */
@Composable
fun LibraryDrawerContent(
    notes: NoteRepository,
    current: NoteView?,
    onSelect: (NoteView) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onNewNote: ((checklist: Boolean) -> Unit)? = null,
    onTemplate: ((NoteTemplateKind) -> Unit)? = null,
    onManageFolders: (() -> Unit)? = null,
    snackbar: SnackbarHostState? = null,
    actionScope: CoroutineScope? = null,
    folded: Set<FolderId> = emptySet(),
    onFold: (FolderId, Boolean) -> Unit = { _, _ -> },
) {
    val strings = SheafTheme.strings
    val drag = LocalLibraryDrag.current
    val dragging = drag?.payload != null
    val reorder = remember { FolderReorderState() }
    // Without the list's snackbar (a modal drawer covers it), the drawer shows its own, over its foot.
    val ownSnackbar = remember { SnackbarHostState() }
    val ownScope = rememberCoroutineScope()
    val writes = rememberFolderWrites(notes, snackbar ?: ownSnackbar, actionScope ?: ownScope)
    val counts by notes.counts.collectAsState(initial = LibraryCounts())
    val folders by notes.folders.collectAsState(initial = emptyList())
    val tags by notes.tags.collectAsState(initial = emptyList())
    val tree = remember(folders) { folderTree(folders) }
    var dialog by remember { mutableStateOf<FolderDialog?>(null) }
    var allTags by rememberSaveable { mutableStateOf(false) }

    // Trash and settings stay at the foot, always in reach. While the views, folders and tags above run on under
    // them, a fade and a divider say so; at rest, with everything in view, there is neither. On a short screen (a
    // phone on its side, large text) a fixed foot would leave the folders a sliver, so it scrolls with the rest.
    val scroll = rememberScrollState()
    val below = scroll.canScrollForward
    CompositionLocalProvider(LocalDenseDrawer provides (onNewNote != null)) {
        BoxWithConstraints(modifier.fillMaxHeight()) {
            // Height counted in lines of text: large text shortens a screen as much as a small one does.
            val footFixed = maxHeight / LocalDensity.current.fontScale >= 600.dp
            val foot: @Composable () -> Unit = {
                Column(Modifier.padding(vertical = 8.dp)) {
                    DrawerItem(Icons.Outlined.Delete, strings.trash, counts.trash, current == NoteView.Trash, drop = DropKey.Trash) { onSelect(NoteView.Trash) }
                    DrawerItem(if (current == null) Icons.Rounded.Settings else Icons.Outlined.Settings, strings.settings, null, current == null) { onSettings() }
                }
            }
            Column(Modifier.fillMaxHeight()) {
                // Items keep Material's own 12dp from the sheet's edges; headings line up with their text at 28dp.
                Column(Modifier.weight(1f).fadingBottom(below && footFixed).verticalScroll(scroll)) {
                    Text(
                        strings.appName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 12.dp).semantics { heading() },
                    )
                    if (onNewNote != null) {
                        NewNoteSplitButton(onNewNote, onTemplate ?: {}, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
                    }

                    DrawerItem(Icons.AutoMirrored.Outlined.Notes, strings.allNotes, counts.all, current == NoteView.All) { onSelect(NoteView.All) }
                    DrawerItem(
                        if (current == NoteView.Pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        strings.pinnedSection,
                        counts.pinned,
                        current == NoteView.Pinned,
                        drop = DropKey.Pinned,
                    ) { onSelect(NoteView.Pinned) }
                    DrawerItem(Icons.Outlined.Checklist, strings.todos, counts.todos, current == NoteView.Todos) { onSelect(NoteView.Todos) }
                    if (counts.pictures > 0 || current == NoteView.Pictures) {
                        DrawerItem(
                            if (current == NoteView.Pictures) Icons.Rounded.Image else Icons.Outlined.Image,
                            strings.picturesView,
                            counts.pictures,
                            current == NoteView.Pictures,
                        ) { onSelect(NoteView.Pictures) }
                    }
                    if (folders.isNotEmpty()) {
                        DrawerItem(Icons.Outlined.Inbox, strings.notInFolder, counts.unfiled, current == NoteView.Unfiled, drop = DropKey.Unfiled) {
                            onSelect(NoteView.Unfiled)
                        }
                    }

                    DrawerSection(strings.folders) {
                        if (onManageFolders != null && folders.isNotEmpty()) {
                            IconButton(onClick = onManageFolders) {
                                Icon(Icons.Outlined.Tune, contentDescription = strings.manageFolders)
                            }
                        }
                        IconButton(onClick = { dialog = FolderDialog.Create(parent = null) }) {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = strings.newFolder)
                        }
                    }
                    val place: (FolderId, FolderPlace) -> Unit = { id, at -> writes.place(id, at) }
                    val parents = remember(folders) { folders.mapNotNullTo(HashSet()) { it.parent } }
                    unfolded(tree, folded).forEach { (folder, depth) ->
                        val closed = folder.id in parents && folder.id in folded
                        // A folded folder stands for the ones inside it, so the list's place always shows.
                        val within = if (closed) folderAndDescendants(folders, folder.id) else setOf(folder.id)
                        val selected = current is NoteView.InFolder && current.id in within
                        // A long press lifts a folder to reorder it, or to drop it inside another; notes dragged from the list
                        // land in it. Its menu's actions are here for screen readers and keyboards too.
                        DrawerItem(
                            icon = folderIcon(folder, selected),
                            label = folder.name,
                            count = folder.noteCount,
                            selected = selected,
                            indent = (depth * 16).dp,
                            tint = folderTones(folder)?.accent,
                            drop = DropKey.Folder(folder.id),
                            landing = reorder.landsInside(folder.id),
                            fold = if (folder.id in parents) Fold(closed, if (closed) strings.showInside(folder.name) else strings.hideInside(folder.name)) { onFold(folder.id, !closed) } else null,
                            actions = folderAccessibilityActions(folder, folders, strings) { dialog = it },
                            modifier = Modifier.folderReorderRow(reorder, folder, folders, place, longPress = true, gesture = !dragging),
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
                    if (!footFixed) {
                        HorizontalDivider(Modifier.padding(horizontal = 28.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        foot()
                    }
                }

                if (footFixed) {
                    HorizontalDivider(
                        Modifier.padding(horizontal = 28.dp),
                        color = if (below) MaterialTheme.colorScheme.outlineVariant else Color.Transparent,
                    )
                    foot()
                }
            }
            if (snackbar == null) SnackbarHost(ownSnackbar, Modifier.align(Alignment.BottomCenter))
        }
    }

    FolderDialogs(notes, writes, dialog, onDone = { dialog = null }, onDeleted = { id ->
        if (current == NoteView.InFolder(id)) onSelect(NoteView.All)
    })
}

/**
 * Fades the content's last [height] out when [on], so a row cut by the edge reads as more to scroll to. It takes
 * less than a row, so whatever is whole above the edge stays readable.
 */
private fun Modifier.fadingBottom(on: Boolean, height: Dp = 32.dp): Modifier = if (!on) {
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

/**
 * The always-open drawer's way to start: an Expressive split button whose main half makes a note and whose arrow
 * opens the other ways: a checklist, and each template by name, one click from its note.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NewNoteSplitButton(onNewNote: (checklist: Boolean) -> Unit, onTemplate: (NoteTemplateKind) -> Unit, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "split arrow")
    Box(modifier) {
        SplitButtonLayout(
            leadingButton = {
                SplitButtonDefaults.LeadingButton(
                    onClick = { onNewNote(false) },
                    modifier = Modifier.heightIn(min = 56.dp),
                    shapes = SplitButtonDefaults.leadingButtonShapesFor(56.dp),
                    contentPadding = SplitButtonDefaults.leadingButtonContentPaddingFor(56.dp),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(SplitButtonDefaults.leadingButtonIconSizeFor(56.dp)))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(strings.newNote, style = MaterialTheme.typography.titleMedium)
                }
            },
            trailingButton = {
                SplitButtonDefaults.TrailingButton(
                    checked = open,
                    onCheckedChange = { open = it },
                    modifier = Modifier.heightIn(min = 56.dp).semantics {
                        contentDescription = strings.moreWaysToStart
                        stateDescription = if (open) strings.expanded else strings.collapsed
                    },
                    shapes = SplitButtonDefaults.trailingButtonShapesFor(56.dp),
                    contentPadding = SplitButtonDefaults.trailingButtonContentPaddingFor(56.dp),
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(SplitButtonDefaults.trailingButtonIconSizeFor(56.dp)).graphicsLayer { rotationZ = turn },
                    )
                }
            },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(strings.newChecklist) },
                leadingIcon = { Icon(Icons.Rounded.Checklist, contentDescription = null) },
                onClick = {
                    open = false
                    onNewNote(true)
                },
            )
            HorizontalDivider()
            Text(
                strings.templatesTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            NoteTemplateKind.entries.forEach { kind ->
                DropdownMenuItem(
                    text = { Text(kind.words(strings).name) },
                    leadingIcon = { Icon(kind.icon, contentDescription = null) },
                    onClick = {
                        open = false
                        onTemplate(kind)
                    },
                )
            }
        }
    }
}

/** Tags shown before the list folds, when there are more than one past it. */
private const val TAGS_FOLDED = 5

/**
 * A medium window's navigation rail, the Material 3 Expressive wide rail in its collapsed form: new note, new
 * checklist and templates at the top, then Notes (all of them), Pinned, To-dos, Folders & tags (which opens the
 * drawer that holds both), the trash and settings. Labels are the rail's own short names, and may take two lines,
 * so none is cut in either language. [current] is the list's view; [settingsOpen] marks Settings.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LibraryRail(
    current: NoteView,
    settingsOpen: Boolean,
    onSelect: (NoteView) -> Unit,
    onFolders: () -> Unit,
    onSettings: () -> Unit,
    onNewNote: (checklist: Boolean) -> Unit,
    onTemplates: () -> Unit,
    modifier: Modifier = Modifier,
    currentFolder: Folder? = null,
) {
    val strings = SheafTheme.strings
    WideNavigationRail(
        modifier = modifier,
        colors = WideNavigationRailDefaults.colors(containerColor = SheafTheme.extras.ground),
        header = {
            // The rail places its header at its start edge and measures it unbounded, so the column takes the collapsed
            // rail's own width to centre its buttons over the items below.
            Column(
                Modifier.width(CollapsedRailWidth).padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FloatingActionButton(onClick = { onNewNote(false) }, elevation = FloatingActionButtonDefaults.loweredElevation()) {
                    Icon(Icons.Rounded.Edit, contentDescription = strings.newNote)
                }
                // Stacked, not side by side: the collapsed rail's header is only as wide as its FAB.
                FilledTonalIconButton(onClick = { onNewNote(true) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Checklist, contentDescription = strings.newChecklist, modifier = Modifier.size(20.dp))
                }
                FilledTonalIconButton(onClick = onTemplates, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.PostAdd, contentDescription = strings.fromTemplate, modifier = Modifier.size(20.dp))
                }
            }
        },
    ) {
        val list = !settingsOpen
        val folders = current is NoteView.InFolder || current is NoteView.Tagged || current == NoteView.Unfiled
        RailItem(Icons.AutoMirrored.Outlined.Notes, Icons.AutoMirrored.Rounded.Notes, strings.railNotes, list && current == NoteView.All) { onSelect(NoteView.All) }
        RailItem(Icons.Outlined.PushPin, Icons.Rounded.PushPin, strings.pinnedSection, list && current == NoteView.Pinned, drop = DropKey.Pinned) {
            onSelect(NoteView.Pinned)
        }
        RailItem(Icons.Outlined.Checklist, Icons.Rounded.Checklist, strings.todos, list && current == NoteView.Todos) { onSelect(NoteView.Todos) }
        // In a folder, the item takes that folder's icon and colour, so the rail says where the list is.
        val shown = currentFolder?.takeIf { current == NoteView.InFolder(it.id) }
        RailItem(
            folderIcon(shown, selected = false),
            folderIcon(shown, selected = true),
            strings.railFoldersAndTags,
            list && folders,
            tint = folderTones(shown)?.accent,
            // Notes dragged over it open the drawer, where the folders are.
            drop = DropKey.RailFolders,
            onHover = onFolders,
            onClick = onFolders,
        )
        RailItem(Icons.Outlined.Delete, Icons.Rounded.Delete, strings.trash, list && current == NoteView.Trash, drop = DropKey.Trash) {
            onSelect(NoteView.Trash)
        }
        RailItem(Icons.Outlined.Settings, Icons.Rounded.Settings, strings.settings, settingsOpen, onClick = onSettings)
    }
}

/** The width of a collapsed wide navigation rail (Material's 96dp), which the shell keeps for it too. */
private val CollapsedRailWidth = 96.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RailItem(
    icon: ImageVector,
    selectedIcon: ImageVector,
    label: String,
    selected: Boolean,
    tint: Color? = null,
    drop: DropKey? = null,
    onHover: () -> Unit = {},
    onClick: () -> Unit,
) {
    val over = drop != null && isDropHovered(drop)
    WideNavigationRailItem(
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .then(if (drop != null) Modifier.noteDropTarget(drop, onHover = onHover) else Modifier)
            .clip(MaterialTheme.shapes.large)
            .background(if (over) SheafTheme.extras.dropTarget else Color.Transparent),
        icon = { Icon(if (selected) selectedIcon else icon, contentDescription = null, tint = tint ?: LocalContentColor.current) },
        // The label wraps within the rail's width (less its inset) rather than running past its edges.
        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 80.dp)) },
        railExpanded = false,
    )
}

/**
 * The always-open drawer keeps its rows at 48dp rather than 56: it is worked with a pointer beside two other panes,
 * and a laptop's height should hold the views and a handful of folders without scrolling.
 */
private val LocalDenseDrawer = staticCompositionLocalOf { false }

/** A folder's arrow over the folders inside it: whether they are [closed] away, and what a tap does. */
private class Fold(val closed: Boolean, val label: String, val toggle: () -> Unit)

@Composable
private fun DrawerItem(
    icon: ImageVector,
    label: String,
    count: Int?,
    selected: Boolean,
    indent: Dp = 0.dp,
    tint: Color? = null,
    drop: DropKey? = null,
    landing: Boolean = false,
    fold: Fold? = null,
    actions: List<CustomAccessibilityAction> = emptyList(),
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // Notes dragged over the row, or a folder about to land inside it, light it up in the drop colour and grow it a
    // little, so the target is plain under a finger.
    val over = landing || (drop != null && isDropHovered(drop))
    val grow by animateFloatAsState(if (over) 1.04f else 1f, label = "drop grow")
    val extras = SheafTheme.extras
    NavigationDrawerItem(
        // A long name or a large font takes a second line rather than losing its end; the row grows to hold it.
        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 4.dp)) },
        // A sub-folder nests by its icon moving in from the start edge (the right in Arabic); the row itself keeps
        // the full width, so its highlight and its count line up with every other row.
        icon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (indent > 0.dp) Spacer(Modifier.width(indent))
                Icon(icon, contentDescription = null, tint = if (over) extras.onDropTarget else tint ?: LocalContentColor.current)
            }
        },
        // Every count sits in the same end column, an empty one as 0; only Settings has none. A folder's arrow
        // stands before its count, so the column holds.
        badge = count?.let {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (fold != null) {
                        val turn by animateFloatAsState(if (fold.closed) 0f else 180f, label = "folder arrow")
                        IconButton(onClick = fold.toggle) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = fold.label, modifier = Modifier.graphicsLayer { rotationZ = turn })
                        }
                    }
                    Text(it.toString(), style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        selected = selected,
        onClick = onClick,
        colors = if (over) {
            NavigationDrawerItemDefaults.colors(
                selectedContainerColor = extras.dropTarget,
                unselectedContainerColor = extras.dropTarget,
                selectedTextColor = extras.onDropTarget,
                unselectedTextColor = extras.onDropTarget,
                selectedBadgeColor = extras.onDropTarget,
                unselectedBadgeColor = extras.onDropTarget,
            )
        } else {
            NavigationDrawerItemDefaults.colors()
        },
        modifier = Modifier
            .padding(NavigationDrawerItemDefaults.ItemPadding)
            .then(if (LocalDenseDrawer.current) Modifier.heightIn(max = 48.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) else Modifier)
            .then(modifier)
            .then(if (drop != null) Modifier.noteDropTarget(drop, onHover = { if (fold?.closed == true) fold.toggle() }) else Modifier)
            .graphicsLayer {
                scaleX = grow
                scaleY = grow
            }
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

/**
 * A folder's overflow: rename, colour and icon, new folder inside, move up, down or into another folder, delete;
 * with [onManage], a way to every folder at once.
 */
@Composable
internal fun FolderMenuButton(folder: Folder, folders: List<Folder>, onAction: (FolderDialog) -> Unit, onManage: (() -> Unit)? = null) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    val pick = { dialog: FolderDialog ->
        open = false
        onAction(dialog)
    }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = strings.folderOptions }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(strings.rename) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = { pick(FolderDialog.Rename(folder)) },
            )
            DropdownMenuItem(
                text = { Text(strings.folderLook) },
                leadingIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                onClick = { pick(FolderDialog.Look(folder)) },
            )
            DropdownMenuItem(
                text = { Text(strings.newFolderInside) },
                leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
                onClick = { pick(FolderDialog.Create(parent = folder.id)) },
            )
            HorizontalDivider()
            if (folderStep(folders, folder.id, up = true) != null) {
                DropdownMenuItem(
                    text = { Text(strings.moveUp) },
                    leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null) },
                    onClick = { pick(FolderDialog.Step(folder, up = true)) },
                )
            }
            if (folderStep(folders, folder.id, up = false) != null) {
                DropdownMenuItem(
                    text = { Text(strings.moveDown) },
                    leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null) },
                    onClick = { pick(FolderDialog.Step(folder, up = false)) },
                )
            }
            DropdownMenuItem(
                text = { Text(strings.moveInto) },
                leadingIcon = { Icon(Icons.Outlined.DriveFolderUpload, contentDescription = null) },
                onClick = { pick(FolderDialog.MoveInto(folder)) },
            )
            if (onManage != null) {
                DropdownMenuItem(
                    text = { Text(strings.manageFolders) },
                    leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                    onClick = {
                        open = false
                        onManage()
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(strings.deleteNamed(folder.name)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
                onClick = { pick(FolderDialog.Delete(folder)) },
            )
        }
    }
}

/** A folder change waiting for a name or a confirmation. */
internal sealed interface FolderDialog {
    data class Create(val parent: FolderId?) : FolderDialog
    data class Rename(val folder: Folder) : FolderDialog
    data class Delete(val folder: Folder) : FolderDialog

    /** Its colour and icon. */
    data class Look(val folder: Folder) : FolderDialog

    /** One place up or down among the folders beside it; applied at once. */
    data class Step(val folder: Folder, val up: Boolean) : FolderDialog

    /** Into another folder, or to the top level. */
    data class MoveInto(val folder: Folder) : FolderDialog
}

/**
 * Shows [dialog], if any, and applies it; moves and looks go through [writes], which reports a failure and offers
 * Undo for a move. [onDeleted] runs after a folder is deleted.
 */
@Composable
internal fun FolderDialogs(notes: NoteRepository, writes: FolderWrites, dialog: FolderDialog?, onDone: () -> Unit, onDeleted: (FolderId) -> Unit = {}) {
    val strings = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val folders by notes.folders.collectAsState(initial = emptyList())
    when (dialog) {
        null -> Unit
        is FolderDialog.Look -> FolderLookSheet(
            // The folder as it is now, so each choice shows as made.
            folder = folders.firstOrNull { it.id == dialog.folder.id } ?: dialog.folder,
            onChange = { color, icon -> writes.look(dialog.folder.id, color, icon) },
            onDismiss = onDone,
        )
        is FolderDialog.MoveInto -> MoveFolderSheet(
            folder = folders.firstOrNull { it.id == dialog.folder.id } ?: dialog.folder,
            folders = folders,
            onPick = { parent ->
                onDone()
                writes.place(dialog.folder.id, FolderPlace(parent, Int.MAX_VALUE))
            },
            onDismiss = onDone,
        )
        is FolderDialog.Step -> LaunchedEffect(dialog) {
            folderStep(notes.folders.first(), dialog.folder.id, dialog.up)?.let { writes.place(dialog.folder.id, it, undo = false) }
            onDone()
        }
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
