// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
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
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.data.createFromTemplate
import app.sheaf.core.designsystem.AppIconLaunchSplash
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.GlassWindow
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalGlassFrozen
import app.sheaf.core.designsystem.SheafSnackbarHost
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.dynamicColorAvailable
import app.sheaf.core.designsystem.motion.LocalNoteOpening
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.slideInHorizontally
import app.sheaf.core.designsystem.motion.slideOutHorizontally
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.onWindowGround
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
import app.sheaf.feature.notes.LocalNoteBounds
import app.sheaf.feature.notes.ManageFoldersScreen
import app.sheaf.feature.notes.NewNoteKind
import app.sheaf.feature.notes.NoteBoundsRegistry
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
import app.sheaf.feature.notes.syncSummary
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.animateDpAsState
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
) {
    val current by settings.settings.collectAsState()
    var showLaunchSplash by rememberSaveable { mutableStateOf(playLaunchAnimation) }
    val strings = appStrings(current.language, Locale.current.toLanguageTag())
    val family = remember(current.arabicFont, current.latinFont) { bundledFamily(current.arabicFont, current.latinFont) }
    val frames = LocalFrameSource.current.let { source -> remember(source) { source?.let(::FrameWatch) } }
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
        glass = current.glass.takeIf { Experiment.LiquidGlass in current.experiments },
        noteFont = family,
        appFont = family.takeIf { current.fontEverywhere },
        motionPace = current.animationPace.factor,
        lowPower = current.powerSaver,
    ) {
        // The root surface gives every screen the theme's ground and its content colour, so nothing falls back to black.
        Surface(modifier.fillMaxSize(), color = SheafTheme.extras.ground) {
            GlassWindow(Modifier.fillMaxSize()) {
                AppLockGate(lock, on = current.appLock) {
                    CompositionLocalProvider(LocalFrameWatch provides frames) {
                        Shell(notes, settings, current, Modifier, sharedText, onSharedTextHandled, onShare, media, pickMarkdownFiles, saveExport, commands, version, start, keyShortcuts, sync, slots)
                    }
                }
                if (showLaunchSplash && current.launchAnimation && !current.powerSaver) {
                    AppIconLaunchSplash(
                        icon = current.appIcon,
                        onFinished = { showLaunchSplash = false },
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
    val drawer = rememberDrawerState(if (start.drawerOpen) DrawerValue.Open else DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val stores = rememberEntryStores()
    val focusManager = LocalFocusManager.current
    val rootFocus = remember { FocusRequester() }
    var pasting by remember { mutableStateOf(false) }
    val detailFocus = remember { DetailFocus() }
    val change: ((AppSettings) -> AppSettings) -> Unit = { settingsRepository.change(it) }

    // A closed entry's ViewModels go once its screen has finished leaving.
    LaunchedEffect(route.detail?.key) {
        delay(800)
        stores.retainOnly(setOfNotNull(route.detail?.key))
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        val layout = ShellLayout.of(width)
        // Notes made here in this run: the editor starts them per "New notes start with" and drops them if left empty.
        var fresh by remember { mutableStateOf(emptySet<String>()) }
        // The one among them that opens on its canvas, until it has.
        var sketch by remember { mutableStateOf<String?>(null) }

        fun show(view: NoteView) {
            route = route.show(view, layout.twoPane)
            pane.closeSearch()
            pane.reset()
            scope.launch { drawer.close() }
        }

        fun open(id: NoteId) {
            route = route.open(id)
            pane.clearSelection()
        }

        fun openSettings() {
            route = route.openSettings()
            scope.launch { drawer.close() }
        }

        fun manageFolders() {
            route = route.copy(detail = DetailKey.Folders)
            scope.launch { drawer.close() }
        }

        // Notes dropped on a folder, Pinned, Not in a folder or the trash; each with Undo.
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
                        val result = snackbar.showSnackbar(strings.movedToFolder(name), actionLabel = strings.undoAction, duration = SnackbarDuration.Short)
                        if (result == SnackbarResult.ActionPerformed) before.forEach { notes.moveNote(it.id, it.folder) }
                    }
                    DropKey.Pinned -> {
                        val newly = before.filterNot { it.pinned }.map { it.id }
                        notes.setPinned(newly, true)
                        val result = snackbar.showSnackbar(strings.pinnedCount(ids.size), actionLabel = strings.undoAction, duration = SnackbarDuration.Short)
                        if (result == SnackbarResult.ActionPerformed) notes.setPinned(newly, false)
                    }
                    DropKey.Trash -> {
                        ids.forEach { notes.trash(it) }
                        val result = snackbar.showSnackbar(strings.movedToTrash(ids.size), actionLabel = strings.undoAction, duration = SnackbarDuration.Short)
                        if (result == SnackbarResult.ActionPerformed) ids.forEach { notes.restore(it) }
                    }
                    DropKey.DrawerEdge, DropKey.RailFolders -> Unit
                }
            }
        }

        // Text and Markdown files dropped on the list from another app: each becomes a note, in the folder on show.
        fun importDropped(texts: List<String>) {
            scope.launch {
                val folder = (route.view.toView() as? NoteView.InFolder)?.id
                val ids = texts.filter { it.isNotBlank() }.map { notes.importMarkdown(it) }
                if (folder != null) notes.moveNotes(ids, folder)
                if (ids.size == 1) open(ids.single()) else if (ids.isNotEmpty()) snackbar.showSnackbar(strings.importedCount(ids.size))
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
            scope.launch {
                val view = route.view.toView()
                val id = make()
                when (view) {
                    is NoteView.InFolder -> notes.moveNote(id, view.id)
                    NoteView.Pinned -> notes.setPinned(id, true)
                    // On the day picked in the calendar; on today, or with none picked, it is simply new.
                    NoteView.Calendar -> pane.calendar.noteDate()?.let { date -> notes.changeDetails(id) { it.copy(date = date) } }
                    else -> Unit
                }
                pane.closeSearch()
                pane.clearSelection()
                drawer.close()
                route = if (view == NoteView.Trash) ShellRoute().open(id) else route.open(id)
            }
        }

        fun newNote(kind: NewNoteKind) = startNote {
            notes.createNote().also { id ->
                fresh = fresh + id.value
                when (kind) {
                    NewNoteKind.Text -> Unit
                    NewNoteKind.Checklist -> startChecklist(notes, id)
                    NewNoteKind.Drawing -> sketch = id.value
                }
            }
        }

        // A template's note is an ordinary one with its title already set, so it is never dropped as empty.
        fun fromTemplate(kind: NoteTemplateKind) {
            pane.choosingTemplate = false
            startNote { notes.createFromTemplate(noteTemplate(kind, strings)) }
        }

        fun import() {
            val pick = pickMarkdownFiles ?: return run { pasting = true }
            scope.launch {
                val files = pick() ?: return@launch
                val ids = files.filter { it.isNotBlank() }.map { notes.importMarkdown(it) }
                if (ids.size == 1) open(ids.single()) else snackbar.showSnackbar(strings.importedCount(ids.size))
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
                    snackbar.showSnackbar(
                        when {
                            !saved -> strings.exportFailed
                            locked > 0 && !withLocked -> strings.exportedWithoutLocked(all.size, locked)
                            else -> strings.exportedCount(all.size)
                        },
                    )
                }
            }
        }

        val backups = rememberBackups(notes, settingsRepository)
        val backupFiles = slots.backups

        fun search() {
            if (!layout.twoPane) closeDetail()
            pane.clearSelection()
            pane.searching = true
        }

        val handle by rememberUpdatedState { command: AppCommand ->
            when (command) {
                AppCommand.NewNote -> newNote(NewNoteKind.Text)
                AppCommand.NewChecklist -> newNote(NewNoteKind.Checklist)
                AppCommand.Search -> search()
                AppCommand.Settings -> openSettings()
                is AppCommand.OpenNote -> scope.launch {
                    // A reminder can outlast its note.
                    if (notes.summary(command.id).first() != null) {
                        drawer.close()
                        open(command.id)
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
            onSharedTextHandled()
            open(id)
        }

        val backStep = backStep(drawer.isOpen, pane.selecting, pane.searching, route, menuOpen = pane.menuOpen)
        BackHandler(enabled = backStep != BackStep.None) {
            when (backStep) {
                BackStep.CloseDrawer -> scope.launch { drawer.close() }
                BackStep.CloseMenu -> pane.closeMenu()
                BackStep.ClearSelection -> pane.clearSelection()
                BackStep.CloseSearch -> pane.closeSearch()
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

        // On a phone, the list stays mounted behind the detail overlay so closing a note or swiping Back never
        // re-composes NotesPane from scratch. All open/close and Predictive Back motion runs purely on GPU layers.
        val noteBounds = remember { NoteBoundsRegistry() }
        var shownDetail by remember { mutableStateOf(route.detail) }
        val detailProgress = remember { Animatable(if (route.detail != null) 1f else 0f) }
        var noteBack by remember { mutableFloatStateOf(0f) }
        var openingNote by remember { mutableStateOf(false) }
        PredictiveBackHandler(
            enabled = backStep == BackStep.Navigate && layout == ShellLayout.Compact && route.detail is DetailKey.Note,
            onProgress = { noteBack = it },
            onBack = ::leaveDetail,
        )
        LaunchedEffect(Unit) {
            snapshotFlow { route.detail to noteBack }.collectLatest { (target, back) ->
                if (target != null) {
                    val freshOpen = shownDetail == null && detailProgress.value <= 0.001f
                    shownDetail = target
                    if (back > 0f) {
                        openingNote = false
                        detailProgress.snapTo((1f - back * NOTE_BACK_REACH).coerceIn(0f, 1f))
                    } else if (detailProgress.value < 0.999f) {
                        openingNote = freshOpen && target is DetailKey.Note
                        try {
                            // Let the newly mounted detail screen complete frame 0 BEFORE starting the spring clock
                            // so composition time never eats the opening animation frames.
                            if (freshOpen) androidx.compose.runtime.withFrameNanos {}
                            detailProgress.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 340f))
                        } finally {
                            openingNote = false
                        }
                    } else {
                        openingNote = false
                    }
                } else if (shownDetail != null) {
                    openingNote = false
                    if (detailProgress.value > 0.001f) {
                        detailProgress.animateTo(0f, spring(dampingRatio = 0.92f, stiffness = 400f))
                    }
                    shownDetail = null
                }
            }
        }

        val frames = LocalFrameWatch.current
        val place = when {
            drawer.isOpen || drawer.targetValue == DrawerValue.Open -> FramePlace.Sidebar
            route.detail is DetailKey.Note -> FramePlace.Note
            route.detail != null -> FramePlace.Settings
            pane.searching -> FramePlace.Search
            route.view == ViewKey.Calendar -> FramePlace.Calendar
            else -> FramePlace.Library
        }
        SideEffect { frames?.place = place }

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
            return true
        }

        fun escape(event: KeyEvent): Boolean {
            if (event.type != KeyEventType.KeyDown || event.key != Key.Escape) return false
            val editing = detailFocus.editing(route.detail?.key)
            when (escapeStep(drawer.isOpen, editing, pane.searching, pane.selecting, route, layout, menuOpen = pane.menuOpen)) {
                EscapeStep.CloseDrawer -> scope.launch { drawer.close() }
                EscapeStep.CloseMenu -> pane.closeMenu()
                EscapeStep.LeaveField -> {
                    focusManager.clearFocus()
                    runCatching { rootFocus.requestFocus() }
                }
                EscapeStep.CloseSearch -> pane.closeSearch()
                EscapeStep.ClearSelection -> pane.clearSelection()
                EscapeStep.CloseDetail -> leaveDetail()
                EscapeStep.None -> return false
            }
            return true
        }

        val listPane: @Composable (Modifier) -> Unit = { mod ->
            NotesPane(
                notes = notes,
                view = route.view.toView(),
                settings = settings,
                onSettingsChange = change,
                state = pane,
                snackbar = snackbar,
                openNote = route.openNote,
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
            )
        }

        val detail: @Composable (DetailKey, Boolean) -> Unit = { entry, stacked ->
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
                            wide = layout != ShellLayout.Compact,
                            onTrashed = { id ->
                                scope.launch {
                                    val result = snackbar.showSnackbar(
                                        strings.movedToTrash(1),
                                        actionLabel = strings.undoAction,
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        notes.restore(id)
                                        open(id)
                                    }
                                }
                            },
                        )
                    }
                }
                DetailKey.Folders -> EntryScope(stores, entry.key) {
                    ManageFoldersScreen(
                        notes = notes,
                        onBack = if (stacked) ::closeDetail else null,
                        onOpenFolder = { show(NoteView.InFolder(it)) },
                        snackbar = snackbar,
                        actionScope = scope,
                    )
                }
                DetailKey.Settings -> EntryScope(stores, entry.key) {
                    val all by notes.notes.collectAsState(initial = null)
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
                        library = library,
                        autoBackupPlace = slots.autoBackups,
                        onBackUpNow = slots.backUpNow,
                        onTestSmoothness = frames?.let { watch -> { testSmoothness(watch) } },
                        onShareText = onShare,
                        onRebuildSearchIndex = notes::catchUpSearch,
                        storageInfo = slots.storageInfo,
                        clearCache = slots.clearCache,
                    )
                }
            }
        }

        val drawerContent: @Composable (Boolean) -> Unit = { permanent ->
            LibraryDrawerContent(
                notes = notes,
                current = if (route.detail == DetailKey.Settings) null else route.view.toView(),
                onSelect = ::show,
                onSettings = ::openSettings,
                onOpen = { id ->
                    open(id)
                    scope.launch { drawer.close() }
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
                )
            }
        }

        // Each detail entry reports its own focus, and lets it go when it leaves, so Esc never sticks.
        val focusedDetail: @Composable (DetailKey, @Composable () -> Unit) -> Unit = { entry, content ->
            DisposableEffect(entry.key) { onDispose { detailFocus.left(entry.key) } }
            Box(Modifier.fillMaxSize().onFocusChanged { detailFocus.changed(entry.key, it.hasFocus) }) { content() }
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
                ShellLayout.Compact -> PushDrawer(
                    drawer = drawer,
                    width = modalDrawerWidth(width),
                    gesturesEnabled = route.detail == null || drawer.isOpen,
                    onClose = { scope.launch { drawer.close() } },
                    content = { drawerContent(false) },
                ) {
                    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    val edge = if (rtl) -1 else 1
                    val scrim = MaterialTheme.colorScheme.scrim
                    val parentFrozen = LocalGlassFrozen.current
                    val morphClip = remember { Path() }
                    val cornerPx = with(density) { 22.dp.toPx() }
                    // Hide list semantics whenever detail is mounted so neither open nor close triggers a mid-animation rebuild.
                    val hideListSemantics = shownDetail != null
                    CompositionLocalProvider(LocalNoteBounds provides noteBounds) {
                        Box(Modifier.fillMaxSize()) {
                            // Layer 0: NotesPane stays alive in composition so returning from a note costs 0ms of
                            // recomposition/layout; GlassScene freezes on its cached GPU layer during the morph.
                            CompositionLocalProvider(
                                LocalGlassFrozen provides {
                                    parentFrozen() || detailProgress.value > 0.001f
                                },
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .then(if (hideListSemantics) Modifier.clearAndSetSemantics {} else Modifier)
                                        .drawWithContent {
                                            val p = detailProgress.value
                                            if (p < 0.995f) {
                                                drawContent()
                                                if (p > 0.001f) drawRect(scrim, alpha = 0.24f * p)
                                            }
                                        }
                                        .graphicsLayer {
                                            val p = detailProgress.value
                                            if (p <= 0.001f || p >= 0.995f) {
                                                scaleX = 1f
                                                scaleY = 1f
                                                return@graphicsLayer
                                            }
                                            val s = 1f - 0.06f * p
                                            scaleX = s
                                            scaleY = s
                                        },
                                ) {
                                    listPane(Modifier.fillMaxSize())
                                }
                            }
                            // Layer 1: Detail overlay (Note / Settings / Folders) with true card-to-screen rounded-rect morph.
                            val active = shownDetail
                            if (active != null) {
                                val noteId = (active as? DetailKey.Note)?.id?.let(::NoteId)
                                CompositionLocalProvider(
                                    LocalNoteOpening provides openingNote,
                                    LocalGlassFrozen provides { detailProgress.value < 0.995f },
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .drawWithContent {
                                                val p = detailProgress.value
                                                if (p <= 0.001f && noteId != null && noteBounds[noteId] != null) return@drawWithContent
                                                val card = if (p < 0.999f && noteId != null) noteBounds[noteId] else null
                                                if (card != null && size.width > 0f && size.height > 0f) {
                                                    val left = card.left * (1f - p)
                                                    val top = card.top * (1f - p)
                                                    val right = card.right + (size.width - card.right) * p
                                                    val bottom = card.bottom + (size.height - card.bottom) * p
                                                    val r = cornerPx * (1f - p)
                                                    morphClip.rewind()
                                                    morphClip.addRoundRect(
                                                        RoundRect(
                                                            left = left,
                                                            top = top,
                                                            right = right,
                                                            bottom = bottom,
                                                            cornerRadius = CornerRadius(r, r),
                                                        ),
                                                    )
                                                    clipPath(morphClip) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                } else {
                                                    drawContent()
                                                }
                                            }
                                            .graphicsLayer {
                                                val p = detailProgress.value
                                                if (p >= 0.999f) {
                                                    scaleX = 1f
                                                    scaleY = 1f
                                                    translationX = 0f
                                                    translationY = 0f
                                                    alpha = 1f
                                                    return@graphicsLayer
                                                }
                                                if (noteId != null) {
                                                    val card = noteBounds[noteId]
                                                    if (card != null && size.width > 0f && size.height > 0f) {
                                                        val startScale = (card.width / size.width).coerceIn(0.75f, 0.96f)
                                                        val scale = startScale + (1f - startScale) * p
                                                        scaleX = scale
                                                        scaleY = scale
                                                        transformOrigin = TransformOrigin(0f, 0f)
                                                        translationX = card.left * (1f - p)
                                                        translationY = card.top * (1f - p)
                                                        alpha = (p / 0.22f).coerceIn(0f, 1f)
                                                    } else {
                                                        val scale = 0.92f + 0.08f * p
                                                        scaleX = scale
                                                        scaleY = scale
                                                        transformOrigin = TransformOrigin.Center
                                                        translationY = (1f - p) * 28.dp.toPx()
                                                        alpha = (p / 0.35f).coerceIn(0f, 1f)
                                                    }
                                                } else {
                                                    translationX = (1f - p) * edge * size.width * 0.18f
                                                    alpha = (p / 0.35f).coerceIn(0f, 1f)
                                                }
                                            },
                                    ) {
                                        focusedDetail(active) { detail(active, true) }
                                    }
                                }
                            }
                        }
                    }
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
                        )
                        Panes(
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
                    Panes(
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
            if (layout == ShellLayout.Compact) DrawerEdge(drag, drawerOpen = drawer.isOpen, onOpen = { scope.launch { drawer.open() } }, Modifier.align(Alignment.CenterStart))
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

/** How far a whole Back gesture winds the way into a note back; the rest runs once the finger lets go. */
private const val NOTE_BACK_REACH = 0.3f

/** Cached rounded clip shape for the note card-to-page GPU transition (avoids per-frame allocation at 120fps). */
private val NoteTransitionShape = RoundedCornerShape(24.dp)

/** How wide the strip at a phone's start edge is that opens the drawer under dragged notes. */
private val DrawerEdgeWidth = 28.dp

/**
 * The start edge of a phone's list. Notes brought to it open the drawer, so the folders come into reach; as soon as a
 * note is lifted, a tab with a folder on it slides out of the edge to say so.
 */
@Composable
private fun DrawerEdge(drag: LibraryDragState, drawerOpen: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val edge = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    // Always there: a target that comes after a drag has begun isn't told of it.
    Box(modifier.fillMaxHeight().width(DrawerEdgeWidth).noteDropTarget(DropKey.DrawerEdge, enabled = !drawerOpen, onHover = onOpen), contentAlignment = Alignment.CenterStart) {
        AnimatedVisibility(
            (drag.lifted || drag.payload != null) && !drawerOpen,
            enter = slideInHorizontally(spring(dampingRatio = 0.6f, stiffness = 380f)) { edge * it } + fadeIn(tween(120)),
            exit = slideOutHorizontally(tween(180)) { edge * it } + fadeOut(tween(160)),
            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
        ) {
            val over = drag.hovered == DropKey.DrawerEdge
            val wide by animateDpAsState(if (over) 64.dp else 44.dp, spring(dampingRatio = 0.55f, stiffness = 500f), label = "edge")
            val fill by animateColorAsState(if (over) scheme.primary else scheme.primaryContainer, label = "edge fill")
            Box(
                Modifier.size(wide, 72.dp).background(fill, RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 24.dp, bottomEnd = 24.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Folder, contentDescription = null, tint = if (over) scheme.onPrimary else scheme.onPrimaryContainer) }
        }
    }
}

/** Room for a phone's toolbar at the foot of a note, which a message leaves clear. */
private val NoteToolbarRoom = 68.dp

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
                transitionSpec = { fadeIn(tween(220, delayMillis = 90)) togetherWith fadeOut(tween(90)) },
                label = "detail",
            ) { entry ->
                if (entry == null) nothingOpen() else detail(entry)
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
