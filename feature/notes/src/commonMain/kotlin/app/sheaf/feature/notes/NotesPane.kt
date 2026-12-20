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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedListItem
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * The list of notes in one [view], with everything done to notes from a list.
 *
 * At the top, a search bar that opens in place over the pane (with filter chips for its scope); under it the
 * view's name and count, filter chips for the smart views, then the pinned notes and the rest under date
 * headings, as a list or a gallery. A swipe pins or trashes a note (with Undo), a long press starts picking
 * notes for a bulk action, and in the trash every note counts down to its deletion.
 *
 * [onMenu] shows the menu button that opens the drawer. [showFab] shows the new-note button, a small menu of a
 * note or a checklist (the drawer or the rail has them when it is always there). [onTrashed] runs before notes
 * go to the trash or are deleted for good, so an editor showing one closes first. The writes that answer with a
 * snackbar and Undo run in [actionScope], so they outlive the pane when a note covers it on a phone.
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
    actionScope: CoroutineScope? = null,
) {
    val strings = SheafTheme.strings
    val paneScope = rememberCoroutineScope()
    val scope = actionScope ?: paneScope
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
    var deleting by remember { mutableStateOf<Set<NoteId>?>(null) }
    val actions = remember(notes, snackbar, strings, scope) { NoteActions(notes, snackbar, strings, scope) }
    val fab = showFab && !trash && !state.selecting && !state.searching

    // Notes that leave the list leave the selection too; nothing is dropped before the list has loaded.
    LaunchedEffect(list) {
        val ids = list?.mapTo(HashSet()) { it.id } ?: return@LaunchedEffect
        if (state.selection.any { it !in ids }) state.select(state.selection.filter { it in ids })
    }
    LaunchedEffect(fab) { if (!fab) state.closeMenu() }

    fun trashNotes(ids: Set<NoteId>) {
        onTrashed(ids)
        actions.trash(ids)
        state.clearSelection()
    }

    // An editor showing a note closes before the note is gone for good.
    fun deleteNow(ids: Set<NoteId>) {
        onTrashed(ids)
        actions.deleteForever(ids)
    }

    fun deleteForever(ids: Set<NoteId>) {
        if (settings.confirmDelete) deleting = ids else deleteNow(ids)
        state.clearSelection()
    }

    fun emptyTrashNow() {
        onTrashed(current.mapTo(HashSet()) { it.id })
        actions.emptyTrash()
    }

    // The new-note button and its scrim float over the whole pane, search bar included.
    Box(modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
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
                        hasFolders = folders.isNotEmpty(),
                        state = state,
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                        onMenu = onMenu,
                        trash = trash,
                        now = now,
                        zone = zone,
                        onOpen = onOpen,
                    )
                }
            },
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
            // The last row scrolls clear of the new-note button: its 56dp, its 16dp margin and a 24dp breath.
            val bottom = if (fab) FabClearance else 24.dp
            Box(Modifier.fillMaxSize().padding(padding).then(keys)) {
                val header: @Composable (Dp) -> Unit = { inset ->
                    PaneHeader(
                        title = viewTitle(view, folderMap, strings),
                        count = list?.size,
                        folder = (view as? NoteView.InFolder)?.let { folderMap[it.id] },
                        onFolderAction = { folderDialog = it },
                        inset = inset,
                    )
                }
                val chips: (@Composable () -> Unit)? = viewChips(view, folders, onViewChange)
                val rowFor: @Composable (NoteSummary, Int, Int, Modifier) -> Unit = { note, index, count, mod ->
                    val time = noteTime(note, settings.sort == NoteSort.Created, now, zone, strings)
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
                        val left = daysLeft(note.trashedAt, settings.trashDays, now)
                        TrashRow(
                            note = note,
                            index = index,
                            count = count,
                            countdown = left?.let(strings::deletesIn) ?: strings.keptUntilDeleted,
                            soon = left != null && left <= 3,
                            selecting = state.selecting,
                            selected = note.id in state.selection,
                            active = note.id == openNote,
                            onClick = click,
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
                val emptyContent: @Composable () -> Unit = {
                    EmptyList(view, strings, onNewNote = if (showFab || view == NoteView.All) ({ onNewNote(false) }) else null)
                }
                if (gallery) {
                    // Cards stay at least 156dp wide: two columns on a phone from 360dp up, one on the smallest.
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Adaptive(156.dp),
                        state = state.gridState,
                        contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = bottom),
                        verticalItemSpacing = 12.dp,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        fullLine("header") { header(0.dp) }
                        // The chips scroll to the pane's edges, past the grid's own padding.
                        if (chips != null) fullLine("chips") { Box(Modifier.bleed(Gutter)) { chips() } }
                        if (empty) fullLine("empty") { emptyContent() }
                        sections.forEach { section ->
                            section.title?.let { title -> fullLine("title:${section.key}") { SectionHeader(sectionTitle(title, strings), inset = 0.dp) } }
                            items(section.notes, key = { it.id.value }) { note -> rowFor(note, 0, 1, Modifier) }
                        }
                    }
                } else {
                    LazyColumn(
                        state = state.listState,
                        contentPadding = PaddingValues(bottom = bottom),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "header", contentType = "header") { header(Gutter) }
                        if (chips != null) item(key = "chips", contentType = "chips") { chips() }
                        if (trash && !empty) {
                            item(key = "retention") {
                                TrashBanner(settings.trashDays, strings, onEmpty = {
                                    if (settings.confirmDelete) state.confirmingEmptyTrash = true else emptyTrashNow()
                                })
                            }
                        }
                        if (empty) item(key = "empty") { emptyContent() }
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
                                        .padding(horizontal = Gutter)
                                        .padding(bottom = if (index < count - 1) SegmentGap else 0.dp),
                                )
                            }
                        }
                    }
                }
                if (state.searching) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (fab) FabClearance - 16.dp else 0.dp))
                clearFocusOnSelect(state, focusManager)
            }
        }
        if (state.creating) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clickable(interactionSource = null, indication = null, onClickLabel = strings.close) { state.closeMenu() },
            )
        }
        AnimatedVisibility(
            visible = fab,
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            CreateMenu(open = state.creating, onOpenChange = { state.creating = it }, onNewNote = onNewNote)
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

    if (state.confirmingEmptyTrash) {
        ConfirmDialog(
            title = strings.emptyTrashTitle,
            text = strings.emptyTrashBody,
            confirmLabel = strings.emptyTrash,
            onConfirm = {
                state.confirmingEmptyTrash = false
                emptyTrashNow()
            },
            onDismiss = { state.confirmingEmptyTrash = false },
        )
    }
    deleting?.let { ids ->
        ConfirmDialog(
            title = strings.deleteForeverQuestion(ids.size),
            text = strings.deleteNoteBody,
            confirmLabel = strings.deleteForever,
            onConfirm = {
                deleting = null
                deleteNow(ids)
            },
            onDismiss = { deleting = null },
        )
    }
}

