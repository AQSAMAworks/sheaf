// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.animateIntAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.expandHorizontally
import app.sheaf.core.designsystem.motion.shrinkHorizontally
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Span
import kotlin.math.roundToInt

/** The narrowest a column gets, and wider for larger text: enough for a couple of words. Past that the table scrolls. */
private val MinColumnWidth = 112.dp
private val MinRowHeight = 48.dp
private val CellPaddingX = 12.dp
private val CellPaddingY = 12.dp

/** The room above and below a table, which its handles reach into. */
private val TableMargin = 12.dp

/** The room below a table that can be saved, for the button on its lower edge. */
private val SaveMargin = 20.dp

/**
 * A table in the note: its columns share the note's width while each keeps [MinColumnWidth], and past that the table
 * scrolls sideways on its own. A tap on a cell puts the caret where it landed. Only the cell being typed in is a text
 * field; the others are plain text, so a large table stays light. The table runs from its own first letter's side.
 *
 * The cell with the caret has a handle on its row and one on its column, each with a menu, and the table's far edges
 * have a button that adds a row or a column there. They sit over the edges, so the text never moves when they come.
 */
@Composable
internal fun TableBlock(
    block: Block,
    table: BlockKind.Table,
    controller: EditorController,
    type: EditorType,
    marks: List<FindMatch>,
    current: FindMatch?,
    readOnly: Boolean,
    modifier: Modifier,
) {
    val tables = controller.tables
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val caretIn = tables.cell.collectAsState().value?.takeIf { it.table == block.id && !readOnly }
    val wanted = tables.focus.collectAsState().value?.takeIf { it.cell.table == block.id && !readOnly }
    val direction = when (tableDirection(table)) {
        TextDirection.Rtl -> LayoutDirection.Rtl
        TextDirection.Ltr -> LayoutDirection.Ltr
        else -> LocalLayoutDirection.current
    }
    if (caretIn != null) EditorBackHandler(enabled = true) { focusManager.clearFocus() }
    val outside = LocalLayoutDirection.current
    val savable = LocalBlockExport.current != null
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        BoxWithConstraints(modifier.fillMaxWidth().padding(top = TableMargin, bottom = if (savable) SaveMargin else TableMargin)) {
            val density = LocalDensity.current
            val textSize = type.body.fontSize
            val edges = remember(maxWidth, table.columns.size, density, textSize) {
                with(density) {
                    val narrowest = maxOf(MinColumnWidth, MinColumnWidth * (textSize.toDp() / 16.dp))
                    columnEdges(maxWidth.roundToPx(), table.columns.size, narrowest.toPx())
                }
            }
            val grid = remember { TableGrid() }
            val scroll = rememberScrollState()
            val shape = MaterialTheme.shapes.medium
            val row = caretIn?.let { cell -> table.rows.indexOfFirst { it.id == cell.row } } ?: -1
            val column = caretIn?.let { table.columns.indexOf(it.column) } ?: -1
            // Sideways the table follows the caret itself: the whole column comes into view, not only the caret.
            val shownColumn = if (column >= 0) column else current?.cell?.let { table.columns.indexOf(it.column) } ?: -1
            LaunchedEffect(shownColumn, edges) {
                if (shownColumn !in 0 until edges.lastIndex) return@LaunchedEffect
                val from = edges[shownColumn]
                val to = edges[shownColumn + 1] - scroll.viewportSize
                if (scroll.value > from) scroll.animateScrollTo(from) else if (scroll.value < to) scroll.animateScrollTo(to)
            }
            val look = TableLook(colors.surfaceContainerHigh, colors.outlineVariant, colors.primary)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    // Its own paper, so lined or squared paper doesn't run through the cells.
                    .background(SheafTheme.extras.paper)
                    .border(1.dp, colors.outlineVariant, shape)
                    .edgeFades(scroll, SheafTheme.extras.paper)
                    .horizontalScroll(scroll)
                    .semantics {
                        contentDescription = strings.tableDescription(table.rows.size, table.columns.size)
                        collectionInfo = CollectionInfo(table.rows.size, table.columns.size)
                    },
            ) {
                val cells = @Composable {
                    GridLayout(table, edges, grid, Modifier.drawBehind { drawGrid(grid, look, row, column) }) { r, c ->
                        val cell = TableCell(block.id, table.rows[r].id, table.columns[c])
                        CellBox(
                            tables = tables,
                            cell = cell,
                            text = table.rows[r].cells[c],
                            header = table.rows[0].cells[c],
                            place = CellPlace(r, c, table.rows.size, table.columns.size),
                            type = type,
                            // The cell losing the caret stays a field until the next has it, so the keyboard stays up.
                            editing = cell == caretIn || cell == wanted?.cell,
                            wanted = wanted?.takeIf { it.cell == cell },
                            marks = if (marks.isEmpty()) marks else marks.filter { it.cell == cell },
                            current = current?.takeIf { it.cell == cell },
                            readOnly = readOnly,
                        )
                    }
                }
                if (readOnly) SelectionContainer { cells() } else cells()
            }
            if (caretIn != null && row >= 0 && column >= 0) {
                TableHandles(tables, table, caretIn, row, column, grid, edges, scroll)
            }
            // Once it holds something. It says what it does while the table is being worked in, and is quiet otherwise.
            if (savable && table.rows.any { line -> line.cells.any { it.isNotBlank() } }) {
                Box(Modifier.align(Alignment.BottomEnd).offset { IntOffset(-4.dp.roundToPx(), (HandleTarget / 2 + 4.dp).roundToPx()) }) {
                    CompositionLocalProvider(LocalLayoutDirection provides outside) { TableSaveButton(block, named = caretIn != null) }
                }
            }
        }
    }
}

