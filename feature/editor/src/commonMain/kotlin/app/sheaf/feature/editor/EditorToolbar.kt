// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatListNumberedRtl
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.TextStyle as InlineStyle

/**
 * What the toolbar knows about the caret: the focused block's kind, whether text is selected, and the styles that
 * show as on: those the whole selection shares, or with only a caret, those the next letter typed will get.
 */
private class Caretstate(val kind: BlockKind?, val hasRange: Boolean, val styles: Set<InlineStyle>) {
    /** B, I, U, S and highlight work on a selection, and with only a caret for what is typed next. */
    val canStyle: Boolean get() = kind?.hasText == true
}

@Composable
private fun caretState(editor: EditorController): Caretstate {
    val selection by editor.selection.collectAsState()
    val content by editor.content.collectAsState()
    val pending by editor.pending.collectAsState()
    val sel = selection
    val block = content.blocks.firstOrNull { it.id == sel?.block }
    val styles = when {
        sel == null -> emptySet()
        sel.collapsed -> block?.let { typingStyles(it, sel.start, pending) }.orEmpty()
        else -> selectionStyles(content, sel)
    }
    return Caretstate(block?.kind, sel?.collapsed == false, styles)
}

/** The styles every run under [selection] shares, so B, I, U and S show as on. */
internal fun selectionStyles(content: NoteRepository.NoteContent, selection: Selection?): Set<InlineStyle> {
    if (selection == null || selection.collapsed) return emptySet()
    val block = content.blocks.firstOrNull { it.id == selection.block } ?: return emptySet()
    var at = 0
    return block.spans
        .filter { span ->
            val from = at
            at += span.text.length
            from < selection.end && at > selection.start
        }
        .map { it.styles }
        .reduceOrNull { a, b -> a intersect b }
        .orEmpty()
}

/**
 * The phone's toolbar: a thin bar docked at the bottom edge, above the keyboard while typing and above the
 * navigation bar otherwise, so it never floats over the text. While typing it holds Aa, checklist, bulleted and
 * numbered lists, a picture and a key that hides the keyboard (with text selected, bold, italic, underline and
 * strikethrough take the lists' place); otherwise Aa, a checklist and a picture, which continue the note. Aa
 * swaps the row for the format panel in place. Nothing here opens a popup, so the text keeps focus and the
 * keyboard stays.
 */
@Composable
internal fun DockedEditorToolbar(
    editor: EditorController,
    typing: Boolean,
    panelOpen: Boolean,
    onPanel: (Boolean) -> Unit,
    onInsertImage: (() -> Unit)?,
    onHideKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
    compactPanel: Boolean = false,
) {
    val strings = SheafTheme.strings
    Surface(modifier.fillMaxWidth().keepsTextFocus(), color = MaterialTheme.colorScheme.surfaceContainer) {
        AnimatedContent(
            targetState = panelOpen,
            transitionSpec = { (fadeIn() + expandVertically()) togetherWith (fadeOut() + shrinkVertically()) },
            label = "format panel",
        ) { open ->
            if (open) {
                FormatPanel(editor, onClose = { onPanel(false) }, onInsertImage = onInsertImage, compact = compactPanel)
            } else {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = DockedBarHeight).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (typing) {
                        QuickActions(editor, onFormat = { onPanel(true) }, onInsertImage = onInsertImage)
                        Spacer(Modifier.weight(1f))
                        ToolButton(Icons.Rounded.KeyboardHide, strings.hideKeyboard, onClick = onHideKeyboard)
                    } else {
                        ContinueActions(editor, onPanel, onInsertImage)
                    }
                }
            }
        }
    }
}

/** The docked bar's height: one row of 48 dp buttons with a little air. */
internal val DockedBarHeight = 56.dp

/** With no caret in the text: Aa (at the end of the note), a checklist item at the end, a picture. */
@Composable
private fun ContinueActions(editor: EditorController, onPanel: (Boolean) -> Unit, onInsertImage: (() -> Unit)?) {
    val strings = SheafTheme.strings
    ToolButton(Icons.Rounded.TextFields, strings.format) {
        editor.focusEnd()
        onPanel(true)
    }
    ToolButton(Icons.Rounded.Checklist, strings.checklist) { editor.addChecklistAtEnd() }
    if (onInsertImage != null) ToolButton(Icons.Rounded.AddPhotoAlternate, strings.insertImage, onClick = onInsertImage)
}

