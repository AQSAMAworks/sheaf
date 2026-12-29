// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.NoticeKind
import app.sheaf.core.designsystem.say
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.motion.elastic
import app.sheaf.core.designsystem.motion.arriving
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.windowGround
import kotlinx.datetime.yearMonth
import kotlinx.datetime.LocalDate
import app.sheaf.core.model.Experiment
import app.sheaf.core.designsystem.NoteTheme
import app.sheaf.core.designsystem.LocalUsage
import app.sheaf.core.model.Feature
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.animateDpAsState
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.SheafSnackbarHost
import app.sheaf.core.designsystem.aurora
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.DateGroup
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.noteWash
import app.sheaf.core.designsystem.hold
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.TodoItem
import app.sheaf.core.model.SearchHit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.shrinkVertically
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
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
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.movingItem
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.flow.first
import androidx.compose.ui.layout.onPlaced
import app.sheaf.feature.notes.map.MapActions
import app.sheaf.feature.notes.map.MapAsks
import app.sheaf.feature.notes.map.MapDoorway
import app.sheaf.feature.notes.map.NoteMapPane
import app.sheaf.feature.notes.map.PhoneMap
import app.sheaf.feature.notes.map.mapCardHeight
import app.sheaf.feature.notes.map.mapFades
import app.sheaf.feature.notes.map.outOfReach
import app.sheaf.feature.notes.map.underMap

