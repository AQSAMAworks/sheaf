// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.designsystem.keepSaying
import app.sheaf.core.data.FileName
import app.sheaf.core.designsystem.NoticeKind
import app.sheaf.core.designsystem.say
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import app.sheaf.core.designsystem.EditorBarSheet
import app.sheaf.core.model.EditorBarLayout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.material.icons.outlined.Wallpaper
import app.sheaf.core.model.CoverLook
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.LocalPageMoment
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.NoteTemplate
import app.sheaf.core.data.createFromTemplate
import app.sheaf.core.data.endingOf
import app.sheaf.core.data.mimeTypeOf
import app.sheaf.core.designsystem.FolderColor
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassEdge
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.NoDeviceLock
import app.sheaf.core.designsystem.NoteTheme
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafSnackbarHost
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.folderIcon
import app.sheaf.core.designsystem.folderTones
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.noteColor
import app.sheaf.core.designsystem.onGlass
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.engine.EngineException
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.SaveTo
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import app.sheaf.core.designsystem.family

/**
 * A note open for editing. Opens the note on entry and saves and closes it when its entry goes (the note stays
 * open across rotation and pane changes, see [EditorHolder]); a note made this run and left empty is deleted.
 *
 * A note in the trash opens only to be read: no caret edits, no toolbar, no pin or move, and the menu offers
 * Restore and Delete forever in place of Move to trash.
 *
 * On a phone the toolbar is a thin bar docked at the bottom edge, above the keyboard while typing; on a large
 * screen or the desktop it floats over the bottom of the page, which keeps room for it under the last line.
 *
 * @param onBack null when the editor is the detail pane beside the list (no back arrow).
 * @param isNew the note was just made: [AppSettings.newNoteStartsWith] decides where the caret starts.
 * @param startDrawing opens an empty canvas as the note opens, once: [onDrawingStarted] says it has.
 * @param folderPicker shows a folder chooser for "Move to folder" and the folder chip.
 * @param onShare shares the note's title and Markdown.
 * @param onNew starts another note: the button at the end of the toolbar.
 * @param onDuplicated opens the copy "Duplicate" made.
 * @param onTrashed the note went to the trash from here (after [onBack]): the app can offer Undo.
 * @param onOpenNote opens another note: one this note links to, or one that links to it. Null leaves such links out.
 * @param fromNote a link in another note led here, so [onBack] goes back to that note.
 * @param onEditorBar the person put other tools in the bar over the keyboard; [settings] say so from then on.
 * @param onMapKnown the person has read whose map it is and goes on to it; [settings] say so from then on.
 * @param media what the platform brings into a note besides text: pictures, recordings, places.
 * @param onShowOnMap shows where the note lies on the map of the notes; null while there is none.
 * @param surroundings the note's place on that map with what lies around it, at the end of the page.
 * @param wide a large screen or the desktop: the toolbar floats and stays, and the text column is capped.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NoteEditorScreen(
    notes: NoteRepository,
    id: NoteId,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    settings: AppSettings = AppSettings(),
    isNew: Boolean = false,
    startDrawing: Boolean = false,
    onDrawingStarted: () -> Unit = {},
    folderPicker: (@Composable (current: FolderId?, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) -> Unit)? = null,
    onShare: ((title: String, text: String) -> Unit)? = null,
    onNew: (() -> Unit)? = null,
    onDuplicated: (NoteId) -> Unit = {},
    onTrashed: (NoteId) -> Unit = {},
    onOpenNote: ((NoteId) -> Unit)? = null,
    fromNote: Boolean = false,
    media: NoteMedia = NoteMedia.None,
    onMapKnown: () -> Unit = {},
    onEditorBar: ((EditorBarLayout) -> Unit)? = null,
    wide: Boolean = false,
    onShowOnMap: (() -> Unit)? = null,
    surroundings: (@Composable () -> Unit)? = null,
) {
    val holder = rememberEditorHolder(notes, id, newNote = if (isNew) settings.newNoteStartsWith else null)
    val controller by holder.controller.collectAsState()
    val summary by holder.summary.collectAsState()
    // Only what the look and the lock need, so typing doesn't come through here.
    val open = controller
    val live = remember(open) { open?.content?.map { it.details to it.folder }?.distinctUntilChanged() }
        ?.collectAsState(open?.content?.value?.let { it.details to it.folder })?.value
    val details = live?.first ?: summary?.details ?: NoteDetails()
    val folder = folderOf(notes, if (live != null) live.second else summary?.folder)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, holder) {
        val watch = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) holder.away() else if (event == Lifecycle.Event.ON_START) holder.back()
        }
        lifecycle.addObserver(watch)
        onDispose { lifecycle.removeObserver(watch) }
    }
    // The page that is about to move waits for this: the note's own look, its lines laid out.
    val moment = LocalPageMoment.current
    val missing by holder.missing.collectAsState()
    if (missing || (open != null && summary != null)) LaunchedEffect(moment) { moment.ready() }
    // Saved as the way back begins, so that the list comes back with what was just written.
    LaunchedEffect(moment, open) {
        if (open == null) return@LaunchedEffect
        snapshotFlow { moment.leaving }.first { it }
        open.flush()
    }
    NoteTheme(noteColor(details.color, folder?.color)) {
        if (details.locked && !holder.unlocked) {
            LockedNote(onOpened = { holder.unlocked = true }, onBack = onBack, modifier = modifier)
        } else {
            if (details.locked) {
                val lock = LocalDeviceLock.current
                DisposableEffect(lock) {
                    lock.showsLocked(true)
                    onDispose { lock.showsLocked(false) }
                }
            }
            EditorScreen(
                notes, id, holder, onBack, modifier, details.over(settings), settings, startDrawing, onDrawingStarted, folderPicker, onShare, onNew, onDuplicated,
                onTrashed, onOpenNote, fromNote, media, onMapKnown, onEditorBar, wide, onShowOnMap, surroundings,
            )
        }
    }
}

/** What the bars and the lines under the title show of a note's content. */
private data class NoteState(val details: NoteDetails, val folder: FolderId?, val pinned: Boolean, val canUndo: Boolean, val canRedo: Boolean, val inked: Boolean) {
    constructor(content: NoteRepository.NoteContent, canUndo: Boolean) :
        this(content.details, content.folder, content.pinned, canUndo, content.canRedo, content.blocks.any { it.ink.isNotEmpty() })
}

/** What [part] makes of this state for [owner]: what reads it is drawn again only when that changes, not with every value. */
@Composable
internal fun <T, R> StateFlow<T>.collectPart(owner: Any, part: (T) -> R): R =
    remember(owner) { map(part).distinctUntilChanged() }.collectAsState(remember(owner) { part(value) }).value

