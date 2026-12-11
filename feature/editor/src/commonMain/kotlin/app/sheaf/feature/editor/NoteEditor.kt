// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafColors
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.Span
import app.sheaf.core.model.TextStyle as InlineStyle
import com.composables.icons.lucide.Bold
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.Italic
import com.composables.icons.lucide.KeyboardOff
import com.composables.icons.lucide.List
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.ListIndentDecrease
import com.composables.icons.lucide.ListIndentIncrease
import com.composables.icons.lucide.ListOrdered
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import com.composables.icons.lucide.PinOff
import com.composables.icons.lucide.Quote
import com.composables.icons.lucide.Share
import com.composables.icons.lucide.SquarePen
import com.composables.icons.lucide.Strikethrough
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.Underline
import com.composables.icons.lucide.X
import kotlin.time.Instant
import kotlinx.coroutines.awaitCancellation
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

/** A note open for editing, with a back button. Opens the note on entry and saves and closes it on exit. */
@Composable
fun NoteEditorScreen(
    notes: NoteRepository,
    id: NoteId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    folderPicker: (@Composable (current: FolderId?, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) -> Unit)? = null,
    onShare: ((title: String, text: String) -> Unit)? = null,
    onNew: (() -> Unit)? = null,
) {
    var controller by remember(id) { mutableStateOf<EditorController?>(null) }
    val summaries by notes.notes.collectAsState(initial = emptyList())
    val edited = summaries.firstOrNull { it.id == id }?.updatedAt
    LaunchedEffect(id) {
        val editor = EditorController(notes.open(id))
        controller = editor
        try {
            awaitCancellation()
        } finally {
            controller = null
            editor.release()
        }
    }

    val colors = SheafTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .imePadding(),
    ) {
        val focusManager = LocalFocusManager.current
        val typing = controller?.let { it.selection.collectAsState().value != null } ?: false
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Box(Modifier.weight(1f))
            controller?.let { editor ->
                if (onShare != null) {
                    HeaderIcon(Lucide.Share, SheafTheme.strings.share, colors.accent) {
                        onShare(editor.content.value.title, editor.markdown())
                    }
                }
                NoteActions(
                    editor = editor,
                    folderPicker = folderPicker,
                    onTrash = {
                        editor.trash()
                        onBack()
                    },
                )
                if (typing) {
                    Box(
                        Modifier
                            .heightIn(min = SheafDimens.minTouch)
                            .clip(SheafTheme.shapes.pill)
                            .clickable(role = Role.Button) { focusManager.clearFocus() }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            SheafTheme.strings.done,
                            style = SheafTheme.typography.control.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accentText,
                        )
                    }
                }
            }
        }
        val strings = SheafTheme.strings
        val stamp = remember(edited) {
            edited?.let {
                val time = Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.currentSystemDefault())
                time.day to Triple(time.month.number, time.year, time.hour * 60 + time.minute)
            }
        }?.let { (day, rest) -> strings.editedStamp(day, rest.first, rest.second, rest.third / 60, rest.third % 60) }
        controller?.let { NoteEditor(it, Modifier.weight(1f), stamp = stamp) }
        controller?.let { editor ->
            if (typing) {
                FormatBar(editor, onHideKeyboard = { focusManager.clearFocus() })
            } else {
                NoteToolbar(editor, onNew)
            }
        }
    }
}

/** Pin, and a menu to move the note into a folder or to the trash. */
@Composable
private fun NoteActions(
    editor: EditorController,
    folderPicker: (@Composable (current: FolderId?, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) -> Unit)?,
    onTrash: () -> Unit,
) {
    val strings = SheafTheme.strings
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val content by editor.content.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    HeaderIcon(
        icon = if (content.pinned) Lucide.PinOff else Lucide.Pin,
        label = if (content.pinned) strings.unpin else strings.pin,
        tint = SheafTheme.colors.accent,
        onClick = { editor.setPinned(!content.pinned) },
    )
    Box {
        HeaderIcon(Lucide.Ellipsis, strings.moreActions, SheafTheme.colors.accent, onClick = { menu = true })
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (folderPicker != null) {
                DropdownMenuItem(
                    text = { Text(strings.moveToFolder) },
                    leadingIcon = { Icon(Lucide.FolderInput, contentDescription = null) },
                    onClick = {
                        menu = false
                        picking = true
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(strings.copyAsMarkdown) },
                leadingIcon = { Icon(Lucide.Copy, contentDescription = null) },
                onClick = {
                    menu = false
                    @Suppress("DEPRECATION")
                    clipboard.setText(AnnotatedString(editor.markdown()))
                },
            )
            DropdownMenuItem(
                text = { Text(strings.moveToTrash) },
                leadingIcon = { Icon(Lucide.Trash2, contentDescription = null) },
                onClick = {
                    menu = false
                    onTrash()
                },
            )
        }
    }
    if (picking && folderPicker != null) {
        folderPicker(
            content.folder,
            { folder ->
                picking = false
                editor.moveTo(folder)
            },
            { picking = false },
        )
    }
}

@Composable
private fun HeaderIcon(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(SheafDimens.minTouch)
            .clip(SheafTheme.shapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier
            .heightIn(min = SheafDimens.minTouch)
            .clip(SheafTheme.shapes.pill)
            .clickable(role = Role.Button, onClick = onBack)
            .semantics(mergeDescendants = true) { contentDescription = strings.backToNotes }
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Lucide.ChevronLeft,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(26.dp).graphicsLayer { if (mirrored) scaleX = -1f },
        )
        Text(strings.notes, style = SheafTheme.typography.control, color = colors.accentText, maxLines = 1)
    }
}

/** The title and the blocks of one note. Every change goes through [controller]; nothing here owns text. */
@Composable
fun NoteEditor(controller: EditorController, modifier: Modifier = Modifier, stamp: String? = null) {
    val strings = SheafTheme.strings
    val content by controller.content.collectAsState()
    val focus by controller.focus.collectAsState()
    val listState = rememberLazyListState()
    val requesters = remember(controller) { HashMap<BlockId, FocusRequester>() }
    val numbers = remember(content.blocks) { listNumbers(content.blocks) }
    val onlyEmptyBlock = content.blocks.singleOrNull()?.let { it.kind == BlockKind.Paragraph && it.text.isEmpty() } == true

    // Bring the block that should get the caret on screen; its row then takes focus.
    LaunchedEffect(focus) {
        val caret = focus ?: return@LaunchedEffect
        val index = content.blocks.indexOfFirst { it.id == caret.block }
        if (index < 0) return@LaunchedEffect
        val item = index + 2 // the date and the title come first
        val visible = listState.layoutInfo.visibleItemsInfo
        if (visible.none { it.index == item }) listState.scrollToItem(item)
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = SheafDimens.screenPadding, vertical = 8.dp),
    ) {
        item(key = "stamp") {
            Text(
                stamp.orEmpty(),
                style = SheafTheme.typography.label,
                color = SheafTheme.colors.inkMuted,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        item(key = "title") {
            TitleField(content.title, controller) {
                content.blocks.firstOrNull { it.kind.hasText }?.let { controller.requestFocus(it.id) }
            }
        }
        items(content.blocks, key = { it.id.value }) { block ->
            BlockRow(
                block = block,
                number = numbers[block.id] ?: 1,
                controller = controller,
                caret = focus,
                requester = requesters.getOrPut(block.id) { FocusRequester() },
                placeholder = if (onlyEmptyBlock) strings.startWriting else null,
            )
        }
        item(key = "end") {
            // Tapping the empty space under the note continues it.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        controller.focusEnd()
                    },
            )
        }
    }
}