/** Where the rows' edges are, in pixels from the table's top: measured by [GridLayout], read by what draws over it. */
@Stable
private class TableGrid {
    var rows by mutableStateOf(IntArray(0))
    var columns by mutableStateOf(IntArray(0))
}

/**
 * Each column's edges, in pixels from the table's start. The columns share [available] equally while each keeps
 * [min]; otherwise they are as wide as leaves half a column at the edge, to show that there is more to the side.
 */
internal fun columnEdges(available: Int, columns: Int, min: Float): IntArray {
    if (columns * min <= available) return IntArray(columns + 1) { (available.toFloat() * it / columns).roundToInt() }
    val whole = (available / min - .49f).toInt().coerceAtLeast(0)
    val width = maxOf(min, available / (whole + .5f).coerceAtLeast(1f))
    return IntArray(columns + 1) { (width * it).roundToInt() }
}

/** The side a table starts from: that of its first letter, or null while it has none. */
internal fun tableDirection(table: BlockKind.Table): TextDirection? =
    table.rows.firstNotNullOfOrNull { row -> row.cells.firstNotNullOfOrNull(::directionOf) }

/** Lays the cells out in rows as tall as their tallest cell. */
@Composable
private fun GridLayout(
    table: BlockKind.Table,
    edges: IntArray,
    grid: TableGrid,
    modifier: Modifier,
    cell: @Composable (row: Int, column: Int) -> Unit,
) {
    Layout(
        modifier = modifier,
        content = {
            // Keyed by id, so a moved row or column keeps its cells, the one being typed in included.
            table.rows.forEachIndexed { r, row ->
                key(row.id) { table.columns.forEachIndexed { c, column -> key(column) { Box { cell(r, c) } } } }
            }
        },
    ) { measurables, _ ->
        val columns = edges.size - 1
        val tops = IntArray(measurables.size / columns + 1)
        val placeables = measurables.chunked(columns).flatMapIndexed { r, row ->
            val height = maxOf(MinRowHeight.roundToPx(), row.withIndex().maxOf { (c, m) -> m.minIntrinsicHeight(edges[c + 1] - edges[c]) })
            tops[r + 1] = tops[r] + height
            row.mapIndexed { c, m -> m.measure(Constraints.fixed(edges[c + 1] - edges[c], height)) }
        }
        if (!grid.rows.contentEquals(tops)) grid.rows = tops
        if (!grid.columns.contentEquals(edges)) grid.columns = edges
        layout(edges.last(), tops.last()) {
            placeables.forEachIndexed { i, p -> p.placeRelative(edges[i % columns], tops[i / columns]) }
        }
    }
}

private class TableLook(val header: Color, val line: Color, val ring: Color)

