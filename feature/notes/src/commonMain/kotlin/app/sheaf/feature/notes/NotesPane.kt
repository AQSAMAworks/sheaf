// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.DateGroup
import app.sheaf.core.designsystem.Elapsed
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.SearchHit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * The list of notes in one [view], with everything done to notes from a list.
 *
 * At the top, a search bar that opens in place over the pane (with filter chips for its scope); under it the
 * view's name and count, chips for the other smart views and the most used tags, then the pinned notes and the
 * rest under date headings, as a list or a gallery. A swipe pins or trashes a note (with Undo), a long press
 * starts picking notes for a bulk action, and in the trash every note counts down to its deletion.
 *
 * [onMenu] shows the menu button that opens the drawer. [showFab] shows the new-note buttons (the drawer has
 * them when it is always open). [onTrashed] runs after notes go to the trash, so an editor showing one can close.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesPane(
    notes: NoteRepository,
    view: NoteView,
    settings: AppSettings,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    state: NotesPaneState,
    snackbar: SnackbarHostState,
    openNote: NoteId?,
    onOpen: (NoteId) -> Unit,
    onNewNote: (checklist: Boolean) -> Unit,
    onViewChange: (NoteView) -> Unit,
    modifier: Modifier = Modifier,
    onMenu: (() -> Unit)? = null,
    showFab: Boolean = true,
    onTrashed: (Set<NoteId>) -> Unit = {},
) {
    val strings = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val list by remember(view, settings.sort) { notes.view(view, settings.sort) }.collectAsState(initial = null)
    val folders by notes.folders.collectAsState(initial = emptyList())
    val folderMap = remember(folders) { folders.associateBy { it.id } }
    val now by rememberNow()
    val zone = remember { TimeZone.currentSystemDefault() }
    val trash = view == NoteView.Trash
    val gallery = settings.defaultView == LibraryLayout.Gallery && !trash
    val current = list.orEmpty()
    val sections = remember(current, view, settings.sort, settings.groupByDate, now / DAY_MS) {
        noteSections(current, view, settings.sort, settings.groupByDate, now, zone)
    }
    val ordered = remember(sections) { sections.flatMap { it.notes } }

    var folderDialog by remember { mutableStateOf<FolderDialog?>(null) }
    var moving by remember { mutableStateOf<Set<NoteId>?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val actions = remember(notes, snackbar, strings, scope) { NoteActions(notes, snackbar, strings, scope) }

    // Notes that leave the list leave the selection too; nothing is dropped before the list has loaded.
    LaunchedEffect(list) {
        val ids = list?.mapTo(HashSet()) { it.id } ?: return@LaunchedEffect
        if (state.selection.any { it !in ids }) state.select(state.selection.filter { it in ids })
    }

    fun trashNotes(ids: Set<NoteId>) {
        onTrashed(ids)
        actions.trash(ids)
        state.clearSelection()
    }

    fun deleteForever(ids: Set<NoteId>) {
        if (settings.confirmDelete) confirm = Confirm.DeleteForever(ids) else actions.deleteForever(ids)
        state.clearSelection()
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
        topBar = {
            if (state.selecting) {
                SelectionBar(
                    count = state.selection.size,
                    trash = trash,
                    allPinned = state.selection.all { id -> current.firstOrNull { it.id == id }?.pinned == true },
                    onClear = state::clearSelection,
                    onSelectAll = { state.select(ordered.map { it.id }) },
                    onPin = { pin ->
                        val ids = state.selection
                        scope.launch { ids.forEach { notes.setPinned(it, pin) } }
                        state.clearSelection()
                    },
                    onMove = { moving = state.selection },
                    onTrash = { trashNotes(state.selection) },
                    onDuplicate = {
                        val ids = state.selection
                        scope.launch { ids.forEach { notes.duplicate(it) } }
                        state.clearSelection()
                    },
                    onRestore = {
                        actions.restore(state.selection)
                        state.clearSelection()
                    },
                    onDeleteForever = { deleteForever(state.selection) },
                )
            } else {
                PaneSearchBar(
                    notes = notes,
                    view = view,
                    viewNotes = current,
                    viewTitle = viewTitle(view, folderMap, strings),
                    state = state,
                    settings = settings,
                    onSettingsChange = onSettingsChange,
                    onMenu = onMenu,
                    trash = trash,
                    now = now,
                    onOpen = onOpen,
                )
            }
        },
        floatingActionButton = {
            val listScrolledBack by remember {
                derivedStateOf {
                    val s = if (gallery) state.gridState.canScrollBackward to state.gridState.lastScrolledBackward
                    else state.listState.canScrollBackward to state.listState.lastScrolledBackward
                    !s.first || s.second
                }
            }
            AnimatedVisibility(
                visible = showFab && !trash && !state.selecting && !state.searching,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                NewNoteButtons(expanded = listScrolledBack, onNewNote = onNewNote)
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val focusManager = LocalFocusManager.current
        val keys = Modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || state.searching || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
                return@onPreviewKeyEvent false
            }
            val at = ordered.indexOfFirst { it.id == openNote }
            when (event.key) {
                Key.DirectionDown, Key.J -> ordered.getOrNull(at + 1)?.let { onOpen(it.id); true } ?: false
                Key.DirectionUp, Key.K -> ordered.getOrNull((if (at < 0) ordered.size else at) - 1)?.let { onOpen(it.id); true } ?: false
                Key.Delete -> if (openNote != null && !trash && at >= 0) {
                    trashNotes(setOf(openNote))
                    true
                } else {
                    false
                }
                else -> false
            }
        }
        Box(Modifier.fillMaxSize().padding(padding).then(keys)) {
            val header: @Composable () -> Unit = {
                PaneHeader(
                    title = viewTitle(view, folderMap, strings),
                    count = list?.size,
                    folder = (view as? NoteView.InFolder)?.let { folderMap[it.id] },
                    trash = trash,
                    canEmpty = current.isNotEmpty(),
                    onFolderAction = { folderDialog = it },
                    onEmptyTrash = { if (settings.confirmDelete) confirm = Confirm.EmptyTrash else actions.emptyTrash() },
                )
            }
            val chips: (@Composable () -> Unit)? = viewChips(notes, view, folders, onViewChange)
            val rowFor: @Composable (NoteSummary, Int, Int, Modifier) -> Unit = { note, index, count, mod ->
                val time = if (trash) {
                    trashCountdown(note, settings.trashDays, now, strings)
                } else {
                    noteTime(note, settings.sort == NoteSort.Created, now, zone, strings)
                }
                val click = { if (state.selecting) state.toggle(note.id) else onOpen(note.id) }
                if (gallery) {
                    GalleryCard(
                        note = note,
                        notes = notes,
                        time = time,
                        folderName = folderLabel(note, folderMap, (view as? NoteView.InFolder)?.id),
                        selecting = state.selecting,
                        selected = note.id in state.selection,
                        active = note.id == openNote && !state.selecting,
                        onClick = click,
                        onLongClick = { state.toggle(note.id) },
                        modifier = mod,
                    )
                } else if (trash) {
                    TrashRow(
                        note = note,
                        index = index,
                        count = count,
                        countdown = time,
                        selecting = state.selecting,
                        selected = note.id in state.selection,
                        onToggle = { state.toggle(note.id) },
                        onRestore = { actions.restore(setOf(note.id)) },
                        onDeleteForever = { deleteForever(setOf(note.id)) },
                        modifier = mod,
                    )
                } else {
                    SwipeableNoteRow(
                        note = note,
                        notes = notes,
                        index = index,
                        count = count,
                        time = time,
                        folderName = folderLabel(note, folderMap, (view as? NoteView.InFolder)?.id),
                        settings = settings,
                        selecting = state.selecting,
                        selected = note.id in state.selection,
                        active = note.id == openNote,
                        onClick = click,
                        onLongClick = { state.toggle(note.id) },
                        onPin = { scope.launch { notes.setPinned(note.id, !note.pinned) } },
                        onTrash = { trashNotes(setOf(note.id)) },
                        modifier = mod,
                    )
                }
            }
            val empty = list != null && current.isEmpty()
            if (gallery) {
                // Two columns from a 320dp phone up to the 360dp list pane beside the editor.
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(136.dp),
                    state = state.gridState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 112.dp),
                    verticalItemSpacing = 12.dp,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    fullLine("header") { header() }
                    if (chips != null) fullLine("chips") { chips() }
                    if (empty) fullLine("empty") { EmptyList(view, strings) }
                    sections.forEach { section ->
                        section.title?.let { title -> fullLine("title:${section.key}") { SectionHeader(sectionTitle(title, strings), inset = 12.dp) } }
                        items(section.notes, key = { it.id.value }) { note -> rowFor(note, 0, 1, Modifier) }
                    }
                }
            } else {
                LazyColumn(
                    state = state.listState,
                    contentPadding = PaddingValues(bottom = 112.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "header", contentType = "header") { header() }
                    if (chips != null) item(key = "chips", contentType = "chips") { chips() }
                    if (trash && !empty) item(key = "retention") { RetentionNote(settings.trashDays, strings) }
                    if (empty) item(key = "empty") { EmptyList(view, strings) }
                    sections.forEach { section ->
                        section.title?.let { title ->
                            item(key = "title:${section.key}", contentType = "section") { SectionHeader(sectionTitle(title, strings)) }
                        }
                        noteItems(section.notes) { note, index, count ->
                            rowFor(
                                note,
                                index,
                                count,
                                Modifier
                                    .animateItem()
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = if (index < count - 1) SegmentGap else 0.dp),
                            )
                        }
                    }
                }
            }
            if (state.searching) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
            clearFocusOnSelect(state, focusManager)
        }
    }

    FolderDialogs(notes, folderDialog, onDone = { folderDialog = null }, onDeleted = { onViewChange(NoteView.All) })

    moving?.let { ids ->
        val shared = ids.map { id -> current.firstOrNull { it.id == id }?.folder }.distinct().singleOrNull()
        FolderPickerSheet(
            notes = notes,
            current = shared,
            onPick = { folder ->
                moving = null
                state.clearSelection()
                scope.launch {
                    ids.forEach { notes.moveNote(it, folder) }
                    val name = if (folder == null) strings.noFolder else folderMap[folder]?.name ?: strings.folder
                    snackbar.showSnackbar(strings.movedToFolder(name), duration = SnackbarDuration.Short)
                }
            },
            onDismiss = { moving = null },
        )
    }

    when (val asking = confirm) {
        null -> Unit
        Confirm.EmptyTrash -> ConfirmDialog(
            title = strings.emptyTrashTitle,
            text = strings.emptyTrashBody,
            confirmLabel = strings.emptyTrash,
            onConfirm = {
                confirm = null
                actions.emptyTrash()
            },
            onDismiss = { confirm = null },
        )
        is Confirm.DeleteForever -> ConfirmDialog(
            title = strings.deleteForeverQuestion(asking.ids.size),
            text = strings.deleteNoteBody,
            confirmLabel = strings.deleteForever,
            onConfirm = {
                confirm = null
                actions.deleteForever(asking.ids)
            },
            onDismiss = { confirm = null },
        )
    }
}

