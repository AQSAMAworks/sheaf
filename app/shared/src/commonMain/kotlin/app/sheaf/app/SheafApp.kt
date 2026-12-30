// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.designsystem.NoticeKind
import app.sheaf.core.designsystem.say
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DrawerDefaults
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.data.createFromTemplate
import app.sheaf.core.designsystem.AppIconLaunchSplash
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.GlassWindow
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.SheafSnackbarHost
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.dynamicColorAvailable
import app.sheaf.core.designsystem.motion.Curtain
import app.sheaf.core.designsystem.motion.LocalCurtain
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.slideInHorizontally
import app.sheaf.core.designsystem.motion.slideOutHorizontally
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.glassRests
import app.sheaf.core.designsystem.sheafStrings
import app.sheaf.core.designsystem.systemHours24
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.model.TimeFormat
import app.sheaf.core.sync.SyncControls
import app.sheaf.feature.editor.NoteEditorScreen
import app.sheaf.feature.editor.NoteMedia
import app.sheaf.feature.notes.DragPreviewLayer
import app.sheaf.feature.notes.DropKey
import app.sheaf.feature.notes.EmptyState
import app.sheaf.feature.notes.FolderPickerSheet
import app.sheaf.feature.notes.ImportMarkdownDialog
import app.sheaf.feature.notes.LibraryDragState
import app.sheaf.feature.notes.LibraryDrawerContent
import app.sheaf.feature.notes.LibraryGlance
import app.sheaf.feature.notes.LibraryRail
import app.sheaf.feature.notes.LocalFolderBackup
import app.sheaf.feature.notes.LocalLibraryDrag
import app.sheaf.feature.notes.ManageFoldersScreen
import app.sheaf.feature.notes.NewNoteKind
import app.sheaf.feature.notes.NoteDragPayload
import app.sheaf.feature.notes.NoteTemplateKind
import app.sheaf.feature.notes.NotesPane
import app.sheaf.feature.notes.NotesPaneState
import app.sheaf.feature.notes.QuickStart
import app.sheaf.feature.notes.SettingsPage
import app.sheaf.feature.notes.SettingsScreen
import app.sheaf.feature.notes.SyncPage
import app.sheaf.feature.notes.TemplateSheet
import app.sheaf.feature.notes.noteDropTarget
import app.sheaf.feature.notes.noteTemplate
import app.sheaf.feature.notes.rememberNotesPaneState
import app.sheaf.feature.notes.syncStuck
import app.sheaf.feature.notes.syncSummary
import kotlin.time.Clock
import kotlinx.coroutines.delay
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.FittedLabel
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import app.sheaf.core.designsystem.LocalUsage
import app.sheaf.core.model.Feature
import app.sheaf.core.model.Hint
import app.sheaf.core.service.FeedbackKind
import app.sheaf.feature.notes.FeedbackScreen
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.spring
import kotlinx.coroutines.flow.collectLatest
import app.sheaf.core.designsystem.frames.FrameGauge
import app.sheaf.core.designsystem.frames.FramePlace
import app.sheaf.core.designsystem.frames.FrameWatch
import app.sheaf.core.designsystem.frames.LocalFrameSource
import app.sheaf.core.designsystem.frames.LocalFrameWatch
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Job
import app.sheaf.core.designsystem.bundledFamily
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.withFrameNanos
import app.sheaf.feature.notes.map.MapActions
import app.sheaf.feature.notes.map.MapAsks
import app.sheaf.feature.notes.map.mapCardHeight
import app.sheaf.feature.notes.map.NoteMapPane
import app.sheaf.feature.notes.map.NoteMapReader
import app.sheaf.feature.notes.map.NoteMapState
import app.sheaf.feature.notes.map.NoteSurroundings
import app.sheaf.feature.notes.map.PhoneMap
import app.sheaf.feature.notes.map.pinchOut
import app.sheaf.feature.notes.map.rememberNoteMapState

/**
 * Root of the app on every platform: the theme and language from [settings], then the library and the editor
 * laid out for the window's width.
 *
 * [sharedText] is Markdown or plain text another app sent in: it becomes a new note, which opens, and then
 * [onSharedTextHandled] runs. [onShare] hands a note's Markdown to the platform's share sheet. [media] lets the
 * platform's picker choose a picture (bytes and MIME type) for a note. [pickMarkdownFiles] returns the text of
 * Markdown files the person picked; without it, import offers a box to paste into. [saveExport] writes every note
 * as (title, Markdown) wherever the person chooses and says whether it worked; without it there is no export.
 * [commands] carries menu items and launcher shortcuts. [version] shows in settings. With [keyShortcuts] the app
 * answers Ctrl or Cmd with N, Shift+N, K and comma itself; a platform whose menu bar already carries them turns it off.
 * [sync] is how notes reach other devices; without it the app says nothing about sync.
 * [slots] are the platform's parts of the settings, and [lock] covers the app while it is locked.
 */
@Composable
fun SheafApp(
    notes: NoteRepository,
    settings: SettingsRepository,
    modifier: Modifier = Modifier,
    sharedText: String? = null,
    onSharedTextHandled: () -> Unit = {},
    onShare: ((title: String, text: String) -> Unit)? = null,
    media: NoteMedia = NoteMedia.None,
    pickMarkdownFiles: (suspend () -> List<String>?)? = null,
    saveExport: (suspend (List<Pair<String, String>>) -> Boolean)? = null,
    commands: Flow<AppCommand> = emptyFlow(),
    version: String = "",
    keyShortcuts: Boolean = true,
    sync: SyncControls? = null,
    slots: SettingsSlots = SettingsSlots(),
    lock: AppLock? = null,
    playLaunchAnimation: Boolean = false,
    curtain: Curtain? = null,
) {
    SheafRoot(
        notes = notes,
        settings = settings,
        modifier = modifier,
        sharedText = sharedText,
        onSharedTextHandled = onSharedTextHandled,
        onShare = onShare,
        media = media,
        pickMarkdownFiles = pickMarkdownFiles,
        saveExport = saveExport,
        commands = commands,
        version = version,
        keyShortcuts = keyShortcuts,
        sync = sync,
        slots = slots,
        lock = lock,
        playLaunchAnimation = playLaunchAnimation,
        curtain = curtain,
    )
}

/** The strings for a language setting; [systemTag] is the device's language for [AppLanguage.System]. */
fun appStrings(language: AppLanguage, systemTag: String): SheafStrings = when (language) {
    AppLanguage.System -> sheafStrings(systemTag)
    AppLanguage.English -> EnglishStrings
    AppLanguage.Arabic -> ArabicStrings
}