/** The header's tint, the hairlines, and a ring around the cell at [row] and [column] when it has the caret. */
private fun DrawScope.drawGrid(grid: TableGrid, look: TableLook, row: Int, column: Int) {
    val rows = grid.rows
    val columns = grid.columns
    if (rows.size < 2 || columns.size < 2) return
    val rtl = layoutDirection == LayoutDirection.Rtl
    val line = 1.dp.toPx()
    drawRect(look.header, size = Size(size.width, rows[1].toFloat()))
    for (i in 1 until rows.lastIndex) drawRect(look.line, Offset(0f, rows[i] - line / 2), Size(size.width, line))
    for (i in 1 until columns.lastIndex) {
        val x = if (rtl) size.width - columns[i] else columns[i].toFloat()
        drawRect(look.line, Offset(x - line / 2, 0f), Size(line, size.height))
    }
    if (row !in 0 until rows.lastIndex || column !in 0 until columns.lastIndex) return
    val width = 2.dp.toPx()
    val from = if (rtl) size.width - columns[column + 1] else columns[column].toFloat()
    val to = if (rtl) size.width - columns[column] else columns[column + 1].toFloat()
    // The ring follows the table's rounded corners where the cell is in one.
    fun corner(atRow: Int, atEdge: Boolean) = CornerRadius(if (row == atRow && atEdge) 10.dp.toPx() else 2.dp.toPx())
    val left = from < 1f
    val right = to > size.width - 1f
    val ring = RoundRect(
        // Inside the table's border where the cell is at its edge.
        Rect(
            left = if (left) from + line else from,
            top = if (row == 0) line else rows[row].toFloat(),
            right = if (right) to - line else to,
            bottom = if (row == rows.size - 2) rows[row + 1] - line else rows[row + 1].toFloat(),
        ).deflate(width / 2),
        topLeft = corner(0, left),
        topRight = corner(0, right),
        bottomRight = corner(rows.size - 2, right),
        bottomLeft = corner(rows.size - 2, left),
    )
    drawPath(Path().apply { addRoundRect(ring) }, look.ring, style = Stroke(width))
}

/** Where a cell is in a table of [rows] rows and [columns] columns. */
private data class CellPlace(val row: Int, val column: Int, val rows: Int, val columns: Int)

private fun BlockKind.Table.place(cell: TableCell) =
    CellPlace(rows.indexOfFirst { it.id == cell.row }, columns.indexOf(cell.column), rows.size, columns.size)

/**
 * One cell: a text field while [editing], plain text otherwise. It takes only what it shows, not the table, so typing
 * in one cell of a long table doesn't redraw the others.
 */
@Composable
private fun CellBox(
    tables: TableController,
    cell: TableCell,
    text: String,
    header: String,
    place: CellPlace,
    type: EditorType,
    editing: Boolean,
    wanted: CellCaret?,
    marks: List<FindMatch>,
    current: FindMatch?,
    readOnly: Boolean,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val (row, column) = place
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // A little smaller than the note's text, as a table holds more in less room. Every cell of a column lines up on
    // the table's start side, whatever language it is in.
    val style = type.body.copy(
        fontSize = type.body.fontSize * CellTextScale,
        lineHeight = type.body.lineHeight * CellTextScale,
        fontWeight = if (row == 0) FontWeight.SemiBold else type.body.fontWeight,
        color = colors.onSurface,
        textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
        textDirection = directionOf(text) ?: if (rtl) TextDirection.Rtl else TextDirection.Ltr,
    )
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(editing, current) { if (editing || current != null) view.bringIntoView() }
    val semantics: SemanticsPropertyReceiver.() -> Unit = {
        contentDescription = if (row == 0) strings.tableHeader(text) else strings.tableCell(header.ifBlank { strings.tableColumn(column + 1) }, row + 1, text)
        collectionItemInfo = CollectionItemInfo(row, 1, column, 1)
        if (row == 0) heading()
        if (!readOnly) {
            val actions = rowActions(tables, cell, place, strings) + columnActions(tables, cell, place, strings) + deleteTable(tables, cell, strings)
            customActions = actions.map { CustomAccessibilityAction(it.label) { it.run(); true } }
        }
    }
    val shown = Modifier.fillMaxSize().bringIntoViewRequester(view)
    if (editing) {
        CellField(tables, cell, text, style, wanted, rtl, shown.semantics(properties = semantics))
        return
    }
    val inline = InlineColors(
        code = Color.Unspecified,
        highlight = Color.Unspecified,
        link = Color.Unspecified,
        mark = colors.tertiary.copy(alpha = FindMarkAlpha),
        current = colors.tertiary,
        onCurrent = colors.onTertiary,
    )
    val annotated = remember(text, marks, current, inline) { listOf(Span(text)).annotated(inline, marks, current) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Box(
        if (readOnly) {
            shown.semantics(properties = semantics)
        } else {
            shown
                .pointerHoverIcon(PointerIcon.Text)
                .pointerInput(cell) {
                    detectTapGestures { at ->
                        val inText = Offset(at.x - CellPaddingX.toPx(), at.y - CellPaddingY.toPx())
                        tables.requestFocus(cell, layout?.getOffsetForPosition(inText) ?: Int.MAX_VALUE)
                    }
                }
                .clearAndSetSemantics {
                    semantics()
                    onClick(strings.editCell) {
                        tables.requestFocus(cell)
                        true
                    }
                }
        },
    ) {
        Text(
            annotated,
            style = style,
            onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = CellPaddingX, vertical = CellPaddingY),
        )
    }
}

