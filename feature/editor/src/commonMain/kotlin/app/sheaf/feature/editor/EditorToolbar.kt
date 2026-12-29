// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.key
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.ScrollableState
import app.sheaf.core.model.EditorTool
import app.sheaf.core.model.EditorBarLayout
import app.sheaf.core.designsystem.title
import app.sheaf.core.designsystem.icon
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatListNumberedRtl
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrain
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.HoldSlide
import app.sheaf.core.designsystem.LocalHoldSlide
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.SlideLabel
import app.sheaf.core.designsystem.holdSlides
import app.sheaf.core.designsystem.onGlass
import app.sheaf.core.designsystem.slideSpot
import app.sheaf.core.designsystem.tick
import app.sheaf.core.designsystem.motion.slideInVertically
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.TextStyle as InlineStyle
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import app.sheaf.core.designsystem.motion.squish

/**
 * What the toolbar knows about the caret: the focused block's kind, whether text is selected, and the styles that
 * show as on: those the whole selection shares, or with only a caret, those the next letter typed will get.
 */
private data class CaretState(
    val kind: BlockKind?,
    val hasRange: Boolean,
    val styles: Set<InlineStyle>,
    /** B, I, U, S and highlight work on a selection, and with only a caret for what is typed next. */
    val canStyle: Boolean = kind?.hasText == true,
    /** More than one line is selected. */
    val manyLines: Boolean = false,
)

/** The caret as the toolbar shows it. Only a change in that draws the toolbar again, not every letter typed. */
@Composable
private fun caretState(editor: EditorController): CaretState {
    val selection = editor.selection.collectAsState()
    val content = editor.content.collectAsState()
    val pending = editor.pending.collectAsState()
    val range = editor.range.range.collectAsState()
    return remember(editor) {
        derivedStateOf {
            val sel = selection.value
            val now = content.value
            if (range.value != null) {
                val lines = editor.range
                CaretState(lines.kind(), hasRange = true, lines.styles(), canStyle = true, manyLines = (lines.lines()?.blocks?.size ?: 0) > 1)
            } else {
                val block = now.blocks.firstOrNull { it.id == sel?.block }
                val styles = when {
                    sel == null -> emptySet()
                    sel.collapsed -> block?.let { typingStyles(it, sel.start, pending.value) }.orEmpty()
                    else -> selectionStyles(now, sel)
                }
                CaretState(block?.kind, sel?.collapsed == false, styles)
            }
        }
    }.value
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
 * The phone's toolbar: a pill at the bottom, above the keyboard, with room of its own so it never covers a line being
 * written or read. While typing it holds Aa, a checklist, a bulleted list, what can be attached, a grip that moves the
 * line it is on (see [MoveLineGrip]), undo, whatever else someone put there, and a key that hides
 * the keyboard (with text selected, bold, italic, underline and strikethrough take the lists' place); otherwise the
 * ways to continue the note, and the new-note button when the app gives one ([onNew]). Aa
 * swaps the row for the format panel in place. One finger can slide along the row, or be held on it, and choose by letting go
 * ([HoldSlide]). Nothing here opens a popup, so the text keeps focus and the
 * keyboard stays.
 */
@Composable
internal fun DockedEditorToolbar(
    editor: EditorController,
    typing: Boolean,
    panelOpen: Boolean,
    onPanel: (Boolean) -> Unit,
    onHideKeyboard: () -> Unit,
    onNew: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compactPanel: Boolean = false,
    panelMaxHeight: () -> Dp = { Dp.Infinity },
    bar: EditorBarLayout = EditorBarLayout.Default,
    /** Opens the choice of what the bar holds. */
    onCustomise: (() -> Unit)? = null,
) {
    val strings = SheafTheme.strings
    val inTable = editor.tables.cell.collectAsState().value != null
    val slide = remember { HoldSlide() }
    val along = rememberScrollState()
    // A bar with more in it than fits is moved by a finger along it, so there only a hold begins a slide.
    val scrolls = typing && !inTable && along.maxValue in 1..<Int.MAX_VALUE
    CompositionLocalProvider(LocalHoldSlide provides slide) { GlassSurface(
        MaterialTheme.shapes.extraLarge,
        SheafTheme.extras.paperFloat,
        // Held or slid along, the bar answers to one finger that is never lifted. The panel scrolls, so it has to be held.
        modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp).keepsTextFocus().holdSlides(slide, bySliding = !panelOpen && !scrolls),
        // The panel is full of words and choices, so its glass is calmer than the bar's.
        depth = if (panelOpen && !inTable) GlassDepth.Card else GlassDepth.Bar,
    ) {
        AnimatedContent(
            targetState = panelOpen && !inTable,
            transitionSpec = { (fadeIn() + expandVertically()) togetherWith (fadeOut() + shrinkVertically()) },
            label = "format panel",
        ) { open ->
            if (open) {
                FormatPanel(editor, onClose = { onPanel(false) }, compact = compactPanel, maxHeight = panelMaxHeight, onCustomise = onCustomise)
                SlideLabel(slide)
            } else {
                // One row of tools makes way for the other in place: the keyboard is on its way up or down meanwhile.
                AnimatedContent(
                    targetState = if (inTable) BarOf.Table else if (typing) BarOf.Writing else BarOf.Reading,
                    transitionSpec = { (fadeIn(tween(180)) + slideInVertically(tween(260)) { it / 4 }) togetherWith fadeOut(tween(90)) },
                    label = "tools",
                ) { of ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = DockedBarHeight).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (of) {
                            BarOf.Table -> {
                                TableActions(editor)
                                Spacer(Modifier.weight(1f))
                                ToolButton(Icons.Rounded.KeyboardHide, strings.hideKeyboard, onClick = onHideKeyboard)
                            }
                            BarOf.Writing -> {
                                Row(Modifier.weight(1f).fadingEdges(along, BarFade).horizontalScroll(along).keepsTextFocus(), verticalAlignment = Alignment.CenterVertically) {
                                    QuickActions(editor, bar, onFormat = { onPanel(true) })
                                }
                                ToolButton(Icons.Rounded.KeyboardHide, strings.hideKeyboard, onClick = onHideKeyboard)
                            }
                            BarOf.Reading -> {
                                ContinueActions(editor, onPanel)
                                Spacer(Modifier.weight(1f))
                                if (onNew != null) {
                                    FilledTonalIconButton(onClick = onNew, modifier = Modifier.padding(end = 4.dp).slideSpot(strings.newNote, onChoose = onNew).size(ControlHeight)) {
                                        Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = strings.newNote)
                                    }
                                }
                            }
                        }
                    }
                }
                SlideLabel(slide)
            }
        }
    } }
}