/** The open note itself. [settings] carry its own typeface and paper; [app] is what they are for the rest of the notes. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditorScreen(
    notes: NoteRepository,
    id: NoteId,
    holder: EditorHolder,
    onBack: (() -> Unit)?,
    modifier: Modifier,
    settings: AppSettings,
    app: AppSettings,
    startDrawing: Boolean,
    onDrawingStarted: () -> Unit,
    folderPicker: (@Composable (current: FolderId?, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) -> Unit)?,
    onShare: ((title: String, text: String) -> Unit)?,
    onNew: (() -> Unit)?,
    onDuplicated: (NoteId) -> Unit,
    onTrashed: (NoteId) -> Unit,
    onOpenNote: ((NoteId) -> Unit)?,
    fromNote: Boolean,
    media: NoteMedia,
    onMapKnown: () -> Unit,
    onEditorBar: ((EditorBarLayout) -> Unit)?,
    wide: Boolean,
    onShowOnMap: (() -> Unit)?,
    surroundings: (@Composable () -> Unit)?,
) {
    val controller by holder.controller.collectAsState()
    val trashedHere by holder.trashed.collectAsState()
    val missing by holder.missing.collectAsState()
    val summary by holder.summary.collectAsState()
    val vanished by holder.vanished.collectAsState()
    var deletedHere by remember(id) { mutableStateOf(false) }
    var confirmingDelete by remember(id) { mutableStateOf(false) }

    val strings = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    // The floating toolbar of a large screen slides down out of the way while the note is scrolled down.
    val toolbarScroll = FloatingToolbarDefaults.exitAlwaysScrollBehavior(exitDirection = FloatingToolbarExitDirection.Bottom)

    var findOpen by remember(id) { mutableStateOf(false) }
    var query by remember(id) { mutableStateOf("") }
    var matchIndex by remember(id) { mutableIntStateOf(0) }
    var panelOpen by remember(id) { mutableStateOf(false) }
    var options by remember(id) { mutableStateOf(false) }
    var looking by remember(id) { mutableStateOf(false) }
    var choosingEmoji by remember(id) { mutableStateOf(false) }
    var reminding by remember(id) { mutableStateOf(false) }
    var dayPicking by remember(id) { mutableStateOf<DayPart?>(null) }
    var goTo by remember(id) { mutableStateOf<BlockId?>(null) }
    // The page is being written over by hand.
    var inkOn by remember(id) { mutableStateOf(false) }
    var clearingInk by remember(id) { mutableStateOf(false) }
    var exporting by remember(id) { mutableStateOf(false) }
    val exportDelivery = LocalExportDelivery.current
    var picking by remember(id) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    val arrivedFiles by notes.arrivedAttachments.collectAsState()

    val editor = controller
    // Deleted for good while open (from the list beside it, or by emptying the trash): nothing typed now could be
    // kept, so the note says it is gone instead of silently dropping what is written.
    val gone = vanished || deletedHere || editor?.gone?.collectAsState()?.value == true
    // Until the note's state has loaded it may be in the trash, so it shows nothing and takes no edits yet.
    val known = summary != null && !gone
    val readOnly = !known || trashedHere || summary?.trashed == true
    SideEffect {
        editor?.readOnly = readOnly
        editor?.workOutSums = settings.workOutSums
    }
    // Only what the bars and the lines under the title show: a letter typed changes none of it, so it draws again
    // nothing here, and in the note only the line it is in.
    val now = editor?.let { open -> open.content.collectPart(open) { NoteState(it, open.canUndo(it)) } }
    val inking = inkOn && !readOnly
    val typing = editor?.let { open -> open.selection.collectPart(open) { it != null } } == true
    val matches = if (!findOpen || editor == null) {
        emptyList()
    } else {
        val content = editor.content.collectAsState().value
        remember(content.title, content.blocks, query) { findMatches(content.title, content.blocks, query) }
    }
    if (matchIndex >= matches.size && matches.isNotEmpty()) matchIndex = matches.lastIndex
    val find = remember(matches, matchIndex) { FindMarks(matches, matchIndex) }
    LaunchedEffect(typing) { if (!typing && !wide) panelOpen = false }

    val hideKeyboard = {
        focusManager.clearFocus()
        keyboard?.hide()
        Unit
    }
    val colorFromPicture by rememberUpdatedState(Experiment.ColorFromPicture in settings.experiments)
    // The experiment: a note that has no colour takes the one of its first picture, once, and it is the note's to change.
    suspend fun lendColor() {
        val note = holder.controller.value ?: return
        if (!colorFromPicture || note.content.value.details.color != null) return
        val color = pictureColors(note.content.value.let { coverBlocks(it.details.covers) + it.blocks }, notes::attachmentPath).firstOrNull() ?: return
        note.changeDetails { if (it.color == null) it.copy(color = color) else it }
    }
    // In the editor's own scope, which outlives the screen being made again while a picker or the camera is open (Android
    // recreates the activity on rotation), so the pictures still arrive in the note.
    fun bring(ask: suspend (NoteId, TakePicture) -> Unit, use: (List<String>) -> Unit = { holder.controller.value?.insertImages(it) }) {
        holder.launch {
            val arrived = ArrayList<String>()
            var lost = false
            ask(id) { bytes, mime ->
                try {
                    arrived += notes.putAttachment(bytes, mime)
                } catch (_: EngineException) {
                    lost = true
                }
            }
            if (lost) launch { snackbar.say(strings.notStored, kind = NoticeKind.Problem) }
            if (arrived.isEmpty()) return@launch
            use(arrived)
            lendColor()
        }
    }
    val said by rememberUpdatedState(strings)
    holder.player = media.player
    val unstored = holder.unstored
    LaunchedEffect(unstored) {
        if (unstored != null && snackbar.keepSaying(said.notStored, NoticeKind.Problem, said.tryAgain)) holder.storeAgain()
    }
    val placeTools = remember(media, holder, settings.knowsMap) {
        val maps = media.maps ?: return@remember PlaceTools()
        PlaceTools(
            open = { holder.placing = Placing(it) },
            // For a place that came from another device too, so not before this one's owner knows whom that asks.
            fetchMap = if (!settings.knowsMap) ({ }) else ({ block ->
                val kind = block.kind as? BlockKind.Place
                val picture = kind?.let { mapPicture(maps, it.at, it.zoom.coerceAtMost(MapCamera.Nearest.toInt())) }
                if (picture != null) holder.controller.value?.keepMap(block.id, kind, notes.putAttachment(picture, "image/png"))
            }),
        )
    }
    val attaching = remember(media, holder, readOnly) {
        if (readOnly) return@remember Attaching()
        Attaching(
            buildMap {
                media.choosePictures?.let { put(Attachable.Pictures) { bring(it) } }
                media.photograph?.let { put(Attachable.Photo) { bring(it) } }
                media.recorder?.let { put(Attachable.Recording) { holder.record(it) { refused -> snackbar.say(if (refused == RecordingStart.Denied) said.microphoneDenied else said.recordingFailed, kind = NoticeKind.Problem) } } }
                if (media.maps != null) put(Attachable.Place) { holder.placing = Placing(null) }
                put(Attachable.Drawing) { holder.controller.value?.insertDrawing() }
            },
        )
    }
    val addCover: (() -> Unit)? = remember(media, holder, readOnly) {
        val choose = media.choosePictures?.takeIf { !readOnly } ?: return@remember null
        {
            bring(choose) { new ->
                holder.controller.value?.changeDetails { d -> d.copy(covers = (d.covers + new).distinct().take(NoteDetails.MAX_COVERS)) }
            }
        }
    }
    val openNote by rememberUpdatedState(onOpenNote)
    val goneMessage by rememberUpdatedState(strings.linkedNoteGone)
    val noteLinks = remember(holder, onOpenNote != null) {
        if (onOpenNote == null) return@remember null
        NoteLinks(
            find = { notes.linkTargets(it, from = id, limit = NOTE_LINK_CHOICES) },
            summary = notes::summary,
            folders = notes.folders,
            backlinks = notes.backlinks(id),
            create = { title, link ->
                // Like a picture, in the editor's own scope: the link is written even if the screen is made again.
                holder.launch {
                    val made = notes.createFromTemplate(NoteTemplate(title, emptyList()))
                    holder.controller.value?.content?.value?.folder?.let { notes.moveNote(made, it) }
                    link(made)
                }
            },
            open = { target ->
                scope.launch { if (notes.summary(target).first() == null) snackbar.say(goneMessage, kind = NoticeKind.Problem) else openNote?.invoke(target) }
            },
        )
    }
    val deleteForever = {
        confirmingDelete = false
        deletedHere = true
        scope.launch {
            notes.deleteForever(id)
            onBack?.invoke()
        }
        Unit
    }
    val openFind = {
        findOpen = true
        matchIndex = 0
    }
    val closeFind = {
        findOpen = false
        query = ""
    }
    val fonts = LocalFontFamilyResolver.current
    val printLetters = remember(fonts) { TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr, cacheSize = 0) }
    val region = androidx.compose.ui.text.intl.Locale.current.region
    val printFolder = folderOf(notes, now?.folder)?.name
    val printFamily = settings.font.family
    val made: suspend (Block?, ExportFormat) -> ExportedFile = { alone, format ->
        val content = holder.controller.value!!.content.value
        exportNote(
            title = if (alone == null) content.title else partTitle(strings, alone.kind, content.title),
            covers = if (alone == null) content.details.covers else emptyList(),
            blocks = if (alone == null) content.blocks else listOf(alone.copy(parent = null, depth = 0)),
            meta = printMeta(strings, printFolder, content.details.date ?: summary?.updatedAt),
            strings = strings,
            format = format,
            fonts = fonts,
            paper = Paper.forRegion(region),
            attachmentPath = notes::attachmentPath,
            family = printFamily,
            alone = alone != null,
            doneDates = settings.doneDates,
        )
    }

    /** Keeps [file] where the settings say and says where that is, with sharing it a tap away. Whether it was kept. */
    suspend fun keep(file: ExportedFile, name: FileName? = null): Boolean {
        val delivery = exportDelivery ?: return false
        val place = when (val kept = delivery.keep(file)) {
            Kept.Cancelled -> return false
            Kept.FolderGone -> {
                scope.launch { snackbar.say(strings.saveFolderGone, kind = NoticeKind.Problem) }
                if (!delivery.save(file)) return false
                null
            }
            is Kept.Saved -> kept.place
        }
        name?.let { notes.countFile(it) }
        scope.launch {
            val share = strings.share.takeIf { delivery.canShare }
            val pressed = snackbar.say(fileNameRead(file.title + "." + file.extension), NoticeKind.Saved, action = share, detail = place?.let(strings::savedTo) ?: strings.exportSaved)
            if (pressed) delivery.share(file)
        }
        return true
    }

    /** What the note keeps of [block] as it came: a photo with nothing lost, not a print of it. */
    suspend fun original(block: Block, attachment: String): ExportedFile? {
        val bytes = notes.attachmentPath(attachment)?.let { path -> withContext(Dispatchers.Default) { readFile(path) } } ?: return null
        val type = mimeTypeOf(bytes)
        val name = block.text.ifBlank { partTitle(strings, block.kind, holder.controller.value?.content?.value?.title.orEmpty()) }
        return ExportedFile(name, endingOf(type).removePrefix(".").ifEmpty { "bin" }, type, bytes)
    }

    /** The picture of [block] with what is drawn on it, as one picture; null when nothing is. */
    suspend fun drawnOn(block: Block, attachment: String): ExportedFile? {
        val path = notes.attachmentPath(attachment) ?: return null
        val made = withContext(Dispatchers.Default) {
            val size = pictureSize(path) ?: return@withContext null
            val ink = inkOnPicture(block, size)
            if (ink.isEmpty()) null else editedPicture(path, PictureEdit(ink = ink), printLetters)
        } ?: return null
        val name = block.text.ifBlank { partTitle(strings, block.kind, holder.controller.value?.content?.value?.title.orEmpty()) }
        return ExportedFile(name, endingOf(made.second).removePrefix("."), made.second, made.first)
    }

    /** Opens the picture of [block], in the note or in its [cover], to cut it, turn it and draw on it. */
    fun editPicture(block: Block, cover: Boolean) {
        val hash = (block.kind as? BlockKind.Image)?.attachment ?: return
        hideKeyboard()
        holder.launch {
            val size = notes.attachmentPath(hash)?.let { path -> withContext(Dispatchers.Default) { pictureSize(path) } }
            holder.viewing = null
            if (size == null) {
                snackbar.say(strings.pictureNotEditable, kind = NoticeKind.Problem)
            } else {
                snackbar.currentSnackbarData?.dismiss()
                holder.editing = PictureEditing(block.id, hash, cover, size, if (cover) emptyList() else inkOnPicture(block, size))
            }
        }
    }

    /** Puts what was made of a picture in its place. */
    fun keepPicture(editing: PictureEditing, into: EditorController, paper: Color) {
        if (editing.saving) return
        editing.saving = true
        holder.launch {
            try {
                // As it is now: whatever is done meanwhile isn't in the file.
                val edit = editing.now
                val ink = editing.inkLeft()
                val cut = editing.cut()
                val made = if (editing.cover || edit.shape != editing.begun.shape || edit.look != editing.begun.look) {
                    val path = notes.attachmentPath(editing.attachment) ?: throw IllegalStateException("the picture isn't here")
                    // A cover has no ink of its own: what is drawn on it becomes part of it.
                    val file = withContext(Dispatchers.Default) { editedPicture(path, edit, printLetters.takeIf { editing.cover }, paper) } ?: throw IllegalStateException("the picture can't be read")
                    notes.putAttachment(file.first, file.second)
                } else {
                    null
                }
                holder.editing = null
                if (!editing.cover) {
                    into.editPicture(editing.block, made, ink, editing.begun.ink.mapTo(HashSet()) { it.id }, cut)
                } else if (made != null && made != editing.attachment) {
                    fun swap(from: String, to: String) = into.changeDetails { d -> d.copy(covers = d.covers.map { if (it == from) to else it }.distinct()) }
                    swap(editing.attachment, made)
                    if (snackbar.say(strings.coverEdited, action = strings.undoAction)) swap(made, editing.attachment)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Out of memory included: a picture too large to make again says so and stays as it was.
                editing.saving = false
                snackbar.say(strings.pictureEditFailed, kind = NoticeKind.Problem)
            }
        }
    }

    fun deliver(alone: Block?, format: ExportFormat, share: Boolean) {
        val delivery = exportDelivery ?: return
        scope.launch {
            try {
                val kept = when (val kind = alone?.kind) {
                    is BlockKind.Image -> kind.attachment
                    is BlockKind.Audio -> kind.attachment
                    else -> null
                }
                val file = (if (kept != null) alone!!.takeIf { it.ink.isNotEmpty() && it.kind is BlockKind.Image }?.let { drawnOn(it, kept) } ?: original(alone, kept) else made(alone, format)) ?: throw IllegalStateException("the file isn't here")
                val name = notes.nameFile(settings.fileNaming, file.title)
                if (share) {
                    delivery.share(file.named(name.name))
                    notes.countFile(name)
                } else if (settings.askFileName && settings.saveTo != SaveTo.Ask) {
                    holder.naming = NamingFile(file, name)
                } else {
                    keep(file.named(name.name), name)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Out of memory included: what is too big to draw says so rather than closing the app.
                snackbar.say(strings.savePartFailed, kind = NoticeKind.Problem)
            }
        }
    }
    val blockExport = exportDelivery?.let { delivery ->
        BlockExport(delivery.canShare, save = { b, f -> deliver(b, f, share = false) }, share = { b, f -> deliver(b, f, share = true) })
    }

    val shareText: ((String) -> Unit)? = onShare?.let { share -> { text -> share(editor?.content?.value?.title.orEmpty(), text) } }

    // Back closes what is open over the note before it leaves the note.
    if (inking) EditorBackHandler(enabled = true) { inkOn = false }
    if (panelOpen || findOpen) {
        EditorBackHandler(enabled = true) { if (panelOpen) panelOpen = false else closeFind() }
    }

    fun shortcut(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val e = editor?.takeIf { known && !trashedHere } ?: return false
        if (event.key == Key.Escape) {
            return when {
                inking -> {
                    inkOn = false
                    true
                }
                findOpen -> closeFind().let { true }
                panelOpen -> {
                    panelOpen = false
                    true
                }
                else -> false
            }
        }
        if (!(event.isCtrlPressed || event.isMetaPressed)) return false
        if (event.key == Key.F) {
            openFind()
            return true
        }
        // A note only being read takes no edits; the controller refuses them too.
        if (readOnly) return false
        when (event.key) {
            Key.Z -> if (event.isShiftPressed) e.redo() else e.undo()
            Key.Y -> e.redo()
            Key.One, Key.NumPad1 -> e.applyKind(BlockKind.Heading(1))
            Key.Two, Key.NumPad2 -> e.applyKind(BlockKind.Heading(2))
            Key.Three, Key.NumPad3 -> e.applyKind(BlockKind.Heading(3))
            Key.Zero, Key.NumPad0 -> e.applyKind(BlockKind.Paragraph)
            Key.L -> if (event.isShiftPressed) e.toggleKind(BlockKind.Todo(false)) else return false
            else -> return false
        }
        return true
    }

    // Pictures, text and Markdown files dropped from outside the app go in after the caret, as one undo step each.
    val dropReader = rememberDropReader()
    var dropHover by remember { mutableStateOf(false) }
    val dropTarget = remember(holder, editor, readOnly) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                dropHover = false
                val target = editor ?: return false
                val read = dropReader.take(event) ?: return false
                // Tied to the note's editor, and checked again once read: a note closed or left while the files
                // were read takes nothing.
                holder.launch {
                    val dropped = read()
                    val pictures = dropped.pictures.map { (bytes, type) -> notes.putAttachment(bytes, type) }
                    if (!target.isOpen) return@launch
                    if (pictures.isNotEmpty()) {
                        target.insertImages(pictures)
                        lendColor()
                    }
                    for (text in dropped.texts) if (target.isOpen) target.insertMarkdown(text)
                }
                return true
            }

            override fun onEntered(event: DragAndDropEvent) {
                dropHover = true
            }

            override fun onExited(event: DragAndDropEvent) {
                dropHover = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                dropHover = false
            }
        }
    }
    val drawingId = editor?.drawing?.collectAsState()?.value?.takeIf { !readOnly }
    // Where the note's page ends in the window, above the toolbar; the "/" menu and the link bar stay clear of it.
    var pageFloor by remember { mutableIntStateOf(Int.MAX_VALUE) }
    var screenFloor by remember { mutableIntStateOf(0) }
    // On a phone the note goes on beneath the bars, all the way to the edges of the screen, so the bars can go out of the way
    // of what is read without the page moving. Under glass it does so on a large screen too.
    val glass = glassChosen
    val under = !wide
    val scene = rememberGlassScene()
    val cover = remember { PageCover() }
    // The keyboard only lies over the page: nothing gets another size for it, and what stands on it asks for its height as it is
    // placed. That is the frame the keyboard moves in; whatever is composed for it comes one later.
    val ime = WindowInsets.ime
    val systemBar = WindowInsets.navigationBars
    val pixels = LocalDensity.current
    val keyboardNow = remember(ime, systemBar, pixels) { { (ime.getBottom(pixels) - systemBar.getBottom(pixels)).coerceAtLeast(0) } }
    SideEffect { cover.keyboardNow = keyboardNow }
    val moment = LocalPageMoment.current
    LaunchedEffect(moment, cover) { snapshotFlow { moment.leaving }.collect { cover.held = if (it) cover.bottom else null } }
    val bars = rememberBarHiding(cover)
    val listState = rememberLazyListState()
    if (editor != null) {
        bars.FollowKeyboard(editor, listState, needed = panelOpen || findOpen || inking || holder.recorder != null, enabled = under && settings.hideBars)
    }
    Box(
        modifier
            .onGloballyPositioned { screenFloor = it.boundsInWindow().bottom.roundToInt() }
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event -> editor != null && !readOnly && dropReader.accepts(event) },
                target = dropTarget,
            ),
    ) {
    Scaffold(
        // The Scaffold sizes the box, as it sized the screen before; the canvas matches it.
        modifier = Modifier
            // Under the open canvas the note is out of sight, so out of a screen reader's way too.
            .then(if (drawingId != null || holder.editing != null) Modifier.clearAndSetSemantics {} else Modifier)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .onPreviewKeyEvent(::shortcut),
        topBar = {
            CompositionLocalProvider(LocalGlassScene provides scene.takeIf { glass }) {
            Box(Modifier.onSizeChanged { cover.top = if (glass || under) it.height else 0 }) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = 1f - bars.gone }) { GlassEdge(SheafTheme.extras.paper) }
            Column(Modifier.graphicsLayer { translationY = -bars.away(size.height) }) {
                EditorTopBar(
                    glass = glass,
                    navigationIcon = {
                        if (onBack != null) {
                            val arrow = @Composable { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = if (fromNote) strings.back else strings.backToNotes) }
                            if (glass) {
                                GlassSurface(
                                    CircleShape,
                                    SheafTheme.extras.paperFloat,
                                    Modifier.padding(horizontal = 8.dp).size(44.dp),
                                    depth = GlassDepth.Button,
                                    onClick = onBack,
                                    contentAlignment = Alignment.Center,
                                ) { arrow() }
                            } else {
                                FilledIconButton(
                                    onClick = onBack,
                                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = SheafTheme.extras.paperFloat, contentColor = MaterialTheme.colorScheme.onSurface),
                                    modifier = Modifier.padding(horizontal = 8.dp).size(44.dp),
                                    content = arrow,
                                )
                            }
                        }
                    },
                    actions = {
                        // One pill for what is done with the note, as round as the button across from it.
                        GlassSurface(
                            CircleShape,
                            SheafTheme.extras.paperFloat,
                            Modifier.padding(end = 8.dp),
                            depth = GlassDepth.Button,
                            elevation = 0.dp,
                            ink = if (glass) MaterialTheme.colorScheme.onSurface else contentColorFor(SheafTheme.extras.paperFloat),
                        ) {
                            Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (inking && editor != null && now != null) {
                                    IconButton(onClick = { editor.undo() }, enabled = now.canUndo) {
                                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = strings.undo)
                                    }
                                    IconButton(onClick = { editor.redo() }, enabled = now.canRedo) {
                                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = strings.redo)
                                    }
                                    IconButton(onClick = { clearingInk = true }, enabled = now.inked) {
                                        Icon(Icons.Rounded.DeleteSweep, contentDescription = strings.clearInk)
                                    }
                                    Button(onClick = { inkOn = false }, modifier = Modifier.padding(start = 4.dp).height(44.dp)) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text(strings.doneDrawing, modifier = Modifier.padding(start = 8.dp))
                                    }
                                } else if (editor != null && now != null && known && !trashedHere) {
                                    // Undo and redo appear once there is history, so a note just opened has a calm bar.
                                    if (!readOnly && (now.canUndo || now.canRedo)) {
                                        IconButton(onClick = { editor.undo() }, enabled = now.canUndo, modifier = Modifier.keepsTextFocus()) {
                                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = strings.undo)
                                        }
                                        IconButton(onClick = { editor.redo() }, enabled = now.canRedo, modifier = Modifier.keepsTextFocus()) {
                                            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = strings.redo)
                                        }
                                    }
                                    if (!readOnly && wide) {
                                        IconToggleButton(checked = now.pinned, onCheckedChange = editor::setPinned) {
                                            Icon(
                                                if (now.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = strings.pin,
                                            )
                                        }
                                    }
                                    if (onShare != null && wide) {
                                        IconButton(
                                            onClick = {
                                                // One place to send a note from: as text, a PDF or a picture.
                                                if (exportDelivery != null) {
                                                    exporting = true
                                                    scope.launch { editor.flush() }
                                                } else {
                                                    onShare(editor.content.value.title, editor.markdown())
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = strings.share)
                                        }
                                    }
                                    if (!readOnly) {
                                        ToolButton(Icons.Rounded.Palette, strings.noteLook) {
                                            hideKeyboard()
                                            looking = true
                                        }
                                        ToolButton(Icons.Rounded.Gesture, strings.drawOnNote) {
                                            hideKeyboard()
                                            panelOpen = false
                                            closeFind()
                                            inkOn = true
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            hideKeyboard()
                                            options = true
                                            // So what the sheet says of the note is of the note as it is now.
                                            scope.launch { editor.flush() }
                                        },
                                    ) { Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions) }
                                }
                            }
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
                AnimatedVisibility(findOpen, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    FindBar(
                        query = query,
                        onQuery = {
                            query = it
                            matchIndex = 0
                        },
                        index = matchIndex,
                        total = matches.size,
                        onMove = { step -> if (matches.isNotEmpty()) matchIndex = (matchIndex + step).mod(matches.size) },
                        onClose = closeFind,
                    )
                }
            }
            // With the bar gone the clock and the battery still stand on paper, not on the words passing under them.
            if (under) {
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .graphicsLayer { alpha = bars.gone }
                        .background(SheafTheme.extras.paper.copy(alpha = .92f)),
                )
                // While someone writes, what is left of the bar: a tap there brings it back.
                if (bars.writing) {
                    val away by remember { derivedStateOf { bars.gone > .5f } }
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                            .size(width = 96.dp, height = 28.dp)
                            .graphicsLayer { alpha = ((bars.gone - .5f) * 2f).coerceIn(0f, 1f) }
                            .then(if (away) Modifier.keepsTextFocus().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = strings.showTopBar, role = Role.Button) { scope.launch { bars.settle(0f) } } else Modifier),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(Modifier.padding(top = 5.dp).size(width = 36.dp, height = 5.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .45f), CircleShape))
                    }
                }
            }
            }
            }
        },
        containerColor = SheafTheme.extras.paper,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .then(if (glass || under) Modifier else Modifier.padding(padding))
                // On a phone the note also goes on under the system's own bar.
                .then(if (under) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))),
        ) {
            // What is left between the top bar and the keyboard: the panel's shape and height follow it, so the note
            // always keeps a fair share of what can be seen.
            val fontScale = LocalDensity.current.fontScale
            val barUnder = if (under) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
            val whole = if (glass || under) maxHeight - padding.calculateTopPadding() - barUnder else maxHeight
            val room = remember(whole, cover, pixels) { { whole - with(pixels) { cover.keyboard.toDp() } } }
            val compactPanel by remember(room, fontScale) { derivedStateOf { compactFormatPanel(room(), fontScale) } }
            // Above the docked toolbar, whose 64 dp and its 16 dp margin a floating one leaves clear.
            val panelMaxHeight = remember(room, wide) { { room() * (1f - NoteShareAbovePanel) - if (wide) FloatingToolbarRoom else 0.dp } }
            // What floats at a wide page's foot stands on the keyboard too.
            val lifted = Modifier.offset { IntOffset(0, -cover.keyboard) }
            // A large screen floats the toolbar over the page, beside the text. On a phone it is docked, full width, above the
            // keyboard while that is up.
            val paper = SheafTheme.extras.paper
            val floating = !readOnly && wide
            val floats = with(pixels) { if (floating) FloatingToolbarRoom.roundToPx() else 0 }
            SideEffect { cover.above = floats }
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalNoteLinks provides noteLinks, LocalAttaching provides attaching, LocalSoundPlayer provides media.player, LocalPlaceTools provides placeTools, LocalBlockExport provides blockExport, LocalShareText provides shareText) {
                    when {
                        trashedHere || missing || gone -> Text(
                            if (trashedHere) strings.movedToTrash else strings.noteGone,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                        editor != null && now != null && known -> {
                            val note = @Composable { place: Modifier ->
                                BoxWithConstraints(
                                    place
                                        .fillMaxWidth()
                                        .then(if (glass) Modifier.glassScene(scene).background(SheafTheme.extras.paper) else Modifier)
                                        .onGloballyPositioned { pageFloor = it.boundsInWindow().bottom.roundToInt() }
                                        // While the panel is open the toolbar stays put, so the panel above it never floats over a gap.
                                        .then(if (floating && !panelOpen && settings.hideBars) Modifier.nestedScroll(toolbarScroll) else Modifier)
                                        .then(if (under) Modifier.nestedScroll(bars) else Modifier),
                                ) {
                                    val side = maxOf(20.dp, (maxWidth - 720.dp) / 2)
                                    // A phone's margins have room for a line's grip, at either end of it.
                                    val margin = if (wide || readOnly) side else maxOf(side, GripMargin)
                                    CompositionLocalProvider(LocalPageFloor provides { if (pageFloor == Int.MAX_VALUE) pageFloor else pageFloor - cover.bottom }) {
                                        NoteEditor(
                                            controller = editor,
                                            modifier = Modifier.fillMaxSize(),
                                            settings = settings,
                                            listState = listState,
                                            // The floating toolbar covers the page's foot: keep the last line clear of it.
                                            contentPadding = PaddingValues(start = margin, end = margin, bottom = if (floating) FloatingToolbarRoom else 24.dp),
                                            opening = if (now.details.covers.isEmpty()) null else ({
                                                val tall = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
                                                CoverPictures(
                                                    now.details.covers,
                                                    CoverLook.of(now.details.coverLook),
                                                    CoverTools(
                                                        attachmentPath = notes::attachmentPath,
                                                        arrived = arrivedFiles,
                                                        open = { holder.viewing = Viewing(coverId(it), cover = true) },
                                                        change = if (readOnly) null else editor::changeDetails,
                                                        add = addCover,
                                                        edit = if (readOnly) null else ({ editPicture(coverBlocks(listOf(it)).single(), cover = true) }),
                                                        marked = { !under || bars.gone < .5f },
                                                    ),
                                                    most = minOf(tall * .5f, 420.dp),
                                                )
                                            }),
                                            header = {
                                                NoteMeta(
                                                    onCover = addCover?.takeIf { now.details.covers.isEmpty() },
                                                    summary = summary,
                                                    details = now.details,
                                                    folder = folderOf(notes, now.folder),
                                                    canMove = folderPicker != null && !readOnly,
                                                    editable = !readOnly,
                                                    shown = settings.showNoteDate,
                                                    onDay = { dayPicking = it },
                                                    onEmoji = { choosingEmoji = true },
                                                    onMove = { picking = true },
                                                    onRestore = { scope.launch { notes.restore(id) } },
                                                )
                                            },
                                            find = find,
                                            attachmentPath = notes::attachmentPath,
                                            arrivedFiles = arrivedFiles,
                                            onOpenImage = { holder.viewing = Viewing(it.id) },
                                            onCaption = { holder.captioning = it.id },
                                            onEditImage = { editPicture(it, cover = false) },
                                            // They go with the bars as someone reads on.
                                            marked = { !under || bars.gone < .5f },
                                            readOnly = readOnly,
                                            inking = inking,
                                            goTo = goTo,
                                            onWentTo = { goTo = null },
                                            cover = cover,
                                            footer = surroundings?.takeIf { !readOnly },
                                        )
                                    }
                                }
                            }
                            // The recording being made stands over whatever tools there are, so the note is still written in.
                            val recording = @Composable { place: Modifier ->
                                val recorder = holder.recorder
                                if (recorder != null) {
                                    RecordingBar(
                                        recorder,
                                        onFinish = {
                                            haptics.confirm()
                                            holder.keepRecording()
                                        },
                                        modifier = place,
                                    )
                                }
                            }
                            val tools = @Composable {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (!floating) recording(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp))
                                    if (!floating && inking) {
                                        InkTools(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp))
                                    } else if (!floating && !readOnly) {
                                        DockedEditorToolbar(
                                            editor = editor,
                                            typing = typing,
                                            panelOpen = panelOpen,
                                            onPanel = { panelOpen = it },
                                            onHideKeyboard = hideKeyboard,
                                            onNew = onNew,
                                            compactPanel = compactPanel,
                                            panelMaxHeight = panelMaxHeight,
                                            bar = settings.editorBar,
                                            onCustomise = onEditorBar?.let { { holder.customising = true } },
                                        )
                                    }
                                }
                            }
                            if (under) {
                                note(Modifier.fillMaxSize())
                                CompositionLocalProvider(LocalGlassScene provides scene.takeIf { glass }) {
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .onSizeChanged { cover.tools = it.height }
                                            .graphicsLayer { translationY = bars.footAway(size.height) - cover.keyboard }
                                            .then(if (glass || readOnly) Modifier else Modifier.background(Brush.verticalGradient(0f to paper.copy(alpha = 0f), .22f to paper, 1f to paper))),
                                    ) {
                                        if (!readOnly) GlassEdge(SheafTheme.extras.paper, bottom = true)
                                        Box(
                                            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
                                            contentAlignment = Alignment.BottomCenter,
                                        ) { tools() }
                                    }
                                }
                            } else {
                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    note(Modifier.weight(1f))
                                    tools()
                                }
                            }
                            CompositionLocalProvider(LocalGlassScene provides scene.takeIf { glass }) {
                            if (floating) recording(Modifier.align(Alignment.BottomCenter).then(lifted).padding(start = 24.dp, end = 24.dp, bottom = FloatingToolbarRoom))
                            if (floating && inking) {
                                InkTools(Modifier.align(Alignment.BottomCenter).then(lifted).padding(bottom = FloatingToolbarMargin))
                            } else if (floating) {
                                FloatingEditorToolbar(
                                    editor = editor,
                                    typing = typing,
                                    panelOpen = panelOpen,
                                    onPanel = { panelOpen = it },
                                    onNew = onNew,
                                    compactPanel = compactPanel,
                                    panelMaxHeight = panelMaxHeight,
                                    scrollBehavior = toolbarScroll,
                                    bottomMargin = FloatingToolbarMargin,
                                    bar = settings.editorBar,
                                    onCustomise = onEditorBar?.let { { holder.customising = true } },
                                    modifier = Modifier.align(Alignment.BottomCenter).then(lifted).padding(bottom = FloatingToolbarMargin),
                                )
                            }
                            }
                        }
                    }
                }
            }
        }
    }

    // The drawing canvas opens over the note (the whole screen on a phone, the note's pane on a large screen), growing
    // out of it on the theme's expressive spring.
    var lastDrawing by remember(id) { mutableStateOf(drawingId) }
    if (drawingId != null) lastDrawing = drawingId
    LaunchedEffect(drawingId) { if (drawingId != null) hideKeyboard() }
    // Not before the note may be edited: until its state has loaded it is only read, and would refuse the drawing.
    LaunchedEffect(controller, startDrawing, readOnly) {
        val ready = controller ?: return@LaunchedEffect
        if (startDrawing && !readOnly) {
            // This can run before the SideEffect that tells the controller the same.
            ready.readOnly = false
            ready.insertDrawing()
            onDrawingStarted()
        }
    }
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = drawingId != null,
        enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = .92f),
        exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = .96f),
        modifier = Modifier.matchParentSize(),
    ) {
        val shown = lastDrawing
        if (editor != null && shown != null) {
            CompositionLocalProvider(LocalBlockExport provides blockExport) { DrawingCanvasScreen(editor, shown, onClose = { editor.closeDrawing() }) }
        }
    }
    val editingPicture = holder.editing?.takeIf { !readOnly }
    var lastEditing by remember(id) { mutableStateOf(editingPicture) }
    if (editingPicture != null) lastEditing = editingPicture
    AnimatedVisibility(
        visible = editingPicture != null,
        enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = .92f),
        exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = .96f),
        modifier = Modifier.matchParentSize(),
    ) {
        val shown = lastEditing
        if (editor != null && shown != null) {
            val paper = SheafTheme.extras.paper
            val first = (editor.block(shown.block)?.kind as? BlockKind.Image)?.original.orEmpty()
            PictureEditorScreen(
                shown, notes::attachmentPath,
                onDone = { keepPicture(shown, editor, paper) },
                onClose = { holder.editing = null },
                onOriginal = if (shown.cover || first.isEmpty()) null else ({
                    editor.restorePicture(shown.block)
                    holder.editing = null
                }),
            )
        }
    }
    val overAll = drawingId != null || editingPicture != null
    // Over the canvas too, as a drawing is saved from there; and above the toolbar and the keyboard, which would hide it.
    SheafSnackbarHost(
        snackbar,
        Modifier
            .align(Alignment.BottomCenter)
            // Under glass the page goes on beneath the tools. Read as it is placed, so a panel growing recomposes nothing.
            .offset {
                val page = (screenFloor - pageFloor).coerceAtLeast(0) + cover.keyboard + if (wide && !readOnly) FloatingToolbarRoom.roundToPx() else 0
                IntOffset(0, -if (overAll) maxOf(page, CanvasToolsRoom.roundToPx()) else page + (cover.tools * (1f - bars.footGone)).roundToInt())
            },
    )
    // While something from outside is held over the note: a frame around it and a word on what a drop does.
    AnimatedVisibility(
        visible = dropHover,
        enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = .98f),
        exit = fadeOut(motion.fastEffectsSpec()),
        modifier = Modifier.matchParentSize(),
    ) {
        val colors = MaterialTheme.colorScheme
        Box(
            Modifier
                .padding(8.dp)
                .border(3.dp, colors.primary, MaterialTheme.shapes.extraLarge)
                .background(colors.primary.copy(alpha = .06f), MaterialTheme.shapes.extraLarge),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                color = colors.primary,
                contentColor = colors.onPrimary,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.padding(top = 24.dp),
            ) {
                Text(strings.dropToAdd, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }
    }
    }

    holder.captioning?.let { asked -> if (editor != null && !readOnly) CaptionSheet(editor, asked, notes::attachmentPath, onDismiss = { holder.captioning = null }) }
    if (holder.customising && onEditorBar != null) EditorBarSheet(settings.editorBar, onChange = onEditorBar, onDismiss = { holder.customising = false })
    val open = controller
    if (picking && folderPicker != null && open != null && !readOnly) {
        folderPicker(
            open.content.value.folder,
            { folder ->
                picking = false
                open.moveTo(folder)
            },
            { picking = false },
        )
    }
    holder.naming?.let { asked ->
        FileNameDialog(
            asked,
            onSave = { chosen ->
                holder.naming = null
                scope.launch {
                    try {
                        keep(asked.file.named(chosen), asked.name.takeIf { it.name == chosen })
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        snackbar.say(strings.savePartFailed, kind = NoticeKind.Problem)
                    }
                }
            },
            onDismiss = { holder.naming = null },
        )
    }
    if (exporting && open != null && known && exportDelivery != null) {
        ExportSheet(
            delivery = exportDelivery,
            keep = { file, name -> keep(file, name) },
            suggest = { notes.nameFile(settings.fileNaming, open.content.value.title.ifBlank { strings.untitled }) },
            onNamed = { notes.countFile(it) },
            asks = settings.saveTo == SaveTo.Ask,
            export = { format -> made(null, format) },
            onResult = { message, failed -> scope.launch { snackbar.say(message, if (failed) NoticeKind.Problem else NoticeKind.Saved) } },
            onDismiss = { exporting = false },
            onShareText = onShare?.let { share -> { share(open.content.value.title, open.markdown()) } },
        )
    }
    if (options && open != null && known) {
        val now = open.content.collectAsState().value
        val lock = LocalDeviceLock.current
        val reminders = LocalReminders.current
        val copy = rememberClipboard()
        NoteOptionsSheet(
            content = now,
            summary = summary,
            folder = folderOf(notes, now.folder),
            actions = NoteActions(
                pin = open::setPinned.takeIf { !readOnly },
                lock = {
                    if (now.details.locked) {
                        open.changeDetails { it.copy(locked = false) }
                    } else {
                        scope.launch {
                            when {
                                !lock.available -> snackbar.say(strings.lockNeedsScreenLock, kind = NoticeKind.Problem)
                                // Passed once now, so a note is never locked by an unlock that doesn't work.
                                lock.unlock(strings.lockNote) -> {
                                    holder.unlocked = true
                                    open.changeDetails { it.copy(locked = true) }
                                    snackbar.say(strings.lockedNow, duration = SnackbarDuration.Long, kind = NoticeKind.Locked)
                                }
                            }
                        }
                    }
                    Unit
                }.takeIf { !readOnly && lock !== NoDeviceLock },
                remind = { reminding = true }.takeIf { !readOnly && reminders?.available == true },
                share = {
                    if (exportDelivery != null) exporting = true else onShare?.invoke(now.title, open.markdown())
                    Unit
                }.takeIf { onShare != null || exportDelivery != null },
                shares = onShare != null || exportDelivery?.canShare == true,
                save = if (exportDelivery != null) ({ format -> deliver(null, format, share = false) }) else null,
                find = openFind,
                // The trash isn't on the map.
                map = onShowOnMap?.takeIf { !readOnly },
                goTo = { goTo = it },
                move = { picking = true }.takeIf { folderPicker != null && !readOnly },
                duplicate = {
                    scope.launch {
                        open.flush()
                        onDuplicated(notes.duplicate(id))
                    }
                    Unit
                }.takeIf { !readOnly },
                copyMarkdown = {
                    copy(open.markdown())
                    scope.launch { snackbar.say(strings.copied, kind = NoticeKind.Copied) }
                },
                clearInk = { clearingInk = true }.takeIf { !readOnly && now.blocks.any { it.ink.isNotEmpty() } },
                trash = {
                    holder.trash()
                    onBack?.invoke()
                    onTrashed(id)
                }.takeIf { !readOnly },
                restore = {
                    scope.launch { notes.restore(id) }
                    Unit
                }.takeIf { readOnly },
                deleteForever = { if (settings.confirmDelete) confirmingDelete = true else deleteForever() }.takeIf { readOnly },
            ),
            onDismiss = { options = false },
        )
    }
    if (looking && open != null && !readOnly) {
        val now = open.content.collectAsState().value
        NoteLookSheet(
            details = now.details,
            folderColor = folderOf(notes, now.folder)?.color,
            settings = app,
            pictures = { pictureColors(coverBlocks(now.details.covers) + now.blocks, notes::attachmentPath) },
            attachmentPath = notes::attachmentPath,
            onAddCover = addCover,
            onChange = open::changeDetails,
            onDismiss = { looking = false },
        )
    }
    if (choosingEmoji && open != null && !readOnly) {
        EmojiSheet(
            chosen = open.content.value.details.emoji,
            onPick = { emoji ->
                choosingEmoji = false
                open.changeDetails { it.copy(emoji = emoji) }
            },
            onDismiss = { choosingEmoji = false },
        )
    }
    if (reminding && open != null && !readOnly) {
        val reminders = LocalReminders.current
        RemindSheet(
            current = open.content.value.details.remindAt,
            onPick = { at ->
                reminding = false
                if (at != null && at <= Clock.System.now().toEpochMilliseconds()) {
                    scope.launch { snackbar.say(strings.remindPast, kind = NoticeKind.Problem) }
                } else {
                    open.changeDetails { it.copy(remindAt = at) }
                    scope.launch {
                        if (at != null) snackbar.say(if (reminders?.allow() == true) strings.reminderAt(strings.noteDayLabel(at)) else strings.remindersOff, kind = NoticeKind.Reminder)
                    }
                }
            },
            onDismiss = { reminding = false },
        )
    }
    val partPicking = dayPicking
    if (partPicking != null && open != null && !readOnly) {
        val at = localTime(open.content.value.details.date ?: summary?.createdAt ?: Clock.System.now().toEpochMilliseconds())
        val set = { to: LocalDateTime ->
            dayPicking = null
            open.changeDetails { it.copy(date = to.millis()) }
        }
        when (partPicking) {
            DayPart.Day -> DayDialog(at.date, onPick = { set(LocalDateTime(it, at.time)) }, onDismiss = { dayPicking = null })
            DayPart.Time -> TimeDialog(at.time, onPick = { set(LocalDateTime(at.date, it)) }, onDismiss = { dayPicking = null })
            DayPart.Made -> {
                dayPicking = null
                open.changeDetails { it.copy(date = null) }
            }
        }
    }
    if (clearingInk && open != null) {
        AlertDialog(
            onDismissRequest = { clearingInk = false },
            text = { Text(strings.clearInkQuestion) },
            confirmButton = {
                TextButton(
                    onClick = {
                        clearingInk = false
                        open.clearInk()
                    },
                ) { Text(strings.clear) }
            },
            dismissButton = { TextButton(onClick = { clearingInk = false }) { Text(strings.cancel) } },
        )
    }
    val maps = media.maps
    holder.placing?.let { asked ->
        val open = holder.controller.value
        if (maps == null || open == null || readOnly) {
            holder.placing = null
        } else {
            PlaceSheet(
                placing = asked,
                maps = maps,
                whereAmI = media.whereAmI,
                knows = settings.knowsMap,
                onKnown = onMapKnown,
                onUse = { chosen ->
                    asked.saving?.cancel()
                    asked.saving = holder.launch {
                        // Without its picture it is still the place; the picture is asked for again later.
                        val map = try {
                            mapPicture(maps, chosen.at, chosen.zoom)?.let { notes.putAttachment(it, "image/png") }.orEmpty()
                        } catch (_: EngineException) {
                            ""
                        }
                        val kind = BlockKind.Place(chosen.at.latitude, chosen.at.longitude, chosen.zoom, chosen.address, map)
                        if (asked.block == null) open.insertPlace(kind, chosen.name) else open.changePlace(asked.block.id, kind, chosen.name)
                        holder.placing = null
                    }
                },
                onDismiss = {
                    asked.saving?.cancel()
                    holder.placing = null
                },
            )
        }
    }
    holder.viewing?.let { asked ->
        val pictures = open?.content?.collectPart(open) { now ->
            if (asked.cover) coverBlocks(now.details.covers) else now.blocks.filter { it.kind is BlockKind.Image }
        }.orEmpty()
        if (open == null || !known || pictures.isEmpty()) {
            holder.viewing = null
        } else {
            PictureViewer(
                pictures = pictures,
                start = asked.block,
                attachmentPath = notes::attachmentPath,
                actions = ViewerActions(
                    caption = if (readOnly || asked.cover) null else ({ block, words ->
                        // Undo would take back this instead.
                        snackbar.currentSnackbarData?.dismiss()
                        open.rename(block.id, words)
                    }),
                    edit = if (readOnly) null else ({ editPicture(it, asked.cover) }),
                    delete = if (readOnly) null else ({
                        val hash = (it.kind as BlockKind.Image).attachment
                        if (asked.cover) open.changeDetails { d -> d.copy(covers = d.covers - hash) } else open.delete(it.id)
                        scope.launch {
                            if (snackbar.say(strings.pictureDeleted, action = strings.undoAction, kind = NoticeKind.Trashed)) open.undo()
                        }
                    }),
                    save = blockExport?.let { export -> { export.save(it, ExportFormat.Image) } },
                    share = blockExport?.takeIf { it.canShare }?.let { export -> { export.share(it, ExportFormat.Image) } },
                ),
                messages = snackbar,
                onDismiss = { holder.viewing = null },
            )
        }
    }
    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(strings.deleteForeverQuestion(1)) },
            confirmButton = { TextButton(onClick = deleteForever) { Text(strings.deleteForever) } },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(strings.cancel) } },
        )
    }
}

