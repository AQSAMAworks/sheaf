// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.animation.togetherWith
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.DateGroup
import app.sheaf.core.designsystem.SheafMenu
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.AnnotatedString

/**
 * The list of notes in one [view], with everything done to notes from a list.
 *
 * At the top, a search bar that opens in place over the pane (with filter chips for its scope); under it the
 * view's name and count (and, in a folder, chips for the folders inside it), then the pinned notes and the rest
 * under date headings, as a list or a gallery. The smart views themselves are the drawer's and the rail's. A swipe pins or trashes a note (with Undo), a long press starts picking
 * notes for a bulk action, and in the trash every note counts down to its deletion.
 *
 * [onMenu] shows the menu button that opens the drawer. [showFab] shows the new-note button, a small menu of a
 * note or a checklist (the drawer or the rail has them when it is always there). [onTrashed] runs before notes
 * go to the trash or are deleted for good, so an editor showing one closes first. The writes that answer with a
 * snackbar and Undo run in [actionScope], so they outlive the pane when a note covers it on a phone.
 * [singleColumnGallery] lays the gallery out as one column of wider cards, for a pane that sits beside a note.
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
    onNewNote: (NewNoteKind) -> Unit,
    onViewChange: (NoteView) -> Unit,
    modifier: Modifier = Modifier,
    onMenu: (() -> Unit)? = null,
    showFab: Boolean = true,
    onTrashed: (Set<NoteId>) -> Unit = {},
    actionScope: CoroutineScope? = null,
    singleColumnGallery: Boolean = false,
    phone: Boolean = false,
    onImport: ((List<String>) -> Unit)? = null,
    onManageFolders: (() -> Unit)? = null,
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
    val todos = view == NoteView.Todos
    val gallery = settings.defaultView == LibraryLayout.Gallery && !trash && !todos
    val current = list.orEmpty()
    val sections = remember(current, view, settings.sort, settings.groupByDate, now / DAY_MS) {
        noteSections(current, view, settings.sort, settings.groupByDate, now, zone)
    }
    // Folded pinned notes are out of sight, so the arrow keys and Select all pass them by.
    val ordered = remember(sections, state.pinnedCollapsed) { sections.filterNot { it.folded(state) }.flatMap { it.notes } }
    // On a phone, All notes shows its pinned notes as a carousel across the top instead of a section of rows.
    val carousel = phone && view == NoteView.All && !state.searching && sections.any { it.title == SectionTitle.Pinned }
    val shownSections = if (carousel) sections.filterNot { it.title == SectionTitle.Pinned } else sections
    val pinnedNotes = if (carousel) sections.first { it.title == SectionTitle.Pinned }.notes else emptyList()
    // In a long library on a phone, up to three notes to pick up again, one tap away above the rest.
    val jumpBack = remember(current, phone, view, settings.sort) {
        if (phone && view == NoteView.All && current.size > JUMP_BACK_MIN) {
            jumpBackIn(current, byEdit = settings.sort == NoteSort.Edited)
        } else {
            emptyList()
        }
    }
    // Notes whose to-dos are ticked from here, on a pinned card or in the To-dos view.
    val checkedToBottom by rememberUpdatedState(settings.checkedToBottom)
    val ticks = remember(notes, view) { TodoTicks(notes, scope) { checkedToBottom } }
    if (todos) remember(ticks, current) { ticks.take(current) }
    val noteDrag = if (trash) null else rememberNoteDrag(notes, state, current)
    val dragging = LocalLibraryDrag.current?.payload != null
    // With the last to-do ticked here, its note's card stays, struck through, rather than the empty message.
    val empty = list != null && current.isEmpty() && !(todos && ticks.shown.isNotEmpty())
    // The shell reads this to keep the space beside an empty list quiet, so the list's own message is the only one.
    LaunchedEffect(empty) { state.listEmpty = empty }

    var folderDialog by remember { mutableStateOf<FolderDialog?>(null) }
    var moving by remember { mutableStateOf<Set<NoteId>?>(null) }
    var deleting by remember { mutableStateOf<Set<NoteId>?>(null) }
    val actions = remember(notes, snackbar, strings, scope) { NoteActions(notes, snackbar, strings, scope) }
    val folderWrites = rememberFolderWrites(notes, snackbar, scope)
    val fab = showFab && !trash && !state.selecting && !state.searching
    // On a phone the search bar scrolls away with the notes and back on the way up; the new-note button with it.
    val bar = remember(state, gallery) {
        ScrollAwayBar { if (gallery) state.gridState.canScrollForward || state.gridState.canScrollBackward else state.listState.canScrollForward || state.listState.canScrollBackward }
    }
    bar.enabled = onMenu != null && !state.searching && !state.selecting
    // A different list, or the bar in use (search, picking), starts with the bar back in place.
    LaunchedEffect(bar.enabled, view) { bar.reset() }
    // While searching, every note in the library, so a result shows its folder, checklist and picture like a row.
    val library by remember(state.searching, trash) { if (state.searching && !trash) notes.notes else flowOf(emptyList()) }
        .collectAsState(initial = emptyList())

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

    // Markdown or text files, or text, dragged in from another app become notes.
    var importing by remember { mutableStateOf(false) }
    val reader = rememberDropReader()
    val importer by rememberUpdatedState(onImport)
    val drag = LocalLibraryDrag.current
    val importTarget = remember(reader, drag, paneScope) {
        val target = object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                importing = true
            }

            override fun onExited(event: DragAndDropEvent) {
                importing = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                importing = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                importing = false
                val take = importer ?: return false
                val read = reader.read(event) ?: return false
                paneScope.launch { read().takeIf { it.isNotEmpty() }?.let(take) }
                return true
            }
        }
        Modifier.dragAndDropTarget(
            shouldStartDragAndDrop = { event -> importer != null && drag?.payload == null && reader.accepts(event) },
            target = target,
        )
    }
    val listTop = if (gallery) state.gridState.firstVisibleItemIndex == 0 else state.listState.firstVisibleItemIndex == 0

    // The new-note button and its scrim float over the whole pane, search bar included.
    Box(modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = SheafTheme.extras.ground,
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
                    val byId = remember(library, current) { (library + current).associateBy { it.id } }
                    val mark = SheafTheme.extras.mark
                    // A result is the same row as in the list, its matches marked: folder, checklist and picture in
                    // the library, the countdown and Restore in the trash.
                    // Opening a result keeps what was searched for, so it is one tap away next time.
                    val onOpen: (NoteId) -> Unit = { id ->
                        val query = state.query
                        if (query.isNotBlank() && !trash) onSettingsChange { it.withRecentSearch(query) }
                        onOpen(id)
                    }
                    val hitRow: @Composable (SearchHit, Int, Int, Modifier) -> Unit = { hit, index, count, mod ->
                        val note = byId[hit.id]
                        val title = highlighted(hit.title.ifBlank { strings.untitled }, hit.titleHighlights, mark)
                        when {
                            note == null -> HitRow(hit, index, count, strings.stamp(stamp(hit.updatedAt, now, zone)), onClick = { onOpen(hit.id) }, modifier = mod)
                            trash -> {
                                val left = daysLeft(note.trashedAt, settings.trashDays, now)
                                TrashRow(
                                    note = note,
                                    index = index,
                                    count = count,
                                    countdown = left?.let(strings::deletesIn) ?: strings.keptUntilDeleted,
                                    soon = left != null && left <= 3,
                                    selecting = false,
                                    selected = false,
                                    active = note.id == openNote,
                                    onClick = { onOpen(note.id) },
                                    onToggle = null,
                                    onRestore = { actions.restore(setOf(note.id)) },
                                    onDeleteForever = { deleteForever(setOf(note.id)) },
                                    modifier = mod,
                                    titleText = title,
                                )
                            }
                            else -> NoteRow(
                                note = note,
                                notes = notes,
                                index = index,
                                count = count,
                                time = noteTime(note, settings.sort == NoteSort.Created, now, zone, strings),
                                folderName = folderLabel(note, folderMap, null),
                                folder = note.folder?.let(folderMap::get),
                                showPreview = true,
                                selecting = false,
                                selected = false,
                                active = note.id == openNote,
                                onClick = { onOpen(note.id) },
                                onLongClick = null,
                                modifier = mod,
                                titleText = title,
                                previewText = hit.snippet.take(snippetEnd(hit.snippet, hit.snippetHighlights, note.tags)).takeIf { it.isNotBlank() }?.let { highlighted(it, hit.snippetHighlights, mark) },
                            )
                        }
                    }
                    // The status bar's strip stays put; only the bar itself scrolls away under it.
                    Box(Modifier.background(SheafTheme.extras.ground).windowInsetsPadding(WindowInsets.statusBars)) {
                        Box(Modifier.scrollAway(bar)) {
                            PaneSearchBar(
                                notes = notes,
                                view = view,
                                viewNotes = current,
                                viewTitle = viewTitle(view, folderMap, strings),
                                folders = folders,
                                onViewChange = onViewChange,
                                state = state,
                                settings = settings,
                                onSettingsChange = onSettingsChange,
                                onMenu = onMenu,
                                trash = trash,
                                hitRow = hitRow,
                            )
                        }
                    }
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
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding).nestedScroll(bar.connection).then(keys).then(importTarget)) {
                // A narrow pane at a large font size: rows keep their title to a line and put a picture under the text.
                val tight = maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f) < 300.dp
                val header: @Composable (Dp) -> Unit = { inset ->
                    PaneHeader(
                        title = viewTitle(view, folderMap, strings),
                        // An empty list's own message says it; "0 notes" over it would only repeat it.
                        count = when {
                            current.isEmpty() -> null
                            todos -> strings.todosLeft(current.sumOf { it.openTodos }, current.size)
                            else -> strings.noteCount(current.size)
                        },
                        folder = (view as? NoteView.InFolder)?.let { folderMap[it.id] },
                        folders = folders,
                        onFolderAction = { folderDialog = it },
                        onManageFolders = onManageFolders,
                        inset = inset,
                        today = if (view == NoteView.All) todayLine(now, zone, strings) else null,
                    )
                }
                val chips: (@Composable () -> Unit)? = subfolderChips(view, folders, onViewChange)
                // A row or card drags (onto a folder, Pinned or the trash, or out of the app as Markdown), and on a
                // phone it is the container the note grows out of.
                val carry: @Composable (NoteSummary) -> Modifier = { note ->
                    Modifier
                        .then(noteDrag?.let { Modifier.noteDragSource(enabled = true, callbacks = it(note)) } ?: Modifier)
                        .noteContainer(note.id.takeIf { phone && !state.searching })
                }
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
                            modifier = mod.then(carry(note)),
                            wide = singleColumnGallery,
                            folder = note.folder?.let(folderMap::get),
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
                            folder = note.folder?.let(folderMap::get),
                            settings = settings,
                            selecting = state.selecting,
                            selected = note.id in state.selection,
                            active = note.id == openNote,
                            onClick = click,
                            onLongClick = { state.toggle(note.id) },
                            onPin = { actions.pin(note.id, !note.pinned) },
                            onTrash = { trashNotes(setOf(note.id)) },
                            modifier = mod,
                            rowModifier = carry(note),
                            tight = tight,
                            swipeable = phone && !dragging,
                            preview = state.swipePreview?.takeIf { it.first == note.id }?.second,
                        )
                    }
                }
                // Every layout already shows a new-note button (the floating one, the rail's or the drawer's), so
                // an empty list only says what goes here.
                // On a phone, where nothing sits beside it, an empty library or folder also offers the templates.
                val emptyContent: @Composable () -> Unit = {
                    EmptyList(view, strings, onTemplates = if (showFab) ({ state.choosingTemplate = true }) else null)
                }
                // Jump back in and the pinned carousel, over the rest of a phone's All notes.
                val leadIn: (@Composable () -> Unit)? = if (jumpBack.isEmpty() && !carousel) {
                    null
                } else {
                    {
                        Column {
                            if (jumpBack.isNotEmpty()) {
                                JumpBackIn(jumpBack, onOpen, if (gallery) Modifier else Modifier.padding(top = 4.dp))
                            }
                            if (carousel) {
                                PinnedHeader(collapsed = state.pinnedCollapsed, count = pinnedNotes.size, inset = Gutter) {
                                    state.pinnedCollapsed = !state.pinnedCollapsed
                                }
                                AnimatedVisibility(!state.pinnedCollapsed, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                    PinnedCarousel(
                                        pinned = pinnedNotes,
                                        notes = notes,
                                        ticks = ticks,
                                        folders = folderMap,
                                        selecting = state.selecting,
                                        selection = state.selection,
                                        onOpen = onOpen,
                                        onToggle = state::toggle,
                                    )
                                }
                            }
                        }
                    }
                }
                val sectionHeading: @Composable (NoteSection, SectionTitle, Dp) -> Unit = { section, title, inset ->
                    if (title == SectionTitle.Pinned) {
                        PinnedHeader(collapsed = state.pinnedCollapsed, count = section.notes.size, inset = inset) {
                            state.pinnedCollapsed = !state.pinnedCollapsed
                        }
                    } else {
                        // The gallery's own 12dp between items already sets a heading off from the cards.
                        if (gallery) SectionHeader(sectionTitle(title, strings), inset = inset, top = 12.dp, bottom = 0.dp) else SectionHeader(sectionTitle(title, strings), inset = inset)
                    }
                }
                // Cards stay at least 156dp wide at the default font size, wider as the font grows: two columns on
                // a phone from 360dp up, one on the smallest or with large text.
                val cardWidth = 156.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                if (gallery) {
                    LazyVerticalStaggeredGrid(
                        columns = if (singleColumnGallery) StaggeredGridCells.Fixed(1) else StaggeredGridCells.Adaptive(cardWidth),
                        state = state.gridState,
                        contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = bottom),
                        verticalItemSpacing = 12.dp,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        fullLine("header") { header(0.dp) }
                        if (chips != null) fullLine("chips") { Box(Modifier.bleed(Gutter)) { chips() } }
                        if (leadIn != null) fullLine("lead-in") { Box(Modifier.bleed(Gutter)) { leadIn() } }
                        if (empty) fullLine("empty") { emptyContent() }
                        shownSections.forEach { section ->
                            section.title?.let { title -> fullLine("title:${section.key}") { sectionHeading(section, title, 0.dp) } }
                            if (!section.folded(state)) {
                                items(section.notes, key = { it.id.value }) { note -> rowFor(note, 0, 1, Modifier.animateItem()) }
                            }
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
                        if (leadIn != null) item(key = "lead-in", contentType = "lead-in") { leadIn() }
                        if (trash && !empty) {
                            item(key = "retention") {
                                TrashBanner(settings.trashDays, strings, onEmpty = {
                                    if (settings.confirmDelete) state.confirmingEmptyTrash = true else emptyTrashNow()
                                })
                            }
                        }
                        if (empty) item(key = "empty") { emptyContent() }
                        if (todos) todoCards(ticks) { note ->
                            TodoCard(
                                note = note,
                                notes = notes,
                                ticks = ticks,
                                folder = note.folder?.let(folderMap::get),
                                selecting = state.selecting,
                                selected = note.id in state.selection,
                                active = note.id == openNote && !state.selecting,
                                onOpen = { if (state.selecting) state.toggle(note.id) else onOpen(note.id) },
                                onLongClick = { state.toggle(note.id) },
                                modifier = Modifier.animateItem().padding(horizontal = Gutter).padding(top = 12.dp).then(carry(note)),
                            )
                        } else shownSections.forEach { section ->
                            section.title?.let { title ->
                                item(key = "title:${section.key}", contentType = "section") { sectionHeading(section, title, Gutter) }
                            }
                            if (!section.folded(state)) noteItems(section.notes) { note, index, count ->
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
                if (state.searching) Box(Modifier.fillMaxSize().background(SheafTheme.extras.ground))
                if (importing) DropToImport()
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (fab) FabClearance - 16.dp else 0.dp))
                clearFocusOnSelect(state, focusManager)
            }
        }
        if (state.creating) {
            // The list fades back into the page under the open menu, so its items stand clear of the notes.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(SheafTheme.extras.ground.copy(alpha = 0.88f))
                    .clickable(interactionSource = null, indication = null, onClickLabel = strings.close) { state.closeMenu() },
            )
        }
        AnimatedVisibility(
            // The button stays in reach; reading down the list, its label folds away and comes back at the top.
            visible = fab,
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            CreateMenu(
                open = state.creating,
                onOpenChange = { state.creating = it },
                onNewNote = onNewNote,
                onTemplates = { state.choosingTemplate = true },
                labelled = listTop && !state.creating,
            )
        }
    }

    FolderDialogs(notes, folderWrites, folderDialog, onDone = { folderDialog = null }, onDeleted = { onViewChange(NoteView.All) })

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

    /** Pins or unpins one note from its swipe, with Undo. */
    fun pin(id: NoteId, pin: Boolean) = scope.launch {
        notes.setPinned(id, pin)
        val result = snackbar.showSnackbar(if (pin) strings.pinnedCount(1) else strings.unpin, actionLabel = strings.undoAction, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) notes.setPinned(id, !pin)
    }

    fun emptyTrash() = scope.launch { notes.emptyTrash() }
}