/** Aa, then the lists and a picture, or the inline styles while text is selected. */
@Composable
private fun RowScope.QuickActions(editor: EditorController, onFormat: () -> Unit, onInsertImage: (() -> Unit)?) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val caret = caretState(editor)
    ToolButton(Icons.Rounded.TextFields, strings.format, onClick = onFormat)
    if (caret.hasRange) {
        InlineStyleButtons(editor, caret)
    } else {
        ToolToggle(Icons.Rounded.Checklist, strings.checklist, checked = caret.kind is BlockKind.Todo) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            editor.toggleKind(BlockKind.Todo(false))
        }
        ToolToggle(Icons.AutoMirrored.Rounded.FormatListBulleted, strings.bulletedList, checked = caret.kind == BlockKind.Bullet) {
            editor.toggleKind(BlockKind.Bullet)
        }
        ToolToggle(numberedListIcon(), strings.numberedList, checked = caret.kind == BlockKind.Numbered) {
            editor.toggleKind(BlockKind.Numbered)
        }
        if (onInsertImage != null) ToolButton(Icons.Rounded.AddPhotoAlternate, strings.insertImage, onClick = onInsertImage)
    }
}

/** The numbered-list icon, its numbers on the side a list starts from (the right, in Arabic). */
@Composable
private fun numberedListIcon(): ImageVector =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) Icons.Rounded.FormatListNumberedRtl else Icons.Rounded.FormatListNumbered

@Composable
private fun InlineStyleButtons(editor: EditorController, caret: Caretstate) {
    val strings = SheafTheme.strings
    listOf(
        Triple(Icons.Rounded.FormatBold, strings.bold, InlineStyle.Bold),
        Triple(Icons.Rounded.FormatItalic, strings.italic, InlineStyle.Italic),
        Triple(Icons.Rounded.FormatUnderlined, strings.underline, InlineStyle.Underline),
        Triple(Icons.Rounded.FormatStrikethrough, strings.strikethrough, InlineStyle.Strikethrough),
    ).forEach { (icon, label, style) ->
        ToolToggle(icon, label, checked = style in caret.styles, enabled = caret.canStyle) { editor.toggleStyle(style) }
    }
}

/**
 * The format panel: paragraph styles (each label set in its own style), then inline styles, lists and nesting, and
 * blocks to insert. It replaces the toolbar row where it stands. Every control is 48 dp tall and has its name for
 * screen readers. With room, the paragraph styles are two connected rows, every label whole down to a 320 dp phone
 * (a label too long for its button shrinks a little rather than being cut). [compact] (a short window, or large
 * text) puts them in one row that scrolls sideways instead, so the panel is four rows and the note keeps more of
 * the screen.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FormatPanel(
    editor: EditorController,
    onClose: () -> Unit,
    onInsertImage: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val strings = SheafTheme.strings
    val type = rememberEditorType(1f)
    val caret = caretState(editor)
    val kind = caret.kind
    val headings = listOf(
        ParagraphStyle(strings.styleTitle, BlockKind.Heading(1), type.heading1),
        ParagraphStyle(strings.styleHeading, BlockKind.Heading(2), type.heading2),
        ParagraphStyle(strings.styleSubheading, BlockKind.Heading(3), type.heading3),
    )
    val texts = listOf(
        ParagraphStyle(strings.styleBody, BlockKind.Paragraph, type.body),
        ParagraphStyle(strings.styleMonospaced, BlockKind.Code(), type.code),
        ParagraphStyle(strings.quote, BlockKind.Quote, type.body),
    )
    // Short rows and no title bar, so with the keyboard up the line being formatted stays in view.
    Column(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 8.dp).semantics { paneTitle = strings.format },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (compact) {
            // Every paragraph style in one sideways row, with the panel's close button.
            Row(verticalAlignment = Alignment.CenterVertically) {
                ParagraphStyleStrip(editor, kind, headings + texts, Modifier.weight(1f))
                ToolButton(Icons.Rounded.Close, strings.close, onClick = onClose)
            }
        } else {
            // Headings on the first row, with the panel's close button; text styles on the second.
            Row(verticalAlignment = Alignment.CenterVertically) {
                ParagraphStyles(editor, kind, headings, Modifier.weight(1f))
                ToolButton(Icons.Rounded.Close, strings.close, onClick = onClose)
            }
            ParagraphStyles(editor, kind, texts, Modifier.fillMaxWidth().padding(end = 8.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(end = 8.dp).semantics { contentDescription = strings.textStyles },
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            val inline = listOf(
                Triple(Icons.Rounded.FormatBold, strings.bold, InlineStyle.Bold),
                Triple(Icons.Rounded.FormatItalic, strings.italic, InlineStyle.Italic),
                Triple(Icons.Rounded.FormatUnderlined, strings.underline, InlineStyle.Underline),
                Triple(Icons.Rounded.FormatStrikethrough, strings.strikethrough, InlineStyle.Strikethrough),
                Triple(Icons.Rounded.BorderColor, strings.highlight, InlineStyle.Highlight),
            )
            inline.forEachIndexed { i, (icon, label, style) ->
                GroupIcon(icon, label, checked = style in caret.styles, enabled = caret.canStyle, index = i, count = inline.size) {
                    editor.toggleStyle(style)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(end = 8.dp).semantics { contentDescription = strings.listsAndIndents },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(3f), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                GroupIcon(Icons.AutoMirrored.Rounded.FormatListBulleted, strings.bulletedList, kind == BlockKind.Bullet, kind != null, 0, 3) {
                    editor.toggleKind(BlockKind.Bullet)
                }
                GroupIcon(numberedListIcon(), strings.numberedList, kind == BlockKind.Numbered, kind != null, 1, 3) {
                    editor.toggleKind(BlockKind.Numbered)
                }
                GroupIcon(Icons.Rounded.Checklist, strings.checklist, kind is BlockKind.Todo, kind != null, 2, 3) {
                    editor.toggleKind(BlockKind.Todo(false))
                }
            }
            Spacer(Modifier.width(12.dp))
            Row(Modifier.weight(2f), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                GroupIcon(Icons.AutoMirrored.Rounded.FormatIndentDecrease, strings.outdent, null, kind != null, 0, 2) {
                    editor.selection.value?.block?.let(editor::outdent)
                }
                GroupIcon(Icons.AutoMirrored.Rounded.FormatIndentIncrease, strings.indent, null, kind != null, 1, 2) {
                    editor.selection.value?.block?.let(editor::indent)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(end = 8.dp).semantics { contentDescription = strings.insertBlocks },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                GroupIcon(Icons.Rounded.Lightbulb, strings.callout, kind == BlockKind.Callout, kind != null, 0, 2) {
                    editor.toggleKind(BlockKind.Callout)
                }
                GroupIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, strings.toggleList, kind == BlockKind.Toggle, kind != null, 1, 2) {
                    editor.toggleKind(BlockKind.Toggle)
                }
            }
            Spacer(Modifier.width(12.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                val count = if (onInsertImage != null) 2 else 1
                GroupIcon(Icons.Rounded.HorizontalRule, strings.divider, null, true, 0, count) { editor.insertDivider() }
                if (onInsertImage != null) {
                    GroupIcon(Icons.Rounded.AddPhotoAlternate, strings.insertImage, null, true, 1, count, onClick = onInsertImage)
                }
            }
        }
    }
}

/** One paragraph style button: its label, the kind it makes, and the type the label is set in. */
private class ParagraphStyle(val label: String, val kind: BlockKind, val style: androidx.compose.ui.text.TextStyle) {
    /** Whether the block with the caret already has this style. */
    fun isOn(current: BlockKind?): Boolean = when (kind) {
        is BlockKind.Code -> current is BlockKind.Code
        else -> current == kind
    }