/**
 * Whether the format panel takes its compact shape (four rows instead of five), given [visible], the height between
 * the top bar and the keyboard (or the window's foot): when the roomy panel would leave the note less than
 * [NoteShareAbovePanel] of it, or when large text ([fontScale]) makes every line of the note taller so the same
 * height holds fewer of them. A phone with its keyboard up always gets the compact panel; a tablet or a desktop
 * window, the roomy one.
 */
internal fun compactFormatPanel(visible: Dp, fontScale: Float): Boolean =
    RoomyPanelHeight > visible * (1f - NoteShareAbovePanel) || visible / fontScale < CompactPanelBelow

/** The least share of the visible height the note keeps while the format panel is open. */
internal const val NoteShareAbovePanel = .45f

/** The roomy format panel's height: five 48 dp rows, the gaps between them and the panel's own padding. */
private val RoomyPanelHeight = 272.dp

/** Below this much visible height in text-scaled dp (large text on a small phone), the panel is compact anyway. */
private val CompactPanelBelow = 560.dp

/** The floating toolbar's gap from the foot of the editor pane. */
private val FloatingToolbarMargin = 16.dp

/**
 * Room under the last line for the floating toolbar on a large screen (its 64 dp, its margin and 16 dp of air above
 * it, and a little more for its shadow), so it never covers what is written.
 */