/** What the docked bar's tools are for now. */
private enum class BarOf { Table, Writing, Reading }

/** At most [most] tall, asked as it is measured: it changes with every frame of the keyboard's movement. */
private fun Modifier.noTaller(most: () -> Dp): Modifier = layout { measurable, constraints ->
    val limit = most().let { if (it == Dp.Infinity) constraints.maxHeight else it.roundToPx().coerceAtLeast(0) }
    val placeable = measurable.measure(constraints.constrain(Constraints(maxHeight = limit)))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** The floating bar's height, as Material's. */
private val FloatingToolbarHeight = 64.dp

/** The docked bar's height: one row of 48 dp buttons with a little air. */
internal val DockedBarHeight = 56.dp

/** With no caret in the text: Aa (at the end of the note), a checklist item at the end, what can be attached, a drawing among it, a table. */
@Composable
private fun ContinueActions(editor: EditorController, onPanel: (Boolean) -> Unit) {
    val strings = SheafTheme.strings
    ToolButton(Icons.Rounded.TextFields, strings.format) {
        editor.focusEnd()
        onPanel(true)
    }
    ToolButton(Icons.Rounded.Checklist, strings.checklist) { editor.addChecklistAtEnd() }
    AttachButton { icon, label, onClick -> ToolButton(icon, label, onClick = onClick) }
    ToolButton(Icons.Rounded.TableChart, strings.insertTable) { editor.insertTable() }
}

/** Aa, then the lists and a picture, or the inline styles while text is selected. */
@Composable
private fun RowScope.QuickActions(editor: EditorController, bar: EditorBarLayout, onFormat: () -> Unit) {
    val strings = SheafTheme.strings
    val caret = caretState(editor)
    if (caret.hasRange) {
        ToolButton(Icons.Rounded.TextFields, strings.format, onClick = onFormat)
        InlineStyleButtons(editor, caret, few = caret.manyLines)
        // Several lines are as often turned into a list as made bold, and are moved together.
        if (caret.manyLines) {
            BarTool(EditorTool.Checklist, editor, caret, onFormat)
            BarTool(EditorTool.Bullets, editor, caret, onFormat)
            MoveLineGrip(editor)
        }
    } else {
        for (tool in bar.shown) key(tool) { BarTool(tool, editor, caret, onFormat) }
    }
}

/** One of the tools someone put in the bar. */
@Composable
private fun BarTool(tool: EditorTool, editor: EditorController, caret: CaretState, onFormat: () -> Unit) {
    val strings = SheafTheme.strings
    val icon = tool.icon()
    val name = tool.title(strings)
    val kind = caret.kind

    @Composable
    fun kindTool(on: Boolean, to: BlockKind) = ToolToggle(icon, name, checked = on, enabled = caret.canStyle) { editor.toggleKind(to) }

    @Composable
    fun styleTool(style: InlineStyle) = ToolToggle(icon, name, checked = style in caret.styles, enabled = caret.canStyle) { editor.toggleStyle(style) }
    when (tool) {
        EditorTool.Format -> ToolButton(icon, name, onClick = onFormat)
        EditorTool.Checklist -> kindTool(kind is BlockKind.Todo, BlockKind.Todo(false))
        EditorTool.Bullets -> kindTool(kind == BlockKind.Bullet, BlockKind.Bullet)
        EditorTool.Numbers -> kindTool(kind is BlockKind.Numbered, BlockKind.Numbered())
        EditorTool.Heading -> kindTool(kind is BlockKind.Heading, (kind as? BlockKind.Heading) ?: BlockKind.Heading(2))
        EditorTool.Quote -> kindTool(kind == BlockKind.Quote, BlockKind.Quote)
        EditorTool.Callout -> kindTool(kind == BlockKind.Callout, BlockKind.Callout)
        EditorTool.Code -> kindTool(kind is BlockKind.Code, (kind as? BlockKind.Code) ?: BlockKind.Code())
        EditorTool.Bold -> styleTool(InlineStyle.Bold)
        EditorTool.Italic -> styleTool(InlineStyle.Italic)
        EditorTool.Underline -> styleTool(InlineStyle.Underline)
        EditorTool.Strikethrough -> styleTool(InlineStyle.Strikethrough)
        EditorTool.Highlight -> styleTool(InlineStyle.Highlight)
        EditorTool.Attach -> AttachButton { sign, label, onClick -> ToolButton(sign, label, onClick = onClick) }
        EditorTool.MoveLine -> MoveLineGrip(editor)
        EditorTool.Undo -> ToolButton(icon, name, enabled = editor.content.collectPart(editor) { editor.canUndo(it) }) { editor.undo() }
        EditorTool.Redo -> ToolButton(icon, name, enabled = editor.content.collectPart(editor) { it.canRedo }) { editor.redo() }
        EditorTool.NoteLink -> if (LocalNoteLinks.current != null) ToolButton(icon, name, enabled = caret.canStyle && kind !is BlockKind.Code) { editor.startNoteLinkAtCaret() }
        EditorTool.Outdent -> ToolButton(icon, name, enabled = kind != null) { editor.selection.value?.block?.let(editor::outdent) }
        EditorTool.Indent -> ToolButton(icon, name, enabled = kind != null) { editor.selection.value?.block?.let(editor::indent) }
        EditorTool.Drawing -> ToolButton(icon, name) { editor.insertDrawing() }
        EditorTool.Table -> ToolButton(icon, name) { editor.insertTable() }
        EditorTool.Divider -> ToolButton(icon, name) { editor.insertDivider() }
    }
}

/**
 * Moves the line with the caret from under the thumb, with the keyboard still up: hold it and slide up or down, and
 * the line steps past its neighbours with the finger, a tick for each. A screen reader gets Move up and Move down.
 */
@Composable
private fun MoveLineGrip(editor: EditorController) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    var held by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (held) 1.12f else 1f, label = "grip")
    Box(
        Modifier
            .size(ControlHeight)
            .graphicsLayer { scaleX = lift; scaleY = lift }
            .clip(CircleShape)
            .background(if (held) scheme.primaryContainer else Color.Transparent)
            .pointerInput(editor) {
                val step = LineStep.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    // Seen at once and felt only as the line moves: a finger passing over on its way to Back feels nothing.
                    held = true
                    val travel = LineTravel(step)
                    try {
                        drag(down.id) { change ->
                            val steps = travel.by(change.positionChange().y)
                            change.consume()
                            repeat(abs(steps)) { if (editor.moveChosen(up = steps < 0)) haptics.tick() }
                        }
                    } finally {
                        held = false
                    }
                }
            }
            .semantics {
                contentDescription = strings.slideToMove
                role = Role.Button
                customActions = listOf(
                    CustomAccessibilityAction(strings.moveUp) { editor.moveChosen(up = true) },
                    CustomAccessibilityAction(strings.moveDown) { editor.moveChosen(up = false) },
                )
            },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = if (held) scheme.onPrimaryContainer else scheme.onSurfaceVariant) }
}

