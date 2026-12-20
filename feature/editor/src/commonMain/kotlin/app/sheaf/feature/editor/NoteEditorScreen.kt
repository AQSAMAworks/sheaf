// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.Elapsed
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.launch
import kotlin.time.Clock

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
 * @param folderPicker shows a folder chooser for "Move to folder" and the folder chip.
 * @param onShare shares the note's title and Markdown.
 * @param onNew starts another note: the button beside the floating toolbar on a large screen ([wide] only).
 * @param onDuplicated opens the copy "Duplicate" made.
 * @param onTrashed the note went to the trash from here (after [onBack]): the app can offer Undo.
 * @param pickImage asks the platform for a picture: its bytes and MIME type, or null when cancelled.
 * @param wide a large screen or the desktop: the toolbar floats and stays, and the text column is capped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    notes: NoteRepository,
    id: NoteId,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    settings: AppSettings = AppSettings(),
    isNew: Boolean = false,
    folderPicker: (@Composable (current: FolderId?, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) -> Unit)? = null,
    onShare: ((title: String, text: String) -> Unit)? = null,
    onNew: (() -> Unit)? = null,
    onDuplicated: (NoteId) -> Unit = {},
    onTrashed: (NoteId) -> Unit = {},
    pickImage: (suspend () -> Pair<ByteArray, String>?)? = null,
    wide: Boolean = false,
) {
    val holder = rememberEditorHolder(notes, id, newNote = if (isNew) settings.newNoteStartsWith else null)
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

    var findOpen by remember(id) { mutableStateOf(false) }
    var query by remember(id) { mutableStateOf("") }
    var matchIndex by remember(id) { mutableIntStateOf(0) }
    var panelOpen by remember(id) { mutableStateOf(false) }
    var info by remember(id) { mutableStateOf(false) }
    var picking by remember(id) { mutableStateOf(false) }
    var viewing by remember(id) { mutableStateOf<Block?>(null) }

    val editor = controller
    // Deleted for good while open (from the list beside it, or by emptying the trash): nothing typed now could be
    // kept, so the note says it is gone instead of silently dropping what is written.
    val gone = vanished || deletedHere || editor?.gone?.collectAsState()?.value == true
    // Until the note's state has loaded it may be in the trash, so it shows nothing and takes no edits yet.
    val known = summary != null && !gone
    val readOnly = !known || trashedHere || summary?.trashed == true
    SideEffect { editor?.readOnly = readOnly }
    val content = editor?.content?.collectAsState()?.value
    val typing = editor?.selection?.collectAsState()?.value != null
    val matches = remember(content, query, findOpen) {
        if (!findOpen || content == null) emptyList() else findMatches(content.title, content.blocks, query)
    }
    if (matchIndex >= matches.size && matches.isNotEmpty()) matchIndex = matches.lastIndex
    LaunchedEffect(typing) { if (!typing && !wide) panelOpen = false }

    val hideKeyboard = {
        focusManager.clearFocus()
        keyboard?.hide()
        Unit
    }
    val insertImage: (() -> Unit)? = pickImage?.let { pick ->
        {
            // In the editor's own scope, which outlives the screen being made again while the picker is open
            // (Android recreates the activity on rotation), so the picture still arrives in the note.
            holder.launch {
                val (bytes, mime) = pick() ?: return@launch
                val hash = notes.putAttachment(bytes, mime)
                holder.controller.value?.insertImage(hash)
            }
        }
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
    // Back closes what is open over the note before it leaves the note.
    if (panelOpen || findOpen) {
        EditorBackHandler(enabled = true) { if (panelOpen) panelOpen = false else closeFind() }
    }

    fun shortcut(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val e = editor?.takeIf { known && !trashedHere } ?: return false
        if (event.key == Key.Escape) {
            return when {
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

    Scaffold(
        modifier = modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .onPreviewKeyEvent(::shortcut),
        topBar = {
            Column {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.backToNotes)
                            }
                        }
                    },
                    actions = {
                        if (editor != null && content != null && known && !trashedHere) {
                            // Undo and redo appear once there is history, so a note just opened has a calm bar.
                            val canUndo = editor.canUndo(content)
                            if (!readOnly && (canUndo || content.canRedo)) {
                                IconButton(onClick = { editor.undo() }, enabled = canUndo, modifier = Modifier.keepsTextFocus()) {
                                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = strings.undo)
                                }
                                IconButton(onClick = { editor.redo() }, enabled = content.canRedo, modifier = Modifier.keepsTextFocus()) {
                                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = strings.redo)
                                }
                            }
                            if (!readOnly) {
                                IconToggleButton(checked = content.pinned, onCheckedChange = editor::setPinned) {
                                    Icon(
                                        if (content.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = strings.pin,
                                    )
                                }
                            }
                            if (onShare != null) {
                                IconButton(onClick = { onShare(content.title, editor.markdown()) }) {
                                    Icon(Icons.Rounded.Share, contentDescription = strings.share)
                                }
                            }
                            OverflowMenu(
                                inTrash = readOnly,
                                canMove = folderPicker != null,
                                onFind = openFind,
                                onDuplicate = {
                                    scope.launch {
                                        editor.flush()
                                        onDuplicated(notes.duplicate(id))
                                    }
                                },
                                onMove = { picking = true },
                                onCopy = { markdown ->
                                    markdown(editor.markdown())
                                    scope.launch { snackbar.showSnackbar(strings.copied) }
                                },
                                onInfo = {
                                    info = true
                                    scope.launch { editor.flush() }
                                },
                                onTrash = {
                                    holder.trash()
                                    onBack?.invoke()
                                    onTrashed(id)
                                },
                                onRestore = { scope.launch { notes.restore(id) } },
                                onDeleteForever = { if (settings.confirmDelete) confirmingDelete = true else deleteForever() },
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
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
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        val bottomInsets = WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            // Measured before the keyboard takes its share, so the panel doesn't change shape as the keyboard moves.
            // Large text makes every line of the note taller, so it counts as less room.
            val compactPanel = maxHeight / LocalDensity.current.fontScale < CompactPanelBelow
            Box(Modifier.fillMaxSize().windowInsetsPadding(bottomInsets)) {
                when {
                    trashedHere || missing || gone -> Text(
                        if (trashedHere) strings.movedToTrash else strings.noteGone,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    editor != null && content != null && known -> {
                        Column(Modifier.fillMaxSize()) {
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                val side = maxOf(20.dp, (maxWidth - 720.dp) / 2)
                                val listState = rememberLazyListState()
                                NoteEditor(
                                    controller = editor,
                                    modifier = Modifier.fillMaxSize(),
                                    settings = settings,
                                    listState = listState,
                                    // The floating toolbar (large screens) covers the page's foot: keep the last line clear of it.
                                    contentPadding = PaddingValues(start = side, end = side, bottom = if (wide && !readOnly) FloatingToolbarRoom else 24.dp),
                                    header = {
                                        NoteMeta(
                                            summary = summary,
                                            folderName = folderName(notes, content.folder),
                                            canMove = folderPicker != null && !readOnly,
                                            // A note just made and still empty hasn't been edited yet.
                                            showEdited = !content.isEmpty(),
                                            onMove = { picking = true },
                                            onRestore = { scope.launch { notes.restore(id) } },
                                        )
                                    },
                                    find = FindMarks(matches, matchIndex),
                                    attachmentPath = notes::attachmentPath,
                                    onOpenImage = { viewing = it },
                                    readOnly = readOnly,
                                )
                            }
                            if (!wide && !readOnly) {
                                DockedEditorToolbar(
                                    editor = editor,
                                    typing = typing,
                                    panelOpen = panelOpen,
                                    onPanel = { panelOpen = it },
                                    onInsertImage = insertImage,
                                    onHideKeyboard = hideKeyboard,
                                    compactPanel = compactPanel,
                                )
                            }
                        }
                        if (wide && !readOnly) {
                            FloatingEditorToolbar(
                                editor = editor,
                                typing = typing,
                                panelOpen = panelOpen,
                                onPanel = { panelOpen = it },
                                onInsertImage = insertImage,
                                onNew = onNew,
                                compactPanel = compactPanel,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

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
    if (info && open != null && known) {
        NoteInfoSheet(
            content = open.content.collectAsState().value,
            summary = summary,
            folderName = folderName(notes, open.content.collectAsState().value.folder),
            onDismiss = { info = false },
        )
    }
    viewing?.let { block ->
        val kind = block.kind as? BlockKind.Image
        if (kind == null || open == null || !known) {
            viewing = null
        } else {
            PictureViewer(
                attachment = kind.attachment,
                attachmentPath = notes::attachmentPath,
                onDelete = if (readOnly) {
                    null
                } else {
                    {
                        viewing = null
                        open.delete(block.id)
                    }
                },
                onDismiss = { viewing = null },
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
 * Below this much height under the top bar (in text-scaled dp), the format panel takes its compact shape (four rows
 * instead of five), so the lines being formatted stay in view on a small phone or with large text.
 */
private val CompactPanelBelow = 700.dp

/** Room under the last line for the floating toolbar on a large screen, so it never covers what is written. */
private val FloatingToolbarRoom = 112.dp

/** The name of [folder], from the folder list (a short list, unlike the notes). */
@Composable
private fun folderName(notes: NoteRepository, folder: FolderId?): String? {
    if (folder == null) return null
    val folders by notes.folders.collectAsState(initial = emptyList())
    return folders.firstOrNull { it.id == folder }?.name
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

@Composable
private fun OverflowMenu(
    inTrash: Boolean,
    canMove: Boolean,
    onFind: () -> Unit,
    onDuplicate: () -> Unit,
    onMove: () -> Unit,
    onCopy: (markdown: (String) -> Unit) -> Unit,
    onInfo: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val strings = SheafTheme.strings
    val copy = rememberClipboard()
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun item(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, action: () -> Unit) = DropdownMenuItem(
                text = { Text(label) },
                leadingIcon = { Icon(icon, contentDescription = null) },
                onClick = {
                    open = false
                    action()
                },
            )
            item(strings.findInNote, Icons.Rounded.Search, onFind)
            if (!inTrash) item(strings.duplicate, Icons.Rounded.LibraryAdd, onDuplicate)
            if (canMove && !inTrash) item(strings.moveToFolder, Icons.AutoMirrored.Rounded.DriveFileMove, onMove)
            item(strings.copyAsMarkdown, Icons.Rounded.ContentCopy) { onCopy(copy) }
            item(strings.noteInfo, Icons.Rounded.Info, onInfo)
            HorizontalDivider()
            if (inTrash) {
                item(strings.restore, Icons.Rounded.RestoreFromTrash, onRestore)
                item(strings.deleteForever, Icons.Rounded.DeleteForever, onDeleteForever)
            } else {
                item(strings.moveToTrash, Icons.Rounded.Delete, onTrash)
            }
        }
    }
}

/**
 * Under the title: the folder chip, the note's tags and when it was last edited; a banner if it is in the trash.
 * One flowing row: every item sits centred in a slot as tall as the chip's touch target, so whether it all fits on
 * one line (a wide window) or wraps (a narrow phone, large text), the lines are evenly spaced and aligned alike.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteMeta(
    summary: NoteSummary?,
    folderName: String?,
    canMove: Boolean,
    showEdited: Boolean,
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val slot = Modifier.heightIn(min = MetaSlot)
            if (!canMove && folderName != null) {
                Row(slot, verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(AssistChipDefaults.IconSize),
                    )
                    Text(
                        folderName,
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
                    label = { Text(folderName ?: strings.noFolder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
            summary?.tags?.forEach { tag ->
                MetaText(strings.tag(tag), SheafTheme.extras.tagText, slot)
            }
            summary?.takeIf { showEdited }?.let {
                val now = remember(it.updatedAt) { Clock.System.now().toEpochMilliseconds() }
                MetaText(strings.editedAgo(Elapsed.between(it.updatedAt, now)), MaterialTheme.colorScheme.onSurfaceVariant, slot)
            }
        }
    }
}

/** The height of each item under the title: the folder chip's touch target, so wrapped lines are spaced alike. */
private val MetaSlot = 48.dp

/** A tag or the edited time under the title, centred in its slot. */
@Composable
private fun MetaText(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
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
    Surface(color = colors.surfaceContainer) {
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