private val FloatingToolbarRoom = 112.dp

/** Room at the foot of the open canvas for its pens, which a message leaves clear. */
private val CanvasToolsRoom = 88.dp

/** [folder] itself, from the folder list (a short list, unlike the notes). */
@Composable
private fun folderOf(notes: NoteRepository, folder: FolderId?): Folder? {
    if (folder == null) return null
    val folders by notes.folders.collectAsState(initial = notes.lastFolders)
    return folders.firstOrNull { it.id == folder }
}

/** Puts [text] on the clipboard. */
@Composable
private fun rememberClipboard(): (String) -> Unit {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    return remember(clipboard) {
        { text: String ->
            @Suppress("DEPRECATION")
            clipboard.setText(AnnotatedString(text))
        }
    }
}

/** Which part of a note's day is being changed; [Made] goes back to when the note was made. */
internal enum class DayPart { Day, Time, Made }

/**
 * Under the title: the note's day, its emoji, the folder chip and its tags; a banner if it is in the trash. One flowing
 * row: every item sits centred in a slot as tall as the chip's touch target, so whether it all fits on one line (a wide
 * window) or wraps (a narrow phone, large text), the lines are evenly spaced and aligned alike.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteMeta(
    summary: NoteSummary?,
    details: NoteDetails,
    folder: Folder?,
    canMove: Boolean,
    editable: Boolean,
    shown: Boolean,
    /** Chooses pictures for the note's cover; null when it has one, or nothing brings pictures. */
    onCover: (() -> Unit)?,
    onDay: (DayPart) -> Unit,
    onEmoji: () -> Unit,
    onMove: () -> Unit,
    onRestore: () -> Unit,
) {
    val strings = SheafTheme.strings
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (summary?.trashed == true) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        strings.inTrash,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                    )
                    TextButton(onClick = onRestore) {
                        Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(strings.restore, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        if (shown) FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val slot = Modifier.heightIn(min = MetaSlot)
            (details.date ?: summary?.createdAt)?.let { DayChip(it, movedFromMade = details.date != null, editable, onDay) }
            EmojiChip(details.emoji, editable, onEmoji)
            if (onCover != null) {
                AssistChip(
                    onClick = onCover,
                    label = { Icon(Icons.Outlined.Wallpaper, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
                    modifier = Modifier.semantics { contentDescription = strings.addCover },
                )
            }
            // The folder wears its own icon and colour here too, as in the list the note came from.
            val tint = folderAccent(folder)
            if (!canMove && folder != null) {
                Row(slot, verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        folderIcon(folder.icon),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(AssistChipDefaults.IconSize),
                    )
                    Text(
                        folder.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            } else if (canMove) {
                // The chip's own touch target (48 dp, around a 32 dp chip) is the slot every other item is centred in.
                AssistChip(
                    onClick = onMove,
                    label = { Text(folder?.name ?: strings.noFolder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(folderIcon(folder?.icon), contentDescription = null, tint = tint, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
            summary?.tags?.forEach { tag ->
                MetaText(strings.tag(tag), SheafTheme.extras.tagText, slot)
            }
        }
    }
}

/** The day and time the note is about. Its menu changes either, or goes back to when the note was made. */
@Composable
private fun DayChip(millis: Long, movedFromMade: Boolean, editable: Boolean, onDay: (DayPart) -> Unit) {
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    MenuBox({ open = it }, enabled = editable) {
        AssistChip(
            onClick = { open = true },
            enabled = editable,
            label = { Text(strings.noteDayLabel(millis), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Rounded.Event, contentDescription = strings.noteDay, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
            colors = AssistChipDefaults.assistChipColors(disabledLabelColor = MaterialTheme.colorScheme.onSurface, disabledLeadingIconContentColor = MaterialTheme.colorScheme.primary),
        )
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun item(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, part: DayPart) = SheafMenuItem(
                text = { Text(label) },
                leadingIcon = { Icon(icon, contentDescription = null) },
                onClick = {
                    open = false
                    onDay(part)
                },
            )
            item(strings.changeDay, Icons.Rounded.EditCalendar, DayPart.Day)
            item(strings.changeTime, Icons.Rounded.Schedule, DayPart.Time)
            if (movedFromMade) item(strings.dayMade, Icons.Rounded.Restore, DayPart.Made)
        }
    }
}

/** The note's emoji, or a quiet way to give it one. */
@Composable
private fun EmojiChip(emoji: String?, editable: Boolean, onClick: () -> Unit) {
    if (emoji == null && !editable) return
    val strings = SheafTheme.strings
    val label = if (emoji == null) strings.addEmoji else strings.emojiChosen(emoji)
    AssistChip(
        onClick = onClick,
        enabled = editable,
        label = {
            if (emoji == null) {
                Icon(Icons.Rounded.AddReaction, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(AssistChipDefaults.IconSize))
            } else {
                Text(emoji, style = MaterialTheme.typography.titleMedium)
            }
        },
        modifier = Modifier.semantics { contentDescription = label },
    )
}

/** The colour of [folder]'s icon: its own, or the plain variant ink. */
@Composable
internal fun folderAccent(folder: Folder?): Color =
    FolderColor.of(folder?.color)?.let { MaterialTheme.colorScheme.folderTones(it).accent } ?: MaterialTheme.colorScheme.onSurfaceVariant

/** The height of each item under the title: the folder chip's touch target, so wrapped lines are spaced alike. */
private val MetaSlot = 48.dp

/** A tag or the edited time under the title, centred in its slot. */
@Composable
private fun MetaText(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/**
 * The buttons over a note: Material's top bar, or under [glass] the same row with no bar of its own, only the buttons
 * floating over the page (Material's cuts off their shadows, and takes the touches meant for the page).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorTopBar(
    glass: Boolean,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    if (glass) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets).height(TopAppBarDefaults.TopAppBarExpandedHeight).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigationIcon()
            Spacer(Modifier.weight(1f))
            actions()
        }
    } else {
        TopAppBar(
            title = {},
            navigationIcon = navigationIcon,
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = SheafTheme.extras.paper,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            scrollBehavior = scrollBehavior,
        )
    }
}

/** Find in note: the query, which match of how many, previous and next, and close. Enter goes to the next match. */
@Composable
private fun FindBar(
    query: String,
    onQuery: (String) -> Unit,
    index: Int,
    total: Int,
    onMove: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    val bar = @Composable { content: @Composable () -> Unit ->
        if (onGlass) {
            GlassSurface(CircleShape, SheafTheme.extras.paperFloat, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) { content() }
        } else {
            Surface(color = colors.surfaceContainer, content = content)
        }
    }
    bar {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.onSurfaceVariant)
            val style = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface)
            BasicTextField(
                value = query,
                onValueChange = { onQuery(it.replace("\n", "")) },
                singleLine = true,
                textStyle = style,
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onMove(1) }),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .focusRequester(requester)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Enter, Key.NumPadEnter -> {
                                onMove(if (event.isShiftPressed) -1 else 1)
                                true
                            }
                            Key.Escape -> {
                                onClose()
                                true
                            }
                            else -> false
                        }
                    },
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text(strings.findInNote, style = style.copy(color = colors.onSurfaceVariant))
                        inner()
                    }
                },
            )
            if (query.isNotBlank()) {
                Text(
                    if (total == 0) strings.noMatches else strings.matchOf(index + 1, total),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            IconButton(onClick = { onMove(-1) }, enabled = total > 0) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = strings.findPrevious)
            }
            IconButton(onClick = { onMove(1) }, enabled = total > 0) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = strings.findNext)
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = strings.closeFind) }
        }
    }
}