@Composable
private fun clearFocusOnSelect(state: NotesPaneState, focusManager: FocusManager) {
    LaunchedEffect(state.selecting) { if (state.selecting) focusManager.clearFocus() }
}

private fun LazyStaggeredGridScope.fullLine(key: String, content: @Composable () -> Unit) {
    item(key = key, span = StaggeredGridItemSpan.FullLine) { content() }
}

private fun LazyListScope.noteItems(notes: List<NoteSummary>, row: @Composable LazyItemScope.(NoteSummary, Int, Int) -> Unit) {
    itemsIndexed(notes, key = { _, note -> note.id.value }, contentType = { _, _ -> "note" }) { index, note ->
        row(note, index, notes.size)
    }
}

/** Library-wide writes started from the pane, each with its snackbar. */
private class NoteActions(
    private val notes: NoteRepository,
    private val snackbar: SnackbarHostState,
    private val strings: SheafStrings,
    private val scope: CoroutineScope,
) {
    fun trash(ids: Set<NoteId>) = scope.launch {
        ids.forEach { notes.trash(it) }
        val result = snackbar.showSnackbar(strings.movedToTrash(ids.size), actionLabel = strings.undoAction, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) ids.forEach { notes.restore(it) }
    }

    fun restore(ids: Set<NoteId>) = scope.launch {
        ids.forEach { notes.restore(it) }
        val result = snackbar.showSnackbar(strings.restoredCount(ids.size), actionLabel = strings.undoAction, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) ids.forEach { notes.trash(it) }
    }

    fun deleteForever(ids: Set<NoteId>) = scope.launch { ids.forEach { notes.deleteForever(it) } }

    fun emptyTrash() = scope.launch { notes.emptyTrash() }
}