/** How far the finger slides for the line to move by one. */
private val LineStep = 30.dp

/** Turns a finger's travel into whole steps of [step], keeping what is left over, so turning back undoes a step after the same distance. */
internal class LineTravel(private val step: Float) {
    private var left = 0f

    /** The steps [delta] completes: negative upwards. */
    fun by(delta: Float): Int {
        left += delta
        val steps = (left / step).toInt()
        left -= steps * step
        return steps
    }
}

/**
 * While a cell has the caret: the menus of its row and its column. Text styles, lists and the format panel don't
 * apply in a cell.
 */
@Composable
private fun TableActions(editor: EditorController) {
    val strings = SheafTheme.strings
    val cell = editor.tables.cell.collectAsState().value ?: return
    val table = editor.content.collectAsState().value.blocks.firstOrNull { it.id == cell.table }?.kind as? BlockKind.Table ?: return
    for (ofColumn in listOf(false, true)) {
        var open by remember(cell) { mutableStateOf(false) }
        MenuBox({ open = it }, label = if (ofColumn) strings.tableColumn else strings.tableRow) {
            TextButton(
                onClick = { open = !open },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
                modifier = Modifier.heightIn(min = ControlHeight),
            ) {
                Icon(if (ofColumn) Icons.Rounded.ViewColumn else Icons.Rounded.TableRows, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(if (ofColumn) strings.tableColumn else strings.tableRow)
            }
            TableMenu(editor.tables, table, cell, ofColumn, expanded = open, onDismiss = { open = false })
        }
    }
    editor.content.collectAsState().value.blocks.firstOrNull { it.id == cell.table }?.let { SaveBlockButton(it) }
}

/** The numbered-list icon, its numbers on the side a list starts from (the right, in Arabic). */
@Composable
private fun numberedListIcon(): ImageVector =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) Icons.Rounded.FormatListNumberedRtl else Icons.Rounded.FormatListNumbered