@Composable
private fun TitleField(title: String, controller: EditorController, onNext: () -> Unit) {
    val colors = SheafTheme.colors
    val style = SheafTheme.typography.noteTitle.copy(color = colors.ink)
    // The field keeps its own copy so the keyboard's state survives; the note is told of every change.
    var value by remember { mutableStateOf(title) }
    if (value != title && !controllerOwnsTitle(value, controller)) value = title
    BasicTextField(
        value = value,
        onValueChange = {
            val line = it.replace('\n', ' ')
            value = line
            controller.setTitle(line)
        },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
        textStyle = style,
        singleLine = true,
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onNext() }),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(SheafTheme.strings.titlePlaceholder, style = style.copy(color = colors.inkMuted))
                inner()
            }
        },
    )
}

/** True while the note already holds what the field shows, so a late redraw doesn't undo typing. */
private fun controllerOwnsTitle(value: String, controller: EditorController) = controller.content.value.title == value

@Composable
private fun BlockRow(
    block: Block,
    number: Int,
    controller: EditorController,
    caret: Caret?,
    requester: FocusRequester,
    placeholder: String?,
) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val indent = (block.depth * 24).dp
    when (val kind = block.kind) {
        BlockKind.Divider -> Box(
            Modifier
                .fillMaxWidth()
                .padding(start = indent, top = 14.dp, bottom = 14.dp)
                .height(SheafDimens.hairline)
                .background(colors.divider),
        )
        is BlockKind.Image -> Text(
            strings.picture,
            style = SheafTheme.typography.preview,
            color = colors.inkMuted,
            modifier = Modifier.padding(start = indent, top = 8.dp, bottom = 8.dp),
        )
        else -> Row(
            Modifier.fillMaxWidth().padding(start = indent, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Leading(block, kind, number, controller)
            BlockField(block, kind, controller, caret, requester, placeholder, Modifier.weight(1f))
        }
    }
}

/** What sits before a block's text: a bullet, a number or a checkbox. */
@Composable
private fun Leading(block: Block, kind: BlockKind, number: Int, controller: EditorController) {
    val colors = SheafTheme.colors
    val haptics = LocalHapticFeedback.current
    val body = SheafTheme.typography.body
    val lineHeight = 24.dp
    when (kind) {
        BlockKind.Bullet -> Box(Modifier.width(24.dp).height(lineHeight), contentAlignment = Alignment.Center) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(colors.inkSecondary))
        }
        BlockKind.Numbered -> Text(
            "$number.",
            style = body,
            color = colors.inkSecondary,
            modifier = Modifier.width(28.dp),
        )
        is BlockKind.Todo -> Box(
            Modifier
                .size(32.dp, lineHeight)
                .toggleable(value = kind.checked, role = Role.Checkbox) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    controller.setChecked(block.id, it)
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val shape = CircleShape
            Box(
                Modifier
                    .size(22.dp)
                    .clip(shape)
                    .background(if (kind.checked) colors.accent else colors.surface)
                    .border(SheafDimens.hairline, if (kind.checked) colors.accent else colors.control, shape),
                contentAlignment = Alignment.Center,
            ) {
                if (kind.checked) Icon(Lucide.Check, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(14.dp))
            }
        }
        else -> Unit
    }
}