/** Whether the app draws dark, by the theme setting and the system's own. */
fun AppSettings.isDark(systemDark: Boolean): Boolean = when (theme) {
    ThemeMode.System -> systemDark
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** Where the shell starts, for the capture harness and previews; the app always starts at the defaults. */
internal data class ShellStart(
    val route: ShellRoute = ShellRoute(),
    val drawerOpen: Boolean = false,
    val query: String? = null,
    val selection: Set<NoteId> = emptySet(),
    /** The new-note menu is open. */
    val creating: Boolean = false,
    /** The trash is asking whether to empty it. */
    val confirmingEmptyTrash: Boolean = false,
    /** The list (or gallery) starts scrolled to its end, to see the last note clear the new-note button. */
    val scrolledToEnd: Boolean = false,
    /** The sheet of templates is open. */
    val choosingTemplate: Boolean = false,
    /** The Pinned section starts folded. */
    val pinnedCollapsed: Boolean = false,
    /** Notes being dragged, the target they are over, and where the chip is (fractions of the window). */
    val dragging: NoteDragPayload? = null,
    val dragOver: DropKey? = null,
    val dragAt: Pair<Float, Float>? = null,
    /** A row held part-way through its swipe: positive towards pin, negative towards the trash. */
    val swipe: Pair<NoteId, Float>? = null,
    /** The day picked in the calendar, in days since 1970. */
    val calendarDay: Long? = null,
    /** The calendar's months are open. */
    val choosingMonth: Boolean = false,
)

@Composable
internal fun SheafRoot(
    notes: NoteRepository,
    settings: SettingsRepository,
    modifier: Modifier = Modifier,
    sharedText: String? = null,
    onSharedTextHandled: () -> Unit = {},
    onShare: ((title: String, text: String) -> Unit)? = null,
    media: NoteMedia = NoteMedia.None,
    pickMarkdownFiles: (suspend () -> List<String>?)? = null,
    saveExport: (suspend (List<Pair<String, String>>) -> Boolean)? = null,
    commands: Flow<AppCommand> = emptyFlow(),
    version: String = "",
    start: ShellStart = ShellStart(),
    keyShortcuts: Boolean = true,
    sync: SyncControls? = null,
    slots: SettingsSlots = SettingsSlots(),
    lock: AppLock? = null,
    playLaunchAnimation: Boolean = false,
    curtain: Curtain? = null,
) {
    val current by settings.settings.collectAsState()
    var opening by rememberSaveable { mutableStateOf(playLaunchAnimation) }
    // Not again for an activity made anew during it.
    val showLaunchSplash = opening && playLaunchAnimation
    val strings = appStrings(current.language, Locale.current.toLanguageTag())
    val family = remember(current.arabicFont, current.latinFont) { bundledFamily(current.arabicFont, current.latinFont) }
    val frames = LocalFrameSource.current.let { source -> remember(source) { source?.let(::FrameWatch) } }
    val light = glassRests(current)
    // What rises on the first page waits for whatever lies over it.
    val over = remember { curtain ?: Curtain(lowered = showLaunchSplash && current.launchAnimation && !light) }
    SheafTheme(
        darkTheme = current.isDark(isSystemInDarkTheme()),
        dynamicColor = current.dynamicColor,
        seed = Color(current.accent.argb),
        pureBlack = current.pureBlack,
        strings = strings,
        haptics = current.haptics,
        hours24 = when (current.timeFormat) {
            TimeFormat.System -> systemHours24()
            TimeFormat.Hours12 -> false
            TimeFormat.Hours24 -> true
        },
        glass = current.glass.takeIf { Experiment.LiquidGlass in current.experiments && !light },
        motion = current.motionPace,
        noteFont = family,
        appFont = family.takeIf { current.fontEverywhere },
    ) {
        // The root surface gives every screen the theme's ground and its content colour, so nothing falls back to black.
        Surface(modifier.fillMaxSize(), color = SheafTheme.extras.ground) {
            GlassWindow(Modifier.fillMaxSize()) {
                AppLockGate(lock, on = current.appLock) {
                    CompositionLocalProvider(LocalFrameWatch provides frames, LocalCurtain provides over, LocalUsage provides notes) {
                        val asked = remember { Channel<AppCommand>(Channel.BUFFERED) }
                        val all = remember(commands) { merge(commands, asked.receiveAsFlow()) }
                        Welcomed(notes, settings, current, slots, restore = { asked.trySend(AppCommand.RestoreBackup) }) {
                            Shell(notes, settings, current, Modifier, sharedText, onSharedTextHandled, onShare, media, pickMarkdownFiles, saveExport, all, version, start, keyShortcuts, sync, slots)
                        }
                    }
                }
                if (showLaunchSplash && current.launchAnimation && !light) {
                    AppIconLaunchSplash(
                        icon = current.appIcon,
                        onFinished = { opening = false },
                        onOpens = over::lift,
                    )
                }
            }
            // Beside the window's content and not in it, so no glass has to look through it.
            if (current.frameMeter && frames != null) FrameGauge(frames)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Shell(
    notes: NoteRepository,
    settingsRepository: SettingsRepository,
    settings: AppSettings,
    modifier: Modifier,
    sharedText: String?,
    onSharedTextHandled: () -> Unit,
    onShare: ((title: String, text: String) -> Unit)?,
    media: NoteMedia,
    pickMarkdownFiles: (suspend () -> List<String>?)?,
    saveExport: (suspend (List<Pair<String, String>>) -> Boolean)?,
    commands: Flow<AppCommand>,
    version: String,
    start: ShellStart,
    keyShortcuts: Boolean,
    sync: SyncControls?,
    slots: SettingsSlots,
) {
    val strings = SheafTheme.strings
    var route by rememberSaveable(stateSaver = ShellRoute.Saver) { mutableStateOf(start.route) }
    val pane = rememberNotesPaneState {
        NotesPaneState(
            query = start.query.orEmpty(),
            searching = start.query != null,
            selection = start.selection,
            creating = start.creating,
            confirmingEmptyTrash = start.confirmingEmptyTrash,
            choosingTemplate = start.choosingTemplate,
            pinnedCollapsed = start.pinnedCollapsed,
            swipePreview = start.swipe,
        ).apply { calendar.start(start.calendarDay, start.choosingMonth) }
    }
    // Notes dragged in the library: what, over which target, and what a drop does (set below).
    val drag = remember { LibraryDragState() }
    drag.haptics = LocalHapticFeedback.current
    val folders by notes.folders.collectAsState(initial = emptyList())
    if (start.scrolledToEnd) {
        // Once the notes have loaded (the list's own position follows its first item's key until then).
        // Each separately: a state waits for its first layout, and only one of list and grid is shown.
        LaunchedEffect(Unit) {
            snapshotFlow { pane.listState.layoutInfo.totalItemsCount }.first { it > 3 }
            pane.listState.scrollToItem(Int.MAX_VALUE / 2)
        }
        LaunchedEffect(Unit) {
            snapshotFlow { pane.gridState.layoutInfo.totalItemsCount }.first { it > 3 }
            pane.gridState.scrollToItem(Int.MAX_VALUE / 2)
        }
    }
    val stage = remember { PhoneStage(route.detail) }
    val curtain = LocalCurtain.current
    // Rows are put together ahead of a finger that hasn't come yet, but not in the frames of the opening.
    LaunchedEffect(pane) {
        curtain?.awaitLift()
        delay(OPENED_MS)
        pane.lookAhead()
    }
    val drawer = rememberDrawerState(if (start.drawerOpen) DrawerValue.Open else DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val stores = rememberEntryStores()
    val focusManager = LocalFocusManager.current
    val rootFocus = remember { FocusRequester() }
    var pasting by remember { mutableStateOf(false) }
    val detailFocus = remember { DetailFocus() }
    val change: ((AppSettings) -> AppSettings) -> Unit = { settingsRepository.change(it) }
    val mapped = Experiment.NoteMap in settings.experiments
    val map = rememberNoteMapState()
    LaunchedEffect(mapped) { if (!mapped && route.map) route = route.copy(map = false) }

    // A closed entry's ViewModels go once its screen has finished leaving.
    LaunchedEffect(route.detail?.key) {
        delay(800)
        snapshotFlow { stage.leaving }.first { !it }
        stores.retainOnly(setOfNotNull(route.detail?.key))
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        val layout = ShellLayout.of(width)
        // Notes made here in this run: the editor starts them per "New notes start with" and drops them if left empty.
        var fresh by remember { mutableStateOf(emptySet<String>()) }
        // The one among them that opens on its canvas, until it has.
        var sketch by remember { mutableStateOf<String?>(null) }

        // On a phone the map lies over the list; in a window with room for two it takes the list's place, beside the open note.
        if (mapped) {
            NoteMapReader(notes, map, wanted = route.map, shape = if (layout.twoPane) (maxWidth - (if (layout == ShellLayout.Medium) RailWidth else PermanentDrawerWidth)) / (maxHeight * 0.85f) else maxWidth / (maxHeight * 0.76f), covered = { !layout.twoPane && stage.cards.covered })
        }
        // The map under a note that two fingers are closing, before it is where the app is.
        var mapUnder by remember { mutableStateOf(false) }
        var notePinch by remember { mutableStateOf<Float?>(null) }
        // The wait for the map to be drawn under the note; the fingers may be gone before it ends.
        var pinchBegins by remember { mutableStateOf<Job?>(null) }

        // A page asked for from a phone's drawer comes over the drawer as it is, which is shut once nobody can see it: shut
        // first, it would show the list on the way to something else. Whoever turns back half-way finds it open.
        fun closeDrawerUnderPage() {
            scope.launch {
                if (layout == ShellLayout.Compact && drawer.isOpen) {
                    snapshotFlow { stage.cards.covered || route.detail == null }.first { it }
                    if (stage.cards.covered) drawer.snapTo(DrawerValue.Closed)
                } else {
                    drawer.close()
                }
            }
        }

        // Another list is put together while the drawer still stands: begun with it, the way back would jump by as long as that takes.
        fun closeDrawerOverList() {
            if (!drawer.isOpen && drawer.targetValue == DrawerValue.Closed) return
            scope.launch {
                repeat(2) { withFrameNanos { } }
                drawer.close()
            }
        }

        fun openMap() {
            map.arrive(route.view.toView(), from = route.openNote)
            route = route.copy(map = true)
            pane.closeSearch()
            pane.clearSelection()
            closeDrawerOverList()
        }

        fun closeMap() {
            route = route.copy(map = false)
        }

        // From a note to where it lies: its page shrinks into its sheet, whose neighbours are lit.
        fun showOnMap(id: NoteId) {
            if (route.map) map.bring(id) else map.arrive(from = id)
            // A search the note was opened from would lie over the map.
            pane.closeSearch()
            pane.clearSelection()
            if (layout.twoPane) {
                route = route.copy(map = true)
                return
            }
            mapUnder = true
            scope.launch {
                // The map is composed and drawn under the page before that leaves.
                repeat(3) { withFrameNanos { } }
                route = route.copy(map = true, detail = null, settingsPage = null)
                mapUnder = false
            }
        }

        fun show(view: NoteView) {
            val before = route.view
            route = route.show(view, layout.twoPane)
            pane.closeSearch()
            pane.reset(arrives = route.view != before)
            closeDrawerOverList()
        }

        fun open(id: NoteId) {
            route = route.open(id)
            pane.clearSelection()
        }

        fun openSettings(page: SettingsPage? = null) {
            route = route.openSettings().copy(settingsPage = page?.name)
            closeDrawerUnderPage()
        }

        val makers = slots.makers

        fun writeFeedback(kind: FeedbackKind? = null, about: String? = null, picture: ByteArray? = null) {
            val feedback = makers.feedback ?: return
            scope.launch {
                feedback.begin(picture, about, kind)
                route = route.writeFeedback()
                closeDrawerUnderPage()
            }
        }

        fun manageFolders() {
            route = route.copy(detail = DetailKey.Folders)
            closeDrawerUnderPage()
        }

        // Notes dropped on a folder, Pinned, No folder or the trash; each with Undo.
        drag.onDrop = { payload, key ->
            val ids = payload.ids
            pane.clearSelection()
            if (key == DropKey.Trash && route.openNote in ids) route = route.copy(detail = null)
            scope.launch {
                if (!layout.twoPane || layout == ShellLayout.Medium) drawer.close()
                val before = notes.notes.first().filter { it.id in ids }
                when (key) {
                    is DropKey.Folder, DropKey.Unfiled -> {
                        val target = (key as? DropKey.Folder)?.id
                        notes.moveNotes(ids, target)
                        val name = target?.let { id -> folders.firstOrNull { it.id == id }?.name } ?: strings.noFolder
                        val result = snackbar.say(strings.movedToFolder(name), action = strings.undoAction, kind = NoticeKind.Moved)
                        if (result) before.forEach { notes.moveNote(it.id, it.folder) }
                    }
                    DropKey.Pinned -> {
                        val newly = before.filterNot { it.pinned }.map { it.id }
                        notes.setPinned(newly, true)
                        val result = snackbar.say(strings.pinnedCount(ids.size), action = strings.undoAction, kind = NoticeKind.Pinned)
                        if (result) notes.setPinned(newly, false)
                    }
                    DropKey.Trash -> {
                        ids.forEach { notes.trash(it) }
                        val result = snackbar.say(strings.movedToTrash(ids.size), action = strings.undoAction, kind = NoticeKind.Trashed)
                        if (result) ids.forEach { notes.restore(it) }
                    }
                    DropKey.DrawerEdge, DropKey.Page, DropKey.RailFolders -> Unit
                }
            }
        }

        // Text and Markdown files dropped on the list from another app: each becomes a note, in the folder on show.
        fun importDropped(texts: List<String>) {
            scope.launch {
                val folder = (route.view.toView() as? NoteView.InFolder)?.id
                val ids = texts.filter { it.isNotBlank() }.map { notes.importMarkdown(it) }
                if (folder != null) notes.moveNotes(ids, folder)
                if (ids.size == 1) open(ids.single()) else if (ids.isNotEmpty()) snackbar.say(strings.importedCount(ids.size))
            }
        }

        if (start.dragging != null) {
            LaunchedEffect(Unit) {
                drag.payload = start.dragging
                drag.hovered = start.dragOver
                drag.previewAt = start.dragAt?.let { (x, y) -> Offset(constraints.maxWidth * x, constraints.maxHeight * y) }
            }
        }

        fun closeDetail() {
            route = route.copy(detail = null)
        }

        // A link in the open note. The field it was in goes with that note, so the shell takes the focus back: Esc and
        // the shortcuts need something focused to reach it.
        fun follow(id: NoteId) {
            route = route.follow(id)
            runCatching { rootFocus.requestFocus() }
        }

        // From the open note: to the note whose link led to it, or else back to the list.
        fun leaveDetail() {
            route.back()?.let { route = it }
        }

        fun openFolders() {
            scope.launch { drawer.open() }
        }

        // A new note lands in the list on show (its folder, or pinned in Pinned, or on the calendar's day) and opens; from the trash, in All notes.
        fun startNote(make: suspend () -> NoteId) {
            stage.cards.held = !layout.twoPane
            scope.launch {
                // On the map, the folder whose island is in sight.
                val view = if (route.map) map.folderInSight?.let { NoteView.InFolder(it) } ?: NoteView.All else route.view.toView()
                val id = make()
                if (route.map) map.expect(id)
                when (view) {
                    is NoteView.InFolder -> notes.moveNote(id, view.id)
                    NoteView.Pinned -> notes.setPinned(id, true)
                    // On the day picked in the calendar; on today, or with none picked, it is simply new.
                    NoteView.Calendar -> pane.calendar.noteDate()?.let { date -> notes.changeDetails(id) { it.copy(date = date) } }
                    else -> Unit
                }
                pane.closeSearch()
                pane.clearSelection()
                route = if (view == NoteView.Trash) ShellRoute().open(id) else route.open(id)
                closeDrawerUnderPage()
            }
        }

        fun newNote(kind: NewNoteKind) = startNote {
            notes.createNote().also { id ->
                fresh = fresh + id.value
                when (kind) {
                    NewNoteKind.Text -> Unit
                    NewNoteKind.Checklist -> {
                        startChecklist(notes, id)
                        notes.did(Feature.NewChecklist)
                    }
                    NewNoteKind.Drawing -> sketch = id.value
                }
            }
        }

        // A template's note is an ordinary one with its title already set, so it is never dropped as empty.
        fun fromTemplate(kind: NoteTemplateKind) {
            pane.choosingTemplate = false
            startNote { notes.createFromTemplate(noteTemplate(kind, strings)).also { notes.did(Feature.NewFromTemplate) } }
        }

        fun import() {
            val pick = pickMarkdownFiles ?: return run { pasting = true }
            scope.launch {
                val files = pick() ?: return@launch
                notes.did(Feature.ImportMarkdown)
                val ids = files.filter { it.isNotBlank() }.map { notes.importMarkdown(it) }
                if (ids.size == 1) open(ids.single()) else snackbar.say(strings.importedCount(ids.size))
            }
        }

        // Locked notes go out only past the device's unlock. A device with none to ask for exports the others.
        val lock = LocalDeviceLock.current
        val export: (() -> Unit)? = saveExport?.let { save ->
            {
                scope.launch {
                    val locked = notes.notes.first().count { it.details.locked }
                    val withLocked = locked > 0 && lock.available
                    if (withLocked && !lock.unlock(strings.unlockToExport)) return@launch
                    val all = notes.exportAllMarkdown(locked = withLocked)
                    val saved = runCatching { save(all) }.getOrDefault(false)
                    if (saved) notes.did(Feature.ExportMarkdown)
                    snackbar.say(
                        when {
                            !saved -> strings.exportFailed
                            locked > 0 && !withLocked -> strings.exportedWithoutLocked(all.size, locked)
                            else -> strings.exportedCount(all.size)
                        },
                        if (saved) NoticeKind.Saved else NoticeKind.Problem,
                    )
                }
            }
        }

        val backups = rememberBackups(notes, settingsRepository)
        val backupFiles = slots.backups

        fun search() {
            if (!layout.twoPane) closeDetail()
            if (route.map) return map.search()
            pane.clearSelection()
            pane.searching = true
            closeDrawerOverList()
        }

        val handle by rememberUpdatedState { command: AppCommand ->
            when (command) {
                AppCommand.NewNote -> newNote(NewNoteKind.Text)
                AppCommand.NewChecklist -> newNote(NewNoteKind.Checklist)
                AppCommand.Search -> search()
                AppCommand.Settings -> openSettings()
                is AppCommand.Feedback -> writeFeedback(picture = command.picture)
                is AppCommand.OpenNote -> scope.launch {
                    // A reminder can outlast its note.
                    if (notes.summary(command.id).first() != null) {
                        open(command.id)
                        closeDrawerUnderPage()
                    }
                }
                AppCommand.BackUp -> if (backupFiles != null) backups.backUp()
                AppCommand.RestoreBackup -> if (backupFiles != null) backups.restore(backupFiles)
                AppCommand.ImportMarkdown -> import()
                AppCommand.ExportAll -> export?.invoke()
                AppCommand.ToggleLayout -> change {
                    it.copy(defaultView = if (it.defaultView == LibraryLayout.List) LibraryLayout.Gallery else LibraryLayout.List)
                }
            }
        }
        LaunchedEffect(commands) { commands.collect { handle(it) } }

        LaunchedEffect(sharedText) {
            if (sharedText.isNullOrBlank()) return@LaunchedEffect
            val id = notes.importMarkdown(sharedText)
            notes.did(Feature.ShareIn)
            onSharedTextHandled()
            open(id)
        }

        val overMap = route.map && map.busy && (layout.twoPane || route.detail == null)
        // Under a page the drawer is not where the app is, though it may not be shut yet.
        val drawerUp = drawer.isOpen && (layout != ShellLayout.Compact || route.detail == null)
        val backStep = backStep(drawerUp, pane.selecting, pane.searching, route, menuOpen = pane.menuOpen, overMap = overMap, chosenOnMap = map.holdsCard)
        BackHandler(enabled = backStep != BackStep.None) {
            when (backStep) {
                BackStep.CloseDrawer -> scope.launch { drawer.close() }
                BackStep.CloseMenu -> pane.closeMenu()
                BackStep.ClearSelection -> pane.clearSelection()
                BackStep.CloseSearch -> pane.closeSearch()
                BackStep.CloseOverMap -> map.closeTop()
                BackStep.ForgetOnMap -> map.choose(null)
                BackStep.Navigate -> route.back()?.let { route = it }
                BackStep.None -> Unit
            }
        }

        // A Back gesture in settings is followed by the finger; it wins over the step above, which it repeats.
        var settingsBack by remember { mutableFloatStateOf(0f) }
        PredictiveBackHandler(
            enabled = backStep == BackStep.Navigate && route.detail == DetailKey.Settings,
            onProgress = { settingsBack = it },
            onBack = ::leaveDetail,
        )

        // On a phone, one screen over the other. A Back gesture in a note winds the change back under the finger: the
        // page shrinks towards the card it came from, and grows again if the finger thinks better of it. On the way to
        // another note, whose link led here, there is no card to shrink towards.
        var noteBack by remember { mutableFloatStateOf(0f) }
        PredictiveBackHandler(
            enabled = backStep == BackStep.Navigate && layout == ShellLayout.Compact && route.detail is DetailKey.Note,
            onProgress = { noteBack = it },
            onBack = ::leaveDetail,
        )
        // From the map the same gesture winds back the way to the list: the sheets start on their way to their rows.
        var mapBack by remember { mutableFloatStateOf(0f) }
        PredictiveBackHandler(
            enabled = backStep == BackStep.Navigate && layout == ShellLayout.Compact && route.map && route.detail == null,
            onProgress = { mapBack = it },
            onBack = ::closeMap,
        )
        if (layout == ShellLayout.Compact) {
            LaunchedEffect(stage) {
                snapshotFlow { Triple(route, noteBack, notePinch) }.collectLatest { (at, back, pinch) ->
                    when {
                        pinch != null -> stage.drag(pinch, NOTE_PINCH_REACH)
                        back == 0f -> stage.go(at.detail)
                        at.back()?.detail == null -> stage.drag(back)
                    }
                }
            }
        }

        val frames = LocalFrameWatch.current
        val place = when {
            drawerUp || (drawer.targetValue == DrawerValue.Open && route.detail == null) -> FramePlace.Sidebar
            route.detail is DetailKey.Note -> FramePlace.Note
            route.detail != null -> FramePlace.Settings
            pane.searching -> FramePlace.Search
            route.view == ViewKey.Calendar -> FramePlace.Calendar
            else -> FramePlace.Library
        }
        SideEffect { frames?.place = place }
        val openSummary by remember(route.openNote) { route.openNote?.let(notes::summary) ?: flowOf(null) }.collectAsState(initial = route.openNote?.let(notes::seenSummary))
        // Until it is known whether a note is locked, it counts as if it were.
        val secret = route.openNote != null && openSummary?.details?.locked != false
        LaunchedEffect(place, secret) { slots.onPlace(place, secret) }
        LaunchedEffect(route.view, route.map, pane.searching) {
            when {
                route.map -> notes.did(Feature.NoteMap)
                route.view == ViewKey.Calendar -> notes.did(Feature.Calendar)
                route.view == ViewKey.Todos -> notes.did(Feature.TodosView)
            }
        }

        // The test of smoothness uses the app by itself, then comes back to the page that started it.
        var walking by remember { mutableStateOf<Job?>(null) }
        val density = LocalDensity.current
        val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

        fun testSmoothness(watch: FrameWatch) {
            if (walking != null) return
            val from = route
            val walk = SmoothnessWalk(
                scroll = if (settings.defaultView == LibraryLayout.Gallery) pane.gridState else pane.listState,
                far = constraints.maxHeight * 1.5f,
                showNotes = { show(NoteView.All) },
                showCalendar = { show(NoteView.Calendar) },
                turnMonth = { pane.calendar.turn(-1) },
                open = { notes.notes.first().filterNot { it.details.locked }.take(3).map { it.id } },
                onOpen = ::open,
                onClose = ::closeDetail,
                openDrawer = if (layout == ShellLayout.Expanded) null else ({ drawer.open() }),
                closeDrawer = { drawer.close() },
            )
            walking = scope.launch {
                try {
                    val setup = listOf(
                        "window" to "${constraints.maxWidth} x ${constraints.maxHeight} px at ${density.density}",
                        "look" to listOf(if (dark) "dark" else "light", settings.defaultView.name.lowercase(), "text ${settings.textSize.name.lowercase()}").joinToString(", "),
                        "glass" to if (Experiment.LiquidGlass in settings.experiments) settings.glass.name.lowercase() else "off",
                        "full display speed" to if (watch.source.canAskForFastest) (if (settings.fullRate) "on" else "off") else "not offered",
                        "notes" to notes.notes.first().size.toString(),
                    )
                    watch.test({ Clock.System.now().toEpochMilliseconds() }, setup) { walk.run(watch) }
                } finally {
                    walking = null
                    scope.launch { drawer.close() }
                    route = from
                }
            }
        }
        BackHandler(enabled = walking != null) { walking?.cancel() }

        fun shortcut(event: KeyEvent): Boolean {
            if (!keyShortcuts || event.type != KeyEventType.KeyDown || !(event.isCtrlPressed || event.isMetaPressed)) return false
            when {
                event.key == Key.N -> newNote(if (event.isShiftPressed) NewNoteKind.Checklist else NewNoteKind.Text)
                event.key == Key.K || (event.key == Key.F && event.isShiftPressed) -> search()
                event.key == Key.Comma -> openSettings()
                else -> return false
            }
            notes.did(Feature.KeyboardShortcut)
            return true
        }

        fun escape(event: KeyEvent): Boolean {
            if (event.type != KeyEventType.KeyDown || event.key != Key.Escape) return false
            val editing = detailFocus.editing(route.detail?.key)
            when (escapeStep(drawerUp, editing, pane.searching, pane.selecting, route, layout, menuOpen = pane.menuOpen, overMap = overMap, chosenOnMap = map.chosen != null)) {
                EscapeStep.CloseDrawer -> scope.launch { drawer.close() }
                EscapeStep.CloseMenu -> pane.closeMenu()
                EscapeStep.LeaveField -> {
                    focusManager.clearFocus()
                    runCatching { rootFocus.requestFocus() }
                }
                EscapeStep.CloseSearch -> pane.closeSearch()
                EscapeStep.ClearSelection -> pane.clearSelection()
                EscapeStep.CloseOverMap -> map.closeTop()
                EscapeStep.ForgetOnMap -> map.choose(null)
                EscapeStep.CloseDetail -> leaveDetail()
                EscapeStep.None -> return false
            }
            return true
        }

        fun learn() {
            scope.launch { open(notes.createLearnNote(strings)) }
        }

        fun actOnHint(hint: Hint) {
            when (hint) {
                Hint.Templates -> pane.choosingTemplate = true
                Hint.Backup -> openSettings(SettingsPage.Saving)
                Hint.Shake -> writeFeedback()
                else -> Unit
            }
        }
        val news = homeCard(
            notes,
            settings,
            change,
            makers,
            version,
            HomeAsks(
                onWrite = { writeFeedback() },
                onThread = { route = route.writeFeedback(it) },
                onHint = ::actOnHint,
                onSupport = { openSettings(SettingsPage.About) },
                say = { words -> scope.launch { snackbar.say(words) } },
            ),
        )

        val listPane: @Composable (Modifier) -> Unit = { mod ->
            NotesPane(
                notes = notes,
                view = route.view.toView(),
                settings = settings,
                onSettingsChange = change,
                state = pane,
                snackbar = snackbar,
                // On a phone the open note covers the list, and the card it goes back into looks as it did.
                openNote = route.openNote.takeIf { layout.twoPane },
                onOpen = ::open,
                onNewNote = ::newNote,
                onViewChange = ::show,
                modifier = mod,
                singleColumnGallery = layout.twoPane,
                onMenu = if (layout == ShellLayout.Compact) ({ scope.launch { drawer.open() } }) else null,
                onTrashed = { ids -> if (route.openNote in ids) closeDetail() },
                actionScope = scope,
                phone = layout == ShellLayout.Compact,
                onImport = ::importDropped,
                onManageFolders = ::manageFolders,
                news = news,
                map = if (mapped && layout == ShellLayout.Compact) PhoneMap(map, open = route.map || mapUnder, back = { mapBack }, onOpen = ::openMap, onClose = ::closeMap) else null,
            )
        }

        val detail: @Composable (DetailKey, Boolean) -> Unit = { entry, stackedOver ->
            // Beside the map a page can be closed too, and the map has the room again.
            val stacked = stackedOver || route.map
            when (entry) {
                is DetailKey.Note -> EntryScope(stores, entry.key) {
                    key(entry.id) {
                        NoteEditorScreen(
                            notes = notes,
                            id = NoteId(entry.id),
                            onBack = if (stacked || entry.trail.isNotEmpty()) ::leaveDetail else null,
                            fromNote = entry.trail.isNotEmpty(),
                            onOpenNote = ::follow,
                            settings = settings,
                            isNew = entry.id in fresh,
                            startDrawing = entry.id == sketch,
                            onDrawingStarted = { sketch = null },
                            folderPicker = { current, onPick, onDismiss -> FolderPickerSheet(notes, current, onPick, onDismiss) },
                            onShare = onShare,
                            onNew = if (stacked) ({ newNote(NewNoteKind.Text) }) else null,
                            onDuplicated = ::open,
                            media = media,
                            onMapKnown = { change { it.copy(knowsMap = true) } },
                            onEditorBar = { bar -> change { it.copy(editorBar = bar) } },
                            wide = layout != ShellLayout.Compact,
                            onShowOnMap = if (mapped) ({ showOnMap(NoteId(entry.id)) }) else null,
                            surroundings = if (mapped && remember(map, entry.id) { derivedStateOf { map.hasAround(NoteId(entry.id)) } }.value) ({ NoteSurroundings(map, NoteId(entry.id), onClick = { showOnMap(NoteId(entry.id)) }) }) else null,
                            onTrashed = { id ->
                                scope.launch {
                                    val result = snackbar.say(strings.movedToTrash(1), NoticeKind.Trashed, action = strings.undoAction)
                                    if (result) {
                                        notes.restore(id)
                                        open(id)
                                    }
                                }
                            },
                        )
                    }
                }
                is DetailKey.Feedback -> makers.feedback?.let { feedback ->
                    EntryScope(stores, entry.key) {
                        key(entry.thread) { FeedbackScreen(feedback, entry.thread, slots.pictures, snackbar, scope, onBack = ::leaveDetail, onSent = ::leaveDetail) }
                    }
                }
                DetailKey.Folders -> EntryScope(stores, entry.key) {
                    ManageFoldersScreen(
                        notes = notes,
                        onBack = if (stacked) ::closeDetail else null,
                        onOpen = ::show,
                        snackbar = snackbar,
                        actionScope = scope,
                    )
                }
                DetailKey.Settings -> EntryScope(stores, entry.key) {
                    val all by notes.notes.collectAsState(initial = remember { notes.lastSeen(NoteView.All) })
                    val library = remember(all, folders, settings.lastBackup) {
                        val now = Clock.System.now().toEpochMilliseconds()
                        all?.let { list ->
                            LibraryGlance(
                                notes = list.size,
                                folders = folders.size,
                                changed = settings.lastBackup.let { at -> list.count { at == null || it.changedSince(at) } },
                                reminding = list.any { note -> note.details.remindAt?.let { it > now } == true },
                                locked = list.count { it.details.locked },
                            )
                        }
                    }
                    SettingsScreen(
                        settings = settings,
                        onChange = change,
                        onBack = if (stacked) ::closeDetail else null,
                        dynamicColorAvailable = dynamicColorAvailable,
                        onImport = ::import,
                        onExport = export,
                        onBackUp = backupFiles?.let { { backups.backUp() } },
                        onRestore = backupFiles?.let { { backups.restore(it) } },
                        version = version,
                        page = SettingsPage.entries.firstOrNull { it.name == route.settingsPage },
                        onPage = { route = route.copy(settingsPage = it?.name) },
                        backProgress = { settingsBack },
                        pickSaveFolder = slots.pickSaveFolder,
                        folderName = slots.folderName,
                        syncPage = sync?.let { controls ->
                            { back ->
                                SyncPage(
                                    controls = controls,
                                    settings = settings.sync,
                                    onChange = { edit -> change { it.copy(sync = edit(it.sync)) } },
                                    onBack = back,
                                    systemBack = { enabled, step -> BackHandler(enabled, step) },
                                )
                            }
                        },
                        syncSummary = sync?.let { syncSummary(it) },
                        syncStuck = sync?.let { syncStuck(it) } ?: false,
                        library = library,
                        autoBackupPlace = slots.autoBackups,
                        onBackUpNow = slots.backUpNow,
                        onTestSmoothness = frames?.let { watch -> { testSmoothness(watch) } },
                        onShareText = onShare,
                        figures = slots.figures,
                        onRebuildSearch = notes::rebuildSearch,
                        makers = makers,
                        onWrite = makers.feedback?.let { { kind, about -> writeFeedback(kind, about) } },
                        onThread = { route = route.writeFeedback(it) },
                        onLearn = ::learn,
                        onImportKeep = backupFiles?.let { { backups.restore(it, fromKeep = true) } },
                    )
                }
            }
        }

        val drawerContent: @Composable (Boolean) -> Unit = { permanent ->
            LibraryDrawerContent(
                notes = notes,
                current = if (permanent && route.detail == DetailKey.Settings) null else route.view.toView(),
                onSelect = ::show,
                onSettings = ::openSettings,
                onOpen = { id ->
                    open(id)
                    closeDrawerUnderPage()
                },
                onNewNote = ::newNote,
                onTemplate = ::fromTemplate,
                permanent = permanent,
                onManageFolders = ::manageFolders,
                // The always-open drawer sits beside the list, whose snackbar says how a folder move went; a modal
                // drawer covers the list, so it shows its own.
                snackbar = if (permanent) snackbar else null,
                actionScope = scope,
                folded = settings.foldedFolders,
                weekStart = settings.weekStart,
                onCalendar = { day ->
                    show(NoteView.Calendar)
                    if (day != null) pane.calendar.open(day)
                },
                onFold = { id, fold -> change { it.copy(foldedFolders = if (fold) it.foldedFolders + id else it.foldedFolders - id) } },
                sync = sync,
                mapOpen = route.map,
                onMap = if (mapped) ::openMap else null,
                sidebar = settings.sidebar,
                onSidebar = { layout -> change { it.copy(sidebar = layout) } },
                open = permanent || drawer.targetValue == DrawerValue.Open,
            )
        }

        // Beside the list with no note open: in the trash, what a deleted note is for (nothing at all while the trash
        // is empty, where the list's own message says it); anywhere else, the quick start.
        val nothingOpen: @Composable () -> Unit = {
            if (route.view == ViewKey.Trash) {
                if (!pane.listEmpty) {
                    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                        Spacer(Modifier.weight(1f))
                        EmptyState(Icons.Outlined.Delete, strings.trashNothingOpen, strings.trashNothingOpenHint)
                        Spacer(Modifier.weight(2f))
                    }
                }
            } else {
                QuickStart(
                    notes,
                    onNewNote = ::newNote,
                    onTemplates = { pane.choosingTemplate = true },
                    onOpen = ::open,
                    besideAllNotes = route.view == ViewKey.All,
                    besideTodos = route.view == ViewKey.Todos,
                    checkedToBottom = settings.checkedToBottom,
                    doneDates = settings.doneDates,
                )
            }
        }

        // Each detail entry reports its own focus, and lets it go when it leaves, so Esc never sticks.
        val focusedDetail: @Composable (DetailKey, @Composable () -> Unit) -> Unit = { entry, content ->
            DisposableEffect(entry.key) { onDispose { detailFocus.left(entry.key) } }
            Box(Modifier.fillMaxSize().onFocusChanged { detailFocus.changed(entry.key, it.hasFocus) }) { content() }
        }

        val mapPanes: @Composable (Dp) -> Unit = { room ->
            MapPanes(
                map,
                asks = MapAsks(onOpen = ::open, actions = remember(notes, snackbar, strings, scope) { MapActions(notes, snackbar, strings, scope) }, onClose = ::closeMap),
                room = room,
                detailEntry = route.detail,
                snackbar = snackbar,
                detail = { entry -> focusedDetail(entry) { detail(entry, false) } },
            )
        }

        // The whole window follows a drag of notes from start to end, so the drag state is reset however it ends.
        val dragEnds = remember(drag) {
            object : DragAndDropTarget {
                override fun onDrop(event: DragAndDropEvent): Boolean = false

                override fun onEnded(event: DragAndDropEvent) {
                    drag.end()
                }
            }
        }
        CompositionLocalProvider(LocalLibraryDrag provides drag, LocalFolderBackup provides backupFiles?.let { { folder -> backups.backUp(folder) } }) {
        Box(
            Modifier
                .fillMaxSize()
                .dragAndDropTarget(shouldStartDragAndDrop = { drag.payload != null }, target = dragEnds)
                .onPreviewKeyEvent(::shortcut)
                .onKeyEvent(::escape)
                .focusRequester(rootFocus)
                .focusable(),
        ) {
            when (layout) {
                ShellLayout.Compact -> PhoneScreens(
                    stage,
                    // The drawer is part of what a page comes over.
                    list = {
                        PushDrawer(
                            drawer = drawer,
                            width = modalDrawerWidth(width),
                            // On the map a finger that moves sideways moves the map.
                            gesturesEnabled = (route.detail == null && !route.map) || drawer.isOpen,
                            onClose = { scope.launch { drawer.close() } },
                            awaitCalm = {
                                curtain?.awaitLift()
                                delay(OPENED_MS)
                                snapshotFlow { pane.scrolling || stage.phase != PhoneStage.Phase.Still }.first { !it }
                            },
                            content = { drawerContent(false) },
                            overPage = { DrawerEdge(drag, drawer, modalDrawerWidth(width)) { open -> scope.launch { if (open) drawer.open() else drawer.close() } } },
                        ) { listPane(Modifier.fillMaxSize()) }
                    },
                ) { entry ->
                    val id = (entry as? DetailKey.Note)?.let { NoteId(it.id) }
                    // Two fingers coming together on a note lead out of it to the map, as they do on the list.
                    val pinch = Modifier.pinchOut(
                        enabled = mapped && id != null && !stage.leaving,
                        first = false,
                        onBegin = {
                            if (route.map) map.bring(id!!) else map.arrive(from = id)
                            pane.closeSearch()
                            pane.clearSelection()
                            mapUnder = true
                            pinchBegins = scope.launch {
                                repeat(3) { withFrameNanos { } }
                                notePinch = 0f
                            }
                        },
                        onMove = { if (notePinch != null) notePinch = it },
                        onEnd = { enough ->
                            pinchBegins?.cancel()
                            if (enough) route = route.copy(map = true, detail = null)
                            notePinch = null
                            scope.launch {
                                withFrameNanos { }
                                snapshotFlow { stage.phase }.first { it == PhoneStage.Phase.Still }
                                mapUnder = false
                            }
                        },
                    )
                    Box(pinch) { focusedDetail(entry) { detail(entry, true) } }
                }
                ShellLayout.Medium -> ModalNavigationDrawer(
                    drawerState = drawer,
                    gesturesEnabled = drawer.isOpen,
                    drawerContent = {
                        ModalDrawerSheet(drawerState = drawer, modifier = Modifier.width(modalDrawerWidth(width)), drawerContainerColor = SheafTheme.extras.ground, windowInsets = WindowInsets(0)) {
                            // The ground goes on behind the system's bars, which the drawer's contents keep clear of.
                            Box(Modifier.fillMaxSize().windowGround().windowInsetsPadding(DrawerDefaults.windowInsets)) { drawerContent(false) }
                        }
                    },
                ) {
                    Row(Modifier.fillMaxSize()) {
                        LibraryRail(
                            current = route.view.toView(),
                            settingsOpen = route.detail == DetailKey.Settings,
                            onSelect = ::show,
                            onFolders = ::openFolders,
                            onSettings = ::openSettings,
                            onNewNote = ::newNote,
                            onTemplates = { pane.choosingTemplate = true },
                            currentFolder = (route.view as? ViewKey.Folder)?.let { key -> folders.firstOrNull { it.id.value == key.id } },
                            mapOpen = route.map,
                            onMap = if (mapped) ::openMap else null,
                        )
                        if (route.map) mapPanes(width - RailWidth) else Panes(
                            listWidth = listPaneWidth(layout, width)!!,
                            list = { listPane(it) },
                            detailEntry = route.detail,
                            nothingOpen = nothingOpen,
                            detail = { entry -> focusedDetail(entry) { detail(entry, false) } },
                        )
                    }
                }
                ShellLayout.Expanded -> PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(
                            Modifier.width(PermanentDrawerWidth),
                            drawerContainerColor = onWindowGround,
                            windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                        ) { drawerContent(true) }
                    },
                ) {
                    if (route.map) mapPanes(width - PermanentDrawerWidth) else Panes(
                        listWidth = listPaneWidth(layout, width)!!,
                        list = { listPane(it) },
                        detailEntry = route.detail,
                        nothingOpen = nothingOpen,
                        detail = { entry -> focusedDetail(entry) { detail(entry, false) } },
                    )
                }
            }
            // On a phone the list (and its snackbars) is hidden under a note or settings; show them here instead.
            if (!layout.twoPane && route.detail != null) {
                SheafSnackbarHost(
                    snackbar,
                    Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding().padding(bottom = if (route.detail is DetailKey.Note) NoteToolbarRoom else 0.dp),
                )
            }
            DragPreviewLayer()
            if (walking != null) SmoothnessCover(onStop = { walking?.cancel() })
        }
        }

        if (backupFiles != null) backups.Sheets(backupFiles, folders, snackbar)

        if (pane.choosingTemplate) {
            TemplateSheet(onPick = ::fromTemplate, onDismiss = { pane.choosingTemplate = false })
        }

        if (pasting) {
            ImportMarkdownDialog(
                onImport = { markdown ->
                    pasting = false
                    scope.launch { open(notes.importMarkdown(markdown)) }
                },
                onDismiss = { pasting = false },
            )
        }

        LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }
    }
}

/** After this the first screen has come to rest, and what it didn't need may take a frame. */
private const val OPENED_MS = 600L

/** How wide the strip at a phone's start edge is that opens the drawer under dragged notes. */
private val DrawerEdgeWidth = 96.dp
private val EdgeTabHeight = 160.dp

/** How far onto the drawer's own margin the page reaches, for notes on their way back to it. */
private val PageMargin = 24.dp

/**
 * The start edge of a phone's list. Notes brought to it open the drawer, so the folders come into reach. As soon as a
 * note is lifted, a tab says so: it slides out of the edge beside the finger, goes up and down with it, and comes out to
 * meet it, while the whole edge lights up. Notes carried to it go in at once; others that only pass over it (a drag begun
 * on a row beside it) have to stay a moment. Taken back over the page, beside the drawer, they shut it again, as often as
 * someone changes their mind.
 *
 * It lies on the page and goes aside with it, so it is never over the drawer. [onMove] opens the drawer or shuts it.
 */
@Composable
private fun DrawerEdge(drag: LibraryDragState, drawer: DrawerState, drawerWidth: Dp, onMove: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val edge = if (rtl) 1 else -1
    val move by rememberUpdatedState(onMove)
    val far = with(LocalDensity.current) { drawerWidth.toPx() }
    // Whether the drawer lies open or shut; null on its way.
    val open by remember(drawer, far) {
        derivedStateOf {
            val at = drawer.currentOffset
            if (at.isNaN()) drawer.isOpen else if (drawer.isAnimationRunning) null else if (at > -1f) true else if (at < 1f - far) false else null
        }
    }
    val over = drag.hovered == DropKey.DrawerEdge
    val beside = over || drag.hovered == DropKey.Page
    // The note has been away from the edge, so coming there is on purpose.
    var away by remember { mutableStateOf(false) }
    // The drawer has been open under this note already.
    var again by remember(drag.payload) { mutableStateOf(false) }
    LaunchedEffect(open) {
        // What was under the finger has gone from there. Its next step says what is under it now.
        if (drag.hovered == DropKey.DrawerEdge || drag.hovered == DropKey.Page) drag.hovered = null
        if (open == true) {
            drag.nearing = 0f
            again = drag.payload != null
        }
    }
    LaunchedEffect(drag.payload, open, over) {
        if (drag.payload == null || open != false) {
            away = false
        } else if (!over) {
            delay(400)
            away = true
            drag.nearing = 0f
        }
    }
    LaunchedEffect(open, over, beside) {
        when {
            open == true && beside -> delay(300)
            // Shut by another finger while the note stays at the edge, it doesn't spring open at once.
            open == false && over -> if (!away && drag.nearing < 1f) delay(if (again) 900 else 300)
            else -> return@LaunchedEffect
        }
        move(open == false)
    }
    val shuts by animateFloatAsState(if (open == true && beside) 1f else 0f, label = "page takes it back")
    Box(
        Modifier.fillMaxSize().drawBehind {
            if (shuts == 0f) return@drawBehind
            val from = if (rtl) size.width else 0f
            val to = if (rtl) from - DrawerEdgeWidth.toPx() else DrawerEdgeWidth.toPx()
            val light = Brush.horizontalGradient(0f to scheme.primary.copy(alpha = 0.4f * shuts), 1f to Color.Transparent, startX = from, endX = to)
            scale(ASIDE_SCALE) { drawRoundRect(light, cornerRadius = CornerRadius(AsideCorner.toPx())) }
        },
    ) {
        Box(Modifier.offset(x = -PageMargin).fillMaxHeight().width(DrawerEdgeWidth + PageMargin).noteDropTarget(DropKey.DrawerEdge))
        Box(Modifier.padding(start = DrawerEdgeWidth).fillMaxSize().noteDropTarget(DropKey.Page))
        EdgeTab(drag, shown = (drag.lifted || drag.payload != null) && (open == false || drawer.targetValue == DrawerValue.Closed), over, edge)
    }
}

/** How near notes [fromEdge] pixels from the folders' edge are to it, 0 to 1, on a page [wide] with an edge [reach] deep. */
internal fun nearFolders(fromEdge: Float, wide: Float, reach: Float): Float {
    val far = maxOf(wide * 0.75f, reach + 1f)
    return ((far - fromEdge) / (far - reach)).coerceIn(0f, 1f) * 0.99f
}

/** The tab that comes out of the [edge] to meet a carried note, and the light along the whole of it. */
@Composable
private fun EdgeTab(drag: LibraryDragState, shown: Boolean, over: Boolean, edge: Int) {
    val scheme = MaterialTheme.colorScheme
    val rtl = edge > 0
    BoxWithConstraints(Modifier.fillMaxHeight().width(DrawerEdgeWidth)) {
        val tall = constraints.maxHeight.toFloat()
        AnimatedVisibility(
            shown,
            enter = slideInHorizontally(spring(dampingRatio = 0.6f, stiffness = 380f)) { edge * it } + fadeIn(tween(120)),
            exit = slideOutHorizontally(tween(180)) { edge * it } + fadeOut(tween(160)),
        ) {
            // Once the platform carries the notes it says where they are, however often they have been to the folders and back.
            val finger = drag.finger?.takeIf { drag.payload != null }
            val wide = LocalWindowInfo.current.containerSize.width.toFloat()
            val nearing = finger?.let { nearFolders(if (rtl) wide - it.x else it.x, wide, constraints.maxWidth.toFloat()) } ?: drag.nearing
            val near by animateFloatAsState(if (over) 1f else nearing, spring(dampingRatio = 0.6f, stiffness = 500f), label = "edge")
            val ready = over || drag.nearing >= 1f
            val fill by animateColorAsState(if (ready) scheme.primary else scheme.primaryContainer, label = "edge fill")
            val ink = if (ready) scheme.onPrimary else scheme.onPrimaryContainer
            // Beside the finger, and in the middle until there is one to follow.
            val height = with(LocalDensity.current) { EdgeTabHeight.toPx() }
            val at by animateFloatAsState((finger?.y ?: drag.fingerY.takeUnless { it.isNaN() } ?: (tall / 2)).coerceIn(height / 2, maxOf(height / 2, tall - height / 2)), spring(dampingRatio = 0.85f, stiffness = 420f), label = "edge place")
            val glow = scheme.primary
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val from = if (rtl) size.width else 0f
                    drawRect(Brush.horizontalGradient(0f to glow.copy(alpha = 0.12f + 0.3f * near.coerceIn(0f, 1f)), 1f to Color.Transparent, startX = from, endX = size.width - from))
                },
            ) {
                // Narrow while the note may only be changing places in its column, so that it can still be read.
                Column(
                    Modifier
                        .offset { IntOffset(0, (at - height / 2).roundToInt()) }
                        .size(46.dp + 30.dp * near, EdgeTabHeight)
                        .graphicsLayer { scaleY = 0.88f + 0.12f * near }
                        .background(fill, RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 28.dp, bottomEnd = 28.dp))
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = ink, modifier = Modifier.graphicsLayer { translationY = 11.dp.toPx() * (1f - near) }.size(26.dp + 6.dp * near))
                    FittedLabel(SheafTheme.strings.folders, MaterialTheme.typography.labelMedium, ink, Modifier.graphicsLayer { alpha = (near * 1.6f - 0.4f).coerceIn(0f, 1f) }, smallest = 8.sp)
                }
            }
        }
    }
}

