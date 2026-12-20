// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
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
) {
    val strings = SheafTheme.strings
    Surface(modifier.fillMaxWidth().keepsTextFocus(), color = MaterialTheme.colorScheme.surfaceContainer) {
        AnimatedContent(
            targetState = panelOpen,
            transitionSpec = { (fadeIn() + expandVertically()) togetherWith (fadeOut() + shrinkVertically()) },
            label = "format panel",
        ) { open ->
            if (open) {
                FormatPanel(editor, onClose = { onPanel(false) }, onInsertImage = onInsertImage)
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
internal val DockedBarHeight = 52.dp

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
        ToolToggle(Icons.Rounded.FormatListNumbered, strings.numberedList, checked = caret.kind == BlockKind.Numbered) {
            editor.toggleKind(BlockKind.Numbered)
        }
        if (onInsertImage != null) ToolButton(Icons.Rounded.AddPhotoAlternate, strings.insertImage, onClick = onInsertImage)
    }
}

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
 * The format panel: paragraph styles as one connected group (each label set in its own style), then inline
 * styles, lists and nesting, and blocks to insert. It replaces the toolbar row where it stands.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FormatPanel(editor: EditorController, onClose: () -> Unit, onInsertImage: (() -> Unit)?, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val type = rememberEditorType(1f)
    val caret = caretState(editor)
    val kind = caret.kind
    val haptics = LocalHapticFeedback.current
    // Four rows and no title bar, so with the keyboard up the line being formatted stays in view.
    Column(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 8.dp).semantics { paneTitle = strings.format },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val styles = listOf(
            Triple(strings.styleTitle, BlockKind.Heading(1) as BlockKind, type.heading1),
            Triple(strings.styleHeading, BlockKind.Heading(2), type.heading2),
            Triple(strings.styleSubheading, BlockKind.Heading(3), type.heading3),
            Triple(strings.styleBody, BlockKind.Paragraph, type.body),
            Triple(strings.styleMonospaced, BlockKind.Code(), type.code),
            Triple(strings.quote, BlockKind.Quote, type.body),
        )
        // The paragraph styles scroll sideways when they don't fit, with the cut edge faded to show there is more;
        // the panel's close button ends the row.
        Row(verticalAlignment = Alignment.CenterVertically) {
            val scroll = rememberScrollState()
            Row(
                Modifier
                    .weight(1f)
                    .fadedEdges(scroll)
                    .horizontalScroll(scroll)
                    .semantics { contentDescription = strings.paragraphStyles },
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                styles.forEachIndexed { i, (label, choice, style) ->
                    val on = when (choice) {
                        is BlockKind.Code -> kind is BlockKind.Code
                        else -> kind == choice
                    }
                    ToggleButton(
                        checked = on,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            editor.applyKind(choice)
                        },
                        enabled = kind?.hasText == true,
                        shapes = connectedShapes(i, styles.size),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                    ) {
                        Text(
                            label,
                            style = style.copy(fontSize = minOf(style.fontSize.value, 18f).sp, lineHeight = 22.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            ToolButton(Icons.Rounded.Close, strings.close, onClick = onClose)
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
                GroupIcon(Icons.Rounded.FormatListNumbered, strings.numberedList, kind == BlockKind.Numbered, kind != null, 1, 3) {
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
    ToggleButton(
        checked = checked == true,
        onCheckedChange = { onClick() },
        enabled = enabled,
        shapes = connectedShapes(index, count),
        colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        modifier = Modifier
            .weight(1f)
            .semantics {
                contentDescription = label
                if (checked == null) role = Role.Button
            },
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ToggleButtonDefaults.IconSize))
    }
}

/** A plain toolbar action. */
@Composable
internal fun ToolButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label) }
}

/** A toolbar on/off button whose shape and colour show when it is on. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ToolToggle(icon: ImageVector, label: String, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    IconToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        enabled = enabled,
        shapes = IconButtonDefaults.toggleableShapes(),
        colors = IconButtonDefaults.iconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Icon(icon, contentDescription = label)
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
                FormatPanel(editor, onClose = { onPanel(false) }, onInsertImage = onInsertImage, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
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

/** Fades the edges of a sideways-scrolling row where more is hidden, on the reading side it continues to. */
private fun Modifier.fadedEdges(state: ScrollState, width: Dp = 28.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = width.toPx()
        val rtl = layoutDirection == LayoutDirection.Rtl
        // The scroll value counts from the reading start: the left in English, the right in Arabic.
        val moreBefore = state.value > 0
        val moreAfter = state.value < state.maxValue
        if (if (rtl) moreAfter else moreBefore) {
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = w), size = Size(w, size.height), blendMode = BlendMode.DstIn)
        }
        if (if (rtl) moreBefore else moreAfter) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - w, endX = size.width),
                topLeft = Offset(size.width - w, 0f),
                size = Size(w, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }
