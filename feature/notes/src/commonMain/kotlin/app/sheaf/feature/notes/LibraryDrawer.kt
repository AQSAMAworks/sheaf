// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.runtime.CompositionLocalProvider
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassEdge
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.glass
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.onGlass
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.windowGround
import androidx.compose.animation.AnimatedContent
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import app.sheaf.core.model.SidebarItem
import app.sheaf.core.model.SidebarLayout
import app.sheaf.core.model.WeekStart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarMonth
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.FittedLabel
import app.sheaf.core.designsystem.SheafSnackbarHost
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.onlyWithRoom
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.Tag
import app.sheaf.core.sync.SyncControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.motion.elastic

/**
 * Every way into the notes, for a drawer that says what is in them before it is asked: the last seven days, a day at
 * a time; a tile for each smart view showing what it holds (how far the to-dos are, what is pinned, the newest
 * picture); the folders in their colours; the hashtags as chips; and at the foot, where they never scroll away,
 * settings and the trash. With [permanent] it is the always-open drawer: a new-note split button leads, and the foot
 * names its buttons. Otherwise it slides in on a phone or tablet, with one new-note button at the foot by the thumb.
 *
 * [current] is the view the list shows; null while settings are open, which marks Settings instead. A folder's own
 * menu (rename, new folder inside, delete) sits in its list's header; here it is offered to screen readers as actions
 * on the folder. A folder dragged to a new place offers Undo, and a move the store refuses says so, in [snackbar]
 * (or, without one, a snackbar of the drawer's own), from [actionScope]. The folders in [folded] keep the folders
 * inside them out of sight; their arrow, or notes held over them, unfolds them through [onFold]. The week starts on
 * [weekStart], and opens the calendar through [onCalendar], on the day picked in it (in days since 1970) or on none.
 * [sync] adds a quiet mark of how sync goes beside the app's name, once it is on.
 *
 * [sidebar] says which parts show and in what order, and the button beside the app's name changes that in place through
 * [onSidebar]. Once the drawer is no longer [open], a day opened in the week is folded and the editing is over.
 */