/** A section heading of the list. */
internal sealed interface SectionTitle {
    data object Pinned : SectionTitle

    data object Notes : SectionTitle

    data class Date(val group: DateGroup) : SectionTitle
}

internal data class NoteSection(val key: String, val title: SectionTitle?, val notes: List<NoteSummary>)

/** Whether the section shows only its heading: the pinned notes, folded away by tapping it. */
private fun NoteSection.folded(state: NotesPaneState): Boolean = title == SectionTitle.Pinned && state.pinnedCollapsed

/**
 * The Pinned heading, which folds the pinned notes away and brings them back. Folded, it says how many it holds,
 * and its arrow points down to where they would open.
 */
@Composable
private fun PinnedHeader(collapsed: Boolean, count: Int, inset: Dp, onToggle: () -> Unit) {
    val strings = SheafTheme.strings
    val turn by animateFloatAsState(if (collapsed) 0f else 180f, label = "pinned arrow")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = if (collapsed) strings.showPinned else strings.hidePinned, onClick = onToggle)
            .padding(start = inset, end = inset)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = if (collapsed) strings.collapsed else strings.expanded
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(strings.pinnedSection, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (collapsed) {
            Text(strings.noteCount(count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        Icon(
            Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn },
        )
    }
}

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
    NoteView.Pictures -> strings.picturesView
    NoteView.Trash -> strings.trash
    is NoteView.InFolder -> folders[view.id]?.name ?: strings.folder
    is NoteView.Tagged -> strings.tag(view.tag)
}