    /** The label's size: the style's own, up to [max] sp so a title fits a button. */
    fun labelSize(max: Float = 18f) = minOf(style.fontSize.value, max).sp
}

/** [choice]'s label, set in its own style; a monospaced face can't join Arabic letters, so Arabic keeps the reading face. */
@Composable
private fun StyleLabel(choice: ParagraphStyle, size: TextUnit, autoSize: TextAutoSize?) {
    val rtl = directionOf(choice.label) == TextDirection.Rtl
    val face = if (rtl) choice.style.copy(fontFamily = null, textDirection = TextDirection.Rtl) else choice.style
    Text(
        choice.label,
        style = face.copy(fontSize = size, lineHeight = 22.sp),
        maxLines = 1,
        softWrap = false,
        autoSize = autoSize,
    )
}

/**
 * The compact panel's paragraph styles: one row of separate buttons, each as wide as its label, that scrolls sideways
 * (the cut-off button at the edge shows there is more). The style the caret's line has is scrolled into view.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ParagraphStyleStrip(editor: EditorController, kind: BlockKind?, choices: List<ParagraphStyle>, modifier: Modifier) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val state = rememberLazyListState()
    val selected = choices.indexOfFirst { it.isOn(kind) }
    LaunchedEffect(selected) {
        if (selected < 0) return@LaunchedEffect
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == selected }
        val whole = item != null && item.offset >= info.viewportStartOffset && item.offset + item.size <= info.viewportEndOffset
        if (!whole) state.animateScrollToItem(selected)
    }
    LazyRow(
        state = state,
        modifier = modifier.semantics { contentDescription = strings.paragraphStyles },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(choices, key = { i, _ -> i }) { _, choice ->
            ToggleButton(
                checked = choice.isOn(kind),
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    editor.applyKind(choice.kind)
                },
                enabled = kind?.hasText == true,
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                elevation = null,
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.heightIn(min = ControlHeight),
            ) {
                // A little smaller than in the roomy rows, so more of the styles show at once.
                StyleLabel(choice, choice.labelSize(max = 16f), autoSize = null)
            }
        }
    }
}

/**
 * A connected row of paragraph styles. Each button's width follows its label's length, so a long label ("Subheading")
 * gets the room a short one ("Title") doesn't need; a label that still doesn't fit shrinks to fit, never cut.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ParagraphStyles(editor: EditorController, kind: BlockKind?, choices: List<ParagraphStyle>, modifier: Modifier) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.semantics { contentDescription = strings.paragraphStyles },
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        choices.forEachIndexed { i, choice ->
            ToggleButton(
                checked = choice.isOn(kind),
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    editor.applyKind(choice.kind)
                },
                enabled = kind?.hasText == true,
                shapes = connectedShapes(i, choices.size),
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                // Flat at rest and under a pointer alike: the panel is one surface, not a stack of cards.
                elevation = null,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(choice.label.length.coerceAtLeast(4).toFloat()).heightIn(min = ControlHeight),
            ) {
                val size = choice.labelSize()
                StyleLabel(choice, size, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = size, stepSize = .5.sp))
            }
        }
    }
}

/** The height of every control in the toolbars and the format panel: a full touch target. */
internal val ControlHeight = 48.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun connectedShapes(index: Int, count: Int) = when {
    count == 1 -> ToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight)
    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    index == count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
}