/** The size of a cell's text next to the note's. */
private const val CellTextScale = .94f

/** The cell being typed in. As in a block, the engine holds the text; the field keeps the caret and what is composed. */
@Composable
private fun CellField(
    tables: TableController,
    cell: TableCell,
    text: String,
    style: TextStyle,
    wanted: CellCaret?,
    rtl: Boolean,
    modifier: Modifier,
) {
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var selection by remember { mutableStateOf(TextRange(wanted?.offset?.coerceAtMost(text.length) ?: text.length)) }
    var composition by remember { mutableStateOf<TextRange?>(null) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var focused by remember { mutableStateOf(false) }
    var moved = false
    val shown = rememberShownText(cell, text, { tables.text(cell) }) { edit ->
        selection = TextRange(edit.follow(selection.start), edit.follow(selection.end))
        composition = null
        moved = true
    }
    if (moved && wanted == null) SideEffect { if (focused) tables.onSelection(cell, selection.end) }
    LaunchedEffect(wanted) {
        if (wanted == null) return@LaunchedEffect
        selection = TextRange(wanted.offset.coerceIn(0, text.length))
        composition = null
        runCatching { requester.requestFocus() }
        if (focused) tables.onSelection(cell, selection.end)
        tables.focusConsumed()
    }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val at = selection.end
        val plain = selection.collapsed && composition == null && !event.isShiftPressed && !event.isAltPressed && !event.isCtrlPressed && !event.isMetaPressed
        when (event.key) {
            Key.Tab -> if (event.isShiftPressed) tables.previous(cell) else tables.next(cell)
            Key.Enter, Key.NumPadEnter -> when {
                composition != null -> return false
                event.isShiftPressed -> tables.insertLineBreak(cell, selection.min, selection.max)
                else -> tables.onEnter(cell)
            }
            Key.Menu -> tables.openMenu(cell)
            Key.F10 -> if (event.isShiftPressed) tables.openMenu(cell) else return false
            Key.Escape -> if (tables.dismissOpenMenu?.invoke() == null && !tables.leave(cell.table, below = true)) focusManager.clearFocus()
            Key.Backspace -> return plain && at == 0 && tables.onBackspaceAtStart(cell)
            Key.DirectionUp, Key.DirectionDown -> {
                val lines = layout ?: return false
                val down = event.key == Key.DirectionDown
                if (!plain || lines.getLineForOffset(at) != if (down) lines.lineCount - 1 else 0) return false
                tables.stepRow(cell, down)
            }
            Key.DirectionLeft, Key.DirectionRight -> {
                val right = event.key == Key.DirectionRight
                // The key points at a side of the screen; which end of the text that is depends on the text's direction.
                val towardsEnd = right != (style.textDirection == TextDirection.Rtl)
                if (!plain || at != if (towardsEnd) text.length else 0) return false
                tables.step(cell, forward = right != rtl)
            }
            else -> return false
        }
        return true
    }
    BasicTextField(
        value = TextFieldValue(
            AnnotatedString(text),
            selection = TextRange(selection.start.coerceIn(0, text.length), selection.end.coerceIn(0, text.length)),
            composition = composition?.takeIf { it.max <= text.length },
        ),
        onValueChange = { new ->
            val stale = tables.text(cell) != shown.text
            val accepted = tables.onTextChange(cell, new.text, new.selection.end, shown.text)
            if (accepted || stale) shown.text = new.text
            if (accepted) {
                selection = new.selection
                composition = new.composition
                tables.onSelection(cell, new.selection.end)
            }
        },
        modifier = modifier
            .writtenIn(LocalPageCover.current)
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) tables.onSelection(cell, selection.end) else tables.onBlur(cell)
            }
            .onPreviewKeyEvent(::onKey),
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        onTextLayout = { layout = it },
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().padding(horizontal = CellPaddingX, vertical = CellPaddingY), propagateMinConstraints = true) { inner() }
        },
    )
}