@Composable
private fun BlockField(
    block: Block,
    kind: BlockKind,
    controller: EditorController,
    caret: Caret?,
    requester: FocusRequester,
    placeholder: String?,
    modifier: Modifier,
) {
    val colors = SheafTheme.colors
    val type = SheafTheme.typography
    val checked = kind is BlockKind.Todo && kind.checked
    val textStyle = when (kind) {
        is BlockKind.Heading -> when (kind.level) {
            1 -> type.heading1
            2 -> type.heading2
            else -> type.heading3
        }
        is BlockKind.Code -> type.code
        else -> type.body
    }.copy(
        color = if (checked || kind == BlockKind.Quote) colors.inkSecondary else colors.ink,
        textDecoration = if (checked) TextDecoration.LineThrough else null,
    )

    // The engine holds the text; the field only keeps where the caret is and what the keyboard is composing.
    var selection by remember(block.id) { mutableStateOf(TextRange(block.text.length)) }
    var composition by remember(block.id) { mutableStateOf<TextRange?>(null) }
    val annotated = remember(block.spans, colors) { block.spans.annotated(colors) }
    val length = annotated.length
    val value = TextFieldValue(
        annotatedString = annotated,
        selection = TextRange(selection.start.coerceIn(0, length), selection.end.coerceIn(0, length)),
        composition = composition?.takeIf { it.max <= length },
    )

    LaunchedEffect(caret) {
        if (caret?.block != block.id) return@LaunchedEffect
        selection = TextRange(caret.offset)
        composition = null
        // The row may not be attached yet on the frame it appears; it asks again when it is.
        runCatching { requester.requestFocus() }
        controller.focusConsumed()
    }

    val decorated = when (kind) {
        BlockKind.Quote -> Modifier.quoteBar(colors.accent).padding(start = 14.dp)
        is BlockKind.Code -> Modifier
            .clip(SheafTheme.shapes.tag)
            .background(colors.surfaceRaised)
            .padding(horizontal = 12.dp, vertical = 10.dp)
        else -> Modifier
    }

    BasicTextField(
        value = value,
        onValueChange = { new ->
            val accepted = controller.onTextChange(block.id, new.text, new.selection.end)
            if (accepted) {
                selection = new.selection
                composition = new.composition
                controller.onSelection(block.id, new.selection.start, new.selection.end)
            }
        },
        modifier = modifier
            .then(decorated)
            .focusRequester(requester)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    controller.onSelection(block.id, selection.start, selection.end)
                } else {
                    controller.onBlur(block.id)
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val shortcut = event.isCtrlPressed || event.isMetaPressed
                val style = when (event.key) {
                    Key.B -> InlineStyle.Bold
                    Key.I -> InlineStyle.Italic
                    Key.U -> InlineStyle.Underline
                    Key.E -> InlineStyle.Code
                    else -> null
                }
                when {
                    event.key == Key.Backspace && composition == null &&
                        selection.collapsed && selection.start == 0 -> {
                        controller.onBackspaceAtStart(block.id)
                        true
                    }
                    event.key == Key.Tab -> {
                        if (event.isShiftPressed) controller.outdent(block.id) else controller.indent(block.id)
                        true
                    }
                    shortcut && style != null && !selection.collapsed -> {
                        controller.toggleStyle(block.id, selection.min, selection.max, style)
                        true
                    }
                    else -> false
                }
            },
        textStyle = textStyle,
        cursorBrush = SolidColor(colors.accent),
        decorationBox = { inner ->
            Box {
                if (placeholder != null && value.text.isEmpty()) {
                    Text(placeholder, style = textStyle.copy(color = colors.inkMuted))
                }
                inner()
            }
        },
    )
}

/** A bar on the reading-start side, which is the right in Arabic. */
private fun Modifier.quoteBar(color: Color): Modifier = drawBehind {
    val width = 3.dp.toPx()
    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
    drawRect(color, topLeft = Offset(x, 0f), size = Size(width, size.height))
}

internal fun List<Span>.annotated(colors: SheafColors): AnnotatedString = buildAnnotatedString {
    for (span in this@annotated) {
        if (span.styles.isEmpty()) {
            append(span.text)
        } else {
            val start = length
            append(span.text)
            addStyle(span.styles.toSpanStyle(colors), start, length)
        }
    }
}

