// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.slideInVertically
import app.sheaf.core.designsystem.motion.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.FittedLabel
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.PeekCard
import app.sheaf.core.designsystem.PeekNav
import app.sheaf.core.designsystem.PeekNavItem
import app.sheaf.core.designsystem.PeekNavStyle
import app.sheaf.core.designsystem.PeekRow
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.aurora
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.onGlass
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.scrollEdge
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.Folder
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.TodoItem
import kotlinx.coroutines.CancellationException
import app.sheaf.core.designsystem.motion.squish

// What floats over a phone's list: round buttons at the top, and under the thumb a dock that answers a tap, a hold and
// a slide. The list runs the whole height behind them and fades out at both ends.

/** The dock's places. The create button stands apart, after them. */
internal enum class DockPlace { Notes, Todos, Calendar, Pinned, Pictures, Unfiled, Search, Create }

/** Resolves the ordered dock items from [layout] plus legacy [calendar] experiment compatibility. */
internal fun dockItems(layout: DockLayout, calendar: Boolean): List<DockItem> {
    val effective = if (calendar && DockItem.Calendar !in layout.shown) layout.show(DockItem.Calendar, true) else layout
    return effective.shown
}

/** The dock's places in order, ending with the detached create button. */
internal fun dockPlaces(calendar: Boolean, layout: DockLayout = DockLayout.Default): List<DockPlace> =
    dockItems(layout, calendar).map { item ->
        when (item) {
            DockItem.Notes -> DockPlace.Notes
            DockItem.Todos -> DockPlace.Todos
            DockItem.Calendar -> DockPlace.Calendar
            DockItem.Pinned -> DockPlace.Pinned
            DockItem.Pictures -> DockPlace.Pictures
            DockItem.Unfiled -> DockPlace.Unfiled
            DockItem.Search -> DockPlace.Search
        }
    } + DockPlace.Create

/** Where the create button is without experiments, for a screen that starts with its card open. */
internal const val DOCK_CREATE = 3

private val DockHeight = 64.dp
internal val DockMargin = 12.dp
private val TopBarHeight = 48.dp

/** The room the top buttons take over a list, under the status bar. */
@Composable
internal fun phoneTopRoom(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TopBarHeight + 16.dp

/** The room the dock takes under a list, over the navigation bar. */
@Composable
internal fun phoneBottomRoom(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + DockHeight + DockMargin

/** A round button floating over the page. */
@Composable
internal fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassSurface(CircleShape, SheafTheme.extras.searchBar, modifier.size(TopBarHeight), GlassDepth.Button, onClick = onClick, contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label)
    }
}

/**
 * The top of a phone's list: the menu at the start, the view's options at the end, and between them the list's name,
 * once its own large title has scrolled away; tapping it goes back up. While notes are picked, the same places hold
 * the way out, how many are picked, and Select all.
 */