private sealed interface Confirm {
    data object EmptyTrash : Confirm

    data class DeleteForever(val ids: Set<NoteId>) : Confirm
}

/** A section heading of the list. */
internal sealed interface SectionTitle {
    data object Pinned : SectionTitle

    data object Notes : SectionTitle

    data class Date(val group: DateGroup) : SectionTitle
}

internal data class NoteSection(val key: String, val title: SectionTitle?, val notes: List<NoteSummary>)

/**
 * The list's sections: pinned notes first (except in the pinned view and the trash), then the rest under date
 * headings when [groupByDate] is on and the list is in date order, else as one run.
 */
internal fun noteSections(
    list: List<NoteSummary>,
    view: NoteView,
    sort: NoteSort,
    groupByDate: Boolean,
    now: Long,
    zone: TimeZone,
): List<NoteSection> {
    val liftPins = view != NoteView.Pinned && view != NoteView.Trash
    val (pinned, rest) = if (liftPins) list.partition { it.pinned } else emptyList<NoteSummary>() to list
    val out = ArrayList<NoteSection>()
    if (pinned.isNotEmpty()) out += NoteSection("pinned", SectionTitle.Pinned, pinned)
    if (rest.isEmpty()) return out
    if (groupByDate && sort != NoteSort.Title) {
        val time: (NoteSummary) -> Long = when {
            view == NoteView.Trash -> { note -> note.trashedAt ?: note.updatedAt }
            sort == NoteSort.Created -> NoteSummary::createdAt
            else -> NoteSummary::updatedAt
        }
        groupByDate(rest, now, zone, time).forEach { (group, notes) -> out += NoteSection("date:$group", SectionTitle.Date(group), notes) }
    } else {
        out += NoteSection("rest", if (pinned.isNotEmpty()) SectionTitle.Notes else null, rest)
    }
    return out
}