/**
 * The list of notes in one [view], with everything done to notes from a list.
 *
 * At the top, the view's name and count (and, in a folder, chips for the folders inside it), then the pinned notes and the rest
 * under date headings, as a list or a gallery. The smart views themselves are the drawer's and the rail's. A swipe pins or trashes a note (with Undo), a long press starts picking
 * notes for a bulk action, and in the trash every note counts down to its deletion.
 *
 * On a [phone] the list runs edge to edge behind round buttons at the top (the menu, through [onMenu], and the view's
 * options) and a dock under the thumb, with the to-dos, search and the new-note button (see [PhoneDock]); picking
 * notes and searching take the dock's place. Wider windows keep a search bar over the list, and the drawer or the
 * rail beside it has the rest. [onTrashed] runs before notes
 * go to the trash or are deleted for good, so an editor showing one closes first. The writes that answer with a
 * snackbar and Undo run in [actionScope], so they outlive the pane when a note covers it on a phone.
 * [singleColumnGallery] lays the gallery out as one column of wider cards, for a pane that sits beside a note.
 *
 * The calendar is this same list under a month's days ([CalendarLead]): the notes of the picked day, or of the month, so
 * they swipe, are picked and dragged as anywhere else. A folder with a colour is
 * shown in it on a phone; between two other panes it would be a tinted strip.
 *
 * A phone's [map] lies over the list and under its dock, so opening it goes nowhere: the rows become its sheets, and the
 * sheets rows again. Two fingers coming together on the list open it too.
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
    onTrashed: (Set<NoteId>) -> Unit = {},
    actionScope: CoroutineScope? = null,
    singleColumnGallery: Boolean = false,
    phone: Boolean = false,
    onImport: ((List<String>) -> Unit)? = null,
    onManageFolders: (() -> Unit)? = null,
    map: PhoneMap? = null,
    /** What Sheaf itself has to say, over all the notes. */
    news: (@Composable (Modifier) -> Unit)? = null,
) {
    val strings = SheafTheme.strings
    val paneScope = rememberCoroutineScope()
    val scope = actionScope ?: paneScope
    // What was last read of this list shows in the first frame: the app's first, and the one that comes back from a note.
    // Another view starts anew: its first frame is never the notes of the one before it. In another order it is the same
    // notes, which stay until they are sorted.
    val cards = LocalNoteCards.current
    val covered = remember(cards) { { cards?.waits == true } }
    val loaded by key(view) {
        remember(settings.sort) { notes.view(view, settings.sort).settlingWhile(covered) }.collectAsState(initial = remember { notes.lastSeen(view, settings.sort) })
    }
    val folders by remember(notes) { notes.folders.settlingWhile(covered) }.collectAsState(initial = remember { notes.lastFolders })
    val folderMap = remember(folders) { folders.associateBy { it.id } }
    val now by rememberNow()
    val zone = remember { TimeZone.currentSystemDefault() }
    val trash = view == NoteView.Trash
    val todos = view == NoteView.Todos
    val calendar = view == NoteView.Calendar
    val today = dayOf(now, zone)
    val byDay = remember(loaded, calendar, zone) { if (calendar) notesByDay(loaded.orEmpty(), zone) else emptyMap() }
    val pickedDay = state.calendar.day
    val month = state.calendar.month(today)
    val list = remember(loaded, byDay, calendar, pickedDay, month) {
        when {
            !calendar || loaded == null -> loaded
            pickedDay != null -> byDay[pickedDay].orEmpty()
            else -> byDay.filterKeys { it.yearMonth == month }.values.flatten()
        }
    }
    val gallery = settings.defaultView == LibraryLayout.Gallery && !trash && !todos
    // Notes whose to-dos are ticked from here: on their rows and cards, on a pinned card or in the To-dos view.
    val checkedToBottom by rememberUpdatedState(settings.checkedToBottom)
    val ticks = remember(notes, view) { TodoTicks(notes, scope) { checkedToBottom } }
    val current = list.orEmpty().let { if (trash || todos) it else ticks.steady(it, settings.sort == NoteSort.Edited && !calendar) }
    // The trash, the to-dos and the calendar have an order of their own.
    val arrangeable = !trash && !todos && !calendar && settings.sort == NoteSort.Manual && !state.selecting && !state.searching
    val arranging = state.arranging && arrangeable
    val startArranging = {
        state.clearSelection()
        state.arranging = true
    }
    LaunchedEffect(settings.sort) { if (settings.sort != NoteSort.Manual) state.arranging = false }
    val sections = remember(current, view, settings.sort, settings.groupByDate, now / DAY_MS) {
        if (calendar) {
            daySections(current, zone, headings = pickedDay == null)
        } else {
            noteSections(current, view, settings.sort, settings.groupByDate, now, zone)
        }
    }
    // Folded pinned notes are out of sight, so the arrow keys and Select all pass them by.
    LaunchedEffect(sections, state.arrangement.carried) { state.arrangement.heard(noteGroups(sections)) }
    LaunchedEffect(arranging) { if (!arranging) state.arrangement.end() }
    val latestSections by rememberUpdatedState(sections)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val ordered = remember(sections, state.pinnedCollapsed) { sections.filterNot { it.folded(state) }.flatMap { it.notes } }
    // On a phone, All notes shows its pinned notes as a carousel across the top instead of a section of rows.
    val carousel = phone && view == NoteView.All && !state.searching && !arranging && sections.any { it.title == SectionTitle.Pinned }
    val shownSections = if (carousel) sections.filterNot { it.title == SectionTitle.Pinned } else sections
    val pinnedNotes = if (carousel) sections.first { it.title == SectionTitle.Pinned }.notes else emptyList()
    if (todos) {
        val library by remember(notes) { notes.notes }.collectAsState(initial = null)
        remember(ticks, current, library) { ticks.take(current, library) }
    }
    // A hold on a note lifts it, to be carried to another place in its list. One of several picked notes goes with the
    // others instead, and a list with an order of its own keeps it.
    val movable = !trash && !todos && !calendar && !state.searching && !arranging && current.size > 1
    val groups = remember(sections) { noteGroups(sections) }
    val liftsNote: (NoteId) -> Boolean = { note ->
        movable && (state.selection.all { it == note } || note in state.selection && groups.any { it.containsAll(state.selection) })
    }
    val gathering = remember { Gathering() }
    val gatherFrom = remember { arrayOf<(List<NoteId>) -> Unit>({}) }
    val noteDrag = if (trash || arranging) null else rememberNoteDrag(notes, state, current, staysInList = { liftsNote(it) || state.sweptFrom == it }, onGather = { gatherFrom[0](it) })
    // The pinned cards lie outside the list that is put in order, so theirs is a drag to elsewhere from the start.
    val pinnedDrag = if (!carousel) null else rememberNoteDrag(notes, state, current, staysInList = { state.sweptFrom == it }, onGather = { gatherFrom[0](it) })
    val dragState = LocalLibraryDrag.current
    val inHand = state.arrangement.carried
    val minis = rememberMiniNotes(notes, remember(current, state.selection, inHand, dragState?.payload) {
        val wanted = (listOfNotNull(inHand) + dragState?.payload?.ids.orEmpty() + state.selection.reversed()).distinct()
        val known = current.associateBy { it.id }
        wanted.mapNotNull(known::get)
    })
    SideEffect { dragState?.minis = minis }
    val dragging = LocalLibraryDrag.current?.payload != null
    // With the last to-do ticked here, its note's card stays, struck through, rather than the empty message.
    val empty = list != null && current.isEmpty() && !(todos && ticks.shown.isNotEmpty())
    // Out of sight, or beside another note, the list may go by what was edited last again.
    LaunchedEffect(ticks, openNote) { snapshotFlow { covered() || openNote != null }.collect { if (it) ticks.letGo() } }
    // The shell reads this to keep the space beside an empty list quiet, so the list's own message is the only one.
    LaunchedEffect(empty) { state.listEmpty = empty }

    var folderDialog by remember { mutableStateOf<FolderDialog?>(null) }
    var moving by remember { mutableStateOf<Set<NoteId>?>(null) }
    var deleting by remember { mutableStateOf<Set<NoteId>?>(null) }
    val actions = remember(notes, snackbar, strings, scope) { NoteActions(notes, snackbar, strings, scope) }
    val folderWrites = rememberFolderWrites(notes, snackbar, scope)
    // On a phone: what the dock needs to know, and whether it is there.
    val docked = phone && !state.selecting && !state.searching && !arranging
    val everything by remember(phone) { if (phone) notes.notes.settlingWhile(covered) else flowOf(emptyList()) }
        .collectAsState(initial = remember { if (phone) notes.lastSeen(NoteView.All).orEmpty() else emptyList() })
    // In a long library, notes the eye wouldn't land on anyway; elsewhere simply the ones edited last.
    val resume = remember(everything, view, settings.sort) {
        if (view == NoteView.All && everything.size > JUMP_BACK_MIN) {
            jumpBackIn(everything, byEdit = settings.sort == NoteSort.Edited, count = PEEK_ROWS)
        } else {
            everything.sortedByDescending { it.updatedAt }.take(PEEK_ROWS)
        }
    }
    val calendarPlace = phone && DockItem.Calendar in settings.dock.shown
    val ahead = remember(everything, calendarPlace, today, strings) {
        if (calendarPlace) todayAndNext(everything, now, zone, PEEK_ROWS).map { it to dayName(dayOf(it.date, zone), today, strings) } else emptyList()
    }
    val nextTodos = if (phone && DockItem.Todos in settings.dock.shown) rememberNextTodos(notes, everything) else emptyList()
    // While searching, every note in the library, so a result shows its folder, checklist and picture like a row.
    val library by remember(state.searching, trash) { if (state.searching && !trash) notes.notes else flowOf(emptyList()) }
        .collectAsState(initial = emptyList())

    // Notes that leave the list leave the selection too; nothing is dropped before the list has loaded.
    LaunchedEffect(list) {
        val ids = list?.mapTo(HashSet<NoteId>()) { it.id } ?: return@LaunchedEffect
        if (state.selection.any { it !in ids }) state.select(state.selection.filter { it in ids })
    }
    LaunchedEffect(docked) { if (!docked) state.dock.dismiss() }
    // Once the list has been shown, whatever comes later is simply there.
    LaunchedEffect(view, list == null) {
        if (list == null) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        state.arrival.end()
    }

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
    // The list's name moves up into the top bar once its large title has gone under it.
    val pastTitle = with(LocalDensity.current) { 44.dp.roundToPx() }
    val titleGone by remember(state, gallery, pastTitle) {
        derivedStateOf {
            if (gallery) {
                state.gridState.firstVisibleItemIndex > 0 || state.gridState.firstVisibleItemScrollOffset > pastTitle
            } else {
                state.listState.firstVisibleItemIndex > 0 || state.listState.firstVisibleItemScrollOffset > pastTitle
            }
        }
    }
    val toTop: () -> Unit = { paneScope.launch { if (gallery) state.gridState.animateScrollToItem(0) else state.listState.animateScrollToItem(0) } }
    val pinPicked: (Boolean) -> Unit = { pin ->
        val ids = state.selection
        scope.launch { ids.forEach { notes.setPinned(it, pin) } }
        state.clearSelection()
    }
    val duplicatePicked = {
        val ids = state.selection
        scope.launch { ids.forEach { notes.duplicate(it) } }
        state.clearSelection()
    }
    val restorePicked = {
        actions.restore(state.selection)
        state.clearSelection()
    }
    // A locked note's words aren't copied from a list, so neither is a selection holding one.
    val copyable = current.none { it.details.locked && it.id in state.selection }
    // Of none picked, as while the bar leaves, nothing is said to be pinned.
    val allPinned = state.selecting && state.selection.all { id -> current.firstOrNull { it.id == id }?.pinned == true }
    val byId by remember(library, current) { lazy(LazyThreadSafetyMode.NONE) { (library + current).associateBy { it.id } } }
    val mark = SheafTheme.extras.mark
    val onMark = SheafTheme.extras.onMark
    // A result is the same row as in the list, its matches marked: folder, checklist and picture in
    // the library, the countdown and Restore in the trash.
    // Opening a result keeps what was searched for, so it is one tap away next time.
    val onOpen: (NoteId) -> Unit = { id ->
        val query = state.query
        if (query.isNotBlank() && !trash) onSettingsChange { it.withRecentSearch(query) }
        // Back from the note closes the note, not months left open under it.
        state.calendar.choosing = false
        onOpen(id)
    }
    val hitRow: @Composable (SearchHit, Int, Int, Modifier) -> Unit = { hit, index, count, mod ->
        val note = byId[hit.id]
        val title = highlighted(hit.title.ifBlank { note?.headline.orEmpty().ifBlank { strings.untitled } }, hit.titleHighlights, mark, onMark)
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
                day = ownDay(note, now, zone, strings),
                showPreview = true,
                selecting = false,
                selected = false,
                active = note.id == openNote,
                onClick = { onOpen(note.id) },
                onLongClick = null,
                modifier = mod,
                titleText = title,
                previewText = hit.snippet.take(snippetEnd(hit.snippet, hit.snippetHighlights, note.tags)).takeIf { it.isNotBlank() }?.let { highlighted(it, hit.snippetHighlights, mark, onMark) },
            )
        }
    }

    val mapOpen = map?.open == true
    // What floats over a phone's list lies over the whole pane.
    ColoredPane((view as? NoteView.InFolder)?.takeIf { phone }?.let { folderMap[it.id]?.color }, if (map != null) modifier.onPlaced { map.state.origin = it } else modifier) {
        val page = rememberGlassScene()
        val glass = phone && glassChosen
        if (map != null) MapDoorway(map, cards)
        Scaffold(
            // On a phone the controls float over the list, so their glass looks through to it.
            // A note that is carried is picked no more, and still is no time for the map.
            modifier = (if (map != null) Modifier.underMap(map, docked && !trash && inHand == null, view, cards) else Modifier).then(if (glass) Modifier.fillMaxSize().glassScene(page).aurora(SheafTheme.extras.ground) else Modifier.fillMaxSize()),
            containerColor = onWindowGround,
            // A phone's list draws behind the system bars and keeps clear of them itself.
            contentWindowInsets = if (phone) WindowInsets(0) else WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
            topBar = {
                if (phone) return@Scaffold
                Box(Modifier.windowGround().windowInsetsPadding(WindowInsets.statusBars)) {
                    if (state.selecting) {
                        SelectionBar(
                            count = state.selection.size,
                            trash = trash,
                            allPinned = allPinned,
                            onClear = state::clearSelection,
                            onSelectAll = { state.select(ordered.map { it.id }) },
                            onPin = pinPicked,
                            onMove = { moving = state.selection },
                            onTrash = { trashNotes(state.selection) },
                            onDuplicate = if (copyable) duplicatePicked else null,
                            onRestore = restorePicked,
                            onDeleteForever = { deleteForever(state.selection) },
                        )
                    } else if (arranging) {
                        ArrangeBar({ state.arranging = false }, Modifier.align(Alignment.Center).padding(horizontal = Gutter, vertical = 8.dp))
                    } else {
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
                            onArrange = startArranging,
                        )
                    }
                }
            },
        ) { padding ->
            val focusManager = LocalFocusManager.current
            val keys = Modifier.onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || state.searching || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
                    return@onPreviewKeyEvent false
                }
                if (calendar && (event.key == Key.PageUp || event.key == Key.PageDown)) {
                    state.calendar.stepMonths(if (event.key == Key.PageUp) -1 else 1, today)
                    return@onPreviewKeyEvent true
                }
                // The calendar's days take the arrows while they have the keyboard.
                if (calendar && state.calendar.focused && event.key != Key.Delete) return@onPreviewKeyEvent false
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
            // The first row starts under a phone's top buttons, and the last scrolls clear of its dock.
            val top = if (phone) phoneTopRoom() else 0.dp
            val bottom = if (phone) phoneBottomRoom() + 24.dp else 24.dp
            val room = remember(state, gallery, rtl) {
                ArrangeRoom(
                    state = state,
                    gallery = gallery,
                    rtl = rtl,
                    sections = { noteGroups(state.arrangement.arranged(latestSections)) },
                    onPlace = { note, after, before -> scope.launch { notes.arrange(note, after, before) } },
                )
            }
            val dragOut = remember { NoteDragOut() }
            val library = LocalLibraryDrag.current
            var listTop by remember { mutableFloatStateOf(0f) }
            val hold = HoldToCarry(
                lifts = liftsNote,
                holds = { state.holds },
                onHeld = { id ->
                    state.hold(id)
                    current.firstOrNull { it.id == id }?.let { note -> noteDrag?.let { dragOut.prepare(it(note)) } }
                },
                onLifted = {
                    library?.lifted = it && phone
                    // Taken out, it goes on to the folders from where it was.
                    if (it || library?.payload == null) {
                        library?.nearing = 0f
                        library?.fingerY = Float.NaN
                    }
                },
                onNearing = { at, near ->
                    library?.nearing = near
                    library?.fingerY = listTop + at.y
                },
                // The hold picked the note, as it does when it is let go where it is.
                onCarried = state::clearSelection,
                with = { note -> state.selection.takeIf { it.size > 1 }?.let { picked -> latestSections.flatMap { it.notes }.map { it.id }.filter { it in picked && it != note } }.orEmpty() },
                gathering = gathering,
                onPlaced = {
                    val listed = noteGroups(state.arrangement.arranged(latestSections)).flatten()
                    actions.arrange(listed, settings.sort, onSettingsChange)
                },
                onTakenOut = { id, at ->
                    current.firstOrNull { it.id == id }?.let { note ->
                        noteDrag?.let {
                            // They are together already.
                            val gather = gatherFrom[0]
                            gatherFrom[0] = {}
                            dragOut.start(it(note), at)
                            gatherFrom[0] = gather
                        }
                    }
                },
            ).takeIf { movable }
            // The platform draws the notes under the finger by itself; what is seen here is the others coming to it.
            gatherFrom[0] = { ids ->
                val slots = room.slots().associate { it.note to it.at }
                slots[ids.first()]?.let { held -> gathering.begin(ids, ids.map(slots::get), held.center, handed = true) }
            }
            val sweep = remember(room) {
                SweepRoom(
                    order = { room.sections().flatten() },
                    noteAt = { at -> room.slots().firstOrNull { at in it.at }?.note },
                    along = { at -> at.y to room.height },
                    scrollBy = room::scrollBy,
                )
            }
            BoxWithConstraints(
                Modifier.fillMaxSize().padding(padding).then(keys).then(importTarget).onGloballyPositioned { listTop = it.positionInRoot().y }.noteDragOut(dragOut).arrangesNotes(room, arranging, hold).sweepsNotes(state, sweep),
            ) {
                // A narrow pane at a large font size: rows keep their title to a line and put a picture under the text.
                val tight = maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f) < 300.dp
                val lead: @Composable () -> Unit = {
                    CalendarLead(
                        state = state.calendar,
                        days = byDay,
                        folders = folderMap,
                        weekStart = firstWeekday(settings.weekStart),
                        today = today,
                        shown = current.size,
                        loaded = list != null,
                        onNewNote = { onNewNote(NewNoteKind.Text) },
                        wheelTurns = {
                            if (gallery) {
                                state.gridState.firstVisibleItemIndex == 0 && state.gridState.firstVisibleItemScrollOffset == 0
                            } else {
                                state.listState.firstVisibleItemIndex == 0 && state.listState.firstVisibleItemScrollOffset == 0
                            }
                        },
                        takeFocus = !phone && !state.searching,
                    )
                }
                val header: @Composable (Dp) -> Unit = { inset ->
                    if (calendar) lead() else PaneHeader(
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
                        large = phone,
                        today = if (view == NoteView.All) todayLine(now, zone, strings) else null,
                        onArrange = startArranging.takeIf { arrangeable && !arranging && current.size > 1 },
                    )
                }
                val chips: (@Composable () -> Unit)? = subfolderChips(view, folders, onViewChange)
                // A row or card drags (onto a folder, Pinned or the trash, or out of the app as Markdown), and on a
                // phone it is the container the note grows out of.
                val carry: @Composable (NoteSummary) -> Modifier = { note ->
                    Modifier
                        .then(noteDrag?.let { Modifier.noteDragSource(enabled = true, callbacks = it(note)) } ?: Modifier)
                        .noteContainer(note.id.takeIf { phone && !state.searching }, noteWash(washColor(note)), if (gallery || todos) 16.dp else 6.dp)
                }
                val todosOf: (NoteSummary, Int) -> (@Composable () -> Unit)? = { note, count ->
                    if (!settings.todosInLists || note.details.locked || !ticks.onCard(note)) null else ({ CardTodos(note, notes, ticks, count, enabled = !state.selecting) })
                }
                val rowFor: @Composable (NoteSummary, Int, Int, Modifier, Modifier) -> Unit = { note, index, count, still, mod ->
                    val time = if (calendar) timeOfDay(note, zone, strings) else noteTime(note, settings.sort == NoteSort.Created, now, zone, strings)
                    // The calendar lists a note under its day already.
                    val day = if (calendar) null else ownDay(note, now, zone, strings)
                    val click = { if (state.selecting) state.toggle(note.id) else onOpen(note.id) }
                    val lifted by remember(note.id) { derivedStateOf { state.arrangement.carried == note.id } }
                    if (arranging) {
                        ArrangeItem(note.id, noteName(note, strings), room, mod, still) {
                            if (gallery) {
                                val folder = folderLabel(note, folderMap, (view as? NoteView.InFolder)?.id)
                                GalleryCard(note, notes, time, folder, selecting = false, selected = false, active = false, onClick = {}, onLongClick = {}, wide = singleColumnGallery, folder = note.folder?.let(folderMap::get), day = day, handle = true)
                            } else {
                                val line = listOfNotNull(time, folderLabel(note, folderMap, (view as? NoteView.InFolder)?.id)).joinToString(PREVIEW_SEPARATOR)
                                ArrangeRow(note, index, count, line, lifted = lifted)
                            }
                        }
                    } else if (gallery) {
                        val card: @Composable (Modifier) -> Unit = { cardModifier -> GalleryCard(
                            note = note,
                            notes = notes,
                            time = time,
                            folderName = folderLabel(note, folderMap, (view as? NoteView.InFolder)?.id),
                            selecting = state.selecting,
                            selected = note.id in state.selection,
                            active = note.id == openNote && !state.selecting,
                            onClick = click,
                            onLongClick = { state.hold(note.id) },
                            modifier = cardModifier.then(carry(note)),
                            wide = singleColumnGallery,
                            folder = note.folder?.let(folderMap::get),
                            day = day,
                            todos = todosOf(note, 3),
                        ) }
                        // A card swipes like a row does: towards the end to pin, towards the start to the trash.
                        SwipeActionsRow(
                            pinned = note.pinned,
                            enabled = phone && !dragging && !state.selecting,
                            shape = MaterialTheme.shapes.largeIncreased,
                            onPin = { actions.pin(note.id, !note.pinned) },
                            onTrash = { trashNotes(setOf(note.id)) },
                            preview = state.swipePreview?.takeIf { it.first == note.id }?.second,
                            modifier = Modifier.carriedAbout(note.id, room, still).then(mod).semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction(if (note.pinned) strings.unpin else strings.pin) { actions.pin(note.id, !note.pinned); true },
                                    CustomAccessibilityAction(strings.moveToTrash) { trashNotes(setOf(note.id)); true },
                                )
                            },
                        ) { card(Modifier) }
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
                            onToggle = { state.hold(note.id) },
                            onRestore = { actions.restore(setOf(note.id)) },
                            onDeleteForever = { deleteForever(setOf(note.id)) },
                            modifier = still.then(mod),
                        )
                    } else {
                        SwipeableNoteRow(
                            note = note,
                            notes = notes,
                            // Off the page, it has corners of its own.
                            index = if (lifted) 0 else index,
                            count = if (lifted) 1 else count,
                            time = time,
                            folderName = folderLabel(note, folderMap, (view as? NoteView.InFolder)?.id),
                            folder = note.folder?.let(folderMap::get),
                            day = day,
                            settings = settings,
                            selecting = state.selecting,
                            selected = note.id in state.selection,
                            active = note.id == openNote,
                            onClick = click,
                            onLongClick = { state.hold(note.id) },
                            onPin = { actions.pin(note.id, !note.pinned) },
                            onTrash = { trashNotes(setOf(note.id)) },
                            modifier = Modifier.carriedAbout(note.id, room, still).then(mod),
                            lifted = lifted,
                            rowModifier = carry(note),
                            tight = tight,
                            swipeable = phone && !dragging,
                            preview = state.swipePreview?.takeIf { it.first == note.id }?.second,
                            todos = todosOf(note, 2),
                        )
                    }
                }
                // Every layout already shows a new-note button (the floating one, the rail's or the drawer's), so
                // an empty list only says what goes here.
                // On a phone, where nothing sits beside it, an empty library or folder also offers the templates.
                val emptyContent: @Composable () -> Unit = {
                    EmptyList(view, strings, onTemplates = if (phone) ({ state.choosingTemplate = true }) else null)
                }
                // The pinned carousel, over the rest of a phone's All notes.
                val leadIn: (@Composable () -> Unit)? = if (!carousel) {
                    null
                } else {
                    {
                        Column(Modifier.arriving(state.arrival, 0)) {
                            PinnedHeader(collapsed = state.pinnedCollapsed, count = pinnedNotes.size, inset = Gutter) {
                                state.pinnedCollapsed = !state.pinnedCollapsed
                            }
                            AnimatedVisibility(!state.pinnedCollapsed, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                PinnedCarousel(
                                    pinned = pinnedNotes,
                                    notes = notes,
                                    ticks = ticks,
                                    folders = folderMap,
                                    onOpen = onOpen,
                                    state = state,
                                    drag = pinnedDrag,
                                )
                            }
                        }
                    }
                }
                val sectionHeading: @Composable (NoteSection, SectionTitle, Dp) -> Unit = { section, title, inset ->
                    if (title == SectionTitle.Pinned && !arranging) {
                        PinnedHeader(collapsed = state.pinnedCollapsed, count = section.notes.size, inset = inset) {
                            state.pinnedCollapsed = !state.pinnedCollapsed
                        }
                    } else {
                        // The gallery's own 12dp between items already sets a heading off from the cards.
                        if (gallery) SectionHeader(sectionTitle(title, strings, today), inset = inset, top = 12.dp, bottom = 0.dp) else SectionHeader(sectionTitle(title, strings, today), inset = inset, top = if (calendar && section == sections.first()) 4.dp else 20.dp)
                    }
                }
                // Cards stay at least 156dp wide at the default font size, wider as the font grows: two columns on
                // a phone from 360dp up, one on the smallest or with large text.
                // What each note's turn is as a list arrives: the pinned carousel over them goes first.
                val orderOf = remember(shownSections, carousel) {
                    shownSections.asSequence().flatMap { it.notes }.take(ARRIVING).withIndex().associate { (i, note) -> note.id to i + if (carousel) 2 else 0 }
                }
                val saying = news.takeIf { view == NoteView.All && list != null && !state.selecting && !state.searching && !arranging }
                val cardWidth = 156.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                // A list of its own for each view: in one that went on, the rows of the last would fade out among the new ones.
                key(view) {
                    if (gallery) {
                        LazyVerticalStaggeredGrid(
                            columns = if (singleColumnGallery) StaggeredGridCells.Fixed(1) else StaggeredGridCells.Adaptive(cardWidth),
                            state = state.gridState,
                            contentPadding = PaddingValues(start = Gutter, end = Gutter, top = top, bottom = bottom),
                            verticalItemSpacing = 12.dp,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.elastic().fillMaxSize(),
                        ) {
                            fullLine("header") { Box(Modifier.bleed(Gutter)) { header(Gutter) } }
                            if (chips != null) fullLine("chips") { Box(Modifier.bleed(Gutter)) { chips() } }
                            if (saying != null) fullLine("news") { saying(Modifier) }
                            if (leadIn != null) fullLine("lead-in") { Box(Modifier.bleed(Gutter)) { leadIn() } }
                            if (empty) fullLine("empty") { emptyContent() }
                            state.arrangement.arranged(shownSections).forEach { section ->
                                section.title?.let { title -> fullLine("title:${section.key}") { sectionHeading(section, title, 0.dp) } }
                                if (arranging || !section.folded(state)) {
                                    items(section.notes, key = { it.id.value }) { note -> rowFor(note, 0, 1, movingItem(), Modifier.arriving(state.arrival, orderOf[note.id] ?: 0)) }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = state.listState,
                            contentPadding = PaddingValues(top = top, bottom = bottom),
                            modifier = Modifier.elastic().fillMaxSize(),
                        ) {
                            item(key = "header", contentType = "header") { header(Gutter) }
                            if (chips != null) item(key = "chips", contentType = "chips") { chips() }
                            if (saying != null) item(key = "news", contentType = "news") { saying(movingItem().padding(horizontal = Gutter)) }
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
                                    onLongClick = { state.hold(note.id) },
                                    onPaint = if (Experiment.PaintTicks in settings.experiments) ({ items, done -> actions.paint(note.id, items, done, ticks) }) else null,
                                    dates = settings.doneDates,
                                    modifier = movingItem().arriving(state.arrival, ticks.shown.indexOfFirst { it.id == note.id }).padding(horizontal = Gutter).padding(top = 12.dp).then(carry(note)),
                                )
                            } else state.arrangement.arranged(shownSections).forEach { section ->
                                section.title?.let { title ->
                                    item(key = "title:${section.key}", contentType = "section") { sectionHeading(section, title, Gutter) }
                                }
                                if (arranging || !section.folded(state)) noteItems(section.notes) { note, index, count ->
                                    rowFor(
                                        note,
                                        index,
                                        count,
                                        movingItem(),
                                        Modifier
                                            .arriving(state.arrival, orderOf[note.id] ?: 0)
                                            .padding(horizontal = Gutter)
                                            .padding(bottom = if (index < count - 1) SegmentGap else 0.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (state.searching && !phone) Box(Modifier.fillMaxSize().windowGround())
                GatheringLayer(gathering, minis, Modifier.fillMaxSize())
                if (importing) DropToImport()
                if (!phone) SheafSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                clearFocusOnSelect(state, focusManager)
            }
        }
        if (map != null && (mapOpen || map.state.inSight)) {
            NoteMapPane(
                map.state,
                open = mapOpen,
                asks = MapAsks(
                    onOpen = onOpen,
                    actions = remember(notes, snackbar, strings, scope) { MapActions(notes, snackbar, strings, scope) },
                    onClose = map.onClose,
                ),
                top = phoneTopRoom(),
                bottom = phoneBottomRoom() + 12.dp,
                enters = true,
            )
        }
        if (phone) CompositionLocalProvider(LocalGlassScene provides page) {
            val folder = (view as? NoteView.InFolder)?.let { folderMap[it.id] }
            val title = viewTitle(view, folderMap, strings)
            // The map has buttons of its own in this place, and the list's fades aren't laid over it. They give way to each
            // other as the map comes and goes; while it is where the app is, only its own answer.
            val overList by remember(map?.state) { derivedStateOf { map == null || map.state.door.value < 1f } }
            if (!mapOpen || overList) PhoneTopBar(
                modifier = Modifier.mapFades(map).then(if (mapOpen) Modifier.outOfReach() else Modifier),
                title = if (calendar) pickedDay?.let { dayName(it, today, strings) } ?: monthTitle(month, strings) else title,
                titleIcon = if (view == NoteView.All) null else ({ Icon(viewIcon(view, folder, selected = true), contentDescription = null, tint = folderTint(folder), modifier = Modifier.size(20.dp)) }),
                showTitle = titleGone,
                selected = state.selection.size,
                onMenu = { onMenu?.invoke() },
                onTitle = toTop,
                onClear = state::clearSelection,
                onSelectAll = { state.select(ordered.map { it.id }) },
            ) { ViewOptionsButton(settings, onSettingsChange, trash, round = true, ordered = !calendar, onArrange = startArranging.takeIf { !todos }) }
            if (!mapOpen || overList) DockFade(Modifier.align(Alignment.BottomCenter).mapFades(map))
            ArrangeDock(arranging, onDone = { state.arranging = false }, modifier = Modifier.align(Alignment.BottomCenter))
            SelectionDock(
                visible = state.selecting,
                trash = trash,
                allPinned = allPinned,
                onPin = pinPicked,
                onMove = { moving = state.selection },
                onDuplicate = if (copyable) ({ duplicatePicked() }) else null,
                onTrash = { trashNotes(state.selection) },
                onRestore = { restorePicked() },
                onDeleteForever = { deleteForever(state.selection) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            PhoneSearch(state, trash, onSubmit = { query -> if (query.isNotBlank() && !trash) onSettingsChange { it.withRecentSearch(query) } }) {
                SearchResults(notes, view, current, title, folders, state, settings, onSettingsChange, onViewChange, hitRow, filtersLast = true)
            }
            // Over the fade and over the results of a search, clear of what is under the thumb.
            val cardUp = mapOpen && map?.state?.chosen != null
            ListNotices(snackbar, covered, Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = phoneBottomRoom() + if (cardUp) mapCardHeight() + 12.dp else 0.dp))
            PhoneDock(
                state = state,
                layout = settings.dock,
                view = view,
                title = title,
                folder = folder,
                library = everything,
                resume = resume,
                nextTodos = nextTodos,
                next = ahead,
                recentSearches = settings.recentSearches,
                visible = docked && map?.state?.searching != true,
                onView = { if (it == view && !mapOpen) toTop() else onViewChange(it) },
                onOpen = onOpen,
                onTick = { note, item -> actions.tick(note.id, item, checkedToBottom) },
                onNewNote = onNewNote,
                onTemplates = { state.choosingTemplate = true },
                map = map,
            )
        }
    }

    FolderDialogs(notes, folderWrites, folderDialog, onDone = { folderDialog = null }, onDeleted = { onViewChange(NoteView.All) })

    moving?.let { ids ->
        val from = ids.mapNotNull { id -> current.firstOrNull { it.id == id } }.associate { it.id to it.folder }
        val places = from.values.distinct()
        FolderPickerSheet(
            notes = notes,
            current = places.singleOrNull(),
            mixed = places.size > 1,
            onPick = { folder ->
                moving = null
                state.clearSelection()
                actions.move(from, folder)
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

@Composable
private fun clearFocusOnSelect(state: NotesPaneState, focusManager: FocusManager) {
    LaunchedEffect(state.selecting) { if (state.selecting) focusManager.clearFocus() }
}

/** The first notes of a list, which is all that is on screen as it arrives. */
private const val ARRIVING = 16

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
        val result = snackbar.say(strings.movedToTrash(ids.size), action = strings.undoAction, kind = NoticeKind.Trashed)
        if (result) ids.forEach { notes.restore(it) }
    }

    fun restore(ids: Set<NoteId>) = scope.launch {
        ids.forEach { notes.restore(it) }
        val result = snackbar.say(strings.restoredCount(ids.size), action = strings.undoAction, kind = NoticeKind.Restored)
        if (result) ids.forEach { notes.trash(it) }
    }

    fun deleteForever(ids: Set<NoteId>) = scope.launch { ids.forEach { notes.deleteForever(it) } }

    /** Pins or unpins one note from its swipe, with Undo. */
    fun pin(id: NoteId, pin: Boolean) = scope.launch {
        notes.setPinned(id, pin)
        val result = snackbar.say(if (pin) strings.pinnedCount(1) else strings.unpin, action = strings.undoAction, kind = NoticeKind.Pinned)
        if (result) notes.setPinned(id, !pin)
    }

    /** Ticks a to-do without opening its note, with Undo. */
    fun tick(id: NoteId, item: TodoItem, toBottom: Boolean) = scope.launch {
        notes.tick(id, item.block, done = true, toBottom = toBottom)
        val result = snackbar.say(strings.ticked(item.text), action = strings.undoAction)
        if (result) notes.tick(id, item.block, done = false, toBottom = toBottom)
    }

    /** Sets the boxes a slide went over, with one Undo for them all; a single one is undone as it was done, by a tap. */
    fun paint(id: NoteId, items: List<TodoItem>, done: Boolean, ticks: TodoTicks) {
        ticks.set(id, items, done)
        if (items.size < 2) return
        scope.launch {
            val said = if (done) strings.tickedCount(items.size) else strings.untickedCount(items.size)
            val result = snackbar.say(said, action = strings.undoAction)
            if (result) ticks.set(id, items, !done)
        }
    }

    fun emptyTrash() = scope.launch { notes.emptyTrash() }

    /** Moves the notes to [folder], each from the folder it is in ([from]), where Undo puts it back. */
    fun move(from: Map<NoteId, FolderId?>, folder: FolderId?) = scope.launch {
        notes.moveNotes(from.keys, folder)
        // Read now, as the folder may have been made for this.
        val name = if (folder == null) strings.noFolder else notes.folders.first().firstOrNull { it.id == folder }?.name ?: strings.folder
        val result = snackbar.say(strings.movedToFolder(name), action = strings.undoAction, kind = NoticeKind.Moved)
        if (result) from.forEach { (id, was) -> notes.moveNote(id, was) }
    }

    /**
     * Keeps a list as it was put by hand: [listed] is all of it, top to bottom, and it was sorted by [sort] until now.
     * From here on it stays in that order. Undo gives back both.
     */
    fun arrange(listed: List<NoteId>, sort: NoteSort, onSettingsChange: ((AppSettings) -> AppSettings) -> Unit) = scope.launch {
        // The order comes first, so the list never shows an older one in between.
        val was = notes.arrangeAs(listed)
        if (sort != NoteSort.Manual) onSettingsChange { it.copy(sort = NoteSort.Manual) }
        val said = if (sort == NoteSort.Manual) strings.noteMoved else strings.nowInYourOrder
        val result = snackbar.say(said, NoticeKind.Ordered, action = strings.undoAction)
        if (!result) return@launch
        if (sort != NoteSort.Manual) onSettingsChange { if (it.sort == NoteSort.Manual) it.copy(sort = sort) else it }
        notes.putOrderBack(was)
    }
}

/** A section heading of the list. */
internal sealed interface SectionTitle {
    data object Pinned : SectionTitle

    data object Notes : SectionTitle

    data class Date(val group: DateGroup) : SectionTitle

    /** A day of the calendar's month. */
    data class Day(val date: LocalDate) : SectionTitle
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
    if (groupByDate && sort != NoteSort.Title && sort != NoteSort.Manual) {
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

/** The calendar's list: its notes, newest first, under their days; or with no [headings], for one day, as a single run. */
internal fun daySections(list: List<NoteSummary>, zone: TimeZone, headings: Boolean): List<NoteSection> = when {
    list.isEmpty() -> emptyList()
    headings -> notesByDay(list, zone).map { (day, notes) -> NoteSection("day:$day", SectionTitle.Day(day), notes) }
    else -> listOf(NoteSection("day", null, list))
}

/** Whole days left before a trashed note goes for good, or null when the trash keeps notes until it is emptied. */
internal fun daysLeft(trashedAt: Long?, trashDays: Int, now: Long): Int? {
    if (trashDays <= 0 || trashedAt == null) return null
    val gone = trashedAt + trashDays * DAY_MS
    return ((gone - now).coerceAtLeast(0) / DAY_MS).toInt()
}

private fun sectionTitle(title: SectionTitle, strings: SheafStrings, today: LocalDate): String = when (title) {
    SectionTitle.Pinned -> strings.pinnedSection
    SectionTitle.Notes -> strings.notesSection
    is SectionTitle.Date -> strings.dateGroup(title.group)
    is SectionTitle.Day -> dayName(title.date, today, strings)
}

/** The name a view goes by. */
fun viewTitle(view: NoteView, folders: Map<FolderId, Folder>, strings: SheafStrings): String = when (view) {
    NoteView.All -> strings.allNotes
    NoteView.Pinned -> strings.pinnedSection
    NoteView.Todos -> strings.todos
    NoteView.Unfiled -> strings.noFolder
    NoteView.Pictures -> strings.picturesView
    NoteView.Calendar -> strings.calendar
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
    large: Boolean,
    /** Starts putting the notes in order by hand, while that is their order. */
    onArrange: (() -> Unit)?,
) {
    val strings = SheafTheme.strings
    Row(
        Modifier.fillMaxWidth().padding(start = inset, end = if (folder != null) (inset - 12.dp).coerceAtLeast(0.dp) else inset, top = 4.dp, bottom = if (large) 8.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = if (large) MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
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
        if (onArrange != null) {
            IconButton(onClick = onArrange) { Icon(Icons.Rounded.SwapVert, contentDescription = strings.arrangeNotes, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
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

/** The pane in a folder's [color], from the ground up, or in the app's own. */
@Composable
private fun ColoredPane(color: String?, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    NoteTheme(color) { Box(modifier, content = content) }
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
        NoteView.Unfiled -> EmptyState(viewIcon(view, null, selected = false), strings.noNotesHere, strings.emptyUnfiled)
        NoteView.Pictures -> EmptyState(Icons.Outlined.Image, strings.noNotesHere, strings.emptyPictures)
        // The line under its days says it.
        NoteView.Calendar -> Unit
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
    day: String?,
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
    lifted: Boolean = false,
    todos: (@Composable () -> Unit)? = null,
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
            day = day,
            showPreview = settings.showPreviews,
            selecting = selecting,
            selected = selected,
            active = active && !selecting,
            onClick = onClick,
            onLongClick = {
                haptics.hold()
                onLongClick()
            },
            tight = tight,
            lifted = lifted,
            todos = todos,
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
    Box(modifier.squish()) {
        SegmentedListItem(
            selected = selected || (active && !selecting),
            onClick = onClick,
            onLongClick = onToggle,
            onLongClickLabel = if (onToggle != null) strings.noteActions else null,
            shapes = segmentShapes(index, count),
            colors = rowColors(),
            modifier = Modifier
                .then(if (selecting && selected) Modifier.border(2.dp, colors.primary, RoundedCornerShape(16.dp)) else Modifier)
                .semantics {
                    if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
                },
            supportingContent = {
                Text(countdown, style = MaterialTheme.typography.bodyMedium, color = if (soon) colors.error else colors.onSurfaceVariant)
            },
            trailingContent = if (!selecting) {
                {
                    // Each button names its note, so a screen reader moving through the list knows which one it acts on.
                    // Delete forever asks first (unless confirmations are off in settings); Restore offers Undo.
                    val title = noteName(note, strings)
                    var more by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = onRestore) {
                            Icon(Icons.Rounded.RestoreFromTrash, contentDescription = strings.restoreNamed(title))
                        }
                        MenuBox({ more = it }) {
                            IconButton(onClick = { more = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions, tint = colors.onSurfaceVariant)
                            }
                            SheafMenu(expanded = more, onDismissRequest = { more = false }) {
                                SheafMenuItem(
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
            Text(titleText?.let { withEmoji(note, it) } ?: AnnotatedString(noteName(note, strings)), style = rowTitleStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        PickedBadge(selecting && selected)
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
    onDuplicate: (() -> Unit)?,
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
                MenuBox({ more = it }) {
                    IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions) }
                    SheafMenu(expanded = more, onDismissRequest = { more = false }) {
                        if (compact && trash) {
                            SheafMenuItem(
                                text = { Text(strings.restore) },
                                leadingIcon = { Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null) },
                                onClick = {
                                    more = false
                                    onRestore()
                                },
                            )
                        }
                        if (compact && !trash) {
                            SheafMenuItem(
                                text = { Text(if (allPinned) strings.unpin else strings.pin) },
                                leadingIcon = { Icon(if (allPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, contentDescription = null) },
                                onClick = {
                                    more = false
                                    onPin(!allPinned)
                                },
                            )
                        }
                        if (!trash && !roomy) {
                            SheafMenuItem(
                                text = { Text(strings.moveToFolder) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
                                onClick = {
                                    more = false
                                    onMove()
                                },
                            )
                        }
                        SheafMenuItem(
                            text = { Text(strings.selectAll) },
                            leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
                            onClick = {
                                more = false
                                onSelectAll()
                            },
                        )
                        if (!trash && onDuplicate != null) {
                            SheafMenuItem(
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
    onArrange: () -> Unit,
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
                        !state.searching -> ViewOptionsButton(settings, onSettingsChange, trash, ordered = view != NoteView.Calendar, onArrange = onArrange.takeIf { view != NoteView.Todos })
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
            containerColor = if (state.searching) onWindowGround else SheafTheme.extras.searchBar,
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

/** The [hits] a search for [query] gave. */
private class Answer(val query: String, val hits: List<SearchHit>)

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

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalCoroutinesApi::class)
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
    filtersLast: Boolean = false,
) {
    val strings = SheafTheme.strings
    val hasFolders = folders.isNotEmpty()
    var scopeFolder by remember { mutableStateOf<FolderId?>(null) }
    var scopeChoice by remember { mutableStateOf(SearchScope.All) }
    var period by remember { mutableStateOf<SearchPeriod?>(null) }
    val narrowed = scopeChoice != SearchScope.All || period != null
    val trash = view == NoteView.Trash
    val now by rememberNow()
    val zone = remember { TimeZone.currentSystemDefault() }
    val limit = searchLimit(narrowed)
    // Every letter searches at once: the answer is there before the next one. What was found comes with what it was
    // found for, so the page never says one search's words over another's results. The library's index leaves the
    // trash out, so in the trash the search looks through its own list.
    val answer by remember(notes, state, limit, trash) {
        snapshotFlow { state.query }.flatMapLatest { query ->
            if (trash || query.isBlank()) flowOf(Answer(query, emptyList())) else notes.search(query, limit = limit).map { Answer(query, it) }
        }
    }.collectAsState(initial = Answer("", emptyList()))
    val settled = answer.query
    val hits = answer.hits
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
    val usage = LocalUsage.current
    LaunchedEffect(settled) {
        if (settled.isBlank() || trash) return@LaunchedEffect
        // Once it is what they looked for, and not on the way there.
        delay(1_500)
        usage.did(if (hits.isEmpty()) Feature.SearchEmpty else Feature.SearchFound)
    }
    // The index stopped at its limit, so there may be more than it gave back.
    val capped = !trash && hits.size >= limit
    val ownView = view is NoteView.InFolder || view is NoteView.Tagged
    val filters: @Composable () -> Unit = {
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
                        unfiled = scopeChoice == SearchScope.Unfiled,
                        onUnfiled = { scopeChoice = SearchScope.Unfiled },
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
    }
    val found: @Composable () -> Unit = {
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
            else -> LazyColumn(Modifier.fillMaxSize().elastic(), contentPadding = PaddingValues(bottom = 24.dp)) {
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
    // With [filtersLast] the chips stand under the results, next to a field at the foot of the page.
    Column(Modifier.fillMaxSize()) {
        if (!filtersLast) filters()
        Column(Modifier.weight(1f)) { found() }
        if (filtersLast) filters()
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
                        highlighted(hit.snippet, hit.snippetHighlights, extras.mark, extras.onMark),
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
            highlighted(hit.title.ifBlank { strings.untitled }, hit.titleHighlights, extras.mark, extras.onMark),
            style = rowTitleStyle(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Sort order, date groups, previews, and list or gallery. Every choice is a setting, so it sticks. The calendar has an
 * order of its own, so without [ordered] the first two are left out.
 */
@Composable
private fun ViewOptionsButton(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, trash: Boolean, round: Boolean = false, ordered: Boolean = true, onArrange: (() -> Unit)? = null) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    MenuBox({ open = it }) {
        if (round) {
            RoundButton(Icons.Rounded.Tune, strings.viewOptions, { open = true })
        } else {
            IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = strings.viewOptions) }
        }
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            if (ordered) {
                Text(
                    strings.sortBy,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                listOf(NoteSort.Edited to strings.sortEdited, NoteSort.Created to strings.sortCreated, NoteSort.Title to strings.sortTitle)
                    .forEach { (sort, label) -> CheckItem(label, settings.sort == sort) { onChange { it.copy(sort = sort) } } }
                if (!trash) {
                    // An order of one's own begins with making it.
                    CheckItem(strings.sortManual, settings.sort == NoteSort.Manual) {
                        onChange { it.copy(sort = NoteSort.Manual) }
                        if (onArrange != null) {
                            open = false
                            onArrange()
                        }
                    }
                }
                HorizontalDivider()
                if (settings.sort != NoteSort.Manual || trash) CheckItem(strings.groupByDate, settings.groupByDate) { onChange { it.copy(groupByDate = !it.groupByDate) } }
            }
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
    SheafMenuItem(
        text = { Text(label) },
        onClick = onClick,
        leadingIcon = icon?.let { { Icon(it, contentDescription = null) } },
        trailingIcon = { if (checked) Icon(Icons.Rounded.Check, contentDescription = SheafTheme.strings.current) else Spacer(Modifier.size(24.dp)) },
        modifier = Modifier.semantics { this.selected = checked },
    )
}

/** Notes a library needs before the dock offers the ones further down it to pick up again. */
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
private fun FolderFilterChip(folders: List<Folder>, chosen: FolderId?, onChoose: (FolderId?) -> Unit, unfiled: Boolean, onUnfiled: () -> Unit) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    val folder = chosen?.let { id -> folders.firstOrNull { it.id == id } }
    val on = folder != null || unfiled
    val outside = viewIcon(NoteView.Unfiled, null, selected = false)
    MenuBox({ open = it }, enabled = !on) {
        FilterChip(
            selected = on,
            onClick = { if (on) onChoose(null) else open = true },
            label = { Text(folder?.let { strings.scopeIn(it.name) } ?: if (unfiled) strings.noFolder else strings.inFolderFilter, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                if (unfiled) Icon(outside, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) else FolderGlyph(folder, size = FilterChipDefaults.IconSize, selected = folder != null)
            },
            trailingIcon = { Icon(if (on) Icons.Rounded.Close else Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            modifier = Modifier.widthIn(max = 240.dp),
        )
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            folderTree(folders).forEach { (option, depth) ->
                SheafMenuItem(
                    text = { Text(option.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { FolderGlyph(option) },
                    onClick = {
                        open = false
                        onChoose(option.id)
                    },
                    modifier = Modifier.padding(start = (depth * 12).dp),
                )
            }
            SheafMenuItem(
                text = { Text(strings.noFolder) },
                leadingIcon = { Icon(outside, contentDescription = null) },
                onClick = {
                    open = false
                    onUnfiled()
                },
            )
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
    MenuBox({ open = it }, enabled = chosen == null) {
        FilterChip(
            selected = chosen != null,
            onClick = { if (chosen != null) onChoose(null) else open = true },
            label = { Text(chosen?.let(label) ?: strings.anyDateFilter, maxLines = 1) },
            leadingIcon = { Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            trailingIcon = { Icon(if (chosen != null) Icons.Rounded.Close else Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
        )
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            SearchPeriod.entries.forEach { option ->
                SheafMenuItem(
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
 * passed over, so they are ones the eye wouldn't land on anyway.
 */
internal fun jumpBackIn(list: List<NoteSummary>, byEdit: Boolean, count: Int = JUMP_BACK_COUNT): List<NoteSummary> {
    val loose = list.filterNot { it.pinned }
    val head = if (byEdit) loose.sortedByDescending { it.updatedAt }.take(count).mapTo(HashSet()) { it.id } else emptySet()
    val candidates = loose.filter { it.id !in head }.sortedByDescending { it.updatedAt }
    val unfinished = candidates.filter { it.openTodos > 0 }
    return (unfinished + candidates.filter { it.openTodos == 0 }).take(count)
}

/** How many notes Jump back in offers. */
private const val JUMP_BACK_COUNT = 3

/** The list's notices, while it is the page on top: under another one, which shows them itself, they would keep a clock of their own. */
@Composable
private fun ListNotices(snackbar: SnackbarHostState, covered: () -> Boolean, modifier: Modifier) {
    if (!covered()) SheafSnackbarHost(snackbar, modifier)
}