private fun Set<InlineStyle>.toSpanStyle(colors: SheafColors): SpanStyle {
    var weight: FontWeight? = null
    var fontStyle: FontStyle? = null
    var family: FontFamily? = null
    var color = Color.Unspecified
    var background = Color.Unspecified
    val decorations = ArrayList<TextDecoration>()
    for (style in this) {
        when (style) {
            InlineStyle.Bold -> weight = FontWeight.Bold
            InlineStyle.Italic -> fontStyle = FontStyle.Italic
            InlineStyle.Underline -> decorations += TextDecoration.Underline
            InlineStyle.Strikethrough -> decorations += TextDecoration.LineThrough
            InlineStyle.Code -> {
                family = FontFamily.Monospace
                background = colors.surfaceRaised
            }
            InlineStyle.Highlight -> background = colors.accentSoft
            is InlineStyle.Link -> {
                color = colors.accentText
                decorations += TextDecoration.Underline
            }
        }
    }
    return SpanStyle(
        color = color,
        fontWeight = weight,
        fontStyle = fontStyle,
        fontFamily = family,
        background = background,
        textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
    )
}

/**
 * Above the keyboard while typing. The row holds Aa, checklist, bulleted and numbered lists, and a key that hides
 * the keyboard. Aa opens the format panel over it: paragraph styles as a row of samples, then bold, italic,
 * underline and strikethrough for the selected text, then lists and nesting. Nothing here opens a popup, so the
 * text keeps focus.
 */