/** Whole days left before a trashed note goes for good, or null when the trash keeps notes until it is emptied. */
internal fun daysLeft(trashedAt: Long?, trashDays: Int, now: Long): Int? {
    if (trashDays <= 0 || trashedAt == null) return null
    val gone = trashedAt + trashDays * DAY_MS
    return ((gone - now).coerceAtLeast(0) / DAY_MS).toInt()
}

private fun trashCountdown(note: NoteSummary, trashDays: Int, now: Long, strings: SheafStrings): String =
    daysLeft(note.trashedAt, trashDays, now)?.let(strings::deletesIn) ?: strings.keptUntilDeleted

private fun sectionTitle(title: SectionTitle, strings: SheafStrings): String = when (title) {
    SectionTitle.Pinned -> strings.pinnedSection
    SectionTitle.Notes -> strings.notesSection
    is SectionTitle.Date -> strings.dateGroup(title.group)
}

/** The name a view goes by. */
fun viewTitle(view: NoteView, folders: Map<FolderId, Folder>, strings: SheafStrings): String = when (view) {
    NoteView.All -> strings.allNotes
    NoteView.Pinned -> strings.pinnedSection
    NoteView.Todos -> strings.todos
    NoteView.Unfiled -> strings.notInFolder
    NoteView.Trash -> strings.recentlyDeleted
    is NoteView.InFolder -> folders[view.id]?.name ?: strings.folder
    is NoteView.Tagged -> strings.tag(view.tag)
}