/**
 * The view's name, with its count on a quiet line under it, and a folder's menu in a folder. It scrolls away with
 * the list while the search bar stays, so the first notes come up high on a phone.
 */
@Composable
private fun PaneHeader(
    title: String,
    count: String?,
    folder: Folder?,
    folders: List<Folder>,
    onFolderAction: (FolderDialog) -> Unit,
    onManageFolders: (() -> Unit)?,
    inset: Dp,
    today: String?,
) {
    val strings = SheafTheme.strings
    Row(
        Modifier.fillMaxWidth().padding(start = inset, end = if (folder != null) inset - 12.dp else inset, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            // One quiet line says the rest: the date over All notes, and how many notes there are.
            val line = listOfNotNull(today, count?.replace(' ', '\u00A0')).joinToString(PREVIEW_SEPARATOR)
            if (line.isNotEmpty()) {
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (folder != null) {
            // The folder's own icon and colour lead its menu, so the list says which folder it is at a glance.
            FolderGlyph(folder, selected = true, size = 20.dp)
            FolderMenuButton(folder, folders, onFolderAction, onManage = onManageFolders)
        }
    }
}

/**
 * In a folder, chips for the folders inside it, wrapping onto more lines rather than running off the edge. The
 * smart views and tags are the drawer's (or the rail's), so other lists have no chips.
 */
@Composable
private fun subfolderChips(view: NoteView, folders: List<Folder>, onViewChange: (NoteView) -> Unit): (@Composable () -> Unit)? {
    if (view !is NoteView.InFolder) return null
    val children = folders.filter { it.parent == view.id }
    if (children.isEmpty()) return null
    return {
        ChipFlow {
            children.forEach { child ->
                FilterChip(
                    selected = false,
                    onClick = { onViewChange(NoteView.InFolder(child.id)) },
                    label = { Text(child.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { FolderGlyph(child, size = FilterChipDefaults.IconSize) },
                    modifier = Modifier.widthIn(max = 240.dp),
                )
            }
        }
    }
}

/** Chips that wrap onto another line when they don't fit, so none is ever cut at the pane's edge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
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

/**
 * What an empty view says. The new-note button beside or over the list is the way to start; with [onTemplates], an
 * empty library or folder also offers to start from a template.
 */
@Composable
private fun EmptyList(view: NoteView, strings: SheafStrings, onTemplates: (() -> Unit)?) {
    val templates: (@Composable () -> Unit)? = onTemplates?.let { open ->
        {
            FilledTonalButton(onClick = open) {
                Icon(Icons.Outlined.PostAdd, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(strings.fromTemplate)
            }
        }
    }
    when (view) {
        NoteView.All -> EmptyState(Icons.Rounded.EditNote, strings.emptyAllTitle, strings.emptyAllBody, action = templates)
        NoteView.Pinned -> EmptyState(Icons.Outlined.PushPin, strings.noNotesHere, strings.emptyPinned)
        NoteView.Todos -> EmptyState(Icons.Outlined.Checklist, strings.noTodosLeft, null)
        NoteView.Trash -> EmptyState(Icons.Outlined.Delete, strings.trashEmpty, null)
        is NoteView.InFolder -> EmptyState(Icons.Outlined.Folder, strings.noNotesHere, strings.folderEmpty, action = templates)
        is NoteView.Tagged -> EmptyState(Icons.Outlined.Tag, strings.noNotesWithTag, null)
        NoteView.Unfiled -> EmptyState(Icons.AutoMirrored.Outlined.Notes, strings.noNotesHere, null)
        NoteView.Pictures -> EmptyState(Icons.Outlined.Image, strings.noNotesHere, strings.emptyPictures)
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
        EmptyIllustration(icon, size = 128.dp)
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

/**
 * A note row that a swipe pins (towards the end) or trashes (towards the start), on a phone; elsewhere a mouse drag
 * picks the note up instead, and the same two actions stay on the row for screen readers.
 */
@Composable
private fun SwipeableNoteRow(
    note: NoteSummary,
    notes: NoteRepository,
    index: Int,
    count: Int,
    time: String,
    folderName: String?,
    folder: Folder?,
    settings: AppSettings,
    selecting: Boolean,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPin: () -> Unit,
    onTrash: () -> Unit,
    modifier: Modifier,
    rowModifier: Modifier,
    tight: Boolean,
    swipeable: Boolean,
    preview: Float?,
) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    SwipeActionsRow(
        pinned = note.pinned,
        enabled = swipeable && !selecting,
        shape = segmentCorners(index, count),
        onPin = onPin,
        onTrash = onTrash,
        preview = preview,
        modifier = modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(if (note.pinned) strings.unpin else strings.pin) { onPin(); true },
                CustomAccessibilityAction(strings.moveToTrash) { onTrash(); true },
            )
        },
    ) {
        NoteRow(
            note = note,
            notes = notes,
            index = index,
            count = count,
            time = time,
            folderName = folderName,
            folder = folder,
            showPreview = settings.showPreviews,
            selecting = selecting,
            selected = selected,
            active = active && !selecting,
            onClick = onClick,
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
            tight = tight,
            modifier = rowModifier,
        )
    }
}

/**
 * A note in the trash: its title and countdown (in the error colour in its last three days), Restore as its one
 * clear action, and Delete forever kept in the row's overflow menu, a step further away. Tapping it opens the note,
 * which says it is in the trash.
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
    onToggle: (() -> Unit)?,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier,
    titleText: AnnotatedString? = null,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    SegmentedListItem(
        selected = selected || (active && !selecting),
        onClick = onClick,
        onLongClick = onToggle,
        onLongClickLabel = if (onToggle != null) strings.noteActions else null,
        shapes = segmentShapes(index, count),
        colors = rowColors(),
        modifier = modifier
            .then(if (selecting && selected) Modifier.border(2.dp, colors.primary, RoundedCornerShape(16.dp)) else Modifier)
            .semantics {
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
                // Each button names its note, so a screen reader moving through the list knows which one it acts on.
                // Delete forever asks first (unless confirmations are off in settings); Restore offers Undo.
                val title = note.title.ifBlank { strings.untitled }
                var more by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = onRestore) {
                        Icon(Icons.Rounded.RestoreFromTrash, contentDescription = strings.restoreNamed(title))
                    }
                    Box {
                        IconButton(onClick = { more = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions, tint = colors.onSurfaceVariant)
                        }
                        SheafMenu(expanded = more, onDismissRequest = { more = false }) {
                            DropdownMenuItem(
                                text = { Text(strings.deleteForever, color = colors.error) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = colors.error) },
                                onClick = {
                                    more = false
                                    onDeleteForever()
                                },
                                modifier = Modifier.semantics { contentDescription = strings.deleteForeverNamed(title) },
                            )
                        }
                    }
                }
            }
        } else {
            null
        },
    ) {
        Text(titleText ?: AnnotatedString(note.title.ifBlank { strings.untitled }), style = rowTitleStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    val measurer = rememberTextMeasurer()
    val titleStyle = MaterialTheme.typography.titleLarge
    val label = strings.selectedCount(count)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The count always shows whole. When it and three buttons don't fit (a small phone, a large font), the
        // first action (pin, or restore in the trash) moves into the overflow; the count shrinks a little as a
        // last resort rather than being cut.
        val titleWidth = with(LocalDensity.current) { measurer.measure(label, titleStyle, maxLines = 1).size.width.toDp() }
        val compact = maxWidth < titleWidth + SelectionBarChrome
        // Filing is what a selection is most often for: its button comes out of the overflow where there is room.
        val roomy = maxWidth >= titleWidth + SelectionBarChrome + 48.dp
        // The bar takes the search bar's place and shape, in the colour of the notes it acts on.
        TopAppBar(
            modifier = Modifier.padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 8.dp).clip(CircleShape),
            expandedHeight = 56.dp,
            windowInsets = WindowInsets(0),
            title = {
                Text(
                    label,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = titleStyle.fontSize),
                )
            },
            navigationIcon = { IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, contentDescription = strings.clearSelection) } },
            actions = {
                // Two actions (three where they fit) and the overflow, so the count keeps its room beside the list on a large screen.
                if (trash) {
                    if (!compact) IconButton(onClick = onRestore) { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = strings.restore) }
                    IconButton(onClick = onDeleteForever) { Icon(Icons.Outlined.DeleteForever, contentDescription = strings.deleteForever) }
                } else {
                    if (!compact) {
                        IconButton(onClick = { onPin(!allPinned) }) {
                            Icon(if (allPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, contentDescription = if (allPinned) strings.unpin else strings.pin)
                        }
                    }
                    if (roomy) {
                        IconButton(onClick = onMove) { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = strings.moveToFolder) }
                    }
                    IconButton(onClick = onTrash) { Icon(Icons.Outlined.Delete, contentDescription = strings.moveToTrash) }
                }
                Box {
                    IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions) }
                    SheafMenu(expanded = more, onDismissRequest = { more = false }) {
                        if (compact && trash) {
                            DropdownMenuItem(
                                text = { Text(strings.restore) },
                                leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null) },
                                onClick = {
                                    more = false
                                    onRestore()
                                },
                            )
                        }
                        if (compact && !trash) {
                            DropdownMenuItem(
                                text = { Text(if (allPinned) strings.unpin else strings.pin) },
                                leadingIcon = { Icon(if (allPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, contentDescription = null) },
                                onClick = {
                                    more = false
                                    onPin(!allPinned)
                                },
                            )
                        }
                        if (!trash && !roomy) {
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
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        )
    }
}

/**
 * What a selection bar spends besides its title: the margins each side (32dp), the close button and its inset (52dp), the title's own start
 * inset (16dp), three 48dp buttons and the end inset (4dp), and a little slack.
 */
private val SelectionBarChrome = Gutter * 2 + 52.dp + 16.dp + 48.dp * 3 + 4.dp + 8.dp

/**
 * The one new-note button: it opens a small menu of a note, a checklist, a drawing or a template, the note nearest the thumb.
 * The button turns into a close mark while the menu is open.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateMenu(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onNewNote: (NewNoteKind) -> Unit,
    onTemplates: () -> Unit,
    labelled: Boolean,
) {
    val strings = SheafTheme.strings
    FloatingActionButtonMenu(
        expanded = open,
        button = {
            // At the top of the list the button is a split one, as in the drawer: "New note" one tap from a note,
            // the other half opening the other ways to start. Reading down, or with the menu open, it folds into the
            // single round button, which turns into a close mark.
            AnimatedContent(
                targetState = labelled && !open,
                transitionSpec = { (fadeIn() + scaleIn(initialScale = .92f)) togetherWith fadeOut() using SizeTransform(clip = false) },
                contentAlignment = Alignment.BottomEnd,
                label = "create button",
            ) { split ->
                if (split) {
                    CreateSplitButton(open, onOpenChange, onNewNote)
                } else {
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
                }
            }
        },
    ) {
        // Each item is lifted like the button itself, so it reads as a control over the faded list.
        val lifted = Modifier.shadow(6.dp, CircleShape)
        FloatingActionButtonMenuItem(
            onClick = {
                onOpenChange(false)
                onTemplates()
            },
            text = { Text(strings.fromTemplate) },
            icon = { Icon(Icons.Outlined.PostAdd, contentDescription = null) },
            modifier = lifted,
        )
        FloatingActionButtonMenuItem(
            onClick = {
                onOpenChange(false)
                onNewNote(NewNoteKind.Drawing)
            },
            text = { Text(strings.drawing) },
            icon = { Icon(Icons.Rounded.Draw, contentDescription = null) },
            modifier = lifted,
        )
        FloatingActionButtonMenuItem(
            onClick = {
                onOpenChange(false)
                onNewNote(NewNoteKind.Checklist)
            },
            text = { Text(strings.checklist) },
            icon = { Icon(Icons.Rounded.Checklist, contentDescription = null) },
            modifier = lifted,
        )
        FloatingActionButtonMenuItem(
            onClick = {
                onOpenChange(false)
                onNewNote(NewNoteKind.Text)
            },
            text = { Text(strings.noteKind) },
            icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            modifier = lifted,
        )
    }
}

/** The labelled form of the create button: a split button lifted like a floating one. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateSplitButton(open: Boolean, onOpenChange: (Boolean) -> Unit, onNewNote: (NewNoteKind) -> Unit) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val height = 56.dp
    val tone = ButtonDefaults.buttonColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer)
    val lift = ButtonDefaults.buttonElevation(defaultElevation = 6.dp, pressedElevation = 6.dp, focusedElevation = 6.dp, hoveredElevation = 8.dp)
    SplitButtonLayout(
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = { onNewNote(NewNoteKind.Text) },
                modifier = Modifier.heightIn(min = height).semantics { traversalIndex = -1f },
                shapes = SplitButtonDefaults.leadingButtonShapesFor(height),
                colors = tone,
                elevation = lift,
                contentPadding = SplitButtonDefaults.leadingButtonContentPaddingFor(height),
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(SplitButtonDefaults.leadingButtonIconSizeFor(height)))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(strings.newNote, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
        },
        trailingButton = {
            SplitButtonDefaults.TrailingButton(
                checked = open,
                onCheckedChange = onOpenChange,
                modifier = Modifier.heightIn(min = height).semantics {
                    contentDescription = strings.moreWaysToStart
                    stateDescription = if (open) strings.expanded else strings.collapsed
                },
                shapes = SplitButtonDefaults.trailingButtonShapesFor(height),
                colors = tone,
                elevation = lift,
                contentPadding = SplitButtonDefaults.trailingButtonContentPaddingFor(height),
            ) {
                // The menu opens upwards, so its arrow points up, and turns over while it is open.
                val turn by animateFloatAsState(if (open) 180f else 0f, label = "create menu arrow")
                Icon(
                    Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    modifier = Modifier.size(SplitButtonDefaults.trailingButtonIconSizeFor(height)).graphicsLayer { rotationZ = turn },
                )
            }
        },
    )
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
    folders: List<Folder>,
    onViewChange: (NoteView) -> Unit,
    state: NotesPaneState,
    settings: AppSettings,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    onMenu: (() -> Unit)?,
    trash: Boolean,
    hitRow: @Composable (SearchHit, Int, Int, Modifier) -> Unit,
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
                onSearch = { query ->
                    if (query.isNotBlank() && !trash) onSettingsChange { it.withRecentSearch(query) }
                    focusManager.clearFocus()
                },
                expanded = state.searching,
                onExpandedChange = { if (it) state.searching = true else close() },
                placeholder = { Text(if (trash) strings.searchDeleted else strings.searchNotes, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
        // Closed, the bar is a step above the cards; open, results sit on the pane's own ground as cards, the
        // same in light and dark.
        colors = SearchBarDefaults.colors(
            containerColor = if (state.searching) SheafTheme.extras.ground else SheafTheme.extras.searchBar,
            // The results start with their filters; a rule under the field would only cut the page in two.
            dividerColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = margin).padding(bottom = if (state.searching) 0.dp else 8.dp),
        // The pane keeps the status bar's strip itself, so the bar can scroll away under it.
        windowInsets = WindowInsets(0),
    ) {
        SearchResults(notes, view, viewNotes, viewTitle, folders, state, settings, onSettingsChange, onViewChange, hitRow)
    }
}

/** What a search looks in: everything, or the same smart views the list's chips offer, or the list's own view. */
private enum class SearchScope { All, Pinned, Todos, Pictures, Unfiled, Folder, ThisView }

/** How many results a search asks for: a page when it shows them all, more when a scope narrows them after. */
internal fun searchLimit(narrowed: Boolean): Int = if (narrowed) 500 else 50

/**
 * The notes of [list] whose title or text holds [query] (in any case), as search hits with each match marked: how
 * the trash is searched, since the library's index leaves deleted notes out. A match deep in the text starts the
 * snippet a few words before it.
 */
internal fun searchList(list: List<NoteSummary>, query: String): List<SearchHit> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    return list.mapNotNull { note ->
        val text = rowPreview(note.preview, emptyList())
        val inTitle = matchRanges(note.title, q)
        val first = text.indexOf(q, ignoreCase = true)
        if (inTitle.isEmpty() && first < 0) return@mapNotNull null
        val cut = if (first > SNIPPET_LEAD) text.lastIndexOf(' ', first - SNIPPET_LEAD).coerceAtLeast(0) else 0
        val snippet = if (cut > 0) "…" + text.substring(cut + 1) else text
        SearchHit(note.id, note.title, inTitle, snippet, matchRanges(snippet, q), note.updatedAt)
    }
}

/** How many characters of text a trash snippet keeps before its first match. */
private const val SNIPPET_LEAD = 24

private fun matchRanges(text: String, query: String): List<IntRange> = buildList {
    var at = text.indexOf(query, ignoreCase = true)
    while (at >= 0) {
        add(at until at + query.length)
        at = text.indexOf(query, at + query.length, ignoreCase = true)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchResults(
    notes: NoteRepository,
    view: NoteView,
    viewNotes: List<NoteSummary>,
    viewTitle: String,
    folders: List<Folder>,
    state: NotesPaneState,
    settings: AppSettings,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    onViewChange: (NoteView) -> Unit,
    hitRow: @Composable (SearchHit, Int, Int, Modifier) -> Unit,
) {
    val strings = SheafTheme.strings
    val hasFolders = folders.isNotEmpty()
    var scopeFolder by remember { mutableStateOf<FolderId?>(null) }
    var settled by remember { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        if (state.query.isNotBlank() && settled.isNotBlank()) delay(150) // wait for a pause in typing
        settled = state.query
    }
    var scopeChoice by remember { mutableStateOf(SearchScope.All) }
    var period by remember { mutableStateOf<SearchPeriod?>(null) }
    val narrowed = scopeChoice != SearchScope.All || period != null
    val trash = view == NoteView.Trash
    val now by rememberNow()
    val zone = remember { TimeZone.currentSystemDefault() }
    val limit = searchLimit(narrowed)
    // The library's index leaves the trash out, so in the trash the search looks through its own list.
    val hits by remember(settled, narrowed, trash) { if (trash) flowOf(emptyList()) else notes.search(settled, limit = limit) }
        .collectAsState(initial = emptyList())
    val trashHits = remember(settled, viewNotes, trash) { if (trash) searchList(viewNotes, settled) else emptyList() }
    val scopeView = when (scopeChoice) {
        SearchScope.Pinned -> NoteView.Pinned
        SearchScope.Todos -> NoteView.Todos
        SearchScope.Unfiled -> NoteView.Unfiled
        SearchScope.Pictures -> NoteView.Pictures
        SearchScope.Folder -> scopeFolder?.let { NoteView.InFolder(it) }
        SearchScope.All, SearchScope.ThisView -> null
    }
    val inScope by remember(scopeView) { scopeView?.let { notes.view(it) } ?: flowOf(emptyList()) }.collectAsState(initial = emptyList())
    val scoped = remember(hits, trashHits, scopeChoice, inScope, viewNotes, period, now, zone) {
        val allowed: Set<NoteId>? = when (scopeChoice) {
            SearchScope.All -> null
            SearchScope.ThisView -> viewNotes.mapTo(HashSet()) { it.id }
            else -> inScope.mapTo(HashSet()) { it.id }
        }
        if (trash) {
            trashHits
        } else {
            hits.filter { hit -> (allowed == null || hit.id in allowed) && period.let { it == null || inPeriod(hit.updatedAt, it, now, zone) } }
        }
    }
    // The index stopped at its limit, so there may be more than it gave back.
    val capped = !trash && hits.size >= limit
    val ownView = view is NoteView.InFolder || view is NoteView.Tagged
    Column(Modifier.fillMaxSize()) {
        // Filter chips scope the search; none chosen looks everywhere, and tapping the chosen one again lets go.
        // One line that scrolls to the edges, so the results start high. The trash has only itself to look in.
        if (!trash) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PeriodFilterChip(period, onChoose = { period = it })
                val options = buildList {
                    add(SearchScope.Pinned to strings.pinnedSection)
                    add(SearchScope.Todos to strings.hasTodos)
                    add(SearchScope.Pictures to strings.hasPictures)
                    if (hasFolders) add(SearchScope.Unfiled to strings.notInFolder)
                    if (ownView) add(SearchScope.ThisView to strings.scopeIn(viewTitle))
                }
                if (hasFolders) {
                    FolderFilterChip(
                        folders = folders,
                        chosen = scopeFolder.takeIf { scopeChoice == SearchScope.Folder },
                        onChoose = { id ->
                            scopeFolder = id
                            scopeChoice = if (id == null) SearchScope.All else SearchScope.Folder
                        },
                    )
                }
                options.forEach { (value, label) ->
                    val on = scopeChoice == value
                    FilterChip(
                        selected = on,
                        onClick = { scopeChoice = if (on) SearchScope.All else value },
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = if (on) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                        } else {
                            null
                        },
                        modifier = Modifier.widthIn(max = 240.dp),
                    )
                }
            }
        }
        if (!trash && settled.isNotBlank()) {
            SearchSuggestions(notes, settled, folders, onPick = { picked ->
                onSettingsChange { it.withRecentSearch(settled) }
                state.closeSearch()
                onViewChange(picked)
            })
        }
        when {
            settled.isBlank() && !trash && settings.recentSearches.isNotEmpty() -> RecentSearches(
                recent = settings.recentSearches,
                onPick = { state.query = it },
                onRemove = { query -> onSettingsChange { it.copy(recentSearches = it.recentSearches.filterNot { q -> q.equals(query, ignoreCase = true) }) } },
                onClear = { onSettingsChange { it.copy(recentSearches = emptyList()) } },
            )
            settled.isBlank() -> Text(
                strings.searchHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Gutter + 8.dp, vertical = 16.dp),
            )
            scoped.isEmpty() -> EmptyState(Icons.Outlined.SearchOff, strings.results(0, settled.trim()), strings.noResultsHint)
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "count") {
                    val query = settled.trim()
                    SectionHeader(if (capped) strings.resultsAtLeast(scoped.size, query) else strings.results(scoped.size, query))
                }
                itemsIndexed(scoped, key = { _, hit -> hit.id.value }) { index, hit ->
                    hitRow(hit, index, scoped.size, Modifier.padding(horizontal = Gutter).padding(bottom = if (index < scoped.lastIndex) SegmentGap else 0.dp))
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
        // Only while a just-found note hasn't reached the library's list yet: the snippet, then the time where a
        // row puts it.
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hit.snippet.isNotBlank()) {
                    Text(
                        highlighted(hit.snippet, hit.snippetHighlights, extras.mark),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        },
    ) {
        Text(
            highlighted(hit.title.ifBlank { strings.untitled }, hit.titleHighlights, extras.mark),
            style = rowTitleStyle(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Sort order, date groups, previews, and list or gallery. Every choice is a setting, so it sticks. */
@Composable
private fun ViewOptionsButton(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, trash: Boolean) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = strings.viewOptions) }
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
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

/** Notes a phone's All notes needs before Jump back in shows over it. */
private const val JUMP_BACK_MIN = 8

/** Today's date, over All notes. */
private fun todayLine(now: Long, zone: TimeZone, strings: SheafStrings): String {
    val day = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
    return strings.todayHeader(day.dayOfWeek.isoDayNumber, day.day, day.month.number)
}

/** What the list shows while files or text from another app are over it: they will become notes. */
@Composable
private fun DropToImport() {
    val extras = SheafTheme.extras
    Box(
        Modifier
            .fillMaxSize()
            .padding(12.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(extras.dropTarget.copy(alpha = 0.94f))
            .border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraLarge),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EmptyIllustration(Icons.AutoMirrored.Outlined.NoteAdd, size = 112.dp)
            Text(SheafTheme.strings.dropToAddNotes, style = MaterialTheme.typography.titleMedium, color = extras.onDropTarget, textAlign = TextAlign.Center)
        }
    }
}

/** A search filter for one folder: a chip that opens the folder list, and names the folder once one is chosen. */
@Composable
private fun FolderFilterChip(folders: List<Folder>, chosen: FolderId?, onChoose: (FolderId?) -> Unit) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    val folder = chosen?.let { id -> folders.firstOrNull { it.id == id } }
    Box {
        FilterChip(
            selected = folder != null,
            onClick = { if (folder != null) onChoose(null) else open = true },
            label = { Text(folder?.let { strings.scopeIn(it.name) } ?: strings.inFolderFilter, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { FolderGlyph(folder, size = FilterChipDefaults.IconSize, selected = folder != null) },
            trailingIcon = { Icon(if (folder != null) Icons.Rounded.Close else Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            modifier = Modifier.widthIn(max = 240.dp),
        )
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            folderTree(folders).forEach { (option, depth) ->
                DropdownMenuItem(
                    text = { Text(option.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { FolderGlyph(option) },
                    onClick = {
                        open = false
                        onChoose(option.id)
                    },
                    modifier = Modifier.padding(start = (depth * 12).dp),
                )
            }
        }
    }
}

/** A search filter for when a note was last edited: a chip that opens the periods, and names the one chosen. */
@Composable
private fun PeriodFilterChip(chosen: SearchPeriod?, onChoose: (SearchPeriod?) -> Unit) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    val label: (SearchPeriod) -> String = {
        when (it) {
            SearchPeriod.Today -> strings.dateGroup(DateGroup.Today)
            SearchPeriod.Last7Days -> strings.last7Days
            SearchPeriod.Last30Days -> strings.last30Days
            SearchPeriod.ThisYear -> strings.thisYear
            SearchPeriod.Older -> strings.beforeThisYear
        }
    }
    Box {
        FilterChip(
            selected = chosen != null,
            onClick = { if (chosen != null) onChoose(null) else open = true },
            label = { Text(chosen?.let(label) ?: strings.anyDateFilter, maxLines = 1) },
            leadingIcon = { Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            trailingIcon = { Icon(if (chosen != null) Icons.Rounded.Close else Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
        )
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            SearchPeriod.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        open = false
                        onChoose(option)
                    },
                )
            }
        }
    }
}

/** Searches made before, newest first: tap one to search it again, or forget one or all. */
@Composable
private fun RecentSearches(recent: List<String>, onPick: (String) -> Unit, onRemove: (String) -> Unit, onClear: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                strings.recentSearches,
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TextButton(onClick = onClear) { Text(strings.clearRecentSearches) }
        }
        recent.forEach { query ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = { onPick(query) })
                    .heightIn(min = 52.dp)
                    .padding(start = Gutter + 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = colors.onSurfaceVariant)
                Text(
                    query,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                )
                IconButton(onClick = { onRemove(query) }) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.removeRecentSearch(query), tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * While typing, the tags and folders whose names hold what is typed (a leading # looks only at tags), as chips that
 * go straight to that list. The notes themselves are the results under them.
 */
@Composable
private fun SearchSuggestions(notes: NoteRepository, query: String, folders: List<Folder>, onPick: (NoteView) -> Unit) {
    val strings = SheafTheme.strings
    val tags by notes.tags.collectAsState(initial = emptyList())
    val q = query.trim()
    val tagOnly = q.startsWith("#")
    val word = q.removePrefix("#").trim()
    if (word.isEmpty()) return
    val tagHits = remember(tags, word) { tags.filter { it.label.contains(word, ignoreCase = true) }.take(MAX_SUGGESTIONS) }
    val folderHits = remember(folders, word, tagOnly) {
        if (tagOnly) emptyList() else folders.filter { it.name.contains(word, ignoreCase = true) }.take(MAX_SUGGESTIONS)
    }
    if (tagHits.isEmpty() && folderHits.isEmpty()) return
    Text(
        strings.suggestions,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = Gutter + 4.dp, top = 4.dp),
    )
    ChipFlow {
        folderHits.forEach { folder ->
            SuggestionChip(
                onClick = { onPick(NoteView.InFolder(folder.id)) },
                label = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                icon = { FolderGlyph(folder, size = SuggestionChipDefaults.IconSize) },
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
        tagHits.forEach { tag ->
            SuggestionChip(
                onClick = { onPick(NoteView.Tagged(tag.label)) },
                label = { Text(strings.tag(tag.label), maxLines = 1, overflow = TextOverflow.Ellipsis, color = SheafTheme.extras.tagText) },
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
    }
}

/** The most tags, and the most folders, a search suggests. */
private const val MAX_SUGGESTIONS = 5

/**
 * The notes Jump back in offers: unfinished checklists first, the one edited last leading, then other notes by
 * their last edit. Pinned notes have their own place, and in edit order the notes that already head the list are
 * passed over, so the three are ones the eye wouldn't land on anyway.
 */
internal fun jumpBackIn(list: List<NoteSummary>, byEdit: Boolean): List<NoteSummary> {
    val loose = list.filterNot { it.pinned }
    val head = if (byEdit) loose.sortedByDescending { it.updatedAt }.take(JUMP_BACK_COUNT).mapTo(HashSet()) { it.id } else emptySet()
    val candidates = loose.filter { it.id !in head }.sortedByDescending { it.updatedAt }
    val unfinished = candidates.filter { it.openTodos > 0 }
    return (unfinished + candidates.filter { it.openTodos == 0 }).take(JUMP_BACK_COUNT)
}

/** How many notes Jump back in offers. */
private const val JUMP_BACK_COUNT = 3