@Composable
private fun FormatBar(editor: EditorController, onHideKeyboard: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val haptics = LocalHapticFeedback.current
    val selection by editor.selection.collectAsState()
    val content by editor.content.collectAsState()
    val kind = content.blocks.firstOrNull { it.id == selection?.block }?.kind
    val hasRange = selection?.collapsed == false
    // The styles every run under the selection shares, so B, I, U and S show as on.
    val styled = selection?.takeIf { !it.collapsed }?.let { sel ->
        val block = content.blocks.firstOrNull { it.id == sel.block } ?: return@let emptySet()
        var at = 0
        block.spans
            .filter { span ->
                val from = at
                at += span.text.length
                from < sel.end && at > sel.start
            }
            .map { it.styles }
            .reduceOrNull { a, b -> a intersect b }
            .orEmpty()
    }.orEmpty()
    var panel by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(colors.surface)) {
        Box(Modifier.fillMaxWidth().height(SheafDimens.hairline).background(colors.divider))
        if (panel) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        strings.format,
                        style = SheafTheme.typography.control.copy(fontWeight = FontWeight.Bold),
                        color = colors.ink,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    FormatButton(Lucide.X, strings.close) { panel = false }
                }
                val type = SheafTheme.typography
                val choices = listOf(
                    Triple(strings.styleTitle, BlockKind.Heading(1) as BlockKind, type.heading1),
                    Triple(strings.styleHeading, BlockKind.Heading(2), type.heading2),
                    Triple(strings.styleSubheading, BlockKind.Heading(3), type.heading3),
                    Triple(strings.styleBody, BlockKind.Paragraph, type.body),
                    Triple(strings.styleMonospaced, BlockKind.Code(), type.code),
                    Triple(strings.quote, BlockKind.Quote, type.body),
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    choices.forEach { (label, choice, style) ->
                        val on = when (choice) {
                            is BlockKind.Code -> kind is BlockKind.Code
                            else -> kind == choice
                        }
                        Box(
                            Modifier
                                .heightIn(min = 44.dp)
                                .clip(SheafTheme.shapes.field)
                                .background(if (on) colors.accent else colors.surfaceRaised)
                                .clickable(role = Role.Button) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (choice == BlockKind.Paragraph) {
                                        selection?.block?.let { editor.setKind(it, BlockKind.Paragraph) }
                                    } else if (!on) {
                                        editor.toggleKind(choice)
                                    }
                                }
                                .semantics { this.selected = on }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = style.copy(fontSize = minOf(style.fontSize.value, 18f).sp, lineHeight = 22.sp),
                                color = if (on) colors.onAccent else colors.ink,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ButtonGroup(Modifier.weight(1f)) {
                        listOf(
                            Triple(Lucide.Bold, strings.bold, InlineStyle.Bold),
                            Triple(Lucide.Italic, strings.italic, InlineStyle.Italic),
                            Triple(Lucide.Underline, strings.underline, InlineStyle.Underline),
                            Triple(Lucide.Strikethrough, strings.strikethrough, InlineStyle.Strikethrough),
                        ).forEach { (icon, label, style) ->
                            FormatButton(icon, label, on = style in styled, enabled = hasRange, modifier = Modifier.weight(1f)) {
                                editor.toggleStyle(style)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ButtonGroup(Modifier.weight(1.5f)) {
                        FormatButton(Lucide.List, strings.bulletedList, on = kind == BlockKind.Bullet, modifier = Modifier.weight(1f)) {
                            editor.toggleKind(BlockKind.Bullet)
                        }
                        FormatButton(Lucide.ListOrdered, strings.numberedList, on = kind == BlockKind.Numbered, modifier = Modifier.weight(1f)) {
                            editor.toggleKind(BlockKind.Numbered)
                        }
                        FormatButton(Lucide.ListChecks, strings.checklist, on = kind is BlockKind.Todo, modifier = Modifier.weight(1f)) {
                            editor.toggleKind(BlockKind.Todo(false))
                        }
                    }
                    ButtonGroup(Modifier.weight(1f)) {
                        FormatButton(Lucide.ListIndentDecrease, strings.outdent, mirror = true, modifier = Modifier.weight(1f)) {
                            selection?.block?.let(editor::outdent)
                        }
                        FormatButton(Lucide.ListIndentIncrease, strings.indent, mirror = true, modifier = Modifier.weight(1f)) {
                            selection?.block?.let(editor::indent)
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                FormatButton(Lucide.Type, strings.format) { panel = true }
                FormatButton(Lucide.ListChecks, strings.checklist, on = kind is BlockKind.Todo) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    editor.toggleKind(BlockKind.Todo(false))
                }
                FormatButton(Lucide.List, strings.bulletedList, on = kind == BlockKind.Bullet) { editor.toggleKind(BlockKind.Bullet) }
                FormatButton(Lucide.ListOrdered, strings.numberedList, on = kind == BlockKind.Numbered) {
                    editor.toggleKind(BlockKind.Numbered)
                }
                FormatButton(Lucide.Quote, strings.quote, on = kind == BlockKind.Quote) { editor.toggleKind(BlockKind.Quote) }
                Box(Modifier.weight(1f))
                FormatButton(Lucide.KeyboardOff, strings.done, onClick = onHideKeyboard)
            }
        }
    }
}

/**
 * At the foot of a note while not typing: start a checklist at the end of the note, open the format panel, and
 * write a new note.
 */
@Composable
private fun NoteToolbar(editor: EditorController, onNew: (() -> Unit)?) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.background)) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FormatButton(Lucide.ListChecks, strings.checklist) { editor.addChecklistAtEnd() }
            FormatButton(Lucide.Type, strings.format) { editor.focusEnd() }
            if (onNew != null) {
                FormatButton(Lucide.SquarePen, strings.newNote, onClick = onNew)
            } else {
                Box(Modifier.size(SheafDimens.minTouch))
            }
        }
    }
}

/** Buttons that belong together, on one rounded grey plate. */
@Composable
private fun ButtonGroup(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.clip(SheafTheme.shapes.field).background(SheafTheme.colors.surfaceRaised),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun FormatButton(
    icon: ImageVector,
    label: String,
    on: Boolean = false,
    enabled: Boolean = true,
    mirror: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = SheafTheme.colors
    val mirrored = mirror && LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier
            .padding(vertical = 4.dp)
            .heightIn(min = SheafDimens.minTouch)
            .widthIn(min = SheafDimens.minTouch)
            .clip(SheafTheme.shapes.field)
            .background(if (on) colors.accentSoft else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                selected = on
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = when {
                !enabled -> colors.control
                on -> colors.accentText
                else -> colors.accent
            },
            modifier = Modifier.size(22.dp).graphicsLayer { if (mirrored) scaleX = -1f },
        )
    }
}