@Composable
private fun InlineStyleButtons(editor: EditorController, caret: CaretState, few: Boolean = false) {
    val strings = SheafTheme.strings
    listOf(
        Triple(Icons.Rounded.FormatBold, strings.bold, InlineStyle.Bold),
        Triple(Icons.Rounded.FormatItalic, strings.italic, InlineStyle.Italic),
        Triple(Icons.Rounded.FormatUnderlined, strings.underline, InlineStyle.Underline),
        Triple(Icons.Rounded.FormatStrikethrough, strings.strikethrough, InlineStyle.Strikethrough),
    ).take(if (few) 2 else 4).forEach { (icon, label, style) ->
        ToolToggle(icon, label, checked = style in caret.styles, enabled = caret.canStyle) { editor.toggleStyle(style) }
    }
}

/**
 * The format panel: paragraph styles (each label set in its own style), then inline styles, lists and nesting, and
 * blocks to insert. It replaces the toolbar row where it stands. Every control is 48 dp tall and has its name for
 * screen readers. With room, the paragraph styles are two connected rows, every label whole down to a 320 dp phone
 * (a label too long for its button shrinks a little rather than being cut). [compact] (little room above the
 * keyboard, or large text; see [compactFormatPanel]) puts them in one row that scrolls sideways instead, so the
 * panel is four rows and the note keeps more of the screen.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FormatPanel(
    editor: EditorController,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    maxHeight: () -> Dp = { Dp.Infinity },
    onCustomise: (() -> Unit)? = null,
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
    // Short rows and no title bar, so with the keyboard up the line being formatted stays in view. Never taller than
    // [maxHeight]: where even that is too much (a phone on its side with the keyboard up) the panel scrolls, so the
    // note keeps its share of the screen.
    Column(
        modifier
            .fillMaxWidth()
            .noTaller(maxHeight)
            .verticalScroll(rememberScrollState())
            .keepsTextFocus()
            .padding(end = 4.dp, top = 4.dp, bottom = 8.dp)
            .semantics { paneTitle = strings.format },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (compact) {
            // Every paragraph style in one sideways row that runs to the panel's edge; the close button keeps a slot
            // of its own beside it, so it never squeezes a style.
            Row(verticalAlignment = Alignment.CenterVertically) {
                ParagraphStyleStrip(editor, kind, headings + texts, Modifier.weight(1f))
                VerticalDivider(Modifier.height(24.dp), color = MaterialTheme.colorScheme.outlineVariant)
                if (onCustomise != null) ToolButton(Icons.Rounded.Tune, strings.customiseBar, onClick = onCustomise)
                ToolButton(Icons.Rounded.Close, strings.close, onClick = onClose)
            }
        } else {
            // Headings on the first row, with the panel's close button; text styles on the second.
            Row(Modifier.padding(start = PanelStart), verticalAlignment = Alignment.CenterVertically) {
                ParagraphStyles(editor, kind, headings, Modifier.weight(1f))
                ToolButton(Icons.Rounded.Close, strings.close, onClick = onClose)
            }
            Row(Modifier.padding(start = PanelStart, end = if (onCustomise == null) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                ParagraphStyles(editor, kind, texts, Modifier.weight(1f))
                if (onCustomise != null) ToolButton(Icons.Rounded.Tune, strings.customiseBar, onClick = onCustomise)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = PanelStart, end = 8.dp).semantics { contentDescription = strings.textStyles },
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            val inline = listOf(
                Triple(Icons.Rounded.FormatBold, strings.bold, InlineStyle.Bold),
                Triple(Icons.Rounded.FormatItalic, strings.italic, InlineStyle.Italic),
                Triple(Icons.Rounded.FormatUnderlined, strings.underline, InlineStyle.Underline),
                Triple(Icons.Rounded.FormatStrikethrough, strings.strikethrough, InlineStyle.Strikethrough),
                Triple(Icons.Rounded.BorderColor, strings.highlight, InlineStyle.Highlight),
            )
            val linkable = LocalNoteLinks.current != null
            val count = if (linkable) inline.size + 1 else inline.size
            inline.forEachIndexed { i, (icon, label, style) ->
                GroupIcon(icon, label, checked = style in caret.styles, enabled = caret.canStyle, index = i, count = count) {
                    editor.toggleStyle(style)
                }
            }
            // The panel closes, so the notes to pick from have the room.
            if (linkable) {
                GroupIcon(Icons.Rounded.Link, strings.linkToNote, null, caret.canStyle && kind !is BlockKind.Code, inline.size, count) {
                    onClose()
                    editor.startNoteLinkAtCaret()
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = PanelStart, end = 8.dp).semantics { contentDescription = strings.listsAndIndents },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(3f), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                GroupIcon(Icons.AutoMirrored.Rounded.FormatListBulleted, strings.bulletedList, kind == BlockKind.Bullet, kind != null || caret.manyLines, 0, 3) {
                    editor.toggleKind(BlockKind.Bullet)
                }
                GroupIcon(numberedListIcon(), strings.numberedList, kind is BlockKind.Numbered, kind != null || caret.manyLines, 1, 3) {
                    editor.toggleKind(BlockKind.Numbered())
                }
                GroupIcon(Icons.Rounded.Checklist, strings.checklist, kind is BlockKind.Todo, kind != null || caret.manyLines, 2, 3) {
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
            Modifier.fillMaxWidth().padding(start = PanelStart, end = 8.dp).semantics { contentDescription = strings.insertBlocks },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Each group as wide as its buttons need, so all of them are the same size.
            val count = if (LocalAttaching.current.offered.isNotEmpty()) 3 else 2
            Row(Modifier.weight(2f), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                GroupIcon(Icons.Rounded.Lightbulb, strings.callout, kind == BlockKind.Callout, kind != null || caret.manyLines, 0, 2) {
                    editor.toggleKind(BlockKind.Callout)
                }
                GroupIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, strings.toggleList, kind == BlockKind.Toggle, kind != null || caret.manyLines, 1, 2) {
                    editor.toggleKind(BlockKind.Toggle)
                }
            }
            Spacer(Modifier.width(12.dp))
            Row(Modifier.weight(count.toFloat()), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                GroupIcon(Icons.Rounded.HorizontalRule, strings.divider, null, true, 0, count) { editor.insertDivider() }
                GroupIcon(Icons.Rounded.TableChart, strings.insertTable, null, true, 1, count) { editor.insertTable() }
                if (count == 3) Box(Modifier.weight(1f)) { AttachButton { icon, label, onClick -> Row { GroupIcon(icon, label, null, true, 2, count, onClick = onClick) } } }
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
 * The compact panel's paragraph styles: one row of separate buttons, each as wide as its label, that scrolls sideways.
 * An end with more styles past it fades out, so the row reads as one that goes on; the style the caret's line has is
 * scrolled wholly into view, clear of the fade.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ParagraphStyleStrip(editor: EditorController, kind: BlockKind?, choices: List<ParagraphStyle>, modifier: Modifier) {
    val strings = SheafTheme.strings
    val state = rememberLazyListState()
    val selected = choices.indexOfFirst { it.isOn(kind) }
    val fade = with(LocalDensity.current) { StripFade.toPx() }
    LaunchedEffect(selected) {
        if (selected < 0) return@LaunchedEffect
        // Wait for the row's first layout, then bring the style in: first anywhere on screen, then clear of the fades.
        var info = snapshotFlow { state.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        if (info.visibleItemsInfo.none { it.index == selected }) {
            state.scrollToItem(selected)
            info = state.layoutInfo
        }
        val item = info.visibleItemsInfo.firstOrNull { it.index == selected } ?: return@LaunchedEffect
        val start = info.viewportStartOffset + fade
        val end = info.viewportEndOffset - fade
        val delta = when {
            item.offset < start -> item.offset - start
            item.offset + item.size > end -> item.offset + item.size - end
            else -> 0f
        }
        if (delta != 0f) state.animateScrollBy(delta)
    }
    LazyRow(
        state = state,
        modifier = modifier
            .fadingEdges(state, StripFade)
            .semantics { contentDescription = strings.paragraphStyles },
        contentPadding = PaddingValues(start = PanelStart, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(choices, key = { i, _ -> i }) { _, choice ->
            ToggleButton(
                checked = choice.isOn(kind),
                onCheckedChange = {
                    editor.applyKind(choice.kind)
                },
                enabled = kind?.hasText == true,
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                elevation = null,
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.keepsTextFocus().heightIn(min = ControlHeight),
            ) {
                // A little smaller than in the roomy rows, so more of the styles show at once.
                StyleLabel(choice, choice.labelSize(max = 16f), autoSize = null)
            }
        }
    }
}

/** The width over which the style strip fades out at an end that has more past it. */
private val StripFade = 40.dp