/** Room for a phone's toolbar at the foot of a note, which a message leaves clear. */
private val NoteToolbarRoom = 68.dp

/**
 * The map in a window with room beside it: it fills everything right of the rail or the drawer, and a note opened from it lies
 * over its end, a sheet of paper beside the map, which keeps clear of it.
 */
@Composable
private fun MapPanes(map: NoteMapState, asks: MapAsks, room: Dp, detailEntry: DetailKey?, snackbar: SnackbarHostState, detail: @Composable (DetailKey) -> Unit) {
    val wide = (room * 0.46f).coerceIn(340.dp, 560.dp)
    // Kept while it goes.
    var last by remember { mutableStateOf(detailEntry) }
    if (detailEntry != null) last = detailEntry
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 84.dp
    LaunchedEffect(map) { map.standOpen() }
    Box(Modifier.fillMaxSize().clipToBounds()) {
        NoteMapPane(map, open = true, asks = asks, top = top, bottom = 24.dp, side = if (detailEntry != null) wide + 8.dp else 0.dp, beside = detailEntry is DetailKey.Note)
        SheafSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (map.chosen != null && detailEntry == null) mapCardHeight() + 36.dp else 0.dp))
        val page = MaterialTheme.shapes.extraLarge
        AnimatedVisibility(
            detailEntry != null,
            enter = fadeIn() + slideInHorizontally { it / 4 },
            exit = fadeOut() + slideOutHorizontally { it / 4 },
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Surface(Modifier.width(wide + 8.dp).fillMaxHeight().padding(top = 8.dp, bottom = 8.dp, end = 8.dp), shape = page, color = SheafTheme.extras.paper, shadowElevation = 3.dp) {
                AnimatedContent(last, contentKey = { it?.key }, transitionSpec = { fadeIn(tween(220)) togetherWith ExitTransition.KeepUntilTransitionsFinished }) { entry -> if (entry != null) detail(entry) }
            }
        }
    }
}

/** The list beside the detail. The detail fades through when it changes; with nothing open it shows [nothingOpen]. */
@Composable
private fun Panes(
    listWidth: androidx.compose.ui.unit.Dp,
    list: @Composable (Modifier) -> Unit,
    detailEntry: DetailKey?,
    nothingOpen: @Composable () -> Unit,
    detail: @Composable (DetailKey) -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        list(Modifier.width(listWidth).fillMaxHeight())
        // A note is a sheet of paper lying on the library's ground; on true black, where the two match, an outline
        // draws its edge. Settings and folders lie on the ground itself.
        val page = MaterialTheme.shapes.extraLarge
        val edge = SheafTheme.extras.paper == SheafTheme.extras.ground
        Box(
            Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp, bottom = 8.dp, end = 8.dp).clip(page)
                .then(if (edge && detailEntry is DetailKey.Note) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, page) else Modifier),
        ) {
            AnimatedContent(
                targetState = detailEntry,
                contentKey = { it?.key },
                // Over the one before, which stays whole until it is covered: two that fade past each other blink.
                transitionSpec = { fadeIn(tween(220)) togetherWith ExitTransition.KeepUntilTransitionsFinished },
                label = "detail",
            ) { entry ->
                Box(Modifier.fillMaxSize().windowGround()) { if (entry == null) nothingOpen() else detail(entry) }
            }
        }
    }
}

/** Turns a new note's first line into a to-do, so it opens as a checklist. */
private suspend fun startChecklist(notes: NoteRepository, id: NoteId) {
    val session = notes.open(id)
    try {
        session.edit {
            val first = blocks().firstOrNull()
            if (first == null) insertBlock(null, 0, BlockKind.Todo(checked = false)) else setKind(first.id, BlockKind.Todo(checked = false))
        }
    } finally {
        session.close()
    }
}