@Composable
fun LibraryDrawerContent(
    notes: NoteRepository,
    current: NoteView?,
    onSelect: (NoteView) -> Unit,
    onSettings: () -> Unit,
    onOpen: (NoteId) -> Unit,
    onNewNote: (NewNoteKind) -> Unit,
    modifier: Modifier = Modifier,
    permanent: Boolean = false,
    onTemplate: (NoteTemplateKind) -> Unit = {},
    onManageFolders: (() -> Unit)? = null,
    snackbar: SnackbarHostState? = null,
    actionScope: CoroutineScope? = null,
    folded: Set<FolderId> = emptySet(),
    onFold: (FolderId, Boolean) -> Unit = { _, _ -> },
    weekStart: WeekStart = WeekStart.System,
    onCalendar: (Long?) -> Unit = { onSelect(NoteView.Calendar) },
    sync: SyncControls? = null,
    sidebar: SidebarLayout = SidebarLayout.Default,
    onSidebar: ((SidebarLayout) -> Unit)? = null,
    open: Boolean = true,
    /** The map of the notes, while it is being tried: a line of its own over the rest. */
    onMap: (() -> Unit)? = null,
    mapOpen: Boolean = false,
) {
    val strings = SheafTheme.strings
    // On the map, the map is where someone is, and no part of the list is marked.
    val marked = current.takeUnless { mapOpen }
    val drag = LocalLibraryDrag.current
    val dragging = drag?.payload != null
    val reorder = rememberFolderReorder()
    // Without the list's snackbar (a drawer over the list covers it), the drawer shows its own, over its foot.
    val ownSnackbar = remember { SnackbarHostState() }
    val ownScope = rememberCoroutineScope()
    val writes = rememberFolderWrites(notes, snackbar ?: ownSnackbar, actionScope ?: ownScope)
    val counts by notes.counts.collectAsState(initial = LibraryCounts())
    val library by notes.notes.collectAsState(initial = emptyList())
    val folders by notes.folders.collectAsState(initial = emptyList())
    val tags by notes.tags.collectAsState(initial = emptyList())
    val tree = remember(folders) { folderTree(folders) }
    var dialog by remember { mutableStateOf<FolderDialog?>(null) }
    var allTags by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var day by rememberSaveable { mutableStateOf<Int?>(null) }
    var strip by remember { mutableStateOf<LayoutCoordinates?>(null) }
    LaunchedEffect(open) {
        if (open) return@LaunchedEffect
        editing = false
        day = null
    }

    // The foot stays in reach while the rest scrolls under it, fading where it runs on. On a short screen (a phone on
    // its side, large text) a fixed foot would leave the folders a sliver, so it scrolls with the rest.
    val scroll = rememberScrollState()
    val shown = unfolded(tree, folded)
    SideEffect { reorder.show(shown) }
    val below = scroll.canScrollForward
    BoxWithConstraints(modifier.fillMaxHeight().onTapOutside({ strip }) { day = null }) {
        // Height counted in lines of text: large text shortens a screen as much as a small one does.
        val footFixed = maxHeight / LocalDensity.current.fontScale >= 600.dp
        // Under glass the folders go on beneath the buttons at the foot, which float over them as the dock does.
        val glass = glassChosen && footFixed && !permanent
        val page = rememberGlassScene()
        val foot: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val named = if (permanent) Modifier.weight(1f) else Modifier
                FootButton(if (current == null) Icons.Rounded.Settings else Icons.Outlined.Settings, strings.settings, current == null, named = permanent, modifier = named, onClick = onSettings)
                FootButton(Icons.Outlined.Delete, strings.trash, marked == NoteView.Trash, named = permanent, count = counts.trash, drop = DropKey.Trash, modifier = named) { onSelect(NoteView.Trash) }
                if (!permanent) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        val words = @Composable {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(strings.newNote, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.onlyWithRoom().padding(start = 8.dp).clearAndSetSemantics { })
                        }
                        val shape = Modifier.heightIn(min = 52.dp).semantics { contentDescription = strings.newNote }
                        if (glass) {
                            val scheme = MaterialTheme.colorScheme
                            GlassSurface(CircleShape, scheme.primary, shape, depth = GlassDepth.Button, ink = scheme.onPrimary, colored = true, onClick = { onNewNote(NewNoteKind.Text) }, contentAlignment = Alignment.Center) {
                                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) { words() }
                            }
                        } else {
                            Button(onClick = { onNewNote(NewNoteKind.Text) }, modifier = Modifier.squish().then(shape), contentPadding = PaddingValues(horizontal = 20.dp)) { words() }
                        }
                    }
                }
            }
        }
        val folderPart: @Composable () -> Unit = {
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
            if (tree.isEmpty()) {
                Text(
                    strings.foldersEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Gutter + 4.dp, vertical = 8.dp),
                )
            } else {
                Column(Modifier.padding(horizontal = Gutter).background(SheafTheme.extras.listContainer, MaterialTheme.shapes.largeIncreased).padding(4.dp)) {
                    Column(Modifier.folderReorderList(reorder, folders, scroll)) { shown.forEach { (folder, depth) -> key(folder.id) {
                        val closed = folder.id in parents && folder.id in folded
                        // A folded folder stands for the ones inside it, so the list's place always shows.
                        val within = if (closed) folderAndDescendants(folders, folder.id) else setOf(folder.id)
                        // A long press lifts a folder to reorder it, or to drop it inside another; notes dragged from the
                        // list land in it. Its menu's actions are here for screen readers and keyboards too.
                        FolderItem(
                            folder = folder,
                            depth = depth,
                            selected = marked is NoteView.InFolder && marked.id in within,
                            landing = reorder.into == folder.id,
                            lifted = reorder.held && reorder.carries(folder.id),
                            name = reorder.nameOf(folder, folders),
                            fold = if (folder.id in parents) Fold(closed, if (closed) strings.showInside(folder.name) else strings.hideInside(folder.name)) { onFold(folder.id, !closed) } else null,
                            actions = folderAccessibilityActions(folder, folders, strings, LocalFolderBackup.current) { dialog = it },
                            modifier = Modifier.folderReorderRow(reorder, folder, folders, place, gesture = !dragging),
                        ) { onSelect(NoteView.InFolder(folder.id)) }
                    } } }
                    // Beside the folders and always last: it is where the others' notes are not, so there is nothing to move or to change.
                    NoFolderItem(counts.unfiled, selected = marked == NoteView.Unfiled) { onSelect(NoteView.Unfiled) }
                }
            }
        }
        val tagPart: @Composable () -> Unit = {
            val folds = tags.size > TAGS_FOLDED + 1
            DrawerSection(strings.tags) {
                if (folds) {
                    TextButton(onClick = { allTags = !allTags }) { Text(if (allTags) strings.showFewer else strings.showAll) }
                }
            }
            TagChips(if (folds && !allTags) tags.take(TAGS_FOLDED) else tags, marked, onSelect)
        }
        Column(Modifier.fillMaxHeight()) {
            val rest = Modifier.weight(1f)
            Column((if (glass) rest.glassScene(page).windowGround() else rest.fadingBottom(below && footFixed)).folderReorderViewport(reorder).elastic().verticalScroll(scroll)) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (editing) strings.sidebar else strings.appName,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).padding(start = Gutter + 4.dp, end = 8.dp, top = 16.dp, bottom = 12.dp).semantics { heading() },
                    )
                    if (editing) {
                        TextButton(onClick = { editing = false }) { Text(strings.done) }
                    } else {
                        if (sync != null) SyncMark(sync, onSettings)
                        if (onSidebar != null) IconButton(onClick = { editing = true }) { Icon(Icons.Outlined.DashboardCustomize, contentDescription = strings.editSidebar, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                AnimatedContent(editing, transitionSpec = { fadeIn(tween(200, 60)) togetherWith fadeOut(tween(90)) }, label = "sidebar") { edits ->
                    if (edits) {
                        SidebarEditor(sidebar, onChange = { onSidebar?.invoke(it) }, Modifier.padding(horizontal = Gutter))
                        return@AnimatedContent
                    }
                    Column {
                        if (permanent) NewNoteSplitButton(onNewNote, onTemplate, Modifier.padding(start = Gutter, end = Gutter, bottom = 16.dp))
                        if (onMap != null) MapEntry(mapOpen, onMap, Modifier.padding(horizontal = Gutter).padding(bottom = 8.dp))
                        sidebarParts(sidebar.shown).forEach { part ->
                            when (part.first()) {
                                SidebarItem.Week -> if (library.isNotEmpty()) {
                                    WeekStrip(library, day, { day = it }, onOpen, onCalendar, firstWeekday(weekStart), Modifier.padding(horizontal = Gutter).padding(bottom = 8.dp).onPlaced { strip = it })
                                }
                                SidebarItem.Folders -> folderPart()
                                SidebarItem.Tags -> if (tags.isNotEmpty()) tagPart()
                                else -> LibraryTiles(notes, library, counts, marked, onSelect = onSelect, modifier = Modifier.padding(horizontal = Gutter).padding(bottom = 8.dp), items = part)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(if (glass) FootRoom else 16.dp))
                if (!footFixed) foot()
            }
            if (footFixed && !glass) foot()
        }
        if (glass) CompositionLocalProvider(LocalGlassScene provides page) {
            Box(Modifier.align(Alignment.BottomCenter)) {
                GlassEdge(SheafTheme.extras.ground, bottom = true)
                foot()
            }
        }
        if (snackbar == null) SheafSnackbarHost(ownSnackbar, Modifier.align(Alignment.BottomCenter))
    }

    FolderDialogs(notes, writes, dialog, onDone = { dialog = null }, onDeleted = { id ->
        if (current == NoteView.InFolder(id)) onSelect(NoteView.All)
    })
}

/** The way to the map of the notes. */
@Composable
private fun MapEntry(selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = if (selected) colors.onSecondaryContainer else colors.onSurface
    Row(
        modifier
            .squish()
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(MaterialTheme.shapes.largeIncreased)
            .background(if (selected) colors.secondaryContainer else SheafTheme.extras.listContainer)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .testTag("drawer-map")
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(mapIcon(selected), contentDescription = null, tint = if (selected) ink else colors.primary, modifier = Modifier.size(22.dp))
        Text(SheafTheme.strings.noteMap, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The foot's own height, for what goes on beneath it to end above it. */
private val FootRoom = 92.dp

/** [shown] with the tiles that follow one another taken together, since they share their lines. */
internal fun sidebarParts(shown: List<SidebarItem>): List<List<SidebarItem>> = shown.fold(emptyList()) { parts, item ->
    if (item.isTile && parts.lastOrNull()?.last()?.isTile == true) parts.dropLast(1) + listOf(parts.last() + item) else parts + listOf(listOf(item))
}

/** The hashtags as chips, each with how many notes carry it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagChips(tags: List<Tag>, current: NoteView?, onSelect: (NoteView) -> Unit) {
    val strings = SheafTheme.strings
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { tag ->
            FilterChip(
                selected = current is NoteView.Tagged && current.tag.equals(tag.label, ignoreCase = true),
                onClick = { onSelect(NoteView.Tagged(tag.label)) },
                label = { Text(strings.tag(tag.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = { Text(tag.noteCount.toString(), style = MaterialTheme.typography.labelMedium) },
                shape = CircleShape,
                border = null,
                colors = FilterChipDefaults.filterChipColors(containerColor = SheafTheme.extras.listContainer, labelColor = SheafTheme.extras.tagText),
                modifier = Modifier.squish().widthIn(max = 240.dp),
            )
        }
    }
}

/** A button at the drawer's foot: round, or with its name beside it when [named]. Notes dragged onto the trash land in it. */
@Composable
private fun FootButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    named: Boolean,
    modifier: Modifier = Modifier,
    count: Int = 0,
    drop: DropKey? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val extras = SheafTheme.extras
    val over = drop != null && isDropHovered(drop)
    val grow by animateFloatAsState(if (over) 1.12f else 1f, label = "drop grow")
    val fill = if (over) extras.dropTarget else if (selected) colors.secondaryContainer else extras.listContainer
    val ink = if (over) extras.onDropTarget else if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Row(
        modifier
            .squish()
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .then(if (drop != null) Modifier.noteDropTarget(drop) else Modifier)
            .heightIn(min = 52.dp)
            .then(if (named) Modifier else Modifier.widthIn(min = 52.dp))
            .then(if (onGlass) Modifier.glass(CircleShape, fill, GlassDepth.Button, ink = ink) else Modifier.clip(CircleShape).background(fill))
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) { if (!named) contentDescription = label }
            .padding(horizontal = if (named) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = ink)
        if (named) FittedLabel(label, MaterialTheme.typography.labelLarge, ink, Modifier.weight(1f, fill = false).padding(start = 6.dp))
        if (count > 0) Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = ink, modifier = Modifier.padding(start = 6.dp))
    }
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
private fun NewNoteSplitButton(onNewNote: (NewNoteKind) -> Unit, onTemplate: (NoteTemplateKind) -> Unit, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "split arrow")
    Box(modifier) {
        SplitButtonLayout(
            leadingButton = {
                SplitButtonDefaults.LeadingButton(
                    onClick = { onNewNote(NewNoteKind.Text) },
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
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            SheafMenuItem(
                text = { Text(strings.newChecklist) },
                leadingIcon = { Icon(Icons.Rounded.Checklist, contentDescription = null) },
                onClick = {
                    open = false
                    onNewNote(NewNoteKind.Checklist)
                },
            )
            SheafMenuItem(
                text = { Text(strings.drawing) },
                leadingIcon = { Icon(Icons.Rounded.Draw, contentDescription = null) },
                onClick = {
                    open = false
                    onNewNote(NewNoteKind.Drawing)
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
                SheafMenuItem(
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
private const val TAGS_FOLDED = 8

/**
 * A medium window's navigation rail, the Material 3 Expressive wide rail in its collapsed form: new note, new
 * checklist and templates at the top, then Notes (all of them), Pinned, To-dos, Calendar, Folders & tags (which opens the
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
    onNewNote: (NewNoteKind) -> Unit,
    onTemplates: () -> Unit,
    modifier: Modifier = Modifier,
    currentFolder: Folder? = null,
    onMap: (() -> Unit)? = null,
    mapOpen: Boolean = false,
) {
    val strings = SheafTheme.strings
    // Material's rail cuts off what doesn't fit; in a short window, or with large text, this one scrolls.
    BoxWithConstraints(modifier) {
        val tall = maxOf(maxHeight, (RailContentHeight + if (onMap != null) RailItemHeight else 0.dp) * LocalDensity.current.fontScale.coerceAtLeast(1f))
        Box(Modifier.verticalScroll(rememberScrollState())) {
            WideNavigationRail(
                modifier = Modifier.height(tall),
                colors = WideNavigationRailDefaults.colors(containerColor = onWindowGround),
                header = {
                    // The rail places its header at its start edge and measures it unbounded, so the column takes the collapsed
                    // rail's own width to centre its buttons over the items below.
                    Column(
                        Modifier.width(CollapsedRailWidth).padding(bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FloatingActionButton(onClick = { onNewNote(NewNoteKind.Text) }, elevation = FloatingActionButtonDefaults.loweredElevation()) {
                            Icon(Icons.Rounded.Edit, contentDescription = strings.newNote)
                        }
                        // Stacked, not side by side: the collapsed rail's header is only as wide as its FAB.
                        FilledTonalIconButton(onClick = { onNewNote(NewNoteKind.Checklist) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.Checklist, contentDescription = strings.newChecklist, modifier = Modifier.size(20.dp))
                        }
                        FilledTonalIconButton(onClick = onTemplates, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Outlined.PostAdd, contentDescription = strings.fromTemplate, modifier = Modifier.size(20.dp))
                        }
                    }
                },
            ) {
                val list = !settingsOpen && !mapOpen
                val folders = current is NoteView.InFolder || current is NoteView.Tagged || current == NoteView.Unfiled
                RailItem(Icons.AutoMirrored.Outlined.Notes, Icons.AutoMirrored.Rounded.Notes, strings.railNotes, list && current == NoteView.All) { onSelect(NoteView.All) }
                RailItem(Icons.Outlined.PushPin, Icons.Rounded.PushPin, strings.pinnedSection, list && current == NoteView.Pinned, drop = DropKey.Pinned) {
                    onSelect(NoteView.Pinned)
                }
                RailItem(Icons.Outlined.Checklist, Icons.Rounded.Checklist, strings.todos, list && current == NoteView.Todos) { onSelect(NoteView.Todos) }
                RailItem(Icons.Outlined.CalendarMonth, Icons.Rounded.CalendarMonth, strings.calendar, list && current == NoteView.Calendar) { onSelect(NoteView.Calendar) }
                if (onMap != null) RailItem(mapIcon(), mapIcon(selected = true), strings.noteMap, mapOpen && !settingsOpen, onClick = onMap)
                // In a folder, the item takes that folder's icon and colour, so the rail says where the list is.
                val shown = currentFolder?.takeIf { current == NoteView.InFolder(it.id) }
                RailItem(
                    if (current == NoteView.Unfiled) viewIcon(current, null, selected = false) else folderIcon(shown, selected = false),
                    if (current == NoteView.Unfiled) viewIcon(current, null, selected = true) else folderIcon(shown, selected = true),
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
    }
}

/** What the rail's buttons and items take at the default text size, with a little to spare. */
private val RailContentHeight = 740.dp
private val RailItemHeight = 68.dp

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

/** A folder's arrow over the folders inside it: whether they are [closed] away, and what a tap does. */
private class Fold(val closed: Boolean, val label: String, val toggle: () -> Unit)

/**
 * A folder in the drawer's tree: its icon on a tile of its own colour, its name, and how many notes it holds. A
 * folder inside another starts further in; its highlight and count keep the full width, so they line up.
 */
@Composable
private fun FolderItem(
    folder: Folder,
    depth: Int,
    selected: Boolean,
    landing: Boolean,
    lifted: Boolean,
    name: String,
    fold: Fold?,
    actions: List<CustomAccessibilityAction>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tones = folderTones(folder)
    DrawerRow(
        name = name,
        count = folder.noteCount,
        drop = DropKey.Folder(folder.id),
        selected = selected,
        landing = landing,
        lifted = lifted,
        depth = depth,
        tile = tones?.container,
        fold = fold,
        actions = actions,
        modifier = modifier,
        onClick = onClick,
    ) { _, size -> FolderGlyph(folder, selected = selected, size = size) }
}

/** The notes in no folder, as one more place among the folders: opened like them, counted, and dropped into. */
@Composable
private fun NoFolderItem(count: Int, selected: Boolean, onClick: () -> Unit) = DrawerRow(
    name = SheafTheme.strings.noFolder,
    count = count,
    drop = DropKey.Unfiled,
    selected = selected,
    modifier = Modifier.testTag("drawer-no-folder"),
    onClick = onClick,
) { ink, size -> Icon(viewIcon(NoteView.Unfiled, null, selected), contentDescription = null, tint = ink, modifier = Modifier.size(size)) }

/** What the folders and the place of the notes in none have in common; [glyph] is given its ink and its size. */
@Composable
private fun DrawerRow(
    name: String,
    count: Int,
    drop: DropKey,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    landing: Boolean = false,
    lifted: Boolean = false,
    depth: Int = 0,
    tile: Color? = null,
    fold: Fold? = null,
    actions: List<CustomAccessibilityAction> = emptyList(),
    glyph: @Composable (Color, Dp) -> Unit,
) {
    // Notes dragged over the row, or a folder about to land inside it, light it up in the drop colour and grow it a
    // little, so the target is plain under a finger.
    val over = landing || isDropHovered(drop)
    val grow by animateFloatAsState(if (over) 1.04f else 1f, label = "drop grow")
    val extras = SheafTheme.extras
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (over) extras.dropTarget else if (selected || lifted) colors.secondaryContainer else extras.listContainer, label = "folder row")
    val ink = if (over) extras.onDropTarget else if (selected || lifted) colors.onSecondaryContainer else colors.onSurface
    Row(
        modifier
            .fillMaxWidth()
            .noteDropTarget(drop, onHover = { if (fold?.closed == true) fold.toggle() })
            .squish()
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .clip(MaterialTheme.shapes.large)
            .background(fill)
            .then(if (over) Modifier.border(2.dp, colors.primary, MaterialTheme.shapes.large) else Modifier)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) { customActions = actions }
            .heightIn(min = 52.dp)
            .padding(start = 8.dp + (depth * 20).dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(if (depth == 0) 36.dp else 30.dp).clip(MaterialTheme.shapes.medium).background(tile ?: colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) { glyph(colors.onSurfaceVariant, if (depth == 0) 20.dp else 17.dp) }
        // A long name or a large font takes a second line rather than losing its end.
        Text(name, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = if (lifted) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 4.dp))
        if (fold != null) {
            val turn by animateFloatAsState(if (fold.closed) 0f else 180f, label = "folder arrow")
            IconButton(onClick = fold.toggle) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = fold.label, tint = ink, modifier = Modifier.graphicsLayer { rotationZ = turn })
            }
        }
        Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = if (over || selected || lifted) ink else colors.onSurfaceVariant)
    }
}

@Composable
private fun DrawerSection(title: String, action: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = Gutter + 4.dp, end = 8.dp, top = 12.dp).height(48.dp),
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
    MenuBox({ open = it }) {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = strings.folderOptions }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            SheafMenuItem(
                text = { Text(strings.rename) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = { pick(FolderDialog.Rename(folder)) },
            )
            SheafMenuItem(
                text = { Text(strings.folderLook) },
                leadingIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                onClick = { pick(FolderDialog.Look(folder)) },
            )
            SheafMenuItem(
                text = { Text(strings.newFolderInside) },
                leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
                onClick = { pick(FolderDialog.Create(parent = folder.id)) },
            )
            HorizontalDivider()
            if (folderStep(folders, folder.id, up = true) != null) {
                SheafMenuItem(
                    text = { Text(strings.moveUp) },
                    leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null) },
                    onClick = { pick(FolderDialog.Step(folder, up = true)) },
                )
            }
            if (folderStep(folders, folder.id, up = false) != null) {
                SheafMenuItem(
                    text = { Text(strings.moveDown) },
                    leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null) },
                    onClick = { pick(FolderDialog.Step(folder, up = false)) },
                )
            }
            SheafMenuItem(
                text = { Text(strings.moveInto) },
                leadingIcon = { Icon(Icons.Outlined.DriveFolderUpload, contentDescription = null) },
                onClick = { pick(FolderDialog.MoveInto(folder)) },
            )
            LocalFolderBackup.current?.let { backUp ->
                SheafMenuItem(
                    text = { Text(strings.backUpFolderEllipsis) },
                    leadingIcon = { Icon(Icons.Outlined.Inventory2, contentDescription = null) },
                    onClick = {
                        open = false
                        backUp(folder.id)
                    },
                )
            }
            if (onManage != null) {
                SheafMenuItem(
                    text = { Text(strings.manageFolders) },
                    leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                    onClick = {
                        open = false
                        onManage()
                    },
                )
            }
            HorizontalDivider()
            SheafMenuItem(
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
    val folders by notes.folders.collectAsState(initial = remember { notes.lastFolders })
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
        is FolderDialog.Create -> FolderFormSheet(
            title = if (dialog.parent == null) strings.newFolder else strings.newFolderInside,
            confirmLabel = strings.create,
            draft = remember(dialog) { FolderDraft(color = nextFolderColor(folders)) },
            onConfirm = { draft ->
                onDone()
                scope.launch { notes.createFolder(draft, dialog.parent) }
            },
            onDismiss = onDone,
        )
        is FolderDialog.Rename -> FolderFormSheet(
            title = strings.renameFolder,
            confirmLabel = strings.done,
            draft = remember(dialog) { FolderDraft(dialog.folder.name, dialog.folder.color, dialog.folder.icon) },
            onConfirm = { draft ->
                onDone()
                val was = dialog.folder
                scope.launch { if (draft.name != was.name) notes.renameFolder(was.id, draft.name) }
                if (draft.color != was.color || draft.icon != was.icon) writes.look(was.id, draft.color, draft.icon)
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