/** Room under a list for the new-note button: 56dp, its 16dp margin and 24dp more. */
private val FabClearance = 96.dp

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

/** The view's name and count, and a folder's menu in a folder. */
@Composable
private fun PaneHeader(
    title: String,
    count: Int?,
    folder: Folder?,
    onFolderAction: (FolderDialog) -> Unit,
    inset: Dp,
) {
    val strings = SheafTheme.strings
    Row(
        Modifier.fillMaxWidth().padding(start = inset, end = if (folder != null) inset - 12.dp else inset, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (count != null) {
                Text(strings.noteCount(count), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (folder != null) FolderMenuButton(folder, onFolderAction)
    }
}

/**
 * Filter chips under the title: Pinned, To-dos and (with folders) Not in a folder, each a smart view. The title
 * already names All notes, so it has no chip; tapping the chosen chip again goes back to it. In a folder, its own
 * folders. Tags live in the drawer.
 */
@Composable
private fun viewChips(view: NoteView, folders: List<Folder>, onViewChange: (NoteView) -> Unit): (@Composable () -> Unit)? {
    val strings = SheafTheme.strings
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
    if (view != NoteView.All && view != NoteView.Pinned && view != NoteView.Todos && view != NoteView.Unfiled) return null
    val options = buildList {
        add(NoteView.Pinned to strings.pinnedSection)
        add(NoteView.Todos to strings.todos)
        if (folders.isNotEmpty()) add(NoteView.Unfiled to strings.notInFolder)
    }
    return {
        ChipRow {
            items(options, key = { it.second }) { (chip, label) ->
                val on = chip == view
                FilterChip(
                    selected = on,
                    onClick = { onViewChange(if (on) NoteView.All else chip) },
                    label = { Text(label, maxLines = 1) },
                    leadingIcon = if (on) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** A row of chips that scrolls when it overflows, its cut edge fading so it reads as more to come. */
@Composable
private fun ChipRow(content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = Gutter, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().fadingEdges(start = state.canScrollBackward, end = state.canScrollForward),
        content = content,
    )
}

/** Fades the content out over [width] at its start and end edges, where it can scroll on. */
private fun Modifier.fadingEdges(start: Boolean, end: Boolean, width: Dp = 32.dp): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        val w = width.toPx()
        val rtl = layoutDirection == LayoutDirection.Rtl
        if (if (rtl) end else start) {
            drawRect(Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = 0f, endX = w), size = Size(w, size.height), blendMode = BlendMode.DstIn)
        }
        if (if (rtl) start else end) {
            drawRect(
                Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = size.width - w, endX = size.width),
                topLeft = Offset(size.width - w, 0f),
                size = Size(w, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/** Lets the content reach [amount] past both sides of where it is put, out to the pane's edges. */
private fun Modifier.bleed(amount: Dp): Modifier = layout { measurable, constraints ->
    val extra = amount.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** The trash's own banner: how long notes stay, and emptying it. */
@Composable
private fun TrashBanner(days: Int, strings: SheafStrings, onEmpty: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter, vertical = 8.dp)
            .clip(MaterialTheme.shapes.large)
            .background(SheafTheme.extras.listContainer)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                strings.trashRetention(days),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
        }
        TextButton(
            onClick = onEmpty,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.align(Alignment.End),
        ) {
            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(strings.emptyTrash)
        }
    }
}

/** What an empty view says; All notes offers a new note. */
@Composable
private fun EmptyList(view: NoteView, strings: SheafStrings, onNewNote: (() -> Unit)?) {
    when (view) {
        NoteView.All -> EmptyState(
            Icons.AutoMirrored.Outlined.Notes,
            strings.emptyAllTitle,
            strings.emptyAllBody,
            action = onNewNote?.let { create -> { NewNoteAction(create) } },
        )
        NoteView.Pinned -> EmptyState(Icons.Outlined.PushPin, strings.noNotesHere, strings.emptyPinned)
        NoteView.Todos -> EmptyState(Icons.Outlined.Checklist, strings.noTodosLeft, null)
        NoteView.Trash -> EmptyState(Icons.Outlined.Delete, strings.trashEmpty, null)
        is NoteView.InFolder -> EmptyState(Icons.Outlined.Folder, strings.noNotesHere, strings.folderEmpty)
        is NoteView.Tagged -> EmptyState(Icons.Outlined.Tag, strings.noNotesWithTag, null)
        NoteView.Unfiled -> EmptyState(Icons.AutoMirrored.Outlined.Notes, strings.noNotesHere, null)
    }
}

/** A tonal "New note" button, for empty places. */
@Composable
fun NewNoteAction(onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(SheafTheme.strings.newNote)
    }
}

/** A big quiet icon with a line or two under it, and perhaps an [action], where a list would be. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String?, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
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
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        if (body != null) {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (action != null) {
            Spacer(Modifier.height(4.dp))
            action()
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

/**
 * A note in the trash: its title and countdown (in the error colour in its last three days), and two plain
 * actions, Restore and Delete forever. Tapping it opens the note, which says it is in the trash.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrashRow(
    note: NoteSummary,
    index: Int,
    count: Int,
    countdown: String,
    soon: Boolean,
    selecting: Boolean,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    SegmentedListItem(
        selected = selected || (active && !selecting),
        onClick = onClick,
        onLongClick = onToggle,
        onLongClickLabel = strings.noteActions,
        shapes = segmentShapes(index, count),
        colors = rowColors(),
        modifier = modifier.semantics {
            if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
        },
        leadingContent = if (selecting) {
            { SelectionMark(selected) }
        } else {
            null
        },
        supportingContent = {
            Text(countdown, style = MaterialTheme.typography.bodyMedium, color = if (soon) colors.error else colors.onSurfaceVariant)
        },
        trailingContent = if (!selecting) {
            {
                Row {
                    IconButton(onClick = onRestore) {
                        Icon(Icons.Outlined.Restore, contentDescription = strings.restore, tint = colors.primary)
                    }
                    IconButton(onClick = onDeleteForever) {
                        Icon(Icons.Outlined.DeleteForever, contentDescription = strings.deleteForever, tint = colors.error)
                    }
                }
            }
        } else {
            null
        },
    ) {
        Text(note.title.ifBlank { strings.untitled }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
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
            // Two actions and the overflow, so the count keeps its room beside the list on a large screen.
            if (trash) {
                IconButton(onClick = onRestore) { Icon(Icons.Outlined.Restore, contentDescription = strings.restore) }
                IconButton(onClick = onDeleteForever) { Icon(Icons.Outlined.DeleteForever, contentDescription = strings.deleteForever) }
            } else {
                IconButton(onClick = { onPin(!allPinned) }) {
                    Icon(if (allPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, contentDescription = if (allPinned) strings.unpin else strings.pin)
                }
                IconButton(onClick = onTrash) { Icon(Icons.Outlined.Delete, contentDescription = strings.moveToTrash) }
            }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions) }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    if (!trash) {
                        DropdownMenuItem(
                            text = { Text(strings.moveToFolder) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
                            onClick = {
                                more = false
                                onMove()
                            },
                        )
                    }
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

/**
 * The one new-note button: it opens a small menu of a note or a checklist, the note nearest the thumb. The
 * button turns into a close mark while the menu is open.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateMenu(open: Boolean, onOpenChange: (Boolean) -> Unit, onNewNote: (checklist: Boolean) -> Unit) {
    val strings = SheafTheme.strings
    FloatingActionButtonMenu(
        expanded = open,
        button = {
            ToggleFloatingActionButton(
                checked = open,
                onCheckedChange = onOpenChange,
                modifier = Modifier.semantics {
                    contentDescription = strings.createMenu
                    stateDescription = if (open) strings.expanded else strings.collapsed
                    traversalIndex = -1f
                },
            ) {
                val icon = if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Add
                Icon(icon, contentDescription = null, modifier = with(ToggleFloatingActionButtonDefaults) { Modifier.animateIcon({ checkedProgress }) })
            }
        },
    ) {
        FloatingActionButtonMenuItem(
            onClick = {
                onOpenChange(false)
                onNewNote(true)
            },
            text = { Text(strings.checklist) },
            icon = { Icon(Icons.Rounded.Checklist, contentDescription = null) },
        )
        FloatingActionButtonMenuItem(
            onClick = {
                onOpenChange(false)
                onNewNote(false)
            },
            text = { Text(strings.noteKind) },
            icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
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
    hasFolders: Boolean,
    state: NotesPaneState,
    settings: AppSettings,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    onMenu: (() -> Unit)?,
    trash: Boolean,
    now: Long,
    zone: TimeZone,
    onOpen: (NoteId) -> Unit,
) {
    val strings = SheafTheme.strings
    val margin by animateDpAsState(if (state.searching) 0.dp else Gutter, label = "search margin")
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
        SearchResults(notes, view, viewNotes, viewTitle, hasFolders, state, now, zone, onOpen)
    }
}

/** What a search looks in: everything, or the same smart views the list's chips offer, or the list's own view. */
private enum class SearchScope { All, Pinned, Todos, Unfiled, ThisView }

/** How many results a search asks for: a page when it shows them all, more when a scope narrows them after. */
internal fun searchLimit(narrowed: Boolean): Int = if (narrowed) 500 else 50

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchResults(
    notes: NoteRepository,
    view: NoteView,
    viewNotes: List<NoteSummary>,
    viewTitle: String,
    hasFolders: Boolean,
    state: NotesPaneState,
    now: Long,
    zone: TimeZone,
    onOpen: (NoteId) -> Unit,
) {
    val strings = SheafTheme.strings
    var settled by remember { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        if (state.query.isNotBlank() && settled.isNotBlank()) delay(150) // wait for a pause in typing
        settled = state.query
    }
    var scopeChoice by remember { mutableStateOf(SearchScope.All) }
    val narrowed = scopeChoice != SearchScope.All
    val hits by remember(settled, narrowed) { notes.search(settled, limit = searchLimit(narrowed)) }.collectAsState(initial = emptyList())
    val scopeView = when (scopeChoice) {
        SearchScope.Pinned -> NoteView.Pinned
        SearchScope.Todos -> NoteView.Todos
        SearchScope.Unfiled -> NoteView.Unfiled
        SearchScope.All, SearchScope.ThisView -> null
    }
    val inScope by remember(scopeView) { scopeView?.let { notes.view(it) } ?: flowOf(emptyList()) }.collectAsState(initial = emptyList())
    val scoped = remember(hits, scopeChoice, inScope, viewNotes) {
        val allowed: Set<NoteId>? = when (scopeChoice) {
            SearchScope.All -> null
            SearchScope.ThisView -> viewNotes.mapTo(HashSet()) { it.id }
            else -> inScope.mapTo(HashSet()) { it.id }
        }
        if (allowed == null) hits else hits.filter { it.id in allowed }
    }
    val ownView = view is NoteView.InFolder || view is NoteView.Tagged
    Column(Modifier.fillMaxSize()) {
        ChipRow {
            val options = buildList {
                add(SearchScope.All to strings.filterAll)
                add(SearchScope.Pinned to strings.pinnedSection)
                add(SearchScope.Todos to strings.todos)
                if (hasFolders) add(SearchScope.Unfiled to strings.notInFolder)
                if (ownView) add(SearchScope.ThisView to strings.scopeIn(viewTitle))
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
                modifier = Modifier.padding(horizontal = Gutter + 8.dp, vertical = 16.dp),
            )
            scoped.isEmpty() -> EmptyState(Icons.Outlined.SearchOff, strings.results(0, settled.trim()), strings.noResultsHint)
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "count") { SectionHeader(strings.results(scoped.size, settled.trim())) }
                itemsIndexed(scoped, key = { _, hit -> hit.id.value }) { index, hit ->
                    HitRow(
                        hit,
                        index,
                        scoped.size,
                        strings.stamp(stamp(hit.updatedAt, now, zone)),
                        onClick = { onOpen(hit.id) },
                        modifier = Modifier.padding(horizontal = Gutter).padding(bottom = if (index < scoped.lastIndex) SegmentGap else 0.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HitRow(hit: SearchHit, index: Int, count: Int, time: String, onClick: () -> Unit, modifier: Modifier) {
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
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                highlighted(hit.title.ifBlank { strings.untitled }, hit.titleHighlights, extras.mark),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                time,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(top = 3.dp),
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