/** The view's name and count, with its own action: a folder's menu, or emptying the trash. */
@Composable
private fun PaneHeader(
    title: String,
    count: Int?,
    folder: Folder?,
    trash: Boolean,
    canEmpty: Boolean,
    onFolderAction: (FolderDialog) -> Unit,
    onEmptyTrash: () -> Unit,
) {
    val strings = SheafTheme.strings
    Row(
        Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (count != null) {
                Text(strings.noteCount(count), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (folder != null) FolderMenuButton(folder, onFolderAction)
        if (trash) TextButton(onClick = onEmptyTrash, enabled = canEmpty) { Text(strings.emptyTrash) }
    }
}

/** Chips under the title: the smart views and the most used tags, or a folder's own folders. */
@Composable
private fun viewChips(notes: NoteRepository, view: NoteView, folders: List<Folder>, onViewChange: (NoteView) -> Unit): (@Composable () -> Unit)? {
    val strings = SheafTheme.strings
    val tags by notes.tags.collectAsState(initial = emptyList())
    val smart = view == NoteView.All || view == NoteView.Pinned || view == NoteView.Todos || view is NoteView.Tagged
    if (view is NoteView.InFolder) {
        val children = folders.filter { it.parent == view.id }
        if (children.isEmpty()) return null
        return {
            ChipRow {
                items(children, key = { it.id.value }) { child ->
                    FilterChip(
                        selected = false,
                        onClick = { onViewChange(NoteView.InFolder(child.id)) },
                        label = { Text(child.name, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                }
            }
        }
    }
    if (!smart) return null
    data class Chip(val key: String, val view: NoteView, val label: String, val icon: ImageVector)
    val options = buildList {
        add(Chip("all", NoteView.All, strings.allNotes, Icons.AutoMirrored.Outlined.Notes))
        add(Chip("pinned", NoteView.Pinned, strings.pinnedSection, Icons.Outlined.PushPin))
        add(Chip("todos", NoteView.Todos, strings.todos, Icons.Outlined.Checklist))
        tags.take(6).forEach { add(Chip("tag:${it.label}", NoteView.Tagged(it.label), it.label, Icons.Outlined.Tag)) }
    }
    return {
        ChipRow {
            items(options, key = { it.key }) { chip ->
                val on = chip.view == view || (chip.view is NoteView.Tagged && view is NoteView.Tagged && chip.view.tag.equals(view.tag, ignoreCase = true))
                FilterChip(
                    selected = on,
                    onClick = { onViewChange(if (on && chip.view != NoteView.All) NoteView.All else chip.view) },
                    label = { Text(chip.label, maxLines = 1) },
                    leadingIcon = {
                        Icon(if (on) Icons.Rounded.Check else chip.icon, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
                    },
                )
            }
        }
    }
}

@Composable
private fun ChipRow(content: LazyListScope.() -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** The trash's own line: how long notes stay. */
@Composable
private fun RetentionNote(days: Int, strings: SheafStrings) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(strings.trashRetention(days), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What an empty view says. */
@Composable
private fun EmptyList(view: NoteView, strings: SheafStrings) {
    when (view) {
        NoteView.All -> EmptyState(Icons.AutoMirrored.Outlined.Notes, strings.emptyAllTitle, strings.emptyAllBody)
        NoteView.Pinned -> EmptyState(Icons.Outlined.PushPin, strings.noNotesHere, strings.emptyPinned)
        NoteView.Todos -> EmptyState(Icons.Outlined.Checklist, strings.noTodosLeft, null)
        NoteView.Trash -> EmptyState(Icons.Outlined.Delete, strings.trashEmpty, null)
        is NoteView.InFolder -> EmptyState(Icons.Outlined.Folder, strings.noNotesHere, strings.folderEmpty)
        is NoteView.Tagged -> EmptyState(Icons.Outlined.Tag, strings.noNotesWithTag, null)
        NoteView.Unfiled -> EmptyState(Icons.AutoMirrored.Outlined.Notes, strings.noNotesHere, null)
    }
}

/** A big quiet icon with a line or two under it, where a list would be. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String?, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body != null) {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** A note row that a swipe pins (towards the end) or trashes (towards the start). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableNoteRow(
    note: NoteSummary,
    notes: NoteRepository,
    index: Int,
    count: Int,
    time: String,
    folderName: String?,
    settings: AppSettings,
    selecting: Boolean,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPin: () -> Unit,
    onTrash: () -> Unit,
    modifier: Modifier,
) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val swipe = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    val shape = segmentCorners(index, count)
    SwipeToDismissBox(
        state = swipe,
        modifier = modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(if (note.pinned) strings.unpin else strings.pin) { onPin(); true },
                CustomAccessibilityAction(strings.moveToTrash) { onTrash(); true },
            )
        },
        enableDismissFromStartToEnd = !selecting,
        enableDismissFromEndToStart = !selecting,
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onPin()
                    scope.launch { swipe.reset() }
                }
                SwipeToDismissBoxValue.EndToStart -> onTrash()
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
        backgroundContent = {
            val direction = swipe.dismissDirection
            val colors = MaterialTheme.colorScheme
            val (container, content) = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> colors.secondaryContainer to colors.onSecondaryContainer
                SwipeToDismissBoxValue.EndToStart -> colors.errorContainer to colors.onErrorContainer
                SwipeToDismissBoxValue.Settled -> Color.Transparent to Color.Transparent
            }
            Row(
                Modifier.fillMaxSize().clip(shape).background(container).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (direction == SwipeToDismissBoxValue.EndToStart) Arrangement.End else Arrangement.Start,
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Icon(if (note.pinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin, contentDescription = null, tint = content)
                    Text(if (note.pinned) strings.unpin else strings.pin, color = content, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 12.dp))
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Text(strings.moveToTrash, color = content, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 12.dp))
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = content)
                }
            }
        },
    ) {
        NoteRow(
            note = note,
            notes = notes,
            index = index,
            count = count,
            time = time,
            folderName = folderName,
            showPreview = settings.showPreviews,
            selecting = selecting,
            selected = selected,
            active = active && !selecting,
            onClick = onClick,
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
        )
    }
}

/** A note in the trash: its countdown, a Restore button, and a menu with Delete forever. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrashRow(
    note: NoteSummary,
    index: Int,
    count: Int,
    countdown: String,
    selecting: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier,
) {
    val strings = SheafTheme.strings
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        SegmentedListItem(
            selected = selected,
            onClick = { if (selecting) onToggle() else menu = true },
            onLongClick = onToggle,
            onLongClickLabel = strings.noteActions,
            shapes = segmentShapes(index, count),
            colors = rowColors(),
            leadingContent = if (selecting) {
                { SelectionMark(selected) }
            } else {
                null
            },
            supportingContent = {
                Text(countdown, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            },
            trailingContent = if (!selecting) {
                {
                    IconButton(onClick = onRestore) { Icon(Icons.Outlined.RestoreFromTrash, contentDescription = strings.restore) }
                }
            } else {
                null
            },
        ) {
            Text(note.title.ifBlank { strings.untitled }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(strings.restore) },
                leadingIcon = { Icon(Icons.Outlined.RestoreFromTrash, contentDescription = null) },
                onClick = {
                    menu = false
                    onRestore()
                },
            )
            DropdownMenuItem(
                text = { Text(strings.deleteForever) },
                leadingIcon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null) },
                onClick = {
                    menu = false
                    onDeleteForever()
                },
            )
        }
    }
}

@Composable
private fun SelectionMark(selected: Boolean) {
    Icon(
        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The bar that replaces search while notes are picked: how many, and what to do with them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(
    count: Int,
    trash: Boolean,
    allPinned: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onPin: (Boolean) -> Unit,
    onMove: () -> Unit,
    onTrash: () -> Unit,
    onDuplicate: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val strings = SheafTheme.strings
    var more by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text(strings.selectedCount(count), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, contentDescription = strings.clearSelection) } },
        actions = {
            if (trash) {
                IconButton(onClick = onRestore) { Icon(Icons.Outlined.RestoreFromTrash, contentDescription = strings.restore) }
                IconButton(onClick = onDeleteForever) { Icon(Icons.Outlined.DeleteForever, contentDescription = strings.deleteForever) }
            } else {
                IconButton(onClick = { onPin(!allPinned) }) {
                    Icon(if (allPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, contentDescription = if (allPinned) strings.unpin else strings.pin)
                }
                IconButton(onClick = onMove) { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = strings.moveToFolder) }
                IconButton(onClick = onTrash) { Icon(Icons.Outlined.Delete, contentDescription = strings.moveToTrash) }
            }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions) }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    DropdownMenuItem(
                        text = { Text(strings.selectAll) },
                        leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
                        onClick = {
                            more = false
                            onSelectAll()
                        },
                    )
                    if (!trash) {
                        DropdownMenuItem(
                            text = { Text(strings.duplicateNotes) },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                            onClick = {
                                more = false
                                onDuplicate()
                            },
                        )
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

/** New note, with New checklist above it; the big button shrinks to its icon while the list scrolls on. */
@Composable
private fun NewNoteButtons(expanded: Boolean, onNewNote: (checklist: Boolean) -> Unit) {
    val strings = SheafTheme.strings
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SmallFloatingActionButton(
            onClick = { onNewNote(true) },
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Icon(Icons.Rounded.Checklist, contentDescription = strings.newChecklist)
        }
        ExtendedFloatingActionButton(
            onClick = { onNewNote(false) },
            expanded = expanded,
            icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            text = { Text(strings.newNote) },
        )
    }
}

/**
 * The search bar at the top of the pane. Closed, it leads with the menu button and ends with view options;
 * open, it covers the pane with results, which chips narrow to checklists, pinned notes or the current view.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaneSearchBar(
    notes: NoteRepository,
    view: NoteView,
    viewNotes: List<NoteSummary>,
    viewTitle: String,
    state: NotesPaneState,
    settings: AppSettings,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    onMenu: (() -> Unit)?,
    trash: Boolean,
    now: Long,
    onOpen: (NoteId) -> Unit,
) {
    val strings = SheafTheme.strings
    val margin by animateDpAsState(if (state.searching) 0.dp else 16.dp, label = "search margin")
    val focusManager = LocalFocusManager.current
    val close = { state.closeSearch() }
    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = state.query,
                onQueryChange = { state.query = it },
                onSearch = { focusManager.clearFocus() },
                expanded = state.searching,
                onExpandedChange = { if (it) state.searching = true else close() },
                placeholder = { Text(strings.searchYourNotes, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    when {
                        state.searching -> IconButton(onClick = close) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.closeSearch)
                        }
                        onMenu != null -> IconButton(onClick = onMenu) { Icon(Icons.Rounded.Menu, contentDescription = strings.openMenu) }
                        else -> Icon(Icons.Rounded.Search, contentDescription = null)
                    }
                },
                trailingIcon = {
                    when {
                        state.searching && state.query.isNotEmpty() -> IconButton(onClick = { state.query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.clear)
                        }
                        !state.searching -> ViewOptionsButton(settings, onSettingsChange, trash)
                        else -> Unit
                    }
                },
            )
        },
        expanded = state.searching,
        onExpandedChange = { if (it) state.searching = true else close() },
        modifier = Modifier.fillMaxWidth().padding(horizontal = margin).padding(bottom = if (state.searching) 0.dp else 8.dp),
    ) {
        SearchResults(notes, view, viewNotes, viewTitle, state, now, onOpen)
    }
}

private enum class SearchScope { All, Checklists, Pinned, ThisView }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchResults(
    notes: NoteRepository,
    view: NoteView,
    viewNotes: List<NoteSummary>,
    viewTitle: String,
    state: NotesPaneState,
    now: Long,
    onOpen: (NoteId) -> Unit,
) {
    val strings = SheafTheme.strings
    var settled by remember { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        if (state.query.isNotBlank() && settled.isNotBlank()) delay(150) // wait for a pause in typing
        settled = state.query
    }
    var scopeChoice by remember { mutableStateOf(SearchScope.All) }
    val hits by remember(settled) { notes.search(settled) }.collectAsState(initial = emptyList())
    val needsAll = scopeChoice == SearchScope.Checklists || scopeChoice == SearchScope.Pinned
    val all by remember(needsAll) { if (needsAll) notes.notes else flowOf(emptyList()) }.collectAsState(initial = emptyList())
    val scoped = remember(hits, scopeChoice, all, viewNotes) {
        val allowed: Set<NoteId>? = when (scopeChoice) {
            SearchScope.All -> null
            SearchScope.Checklists -> all.filter { it.openTodos + it.doneTodos > 0 }.mapTo(HashSet()) { it.id }
            SearchScope.Pinned -> all.filter { it.pinned }.mapTo(HashSet()) { it.id }
            SearchScope.ThisView -> viewNotes.mapTo(HashSet()) { it.id }
        }
        if (allowed == null) hits else hits.filter { it.id in allowed }
    }
    val scoped2 = view != NoteView.All && view != NoteView.Trash
    Column(Modifier.fillMaxSize()) {
        ChipRow {
            val options = buildList {
                add(SearchScope.All to strings.filterAll)
                add(SearchScope.Checklists to strings.scopeChecklists)
                add(SearchScope.Pinned to strings.pinnedSection)
                if (scoped2) add(SearchScope.ThisView to strings.scopeIn(viewTitle))
            }
            items(options, key = { it.first.name }) { (value, label) ->
                FilterChip(
                    selected = scopeChoice == value,
                    onClick = { scopeChoice = value },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = if (scopeChoice == value) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
            }
        }
        when {
            settled.isBlank() -> Text(
                strings.searchHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
            scoped.isEmpty() -> EmptyState(Icons.Outlined.SearchOff, strings.results(0, settled.trim()), strings.noResultsHint)
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "count") { SectionHeader(strings.results(scoped.size, settled.trim())) }
                itemsIndexed(scoped, key = { _, hit -> hit.id.value }) { index, hit ->
                    HitRow(
                        hit,
                        index,
                        scoped.size,
                        now,
                        onClick = { onOpen(hit.id) },
                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = if (index < scoped.lastIndex) SegmentGap else 0.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HitRow(hit: SearchHit, index: Int, count: Int, now: Long, onClick: () -> Unit, modifier: Modifier) {
    val strings = SheafTheme.strings
    val extras = SheafTheme.extras
    SegmentedListItem(
        onClick = onClick,
        shapes = segmentShapes(index, count),
        colors = rowColors(),
        modifier = modifier,
        supportingContent = if (hit.snippet.isNotBlank()) {
            {
                Text(
                    highlighted(hit.snippet, hit.snippetHighlights, extras.mark),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            null
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                highlighted(hit.title.ifBlank { strings.untitled }, hit.titleHighlights, extras.mark),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                strings.ago(Elapsed.between(hit.updatedAt, now)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** Sort order, date groups, previews, and list or gallery. Every choice is a setting, so it sticks. */
@Composable
private fun ViewOptionsButton(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, trash: Boolean) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = strings.viewOptions) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                strings.sortBy,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            listOf(NoteSort.Edited to strings.sortEdited, NoteSort.Created to strings.sortCreated, NoteSort.Title to strings.sortTitle)
                .forEach { (sort, label) -> CheckItem(label, settings.sort == sort) { onChange { it.copy(sort = sort) } } }
            HorizontalDivider()
            CheckItem(strings.groupByDate, settings.groupByDate) { onChange { it.copy(groupByDate = !it.groupByDate) } }
            CheckItem(strings.showPreviews, settings.showPreviews) { onChange { it.copy(showPreviews = !it.showPreviews) } }
            if (!trash) {
                HorizontalDivider()
                CheckItem(strings.layoutList, settings.defaultView == LibraryLayout.List, Icons.Outlined.ViewAgenda) {
                    onChange { it.copy(defaultView = LibraryLayout.List) }
                }
                CheckItem(strings.layoutGallery, settings.defaultView == LibraryLayout.Gallery, Icons.Outlined.GridView) {
                    onChange { it.copy(defaultView = LibraryLayout.Gallery) }
                }
            }
        }
    }
}

@Composable
private fun CheckItem(label: String, checked: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        leadingIcon = icon?.let { { Icon(it, contentDescription = null) } },
        trailingIcon = { if (checked) Icon(Icons.Rounded.Check, contentDescription = SheafTheme.strings.current) else Spacer(Modifier.size(24.dp)) },
        modifier = Modifier.semantics { this.selected = checked },
    )
}