// ---------------------------------------------------------------------------------------------------------
// Rows and columns: what their menus offer
// ---------------------------------------------------------------------------------------------------------

/** One entry of a row's or column's menu, also a screen reader's action on its cells. */
internal class TableAction(val label: String, val icon: ImageVector, val run: () -> Unit)

/** What can be done to the row of [cell], which is at [place]. What can't be done now is left out. */
private fun rowActions(tables: TableController, cell: TableCell, place: CellPlace, strings: SheafStrings): List<TableAction> = buildList {
    if (place.rows < BlockKind.Table.MAX_ROWS) {
        add(TableAction(strings.insertRowAbove, Icons.Rounded.Add) { tables.insertRow(cell, below = false) })
        add(TableAction(strings.insertRowBelow, Icons.Rounded.Add) { tables.insertRow(cell, below = true) })
    }
    if (place.row > 0) add(TableAction(strings.moveRowUp, Icons.Rounded.ArrowUpward) { tables.moveRow(cell, -1) })
    if (place.row < place.rows - 1) add(TableAction(strings.moveRowDown, Icons.Rounded.ArrowDownward) { tables.moveRow(cell, 1) })
    if (place.rows > 1) add(TableAction(strings.deleteRow, Icons.Rounded.Delete) { tables.deleteRow(cell) })
}

private fun columnActions(tables: TableController, cell: TableCell, place: CellPlace, strings: SheafStrings): List<TableAction> = buildList {
    if (place.columns < BlockKind.Table.MAX_COLUMNS) {
        add(TableAction(strings.insertColumnBefore, Icons.Rounded.Add) { tables.insertColumn(cell, after = false) })
        add(TableAction(strings.insertColumnAfter, Icons.Rounded.Add) { tables.insertColumn(cell, after = true) })
    }
    if (place.column > 0) add(TableAction(strings.moveColumnBack, Icons.AutoMirrored.Rounded.ArrowBack) { tables.moveColumn(cell, -1) })
    if (place.column < place.columns - 1) add(TableAction(strings.moveColumnForward, Icons.AutoMirrored.Rounded.ArrowForward) { tables.moveColumn(cell, 1) })
    if (place.columns > 1) add(TableAction(strings.deleteColumn, Icons.Rounded.Delete) { tables.deleteColumn(cell) })
}

private fun deleteTable(tables: TableController, cell: TableCell, strings: SheafStrings) =
    TableAction(strings.deleteTable, Icons.Rounded.Delete) { tables.delete(cell.table) }

/** The menu of [cell]'s row, or its column when [ofColumn]: from its handle, or from the toolbar. */
@Composable
internal fun TableMenu(tables: TableController, table: BlockKind.Table, cell: TableCell, ofColumn: Boolean, expanded: Boolean, offset: DpOffset = DpOffset.Zero, onDismiss: () -> Unit) {
    // The cell keeps the caret, so Back and Escape reach it rather than the menu: they close the menu first.
    EditorBackHandler(enabled = expanded, onBack = onDismiss)
    if (expanded) {
        val dismiss by rememberUpdatedState(onDismiss)
        DisposableEffect(tables) {
            val close = { dismiss() }
            tables.dismissOpenMenu = close
            onDispose { if (tables.dismissOpenMenu === close) tables.dismissOpenMenu = null }
        }
    }
    val strings = SheafTheme.strings
    val place = table.place(cell)
    val actions = if (ofColumn) columnActions(tables, cell, place, strings) else rowActions(tables, cell, place, strings)
    // Not focusable, so the caret stays in the cell and the keyboard stays up.
    SheafMenu(expanded = expanded, onDismissRequest = onDismiss, offset = offset, properties = PopupProperties(focusable = false)) {
        val item = @Composable { action: TableAction ->
            SheafMenuItem(
                text = { Text(action.label) },
                leadingIcon = { Icon(action.icon, contentDescription = null) },
                onClick = {
                    onDismiss()
                    action.run()
                },
            )
        }
        actions.forEach { item(it) }
        HorizontalDivider()
        item(deleteTable(tables, cell, strings))
    }
}