/** One icon in a connected group. [checked] null makes it a plain action rather than an on/off style. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowScope.GroupIcon(
    icon: ImageVector,
    label: String,
    checked: Boolean?,
    enabled: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    // The weight goes on a plain box: a tooltip's own wrapper doesn't pass it on to the row.
    Box(Modifier.weight(1f)) {
        Labelled(label) {
            ToggleButton(
                checked = checked == true,
                onCheckedChange = { onClick() },
                enabled = enabled,
                shapes = connectedShapes(index, count),
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                elevation = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ControlHeight)
                    .semantics {
                        contentDescription = label
                        if (checked == null) role = Role.Button
                    },
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(ToggleButtonDefaults.IconSize))
            }
        }
    }
}

/** A plain toolbar action: 48 dp, so neighbours never share a touch, with its name as a tooltip. */
@Composable
internal fun ToolButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Labelled(label) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(ControlHeight)) { Icon(icon, contentDescription = label) }
    }
}

/**
 * [content] with [label] as a plain tooltip: shown on hover with a mouse (the desktop) and on a long press by touch.
 * The tooltip never takes focus, so the caret stays in the text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Labelled(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        modifier = modifier,
        focusable = false,
        content = content,
    )
}

/** A toolbar on/off button whose shape and colour show when it is on. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ToolToggle(icon: ImageVector, label: String, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Labelled(label) {
        IconToggleButton(
            checked = checked,
            onCheckedChange = { onClick() },
            enabled = enabled,
            shapes = IconButtonDefaults.toggleableShapes(),
            colors = IconButtonDefaults.iconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier.size(ControlHeight),
        ) {
            Icon(icon, contentDescription = label)
        }
    }
}

/**
 * The floating toolbar of a large screen and the desktop, always there, with the new-note button when the app
 * gives one. The page keeps room under its last line for it. The format panel opens above it as a floating card.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloatingEditorToolbar(
    editor: EditorController,
    typing: Boolean,
    panelOpen: Boolean,
    onPanel: (Boolean) -> Unit,
    onInsertImage: (() -> Unit)?,
    onNew: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compactPanel: Boolean = false,
) {
    val strings = SheafTheme.strings
    Column(modifier.keepsTextFocus(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(visible = panelOpen, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 6.dp,
                modifier = Modifier.widthIn(max = 520.dp).padding(horizontal = 16.dp),
            ) {
                FormatPanel(
                    editor,
                    onClose = { onPanel(false) },
                    onInsertImage = onInsertImage,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    compact = compactPanel,
                )
            }
        }
        val actions: @Composable RowScope.() -> Unit = {
            if (typing) {
                QuickActions(editor, onFormat = { onPanel(!panelOpen) }, onInsertImage = onInsertImage)
            } else {
                ContinueActions(editor, onPanel, onInsertImage)
            }
        }
        if (onNew != null) {
            HorizontalFloatingToolbar(
                expanded = true,
                floatingActionButton = {
                    FloatingToolbarDefaults.StandardFloatingActionButton(onClick = onNew) {
                        Icon(Icons.Rounded.Add, contentDescription = strings.newNote)
                    }
                },
                content = actions,
            )
        } else {
            HorizontalFloatingToolbar(expanded = true, content = actions)
        }
    }
}

/**
 * The toolbar's buttons never take focus, so pressing one with a mouse leaves the caret (and the selection the
 * button acts on) in the text. Keyboards reach the same commands through shortcuts.
 */
internal fun Modifier.keepsTextFocus(): Modifier = focusProperties { canFocus = false }