@Composable
internal fun PhoneTopBar(
    title: String,
    titleIcon: (@Composable () -> Unit)?,
    showTitle: Boolean,
    selected: Int,
    onMenu: () -> Unit,
    onTitle: () -> Unit,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
    options: @Composable () -> Unit,
) {
    val strings = SheafTheme.strings
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().scrollEdge(SheafTheme.extras.ground))
        AnimatedContent(
            targetState = selected > 0,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith fadeOut() },
            label = "top bar",
        ) { picking ->
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Gutter, vertical = 8.dp).height(TopBarHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (picking) {
                    RoundButton(Icons.Rounded.Close, strings.clearSelection, onClear)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        // Kept while the bar fades back, when nothing is picked any more.
                        val count = remember { mutableStateOf(selected) }.also { if (selected > 0) it.value = selected }.value
                        NamePill(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                            Text(strings.selectedCount(count), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    RoundButton(Icons.Rounded.SelectAll, strings.selectAll, onSelectAll)
                } else {
                    RoundButton(Icons.Rounded.Menu, strings.openMenu, onMenu)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        androidx.compose.animation.AnimatedVisibility(
                            showTitle,
                            enter = fadeIn() + scaleIn(initialScale = 0.86f) + slideInVertically { it / 2 },
                            exit = fadeOut() + scaleOut(targetScale = 0.9f) + slideOutVertically { it / 2 },
                        ) {
                            NamePill(Modifier.clickable(role = Role.Button, onClickLabel = strings.scrollToTop, onClick = onTitle)) {
                                titleIcon?.invoke()
                                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    options()
                }
            }
        }
    }
}

@Composable
private fun NamePill(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    GlassSurface(CircleShape, SheafTheme.extras.searchBar, depth = GlassDepth.Button) {
        Row(
            modifier.height(44.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** The page going out behind the dock, so a row under it never reads through the gaps. */
@Composable
internal fun DockFade(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(phoneBottomRoom() + 28.dp).scrollEdge(SheafTheme.extras.ground, bottom = true))
}

/**
 * A phone's dock. A tap goes: to all notes (or, there already, to the top), to the to-dos, to search, or to a new note.
 * A hold opens what is behind an item without leaving the list, and the same finger slides up onto a row and lets go:
 * notes to pick up again ([resume]), the next to-dos (letting go on one ticks it, with no note opened), recent searches, and the
 * other ways to start. The first item is also where the person is: in a folder it takes that folder's icon and name.
 * With [calendarPlace] the calendar has a place of its own, whose card holds today's notes and the ones dated after it
 * ([next], with their days).
 */
@Composable
internal fun PhoneDock(
    state: NotesPaneState,
    view: NoteView,
    title: String,
    folder: Folder?,
    library: List<NoteSummary>,
    resume: List<NoteSummary>,
    nextTodos: List<Pair<NoteSummary, TodoItem>>,
    recentSearches: List<String>,
    visible: Boolean,
    onHome: () -> Unit,
    onTodos: () -> Unit,
    onOpen: (NoteId) -> Unit,
    onTick: (NoteSummary, TodoItem) -> Unit,
    onNewNote: (NewNoteKind) -> Unit,
    onTemplates: () -> Unit,
    modifier: Modifier = Modifier,
    dockLayout: DockLayout = DockLayout.Default,
    calendarPlace: Boolean = false,
    next: List<Pair<NoteSummary, String>> = emptyList(),
    onCalendar: () -> Unit = {},
    onView: (NoteView) -> Unit = {},
) {
    val strings = SheafTheme.strings
    val shown = remember(dockLayout, calendarPlace) { dockItems(dockLayout, calendarPlace) }
    val activeItem = when (view) {
        NoteView.Todos -> DockItem.Todos.takeIf { it in shown }
        NoteView.Calendar -> DockItem.Calendar.takeIf { it in shown }
        NoteView.Pinned -> DockItem.Pinned.takeIf { it in shown }
        NoteView.Pictures -> DockItem.Pictures.takeIf { it in shown }
        NoteView.Unfiled -> DockItem.Unfiled.takeIf { it in shown }
        else -> null
    }
    val home = view == NoteView.All || activeItem != null
    val left = remember(library) { library.sumOf { it.openTodos } }
    val pinnedCount = remember(library) { library.count { it.pinned } }
    val tones = folderTones(folder)
    val icon = if (home) Icons.AutoMirrored.Outlined.Notes else viewIcon(view, folder, selected = false)

    fun itemFor(item: DockItem): PeekNavItem = when (item) {
        DockItem.Notes -> PeekNavItem(
            label = if (home) strings.railNotes else title,
            icon = icon,
            selectedIcon = if (home) Icons.AutoMirrored.Rounded.Notes else viewIcon(view, folder, selected = true),
            tag = "dock:notes",
            tint = tones?.accent ?: Color.Unspecified,
            peek = {
                if (resume.isEmpty()) {
                    null
                } else {
                    PeekCard(
                        strings.jumpBackIn,
                        resume.map { note ->
                            PeekRow(noteName(note, strings), supporting = if (note.details.locked) strings.lockedPreview else rowPreview(note.underHeadline, note.tags), icon = if (note.details.locked) Icons.Rounded.Lock else if (note.openTodos > 0) Icons.Outlined.Checklist else Icons.AutoMirrored.Outlined.Notes) { onOpen(note.id) }
                        },
                        PeekRow(strings.newNote, icon = Icons.Rounded.Edit) { onNewNote(NewNoteKind.Text) },
                    )
                }
            },
        )
        DockItem.Todos -> PeekNavItem(
            label = strings.todos,
            icon = Icons.Outlined.Checklist,
            selectedIcon = Icons.Rounded.Checklist,
            description = if (left > 0) strings.todos + ", " + strings.leftToDo(left) else strings.todos,
            badge = left.takeIf { it > 0 }?.let { if (it > 99) "99+" else it.toString() },
            tag = "dock:todos",
            peek = {
                PeekCard(
                    strings.nextUp,
                    nextTodos.map { (note, todo) ->
                        PeekRow(todo.text, supporting = noteName(note, strings), icon = Icons.Rounded.CheckBoxOutlineBlank) { onTick(note, todo) }
                    },
                    PeekRow(strings.newChecklist, icon = Icons.Rounded.Checklist) { onNewNote(NewNoteKind.Checklist) },
                )
            },
        )
        DockItem.Calendar -> PeekNavItem(
            label = strings.calendar,
            icon = Icons.Outlined.CalendarMonth,
            selectedIcon = Icons.Rounded.CalendarMonth,
            tag = "dock:calendar",
            peek = {
                next.takeIf { it.isNotEmpty() }?.let { ahead ->
                    PeekCard(
                        strings.todayAndNext,
                        ahead.map { (note, day) -> PeekRow(noteName(note, strings), supporting = day, icon = if (note.details.locked) Icons.Rounded.Lock else Icons.AutoMirrored.Outlined.Notes) { onOpen(note.id) } },
                    )
                }
            },
        )
        DockItem.Pinned -> PeekNavItem(
            label = strings.pinnedSection,
            icon = Icons.Outlined.PushPin,
            selectedIcon = Icons.Rounded.PushPin,
            badge = pinnedCount.takeIf { it > 0 }?.let { if (it > 99) "99+" else it.toString() },
            tag = "dock:pinned",
            peek = {
                library.filter { it.pinned }.take(PEEK_ROWS).takeIf { it.isNotEmpty() }?.let { pinned ->
                    PeekCard(
                        strings.pinnedSection,
                        pinned.map { note -> PeekRow(noteName(note, strings), supporting = if (note.details.locked) strings.lockedPreview else rowPreview(note.underHeadline, note.tags), icon = Icons.Rounded.PushPin) { onOpen(note.id) } },
                    )
                }
            },
        )
        DockItem.Pictures -> PeekNavItem(
            label = strings.picturesView,
            icon = Icons.Outlined.Image,
            selectedIcon = Icons.Outlined.Image,
            tag = "dock:pictures",
            peek = {
                library.filter { it.thumbnail != null || it.voiceMs > 0 }.take(PEEK_ROWS).takeIf { it.isNotEmpty() }?.let { media ->
                    PeekCard(
                        strings.picturesView,
                        media.map { note -> PeekRow(noteName(note, strings), icon = Icons.Outlined.Image) { onOpen(note.id) } },
                    )
                }
            },
        )
        DockItem.Unfiled -> PeekNavItem(
            label = strings.notInFolder,
            icon = Icons.Outlined.Inbox,
            selectedIcon = Icons.Outlined.Inbox,
            tag = "dock:unfiled",
            peek = {
                library.filter { it.folder == null }.take(PEEK_ROWS).takeIf { it.isNotEmpty() }?.let { unfiled ->
                    PeekCard(
                        strings.notInFolder,
                        unfiled.map { note -> PeekRow(noteName(note, strings), supporting = if (note.details.locked) strings.lockedPreview else rowPreview(note.underHeadline, note.tags), icon = Icons.Outlined.Inbox) { onOpen(note.id) } },
                    )
                }
            },
        )
        DockItem.Search -> PeekNavItem(
            label = strings.search,
            icon = Icons.Rounded.Search,
            tag = "dock:search",
            peek = {
                recentSearches.take(PEEK_ROWS).takeIf { it.isNotEmpty() }?.let { searches ->
                    PeekCard(strings.recentSearches, searches.map { words -> PeekRow(words, icon = Icons.Rounded.History) { state.search(words) } })
                }
            },
        )
    }

    val create = PeekNavItem(
        label = strings.newNote,
        icon = Icons.Rounded.Add,
        tag = "dock:create",
        peek = {
            PeekCard(
                strings.startWith,
                listOf(
                    PeekRow(strings.fromTemplate, icon = Icons.Outlined.PostAdd, onOpen = onTemplates),
                    PeekRow(strings.drawing, icon = Icons.Rounded.Draw) { onNewNote(NewNoteKind.Drawing) },
                    PeekRow(strings.checklist, icon = Icons.Rounded.Checklist) { onNewNote(NewNoteKind.Checklist) },
                    PeekRow(strings.noteKind, icon = Icons.Rounded.Edit) { onNewNote(NewNoteKind.Text) },
                ),
            )
        },
    )
    AnimatedVisibility(
        visible,
        enter = fadeIn() + slideInVertically { it / 6 },
        exit = fadeOut() + slideOutVertically { it / 6 },
        modifier = modifier,
    ) {
        val padding = when {
            shown.size >= 5 -> 7.dp
            shown.size == 4 -> 11.dp
            else -> 16.dp
        }
        val selectedIndex = shown.indexOf(activeItem ?: DockItem.Notes).coerceAtLeast(0)
        PeekNav(
            state = state.dock,
            items = shown.map(::itemFor),
            selected = selectedIndex,
            onSelect = { index ->
                if (index == shown.size) {
                    onNewNote(NewNoteKind.Text)
                } else {
                    when (shown[index]) {
                        DockItem.Notes -> onHome()
                        DockItem.Todos -> onTodos()
                        DockItem.Calendar -> onCalendar()
                        DockItem.Pinned -> onView(NoteView.Pinned)
                        DockItem.Pictures -> onView(NoteView.Pictures)
                        DockItem.Unfiled -> onView(NoteView.Unfiled)
                        DockItem.Search -> state.search("")
                    }
                }
            },
            style = dockStyle().copy(itemPadding = padding),
            holdLabel = strings.peek,
            dismissLabel = strings.close,
            detached = create,
            barModifier = Modifier.navigationBarsPadding().padding(start = Gutter, end = Gutter, bottom = DockMargin),
        )
    }
}

/** How many notes, to-dos or searches a card offers: few enough that the finger never travels far. */
internal const val PEEK_ROWS = 4

@Composable
private fun dockStyle(): PeekNavStyle {
    val colors = MaterialTheme.colorScheme
    val extras = SheafTheme.extras
    val type = MaterialTheme.typography
    return PeekNavStyle(
        bar = extras.searchBar,
        barOutline = colors.outlineVariant.copy(alpha = 0.5f),
        // Whatever passes under the glass, full-strength ink reads on it.
        content = if (onGlass) colors.onSurface else colors.onSurfaceVariant,
        selectedContent = colors.onSecondaryContainer,
        pill = colors.secondaryContainer,
        card = extras.menu,
        cardOutline = colors.outlineVariant.copy(alpha = 0.6f),
        cardContent = colors.onSurface,
        cardSecondary = if (onGlass) colors.onSurface.copy(alpha = 0.78f) else colors.onSurfaceVariant,
        accent = colors.primary,
        rowHighlight = colors.secondaryContainer,
        label = colors.inverseSurface,
        onLabel = colors.inverseOnSurface,
        detached = colors.primary,
        onDetached = colors.onPrimary,
        scrim = colors.scrim.copy(alpha = 0.32f),
        itemStyle = type.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        titleStyle = type.labelLarge,
        rowStyle = type.bodyLarge.copy(fontWeight = FontWeight.Medium),
        supportingStyle = type.bodySmall,
    )
}

/** The icon a view goes by. */
internal fun viewIcon(view: NoteView, folder: Folder?, selected: Boolean): ImageVector = when (view) {
    NoteView.All -> if (selected) Icons.AutoMirrored.Rounded.Notes else Icons.AutoMirrored.Outlined.Notes
    NoteView.Pinned -> if (selected) Icons.Rounded.PushPin else Icons.Outlined.PushPin
    NoteView.Todos -> if (selected) Icons.Rounded.Checklist else Icons.Outlined.Checklist
    NoteView.Unfiled -> Icons.Outlined.Inbox
    NoteView.Pictures -> Icons.Outlined.Image
    NoteView.Calendar -> if (selected) Icons.Rounded.CalendarMonth else Icons.Outlined.CalendarMonth
    NoteView.Trash -> Icons.Outlined.Delete
    is NoteView.InFolder -> folderIcon(folder, selected)
    is NoteView.Tagged -> Icons.Outlined.Tag
}

/** The first open to-dos of the notes edited last, for the dock's card; read again when those notes change. */
@Composable
internal fun rememberNextTodos(notes: NoteRepository, library: List<NoteSummary>): List<Pair<NoteSummary, TodoItem>> {
    val from = remember(library) { library.filter { it.openTodos > 0 }.sortedWith(compareByDescending<NoteSummary> { it.pinned }.thenByDescending { it.updatedAt }).take(PEEK_ROWS) }
    var next by remember { mutableStateOf(emptyList<Pair<NoteSummary, TodoItem>>()) }
    LaunchedEffect(from.map { Triple(it.id, it.updatedAt, it.openTodos) }) {
        next = try {
            pickTodos(from.map { note -> note to notes.todos(note.id) }, PEEK_ROWS)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    return next
}

/** [count] open to-dos from [lists]: the first of each note, then the second of each, so one long list doesn't crowd out the rest. */
internal fun <N> pickTodos(lists: List<Pair<N, List<TodoItem>>>, count: Int): List<Pair<N, TodoItem>> {
    val open = lists.map { (note, items) -> note to items.filter { !it.checked && it.text.isNotBlank() } }
    val chosen = HashSet<TodoItem>()
    var round = 0
    while (chosen.size < count && open.any { it.second.size > round }) {
        for ((_, items) in open) if (chosen.size < count) items.getOrNull(round)?.let(chosen::add)
        round++
    }
    // Shown note by note, in each note's own order.
    return open.flatMap { (note, items) -> items.filter { it in chosen }.map { note to it } }
}

/** What to do with the picked notes, in the dock's place under the thumb. */
@Composable
internal fun SelectionDock(
    visible: Boolean,
    trash: Boolean,
    allPinned: Boolean,
    onPin: (Boolean) -> Unit,
    onMove: () -> Unit,
    /** Null while a locked note is picked: its text isn't copied from a list. */
    onDuplicate: (() -> Unit)?,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = SheafTheme.strings
    AnimatedVisibility(visible, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }, modifier = modifier) {
        GlassSurface(
            shape = RoundedCornerShape(28.dp),
            solid = SheafTheme.extras.searchBar,
            elevation = 8.dp,
            modifier = Modifier.navigationBarsPadding().padding(start = Gutter, end = Gutter, bottom = DockMargin).widthIn(max = 420.dp).fillMaxWidth(),
        ) {
            Row(Modifier.padding(6.dp)) {
                if (trash) {
                    DockAction(Icons.Rounded.RestoreFromTrash, strings.restore, onClick = onRestore)
                    DockAction(Icons.Outlined.DeleteForever, strings.deleteForever, danger = true, onClick = onDeleteForever)
                } else {
                    DockAction(if (allPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, if (allPinned) strings.unpin else strings.pin) { onPin(!allPinned) }
                    DockAction(Icons.AutoMirrored.Outlined.DriveFileMove, strings.move, onClick = onMove)
                    if (onDuplicate != null) DockAction(Icons.Outlined.ContentCopy, strings.duplicateNotes, onClick = onDuplicate)
                    DockAction(Icons.Outlined.Delete, strings.delete, description = strings.moveToTrash, danger = true, onClick = onTrash)
                }
            }
        }
    }
}

@Composable
private fun RowScope.DockAction(icon: ImageVector, label: String, description: String = label, danger: Boolean = false, onClick: () -> Unit) {
    val ink = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.weight(1f).squish().clip(MaterialTheme.shapes.largeIncreased).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp, horizontal = 2.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ink)
        FittedLabel(label, MaterialTheme.typography.labelMedium, ink, smallest = 10.sp)
    }
}

/**
 * Search on a phone: the field sits where the dock was, just over the keyboard, and the results fill the page above
 * it. [results] draws them, filters last, so the chips are by the thumb too.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneSearch(state: NotesPaneState, trash: Boolean, onSubmit: (String) -> Unit, modifier: Modifier = Modifier, results: @Composable () -> Unit) {
    val strings: SheafStrings = SheafTheme.strings
    AnimatedVisibility(state.searching, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val focus = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        // Words brought from a recent search show their results at once; an empty field asks for the keyboard.
        LaunchedEffect(Unit) { if (state.query.isEmpty()) runCatching { focus.requestFocus() } }
        // Search covers the list with a page of its own, so its glass looks through to that and not to the list.
        val page = rememberGlassScene()
        val ground = SheafTheme.extras.ground
        Box(if (glassChosen) Modifier.fillMaxSize().glassScene(page).aurora(ground) else Modifier.fillMaxSize().background(ground))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) { results() }
            Row(
                Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 4.dp, bottom = DockMargin),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompositionLocalProvider(LocalGlassScene provides page) {
                    GlassSurface(CircleShape, SheafTheme.extras.searchBar, Modifier.weight(1f), elevation = 6.dp) {
                        SearchBarDefaults.InputField(
                            query = state.query,
                            onQueryChange = { state.query = it },
                            onSearch = {
                                onSubmit(it)
                                focusManager.clearFocus()
                            },
                            expanded = true,
                            onExpandedChange = { if (!it) state.closeSearch() },
                            placeholder = { Text(if (trash) strings.searchDeleted else strings.searchNotes, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { IconButton(onClick = state::closeSearch) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.closeSearch) } },
                            trailingIcon = {
                                if (state.query.isNotEmpty()) IconButton(onClick = { state.query = "" }) { Icon(Icons.Rounded.Close, contentDescription = strings.clear) }
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                }
            }
        }
    }
}