/** The keyboard's menu of [cell]: its row's and its column's entries, focused so the arrow keys go through them. */
@Composable
private fun CellMenu(tables: TableController, table: BlockKind.Table, cell: TableCell) {
    val strings = SheafTheme.strings
    val open = tables.menu.collectAsState().value == cell
    val place = table.place(cell)
    SheafMenu(expanded = open, onDismissRequest = { tables.closeMenu(); tables.requestFocus(cell) }) {
        val export = LocalBlockExport.current
        val block = tables.block(cell.table)
        if (export != null && block != null) {
            SaveEntries(block, export) { tables.closeMenu() }
            HorizontalDivider()
        }
        val groups = listOf(rowActions(tables, cell, place, strings), columnActions(tables, cell, place, strings), listOf(deleteTable(tables, cell, strings)))
        groups.forEachIndexed { i, actions ->
            if (i > 0) HorizontalDivider()
            actions.forEach { action ->
                SheafMenuItem(
                    text = { Text(action.label) },
                    leadingIcon = { Icon(action.icon, contentDescription = null) },
                    onClick = {
                        tables.closeMenu()
                        action.run()
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------
// Handles
// ---------------------------------------------------------------------------------------------------------

/** How far a handle's 48 dp target reaches out past the table's edge; the rest lies over the cell's padding. */
private val HandleReach = 32.dp
private val HandleTarget = 48.dp

/**
 * What the table shows while a cell has the caret: a handle on the cell's column, on the top edge, and on its row, on
 * the start edge, each opening its menu, and a button on the bottom and on the far edge that adds a row or a column.
 */
@Composable
private fun BoxScope.TableHandles(
    tables: TableController,
    table: BlockKind.Table,
    cell: TableCell,
    row: Int,
    column: Int,
    grid: TableGrid,
    edges: IntArray,
    scroll: ScrollState,
) {
    val strings = SheafTheme.strings
    val density = LocalDensity.current
    val glide = MaterialTheme.motionScheme.fastSpatialSpec<Int>()
    if (row + 1 >= grid.rows.size || column + 1 >= edges.size) return
    val rowMiddle by animateIntAsState((grid.rows[row] + grid.rows[row + 1]) / 2, glide)
    val columnMiddle by animateIntAsState((edges[column] + edges[column + 1]) / 2, glide)
    val half = with(density) { (HandleTarget / 2).roundToPx() }
    val reach = with(density) { HandleReach.roundToPx() }
    val width = { minOf(edges.last(), scroll.viewportSize) }

    // The column's handle stays over the part of the column in view.
    Handle(strings.tableColumn, tables, table, cell, ofColumn = true) {
        IntOffset((columnMiddle - scroll.value).coerceIn(half, maxOf(half, width() - half)) - half, -reach)
    }
    Box(Modifier.offset { IntOffset((columnMiddle - scroll.value).coerceIn(0, width()), rowMiddle) }) { CellMenu(tables, table, cell) }
    Handle(strings.tableRow, tables, table, cell, ofColumn = false) { IntOffset(-reach, rowMiddle - half) }
    if (tables.canAddRow(table)) {
        AddButton(strings.addRow, { tables.addRow(cell.table, column) }, Alignment.TopCenter) {
            IntOffset(width() / 2 - half, grid.rows.last() + reach - 2 * half)
        }
    }
    // Only where the last column is in view, and not on a table of a line or two, where the note's drag handle is in
    // the way at the far edge; the column's menu adds one too.
    if (tables.canAddColumn(table) && !scroll.canScrollForward && grid.rows.last() > 4 * half) {
        AddButton(strings.addColumn, { tables.addColumn(cell.table, row) }, Alignment.CenterStart) {
            IntOffset(width() + reach - 2 * half, grid.rows.last() / 2 - half)
        }
    }
}

@Composable
private fun Handle(label: String, tables: TableController, table: BlockKind.Table, cell: TableCell, ofColumn: Boolean, at: () -> IntOffset) {
    val colors = MaterialTheme.colorScheme
    var open by remember(cell) { mutableStateOf(false) }
    val interactions = remember { MutableInteractionSource() }
    // A row's sits a little further out, clear of the text beside it.
    val out = HandleReach - HandleThickness / 2 - if (ofColumn) 0.dp else 3.dp
    Box(
        Modifier
            .offset { at() }
            .size(HandleTarget)
            .keepsTextFocus()
            .clickable(interactions, indication = null, role = Role.DropdownList) { open = !open }
            .semantics { contentDescription = label },
        contentAlignment = if (ofColumn) Alignment.TopCenter else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = if (ofColumn) 0.dp else out, y = if (ofColumn) out else 0.dp)
                .size(width = if (ofColumn) HandleLength else HandleThickness, height = if (ofColumn) HandleThickness else HandleLength)
                .clip(CircleShape)
                .background(colors.primary)
                .indication(interactions, ripple(color = colors.onPrimary)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (ofColumn) Icons.Rounded.MoreHoriz else Icons.Rounded.MoreVert,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
        TableMenu(tables, table, cell, ofColumn, expanded = open, offset = DpOffset(if (ofColumn) 0.dp else HandleReach, 0.dp), onDismiss = { open = false })
    }
}

private val HandleLength: Dp = 32.dp
private val HandleThickness: Dp = 14.dp

/** A small round plus on the table's far edge, its target reaching out from the table towards [alignment]'s far side. */
@Composable
private fun AddButton(label: String, onClick: () -> Unit, alignment: Alignment, at: () -> IntOffset) {
    val colors = MaterialTheme.colorScheme
    val inset = HandleTarget - HandleReach - AddButtonSize / 2
    val interactions = remember { MutableInteractionSource() }
    Box(
        Modifier
            .offset { at() }
            .size(HandleTarget)
            .keepsTextFocus()
            .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = alignment,
    ) {
        Box(
            Modifier
                .offset(x = if (alignment == Alignment.CenterStart) inset else 0.dp, y = if (alignment == Alignment.TopCenter) inset else 0.dp)
                .size(AddButtonSize)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh)
                .indication(interactions, ripple())
                .border(1.dp, colors.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

private val AddButtonSize: Dp = 24.dp

/**
 * On the table's lower edge, at its end corner: saves or shares the table alone. A small round button on a table that
 * is only read, with its word beside it ([named]) while a cell has the caret, so it is come across where tables are made.
 */
@Composable
private fun TableSaveButton(block: Block, named: Boolean) {
    val export = LocalBlockExport.current ?: return
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    var open by remember { mutableStateOf(false) }
    EditorBackHandler(enabled = open) { open = false }
    Labelled(strings.savePart) {
        Box(
            Modifier
                .heightIn(min = HandleTarget)
                .widthIn(min = HandleTarget)
                .keepsTextFocus()
                .clickable(interactions, indication = null, role = Role.DropdownList) { open = !open }
                .semantics { contentDescription = strings.savePart },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Row(
                Modifier
                    .height(SaveButtonHeight)
                    .clip(CircleShape)
                    .background(if (named) colors.secondaryContainer else colors.surfaceContainerHigh)
                    .border(1.dp, if (named) Color.Transparent else colors.outlineVariant, CircleShape)
                    .indication(interactions, ripple())
                    .padding(horizontal = 6.dp)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = if (named) colors.onSecondaryContainer else colors.onSurfaceVariant
                Icon(Icons.Rounded.SaveAlt, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
                AnimatedVisibility(named, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                    Text(strings.savePartShort, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.padding(start = 6.dp, end = 4.dp))
                }
            }
            SheafMenu(expanded = open, onDismissRequest = { open = false }, properties = PopupProperties(focusable = false)) {
                SaveEntries(block, export) { open = false }
            }
        }
    }
}

private val SaveButtonHeight: Dp = 28.dp

/** Fades the table into the [paper] at a side it runs on past, so a column cut there reads as more to scroll to. */
private fun Modifier.edgeFades(scroll: ScrollState, paper: Color): Modifier = drawWithContent {
    drawContent()
    val width = EdgeFade.toPx().coerceAtMost(size.width / 4)
    fun fade(atLeft: Boolean) {
        val edge = if (atLeft) 0f else size.width
        val inner = if (atLeft) width else size.width - width
        drawRect(
            Brush.horizontalGradient(0f to paper, 1f to paper.copy(alpha = 0f), startX = edge, endX = inner),
            topLeft = Offset(minOf(edge, inner), 0f),
            size = Size(width, size.height),
        )
    }
    val ltr = layoutDirection == LayoutDirection.Ltr
    if (scroll.canScrollBackward) fade(atLeft = ltr)
    if (scroll.canScrollForward) fade(atLeft = !ltr)
}

private val EdgeFade = 28.dp