/** The same for the bar's tools, which stand closer. */
private val BarFade = 28.dp

/** Where the panel's rows start, from the panel's leading edge. */
private val PanelStart = 12.dp

/**
 * Fades the content out over [width] at each end [state] can still scroll toward (the leading end is the right in
 * Arabic), so a row cut by the edge shows that it goes on rather than looking clipped.
 */
private fun Modifier.fadingEdges(state: ScrollableState, width: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val px = width.toPx().coerceAtMost(size.width / 2)
            val rtl = layoutDirection == LayoutDirection.Rtl
            fun fadeAt(left: Boolean) {
                val from = if (left) 0f else size.width - px
                val colors = if (left) listOf(Color.Transparent, Color.Black) else listOf(Color.Black, Color.Transparent)
                drawRect(
                    Brush.horizontalGradient(colors, startX = from, endX = from + px),
                    topLeft = Offset(from, 0f),
                    size = Size(px, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (state.canScrollBackward) fadeAt(left = !rtl)
            if (state.canScrollForward) fadeAt(left = rtl)
        }

/**
 * A connected row of paragraph styles. Each button's width follows its label's length, so a long label ("Subheading")
 * gets the room a short one ("Title") doesn't need; a label that still doesn't fit shrinks to fit, never cut.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ParagraphStyles(editor: EditorController, kind: BlockKind?, choices: List<ParagraphStyle>, modifier: Modifier) {
    val strings = SheafTheme.strings
    Row(
        modifier.semantics { contentDescription = strings.paragraphStyles },
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        choices.forEachIndexed { i, choice ->
            ToggleButton(
                checked = choice.isOn(kind),
                onCheckedChange = {
                    editor.applyKind(choice.kind)
                },
                enabled = kind?.hasText == true,
                shapes = connectedShapes(i, choices.size),
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                // Flat at rest and under a pointer alike: the panel is one surface, not a stack of cards.
                elevation = null,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(choice.label.length.coerceAtLeast(4).toFloat())
                    .slideSpot(enabled = kind?.hasText == true) { editor.applyKind(choice.kind) }
                    .heightIn(min = ControlHeight),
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
                // Little padding, so the icon keeps its size in the narrow buttons of a small phone.
                contentPadding = PaddingValues(4.dp),
                modifier = Modifier
                    .slideSpot(label, enabled, onChoose = onClick)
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
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.slideSpot(label, enabled, onChoose = onClick).squish(enabled = enabled).size(ControlHeight)) { Icon(icon, contentDescription = label) }
    }
}

/**
 * [content] with [label] as a plain tooltip: shown on hover with a mouse (the desktop) and on a long press by touch.
 * The tooltip never takes focus, so the caret stays in the text. Where a held finger slides to choose, the name follows the
 * finger instead ([SlideLabel]), and only a mouse brings the tooltip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Labelled(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val slides = LocalHoldSlide.current != null
    val state = rememberTooltipState()
    val pointer = remember { MutableInteractionSource() }
    if (slides) {
        val hovered by pointer.collectIsHoveredAsState()
        LaunchedEffect(hovered) { if (hovered) state.show() else state.dismiss() }
    }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = state,
        modifier = modifier.then(if (slides) Modifier.hoverable(pointer) else Modifier),
        focusable = false,
        enableUserInput = !slides,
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
            modifier = Modifier.slideSpot(label, enabled, onChoose = onClick).size(ControlHeight),
        ) {
            Icon(icon, contentDescription = label)
        }
    }
}

/**
 * The floating toolbar of a large screen and the desktop, at the foot of the editor pane, with the new-note button when the app gives one, [bottomMargin] above the pane's foot. The page keeps room under its last line for
 * it. With [scrollBehavior] (whose nested scrolling the note's list must feed) it slides away while the note is
 * scrolled down, to read, and comes back on a scroll up, when the caret moves to another line
 * or the panel opens. The format panel opens above it as a floating card.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloatingEditorToolbar(
    editor: EditorController,
    typing: Boolean,
    panelOpen: Boolean,
    onPanel: (Boolean) -> Unit,
    onNew: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compactPanel: Boolean = false,
    panelMaxHeight: () -> Dp = { Dp.Infinity },
    scrollBehavior: FloatingToolbarScrollBehavior? = null,
    bottomMargin: Dp = 0.dp,
    bar: EditorBarLayout = EditorBarLayout.Default,
    onCustomise: (() -> Unit)? = null,
) {
    val strings = SheafTheme.strings
    // Back in view whenever the caret moves to another line or the panel opens or closes, however far it slid away.
    val caretBlock = editor.selection.collectAsState().value?.block
    val inTable = editor.tables.cell.collectAsState().value != null
    if (scrollBehavior != null) {
        LaunchedEffect(typing, caretBlock, panelOpen) {
            val state = scrollBehavior.state
            if (state.offset != 0f) animate(state.offset, 0f, animationSpec = spring()) { value, _ -> state.offset = value }
        }
    }
    val holds = remember { HoldSlide() }
    CompositionLocalProvider(LocalHoldSlide provides holds) { Column(modifier.keepsTextFocus().holdSlides(holds), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(visible = panelOpen && !inTable, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            GlassSurface(
                MaterialTheme.shapes.extraLarge,
                SheafTheme.extras.paperFloat,
                Modifier.widthIn(max = 520.dp).padding(horizontal = 16.dp),
                depth = GlassDepth.Card,
                elevation = 6.dp,
            ) {
                FormatPanel(
                    editor,
                    onClose = { onPanel(false) },
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    compact = compactPanel,
                    maxHeight = panelMaxHeight,
                    onCustomise = onCustomise,
                )
            }
        }
        val actions: @Composable RowScope.() -> Unit = {
            if (inTable) {
                TableActions(editor)
            } else if (typing) {
                QuickActions(editor, bar, onFormat = { onPanel(!panelOpen) })
            } else {
                ContinueActions(editor, onPanel)
            }
        }
        // The slide is done here rather than by the toolbar itself, so it goes all the way past the pane's foot,
        // margin and shadow included, and leaves no sliver showing.
        val margin = with(LocalDensity.current) { (bottomMargin + 8.dp).toPx() }
        val slide = if (scrollBehavior == null) {
            Modifier
        } else {
            Modifier
                .onSizeChanged { scrollBehavior.state.offsetLimit = -(it.height + margin) }
                .graphicsLayer { translationY = -scrollBehavior.state.offset }
        }
        val colors = FloatingToolbarDefaults.standardFloatingToolbarColors(toolbarContainerColor = SheafTheme.extras.paperFloat)
        Box(slide) {
            if (onGlass) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassSurface(CircleShape, SheafTheme.extras.paperFloat) {
                        Row(Modifier.height(FloatingToolbarHeight).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
                    }
                    if (onNew != null) {
                        val scheme = MaterialTheme.colorScheme
                        GlassSurface(
                            MaterialTheme.shapes.large,
                            scheme.primaryContainer,
                            Modifier.size(FloatingToolbarHeight),
                            ink = scheme.onPrimaryContainer,
                            colored = true,
                            onClick = onNew,
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = strings.newNote) }
                    }
                }
            } else if (onNew != null) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    floatingActionButton = {
                        FloatingToolbarDefaults.StandardFloatingActionButton(onClick = onNew) {
                            Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = strings.newNote)
                        }
                    },
                    colors = colors,
                    content = actions,
                )
            } else {
                HorizontalFloatingToolbar(expanded = true, colors = colors, content = actions)
            }
            Box(Modifier.matchParentSize()) { SlideLabel(holds) }
        }
    } }
}

/**
 * The toolbar's buttons never take focus, so pressing one with a mouse leaves the caret (and the selection the
 * button acts on) in the text. Keyboards reach the same commands through shortcuts. It holds only as far as the next
 * thing that scrolls: what is inside that needs its own.
 */
internal fun Modifier.keepsTextFocus(): Modifier = focusProperties { canFocus = false }
