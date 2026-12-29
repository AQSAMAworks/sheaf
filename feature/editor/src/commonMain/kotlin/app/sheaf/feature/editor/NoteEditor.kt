// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import app.sheaf.core.model.PictureLayout
import app.sheaf.core.designsystem.SheafStrings
import androidx.compose.material.icons.rounded.SelectAll
import app.sheaf.core.model.GripSide
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.core.Animatable
import app.sheaf.core.designsystem.motion.LocalPageMoment
import app.sheaf.core.designsystem.motion.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.sheaf.core.data.NoteRepository
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.PaintTicksState
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.drop
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.paintBox
import app.sheaf.core.designsystem.paintTicks
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.rememberPaintTicks
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.designsystem.tick
import app.sheaf.core.designsystem.toggle
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.PictureSide
import app.sheaf.core.model.Caret
import app.sheaf.core.model.DrawingCanvas
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.Span
import app.sheaf.core.model.TextStyle as InlineStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import app.sheaf.core.designsystem.motion.elastic
import app.sheaf.core.designsystem.family

/** What the find bar has found, for the editor to mark and scroll to. */
class FindMarks(val matches: List<FindMatch>, val current: Int) {
    val currentMatch: FindMatch? get() = matches.getOrNull(current)

    companion object {
        val None = FindMarks(emptyList(), 0)
    }
}

/**
 * The title and the blocks of one note. Every change goes through [controller]; nothing here owns text.
 *
 * [header] sits under the title (the note's folder, tags and when it was edited). [find] marks matches and
 * brings the current one on screen. [attachmentPath] resolves a picture's hash to a file, and [arrivedFiles] goes up as
 * more of them come from another device. With [readOnly] (a note
 * in the trash) the text can be read, selected and copied but not changed, and to-dos can't be ticked. While
 * [inking] the page is written over by hand (see [NoteInk]) and nothing under the ink answers. A block named by [goTo]
 * is brought to the top, out of any toggle hiding it. [cover] is what floats over the page's top and foot.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteEditor(
    controller: EditorController,
    modifier: Modifier = Modifier,
    settings: AppSettings = AppSettings(),
    listState: LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    header: (@Composable () -> Unit)? = null,
    /** Above the title: the pictures on the note's cover. */
    opening: (@Composable () -> Unit)? = null,
    find: FindMarks = FindMarks.None,
    attachmentPath: suspend (String) -> String? = { null },
    arrivedFiles: Int = 0,
    onOpenImage: (Block) -> Unit = {},
    onCaption: (Block) -> Unit = {},
    /** Opens a picture to crop, turn and draw on it; null where that can't be done. */
    onEditImage: ((Block) -> Unit)? = null,
    /** Whether the small marks on pictures that open their options show now. */
    marked: () -> Boolean = { true },
    readOnly: Boolean = false,
    inking: Boolean = false,
    goTo: BlockId? = null,
    onWentTo: () -> Unit = {},
    cover: PageCover = remember { PageCover() },
    /** What stands after the note and the notes that link to it. */
    footer: (@Composable () -> Unit)? = null,
) = CompositionLocalProvider(LocalPageCover provides cover) {
    val strings = SheafTheme.strings
    val type = rememberEditorType(settings.textSize.scale, settings.font.family)
    // Never read here but through what follows, which changes only when the page itself does: a letter typed then draws
    // again the line it is in, and neither the page nor the lines around it.
    val content = controller.content.collectAsState()
    val blocks = remember(controller) { derivedStateOf(structuralEqualityPolicy()) { PageLines(content.value.blocks) } }.value.blocks
    val title by remember(controller) { derivedStateOf { content.value.title } }
    val focus by controller.focus.collectAsState()
    val cellFocus by controller.tables.focus.collectAsState()
    val caretCell by controller.tables.cell.collectAsState()
    val titleFocus by controller.titleFocus.collectAsState()
    val requesters = remember(controller) { HashMap<BlockId, FocusRequester>() }
    var collapsed by remember(controller) { mutableStateOf(emptySet<BlockId>()) }
    val shown = remember(blocks, collapsed) { visibleBlocks(blocks, collapsed) }
    val numbers = remember(blocks) { listNumbers(blocks) }
    val direction = LocalLayoutDirection.current
    // Which way the lines without words go. Only a change of a line's own direction asks for it again.
    val titleReads by remember(controller) { derivedStateOf { directionOf(content.value.title) } }
    val directions = remember(controller) { LineDirections() }
    val reads = remember(blocks, titleReads, direction) { NoteDirection(if (titleReads == null) "" else content.value.title, blocks, direction, directions) }
    val onlyEmptyBlock = blocks.singleOrNull()?.let { it.kind.hasText && it.text.isEmpty() } == true
    val headerItems = if (header != null) 2 else 1
    val marksByBlock = remember(find) { find.matches.groupBy { it.block } }
    // Pictures that follow each other share rows, so a row of the list is not always one block.
    val aspects = rememberAspects(blocks, attachmentPath, arrivedFiles)
    val pageWidth = remember { mutableFloatStateOf(0f) }
    val rowsKept = remember(controller) { RowsKept() }
    fun rowsOf(blocks: List<Block>) = rowsKept.of(blocks, pageWidth.floatValue, aspects)
    val paper = paperColor().takeIf { settings.paper != PaperStyle.Plain }
    val lines = paper.takeIf { settings.paper == PaperStyle.Lines }
    val noteLinks = LocalNoteLinks.current
    val linkedFrom = noteLinks?.backlinks?.collectAsState(emptyList())?.value.orEmpty()

    // Bring the block that should get the caret on screen; its row then takes focus.
    LaunchedEffect(focus, cellFocus) {
        val target = focus?.block ?: cellFocus?.cell?.table ?: return@LaunchedEffect
        val hiding = togglesHiding(blocks, target, collapsed)
        if (hiding.isNotEmpty()) collapsed = collapsed - hiding
        val index = rowsOf(visibleBlocks(blocks, collapsed - hiding)).indexOfFirst { target in it }
        if (index < 0) return@LaunchedEffect
        val item = index + headerItems
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == item }) listState.scrollToItem(item, scrollOffset = -cover.top)
    }

    val touch = remember(controller, listState, cover) { RangeTouch(controller, listState, cover) }
    // When the page gets shorter (the format panel or the keyboard opens), the line being written keeps clear of the
    // new edge. A block taller than half the page is left to its text field, which follows the caret itself.
    val clearance = with(LocalDensity.current) { CaretClearance.roundToPx() }
    LaunchedEffect(listState, controller, clearance) {
        var before = 0
        snapshotFlow { listState.layoutInfo.viewportSize.height }.collectLatest { height ->
            val shorter = height < before
            before = height
            val block = controller.selection.value?.block
            if (!shorter || block == null) return@collectLatest
            // The height can change while the page is being measured, when it can't be scrolled.
            withFrameNanos { }
            val info = listState.layoutInfo
            val row = info.visibleItemsInfo.firstOrNull { it.key == block.value }
            if (row == null) {
                // One beside a picture is in the picture's row, which may be far taller.
                val at = touch.placeOf(block)?.takeIf { touch.besides[block]?.first?.isAttached == true && it.height < height / 2 } ?: return@collectLatest
                val over = at.bottom + clearance - (height - cover.bottom)
                if (over > 0) listState.scrollBy(over)
                return@collectLatest
            }
            val under = row.offset + row.size + clearance - (info.viewportEndOffset - cover.bottom)
            if (under > 0 && row.size < height / 2) listState.scrollBy(under.toFloat())
        }
    }

    // A line moved from the toolbar or its menu stays in view, with the caret in it.
    val caretBlock = controller.selection.collectPart(controller) { it?.block }
    val caretIndex = remember(shown, aspects, pageWidth.floatValue, caretBlock) { caretBlock?.let { block -> rowsOf(shown).indexOfFirst { block in it } } ?: -1 }
    var placed by remember(controller) { mutableStateOf<Pair<BlockId?, Int>>(null to -1) }
    LaunchedEffect(caretBlock, caretIndex) {
        val moved = placed.first == caretBlock && placed.second != caretIndex
        placed = caretBlock to caretIndex
        if (!moved || caretIndex < 0) return@LaunchedEffect
        val info = listState.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == caretIndex + headerItems }
        val whole = row != null && row.offset >= info.viewportStartOffset + cover.top && row.offset + row.size <= info.viewportEndOffset - cover.bottom
        if (!whole) listState.animateScrollToItem(caretIndex + headerItems, scrollOffset = -info.viewportSize.height / 3)
    }

    // The find bar's current match: open the toggles hiding it and scroll to it.
    val current = find.currentMatch
    LaunchedEffect(current) {
        val match = current ?: return@LaunchedEffect
        val block = match.block
        if (block == null) {
            listState.animateScrollToItem(0)
            return@LaunchedEffect
        }
        val hiding = togglesHiding(blocks, block, collapsed)
        val open = collapsed - hiding
        if (hiding.isNotEmpty()) collapsed = open
        val index = rowsOf(visibleBlocks(blocks, open)).indexOfFirst { block in it }
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == index + headerItems }) {
            listState.animateScrollToItem(index + headerItems, scrollOffset = -cover.top)
        }
    }

    LaunchedEffect(goTo) {
        val block = goTo ?: return@LaunchedEffect
        val open = collapsed - togglesHiding(blocks, block, collapsed)
        collapsed = open
        val index = rowsOf(visibleBlocks(blocks, open)).indexOfFirst { block in it }
        if (index >= 0) listState.animateScrollToItem(index + headerItems, scrollOffset = -cover.top)
        onWentTo()
    }

    val gridColor = paper.takeIf { settings.paper == PaperStyle.Grid }
    val gridStep = with(LocalDensity.current) { type.body.lineHeight.toDp() }
    val drag = remember(controller) { BlockDrag() }
    // Where pictures begin across the page and how much room they have, in pixels, for one that is carried.
    val pictureLeft = remember { floatArrayOf(0f) }
    val pictureRoom = remember { floatArrayOf(0f) }
    val dp by rememberUpdatedState(LocalDensity.current.density)
    val haptics = LocalHapticFeedback.current
    // What is selected across lines, and the hand that selects it.
    touch.shown = shown
    touch.rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val range by controller.range.range.collectAsState()
    val across = range?.let { selected ->
        // Its ends count letters, so it goes by what the lines say now.
        val now = content.value.blocks
        remember(now, selected) { selected.over(now) }
    }
    LaunchedEffect(across == null) { if (across == null) controller.range.clear() }
    EditorBackHandler(enabled = across != null) { controller.range.clear() }
    RangeScrolling(touch, listState, headerItems)
    // While a block is dragged near the top or the bottom, the note scrolls to bring more of it into reach.
    // While a block is dragged: follow the pointer to the nearest gap, and near the top or bottom edge scroll the
    // note frame by frame until the pointer moves away. A still pointer mid-note costs no frames.
    LaunchedEffect(drag.id) {
        if (drag.id == null) return@LaunchedEffect
        fun retarget() {
            val target = dropTarget(listState, touch, drag, pictureLeft[0], pictureRoom[0], dp)
            if (target != drag.target) {
                // Where the line already is isn't a place it has moved to.
                if (target != null && drag.target != null) haptics.tick()
                drag.target = target
            }
        }
        snapshotFlow { drag.pointerX to drag.pointerY }.collectLatest { (_, y) ->
            retarget()
            while (true) {
                val speed = edgeSpeed(y, listState.layoutInfo.viewportSize.height.toFloat(), cover)
                if (speed == 0f) break
                withFrameNanos { }
                val moved = listState.scrollBy(speed)
                if (moved == 0f) break
                drag.scrolled += moved
                retarget()
            }
        }
    }
    val dropLine = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    // The side margins are laid out by each row rather than by the list, so a block's drag handle can sit in them.
    val sides = PaddingValues(start = contentPadding.calculateStartPadding(direction), end = contentPadding.calculateEndPadding(direction))
    // A phone keeps room at both ends of a line for the grip, whichever way the line reads. What fills its whole width needs
    // none of that, and has the grip, when there is one, over its edge.
    val even = minOf(sides.calculateStartPadding(direction), sides.calculateEndPadding(direction)).let { if (it <= GripMargin) minOf(it, PictureSideMargin) else it }
    val evenSides = PaddingValues(horizontal = even)
    val textUnit = with(density) { 1.dp.toPx() } * density.fontScale * settings.textSize.scale
    BoxWithConstraints(modifier.onGloballyPositioned { touch.root = it }.then(if (inking) Modifier else Modifier.selectsAcrossLines(touch, haptics))) {
    val textWidth = maxWidth - contentPadding.calculateLeftPadding(direction) - contentPadding.calculateRightPadding(direction)
    val rowWidth = (textWidth + sides.calculateStartPadding(direction) + sides.calculateEndPadding(direction) - even * 2).value
    if (pageWidth.floatValue != rowWidth) pageWidth.floatValue = rowWidth
    pictureLeft[0] = with(density) { evenSides.calculateLeftPadding(direction).toPx() }
    pictureRoom[0] = with(density) { rowWidth.dp.toPx() }
    val sizing = remember(controller) { PictureSizing(controller) }
    val sized = sizing.shown
    val rows = remember(shown, aspects, textWidth, sized) { rowsOf(sizing.over(shown)) }
    // Someone who goes back to writing is done with the picture.
    LaunchedEffect(caretBlock, inking, readOnly) { sizing.end() }
    val page = remember(rows, contentPadding, direction, density, constraints.maxWidth, textUnit) {
        with(density) {
            InkPage(
                left = contentPadding.calculateLeftPadding(direction).toPx(),
                right = constraints.maxWidth - contentPadding.calculateRightPadding(direction).toPx(),
                width = constraints.maxWidth.toFloat(),
                dp = textUnit,
                pictures = PageShape(rowWidth, aspects).places(rows, evenSides.calculateLeftPadding(direction).toPx(), 1.dp.toPx(), direction == LayoutDirection.Rtl),
            )
        }
    }
    touch.rows = rows
    val tops = remember(controller) { mutableStateMapOf<BlockId, Int>() }
    val shows by rememberUpdatedState(marked)
    val pictures = remember(controller, drag, touch, readOnly, attachmentPath, arrivedFiles, onOpenImage, onCaption, onEditImage, sizing, tops) {
        PictureTools(controller, drag, sizing, { touch.root }, readOnly, attachmentPath, arrivedFiles, onOpenImage, onCaption, onEditImage, { shows() }, tops)
    }
    // Room to go on writing by hand under the last line, and all of what already hangs below it.
    val overhang = shown.lastOrNull()?.let { with(density) { page.inkBottom(it).toDp() } } ?: 0.dp
    val inkRoom = maxOf(if (overhang > 0.dp) overhang + 48.dp else 0.dp, if (inking) overhang + maxHeight * .7f else 0.dp)
    // Lined paper goes on to the foot of the page, unless something follows the note.
    val pageHeight = if (linkedFrom.isEmpty()) maxHeight else 0.dp
    val paint = if (Experiment.PaintTicks in settings.experiments && !readOnly && !inking) rememberPaintTicks<BlockId>() else null
    // The page brings the caret clear of what covers it; what scrolls inside a block (a wide table) has its own edges.
    val whole = LocalBringIntoViewSpec.current
    val clear = remember(whole, cover) { CoveredView(whole, cover) }
    val toggle = remember(controller) { { id: BlockId -> collapsed = if (id in collapsed) collapsed - id else collapsed + id } }
    val carets = remember(controller) { CaretPlaces(controller) }
    LaunchedEffect(carets) { carets.follow() }
    val linePage = remember(content, controller, settings, type, paint, lines, pictures, listState, touch, sides, evenSides, direction, density, whole, readOnly, carets) {
        LinePage(content, controller, settings, type, paint, lines, pictures, listState, touch, sides, evenSides, direction, density, whole, readOnly, requesters, toggle, carets)
    }
    // Everything about a line that isn't in it. A line whose look is as it was isn't drawn again, whatever became of the others.
    fun look(line: Block, row: PageRow, inset: Int): LineLook {
        val own = if (inset == 0) row.blocks else listOf(line)
        return LineLook(
            number = numbers[line.id] ?: 1,
            aspect = (line.kind as? BlockKind.Image)?.let { aspects[it.attachment] },
            folded = line.id in collapsed,
            marks = marksByBlock[line.id].orEmpty(),
            match = current?.takeIf { it.block == line.id },
            reads = if (line.kind.hasText) reads.of(line.id) else direction,
            placeholder = if (onlyEmptyBlock && !readOnly) strings.startWriting else if (inset > 0 && !readOnly && row.beside.size == 1) strings.writeHere else null,
            part = across?.parts?.get(line.id),
            ends = across?.let { (it.first.block == line.id) to (it.last.block == line.id) },
            ranged = range != null,
            selected = !line.kind.hasText && own.any { b -> across?.parts?.get(b.id)?.let { it.start < it.end } == true },
            among = (across?.blocks?.size ?: 0) > 1,
            group = across?.blocks?.takeIf { it.size > 1 && own.any { b -> across.parts.containsKey(b.id) } },
        )
    }
    // The selection's bar floats over the note from within its page, so it looks through to a recording of its own.
    val bared = rememberGlassScene()
    val recorded = glassChosen && across != null
    Box(if (recorded) Modifier.fillMaxSize().glassScene(bared).background(SheafTheme.extras.paper) else Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides clear) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .elastic()
            .paintTicks(paint, isDone = { id -> (controller.block(id)?.kind as? BlockKind.Todo)?.checked == true }) { ids, done ->
                controller.setChecked(ids, done, settings.checkedToBottom)
            }
            .then(if (gridColor != null) Modifier.paperGrid(listState, gridColor, gridStep, cover) else Modifier)
            .drawWithContent {
                drawContent()
                val target = drag.target ?: return@drawWithContent
                if (drag.id == null) return@drawWithContent
                // The drop line, where the block will land, starting at the depth it will take.
                val x = with(density) { (contentPadding.calculateLeftPadding(layoutDirection) + (target.depth * 36).dp).toPx() }
                val end = size.width - with(density) { contentPadding.calculateRightPadding(layoutDirection).toPx() }
                val stroke = with(density) { 3.dp.toPx() }
                if (target.side != null) {
                    // Between two lines, on the side of the page the picture will stand on.
                    drawRoundRect(dropLine, Offset(target.left, target.y - stroke / 2), Size(target.width, stroke), CornerRadius(stroke / 2))
                    return@drawWithContent
                }
                if (target.x != null) {
                    // Beside a picture, where the one being carried will stand.
                    drawRoundRect(dropLine, Offset(target.x - stroke / 2, target.y), Size(stroke, target.height), CornerRadius(stroke / 2))
                    return@drawWithContent
                }
                val rtl = layoutDirection == LayoutDirection.Rtl
                val (from, to) = if (rtl) (size.width - end) to (size.width - x) else x to end
                drawRoundRect(
                    dropLine,
                    topLeft = Offset(from, target.y - stroke / 2),
                    size = Size(to - from, stroke),
                    cornerRadius = CornerRadius(stroke / 2),
                )
                drawCircle(dropLine, radius = stroke * 1.6f, center = Offset(if (rtl) to else from, target.y))
            },
        contentPadding = remember(contentPadding, cover, density) { CoveredPadding(contentPadding, cover, density) },
    ) {
        item(key = "title", contentType = "title") {
            Column(Modifier.below(cover)) {
                if (opening != null) Box(Modifier.padding(evenSides)) { opening() }
                Box(Modifier.padding(sides)) {
                    TitleField(
                        title = title,
                        controller = controller,
                        style = type.title,
                        reads = reads.most,
                        marks = marksByBlock[null].orEmpty(),
                        current = current?.takeIf { it.block == null },
                        focusNow = titleFocus,
                        readOnly = readOnly,
                        onNext = { blocks.firstOrNull { it.kind.hasText }?.let { controller.requestFocus(it.id) } },
                    )
                }
            }
        }
        if (header != null) item(key = "header", contentType = "header") { Box(Modifier.padding(sides)) { header() } }
        itemsIndexed(rows, key = { _, row -> row.head.id.value }, contentType = { _, row -> if (row.isMosaic) PageRow::class else row.head.kind::class }) { at, row ->
            val line = row.head
            val snug = if (row.blocks.all { it.kind.isNamed }) {
                val under = rows.getOrNull(at - 1)?.head?.kind?.hasText == true
                val over = rows.getOrNull(at + 1)?.head?.kind?.hasText == true
                remember(under, over) { Modifier.snug(under, over) }
            } else {
                Modifier
            }
            val motion = MaterialTheme.motionScheme
            NoteLine(
                row,
                line,
                look(line, row, inset = 0),
                if (row.beside.isEmpty()) emptyList() else row.beside.map { look(it, row, inset = row.head.depth + 1) },
                linePage,
                inset = 0,
                if (line.kind.isNamed) evenSides else sides,
                settings.gripSide,
                // New blocks fade in and moved ones glide to their place, on the theme's expressive springs.
                Modifier
                    // The handles of the table with the caret reach over the blocks around it.
                    .zIndex(if (caretCell?.table == line.id || across?.first?.block?.let { it in row } == true || across?.last?.block?.let { it in row } == true) 1f else 0f)
                    .animateItem(fadeInSpec = motion.defaultEffectsSpec(), placementSpec = motion.defaultSpatialSpec(), fadeOutSpec = motion.defaultEffectsSpec()),
                snug,
            )
        }
        item(key = "end", contentType = "end") {
            // Tapping the empty space under the note continues it.
            val ruled = lines
            Box(
                Modifier
                    .padding(sides)
                    .fillMaxWidth()
                    .height(maxOf(if (linkedFrom.isEmpty() && footer == null) 200.dp else 72.dp, inkRoom))
                    .then(if (ruled != null) Modifier.ruled(ruled, gridStep, past = pageHeight) else Modifier)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = !readOnly) {
                        controller.focusEnd()
                    },
            )
        }
        if (noteLinks != null) linkedFrom(linkedFrom, strings, sides, onOpen = noteLinks.open)
        if (footer != null) item(key = "footer", contentType = "footer") { Box(Modifier.padding(sides).fillMaxWidth()) { footer() } }
    }
    }
    NoteInk(controller, rows, listState, headerItems, page, pictures::places, touch::besideAt, drawing = inking && !readOnly, Modifier.matchParentSize())
    }
    CompositionLocalProvider(LocalGlassScene provides bared.takeIf { recorded }) { RangeBar(controller, touch, listState, readOnly) }
    // What is being dragged, lifted beside the pointer: the block's first words, or what it is.
    val dragged = drag.id?.let { id -> content.value.blocks.firstOrNull { it.id == id } }
    val carried = (dragged?.kind as? BlockKind.Image)?.takeIf { drag.pointerX >= 0f }
    val together = drag.group.takeIf { it.size > 1 }?.let { ids -> content.value.blocks.filter { it.id in ids } }
    if (dragged != null && together != null) {
        CarriedLines(together, drag, pictures, Modifier.padding(start = contentPadding.calculateStartPadding(LocalLayoutDirection.current)))
    } else if (carried != null) {
        CarriedPicture(carried, pictures)
    } else if (dragged != null) {
        val label = carriedWords(dragged, strings)
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
            shadowElevation = 6.dp,
            modifier = Modifier
                .padding(start = contentPadding.calculateStartPadding(LocalLayoutDirection.current))
                .widthIn(max = 320.dp)
                // Above the pointer, so neither a finger nor the chip hides the drop line.
                .graphicsLayer { translationY = drag.pointerY - 64.dp.toPx() },
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DragIndicator, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
    }
}

/** What the lines of a note are drawn with, the same for all of them. */
@Stable
private class LinePage(
    val content: State<NoteRepository.NoteContent>,
    val controller: EditorController,
    val settings: AppSettings,
    val type: EditorType,
    val paint: PaintTicksState<BlockId>?,
    /** The colour of the rules under the text, on lined paper. */
    val rules: Color?,
    val pictures: PictureTools,
    val list: LazyListState,
    val touch: RangeTouch,
    val sides: PaddingValues,
    val evenSides: PaddingValues,
    val direction: LayoutDirection,
    val density: Density,
    val bringIntoView: BringIntoViewSpec,
    val readOnly: Boolean,
    val requesters: HashMap<BlockId, FocusRequester>,
    val onToggle: (BlockId) -> Unit,
    val carets: CaretPlaces,
)

/** What the caret has to do with a line: where it is to go in it, whether it is there, and whether a menu is open at it. */
private data class LineCaret(val to: Caret?, val here: Boolean, val asks: Boolean)

/**
 * The [LineCaret] of each line that was drawn, each a state of its own: the caret going from one line to another draws again
 * those two, and the lines between don't even ask.
 */
private class CaretPlaces(private val controller: EditorController) {
    private val lines = HashMap<BlockId, MutableState<LineCaret>>()
    private var to = controller.focus.value
    private var here = controller.selection.value?.block
    private var slash = controller.slash.value?.block
    private var sum = controller.sum.value?.block

    fun of(line: BlockId): LineCaret = lines.getOrPut(line) { mutableStateOf(look(line)) }.value

    private fun look(line: BlockId) = LineCaret(to?.takeIf { it.block == line }, here == line, slash == line || sum == line)

    suspend fun follow() = coroutineScope {
        launch { controller.focus.collect { now -> moved(to?.block, now?.block) { to = now } } }
        launch { controller.selection.collect { now -> moved(here, now?.block) { here = now?.block } } }
        launch { controller.slash.collect { now -> moved(slash, now?.block) { slash = now?.block } } }
        launch { controller.sum.collect { now -> moved(sum, now?.block) { sum = now?.block } } }
    }

    private inline fun moved(from: BlockId?, into: BlockId?, change: () -> Unit) {
        change()
        if (from != null) lines[from]?.value = look(from)
        if (into != null && into != from) lines[into]?.value = look(into)
    }
}

/** What one line has of the page and isn't in its block. Compared by its contents: the line is drawn again only when one of these changes. */
@Immutable
private data class LineLook(
    val number: Int,
    /** How wide a picture is for its height. */
    val aspect: Float?,
    val folded: Boolean,
    val marks: List<FindMatch>,
    val match: FindMatch?,
    /** The way it reads while it has no words. */
    val reads: LayoutDirection,
    val placeholder: String?,
    val part: RangePart?,
    /** Whether a selection across lines begins, and whether it ends in it. */
    val ends: Pair<Boolean, Boolean>?,
    val ranged: Boolean,
    val selected: Boolean,
    val among: Boolean,
    val group: List<Block>?,
)

/**
 * One line of the note with its grip, and with it the lines that stand beside a picture, which are in its row ([beside] is
 * their look). Those have an [inset]: how much of their depth the row takes. Everything it is given can be compared, so that a
 * line added, moved or ticked draws again that line and not the page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteLine(
    row: PageRow,
    line: Block,
    look: LineLook,
    beside: List<LineLook>,
    page: LinePage,
    inset: Int,
    around: PaddingValues,
    side: GripSide,
    modifier: Modifier,
    within: Modifier,
) {
    val own = row.takeIf { inset == 0 }
    val caret = page.carets.of(line.id)
    DraggableBlock(
        block = if (inset == 0) line else line.copy(depth = line.depth - inset),
        reads = look.reads,
        caretHere = caret.here,
        drag = page.pictures.drag,
        listState = page.list,
        pictures = page.pictures,
        readOnly = page.readOnly,
        sides = around,
        selected = look.selected,
        gripped = own == null || !row.isMosaic && row.beside.isEmpty(),
        among = look.among,
        group = look.group,
        ends = look.ends,
        gripSide = side,
        touch = page.touch,
        onSelectAll = { page.touch.selectAll(RangeInput.Touch) },
        modifier = modifier,
    ) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides page.bringIntoView) {
            val now = page.pictures.sizing.over(page.content.now(line))
            val block = if (inset == 0) now else now.copy(depth = now.depth - inset)
            val even = page.evenSides.calculateStartPadding(page.direction)
            when {
                own != null && row.isMosaic -> PictureGroup(row.saying { page.content.now(it) }, page.pictures, even, within.padding(start = (line.depth * 36).dp))
                block.kind is BlockKind.Image -> PictureRow(
                    if (own != null) row.copy(blocks = listOf(block)) else PageRow(listOf(block)),
                    look.aspect,
                    page.pictures,
                    within.padding(start = (block.depth * 36).dp),
                    beside = if (row.beside.isEmpty() || own == null) null else { place ->
                        // The lines go out into the page's own margin, where their grips are.
                        val (toLeft, toRight) = (place != LinesPlace.Right) to (place != LinesPlace.Left)
                        Column(Modifier.reachesOut(if (toLeft) even else 0.dp, if (toRight) even else 0.dp)) {
                            val rim = PaddingValues.Absolute(
                                left = if (toLeft) page.sides.calculateLeftPadding(page.direction) else 0.dp,
                                right = if (toRight) page.sides.calculateRightPadding(page.direction) else 0.dp,
                            )
                            val (left, right) = with(page.density) { rim.calculateLeftPadding(page.direction).toPx() to rim.calculateRightPadding(page.direction).toPx() }
                            val grips = when (place) {
                                LinesPlace.Left -> GripSide.Left
                                LinesPlace.Right -> GripSide.Right
                                LinesPlace.Under -> page.settings.gripSide
                            }
                            row.beside.forEachIndexed { i, nested ->
                                key(nested.id) {
                                    SideEffect { if (place == LinesPlace.Under) page.touch.underneath += nested.id else page.touch.underneath -= nested.id }
                                    val at = Modifier.onPlaced { page.touch.besides[nested.id] = Triple(it, left, right) }
                                    NoteLine(row, nested, beside[i], emptyList(), page, row.head.depth + 1, rim, grips, at, Modifier)
                                }
                            }
                        }
                    },
                )
                else -> BlockRow(
                    block = block,
                    reads = look.reads,
                    number = look.number,
                    controller = page.controller,
                    settings = page.settings,
                    paint = page.paint,
                    type = page.type,
                    caret = caret.to,
                    requester = page.requesters.getOrPut(block.id) { FocusRequester() },
                    placeholder = look.placeholder,
                    marks = look.marks,
                    current = look.match,
                    lines = page.rules,
                    collapsed = look.folded,
                    onToggle = { page.onToggle(block.id) },
                    pictures = page.pictures,
                    readOnly = page.readOnly,
                    touch = page.touch,
                    part = look.part,
                    ends = look.ends,
                    ranged = look.ranged,
                    asks = caret.asks,
                    modifier = within,
                )
            }
        }
    }
}

/** What stands for [block] while it is carried. */
private fun carriedWords(block: Block, strings: SheafStrings): String = when (block.kind) {
    is BlockKind.Image -> block.text.ifBlank { strings.picture }
    is BlockKind.Drawing -> strings.drawing
    is BlockKind.Table -> strings.table
    is BlockKind.Place -> block.text.ifBlank { strings.place }
    is BlockKind.Audio -> block.text.ifBlank { strings.recording }
    BlockKind.Divider -> strings.divider
    else -> block.text.lineSequence().firstOrNull().orEmpty().take(60).ifBlank { strings.dragToMove }
}

/** Several lines and pictures being moved together, gathered in a small sheet beside the pointer. */
@Composable
private fun CarriedLines(blocks: List<Block>, drag: BlockDrag, pictures: PictureTools, modifier: Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val written = blocks.filter { !it.kind.hasText || it.text.isNotBlank() }.ifEmpty { blocks }
    Box(modifier.widthIn(max = 280.dp).graphicsLayer { translationY = drag.pointerY - size.height - 24.dp.toPx() }) {
        // The sheets under the one on top.
        Surface(shape = MaterialTheme.shapes.medium, color = colors.secondaryContainer, shadowElevation = 3.dp, modifier = Modifier.matchParentSize().graphicsLayer { rotationZ = 2.5f }) { }
        Surface(shape = MaterialTheme.shapes.medium, color = colors.secondaryContainer, shadowElevation = 6.dp) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (block in written.take(CARRIED_LINES)) {
                    val picture = block.kind as? BlockKind.Image
                    if (picture != null) {
                        SmallPicture(picture, pictures, Modifier.height(44.dp).clip(MaterialTheme.shapes.small))
                    } else {
                        Text(carriedWords(block, strings), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (written.size > CARRIED_LINES) Text(strings.andMoreLines(written.size - CARRIED_LINES), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** How many of the lines carried together say what they are. */
private const val CARRIED_LINES = 3

/**
 * The [blocks] of a note, equal to those before as long as the page has the same lines in the same places: what a line
 * says is left out, but for whether it says anything and which way it reads. The text in [blocks] may so be an older
 * one: a row asks [now] for its own.
 */
private class PageLines(val blocks: List<Block>) {
    override fun equals(other: Any?): Boolean =
        other is PageLines && blocks.size == other.blocks.size && blocks.indices.all { samePlace(blocks[it], other.blocks[it]) }

    override fun hashCode(): Int = blocks.size

    private fun samePlace(a: Block, b: Block): Boolean = a === b ||
        a.id == b.id && a.parent == b.parent && a.depth == b.depth && a.kind == b.kind && a.ink == b.ink &&
        a.text.let { was -> b.text.let { now -> was.isEmpty() == now.isEmpty() && was.isBlank() == now.isBlank() && directionOf(was) == directionOf(now) } }
}

/** The rows of a page as they were last worked out: the caret, the focus and the list ask for the same ones. */
private class RowsKept {
    private var blocks: List<Block>? = null
    private var width = 0f
    private var aspects: Map<String, Float> = emptyMap()
    private var rows: List<PageRow> = emptyList()

    fun of(blocks: List<Block>, width: Float, aspects: Map<String, Float>): List<PageRow> {
        if (blocks !== this.blocks || width != this.width || aspects != this.aspects) {
            rows = PageShape(width, aspects).rows(blocks)
            this.blocks = blocks
            this.width = width
            this.aspects = aspects
        }
        return rows
    }
}

/** The block [line] stands for, as it is now: what calls this is drawn again when that block changes, and only then. */
@Composable
private fun State<NoteRepository.NoteContent>.now(line: Block): Block = remember(this, line.id) {
    var at = 0
    // A line that has just gone keeps its last words for the frame that takes it away.
    var last = line
    derivedStateOf {
        val blocks = value.blocks
        if (blocks.getOrNull(at)?.id != line.id) at = blocks.indexOfFirst { it.id == line.id }
        blocks.getOrNull(at)?.also { last = it } ?: last
    }
}.value

/** How close to the top or the bottom, as a share of the note's height, a dragged block starts it scrolling. */
private const val DragScrollEdge = .12f

/** The most the note scrolls in one frame while a block is dragged to its edge, in pixels. */
private const val DragScrollStep = 28f

/** The least share of [DragScrollStep] a frame scrolls by. */
private const val DragScrollSlowest = 0.2f

/** How far the note scrolls in a frame while something is dragged at [y] in a page [height] tall: nothing until it nears an edge of what [cover] leaves. */
internal fun edgeSpeed(y: Float, height: Float, cover: PageCover): Float {
    val top = cover.top.toFloat()
    val foot = height - cover.bottom
    val edge = (foot - top) * DragScrollEdge
    // Never so slow at the zone's rim that the note only seems stuck.
    val speed = when {
        y < top + edge -> -((top + edge - y) / edge).coerceAtLeast(DragScrollSlowest)
        y > foot - edge -> ((y - (foot - edge)) / edge).coerceAtLeast(DragScrollSlowest)
        else -> 0f
    }
    return speed.coerceIn(-1f, 1f) * DragScrollStep
}

/**
 * A block being dragged by its handle: which one, where the pointer is (in the note's viewport, from its top) and
 * where it would land. [scrolled] counts what the drag's own scrolling moved the note, so the pointer's place stays
 * right while the block under it scrolls.
 */
internal class BlockDrag {
    var id by mutableStateOf<BlockId?>(null)
    var pointerY by mutableFloatStateOf(0f)

    /** Where the pointer is across the note, while what it carries can go beside something: a picture. Below 0 otherwise. */
    var pointerX by mutableFloatStateOf(-1f)
    var target by mutableStateOf<DropTarget?>(null)
    var scrolled = 0f

    /** All that goes together, when what is dragged is one of several that are selected. */
    var group by mutableStateOf(emptyList<BlockId>())

    /** Where the dragged row was in the viewport when the drag began. */
    var startOffset = 0f
    var startScrolled = 0f

    /** Where each picture on screen is. */
    val cells = HashMap<BlockId, LayoutCoordinates>()

    fun reset() {
        id = null
        target = null
        pointerX = -1f
        group = emptyList()
    }

    /** Lets go: what was carried goes where the line shows. */
    fun drop(controller: EditorController, haptics: HapticFeedback) {
        val at = target
        val carried = id
        val all = group
        reset()
        if (carried == null || at == null) return
        if (all.size > 1) {
            // Let go within itself it stays as it is.
            if (at.before !in all && controller.moveBlocks(all, at.before)) haptics.drop()
            return
        }
        val picture = controller.block(carried)?.kind as? BlockKind.Image
        // Put beside others it is one of their row again, with nothing of its own; elsewhere it takes the side it is let go on.
        val kind = when {
            at.x != null && at.under == null -> picture?.copy(width = 0, side = PictureSide.Center, layout = at.layout ?: picture.layout)
            at.side != null -> picture?.putOn(at.side, at.part, lines = controller.content.value.blocks.any { it.parent == carried })
            else -> picture
        }
        if (controller.moveBlockBefore(carried, at.before, kind, at.under)) haptics.drop()
    }
}

/**
 * Where a dragged block lands: just before [before] (at the end of the note when null), drawn at [y] and [depth]. With an
 * [x] it lands beside a picture, and the line stands there, [height] tall.
 */
internal data class DropTarget(
    val before: BlockId?,
    val y: Float,
    val depth: Int,
    val x: Float? = null,
    val height: Float = 0f,
    /** For a picture narrower than the page: where across it it will stand, how wide it is there and where that begins. */
    val side: PictureSide? = null,
    val width: Float = 0f,
    val left: Float = 0f,
    /** The same width in hundredths of the page. */
    val part: Int = 0,
    /** The picture it lands next to the words of, last of them unless [before] is one: a line put beside a picture. */
    val under: BlockId? = null,
    /** How the pictures lie that it joins. */
    val layout: PictureLayout? = null,
)

/** The side of the picture under the pointer that is nearest to it, for a picture being carried. */
private fun besidePicture(touch: RangeTouch, drag: BlockDrag): DropTarget? {
    if (drag.pointerX < 0f) return null
    val page = touch.root?.takeIf { it.isAttached } ?: return null
    for (row in touch.rows) {
        // Over itself it is only being put on another side of the page.
        if (row.head.kind !is BlockKind.Image || row.beside.isNotEmpty() || !row.isMosaic && row.head.id == drag.id) continue
        val places = row.blocks.mapNotNull { b -> drag.cells[b.id]?.takeIf { it.isAttached }?.let { b to page.localBoundingBoxOf(it, clipBounds = false) } }
        val bounds = places.firstOrNull()?.second ?: continue
        // Near its top or foot the picture goes over or under the row instead.
        val rim = bounds.height * .12f
        if (drag.pointerY !in bounds.top + rim..bounds.bottom - rim) continue
        val (block, at) = places.minBy { (_, r) -> if (drag.pointerX in r.left..r.right) 0f else minOf(abs(drag.pointerX - r.left), abs(drag.pointerX - r.right)) }
        val gap = places.zipWithNext { (_, a), (_, b) -> maxOf(b.left - a.right, a.left - b.right) / 2 }.firstOrNull() ?: 0f
        val rtl = places.size > 1 && places.first().second.left > places.last().second.left || touch.rightToLeft
        val first = (drag.pointerX < at.center.x) != rtl
        val before = if (first) block.id else touch.shown.getOrNull(touch.shown.indexOfFirst { it.id == block.id } + 1)?.id
        return DropTarget(before, at.top, block.depth, x = if (drag.pointerX < at.center.x) at.left - gap else at.right + gap, height = at.height, layout = (row.head.kind as BlockKind.Image).layout)
    }
    return null
}

/**
 * Where what is carried would land: beside a picture, or in the nearest gap, on the side of the page it is held over. Pictures
 * begin [left] pixels into the page and have [room], with [dp] pixels to one dp.
 */
private fun dropTarget(state: LazyListState, touch: RangeTouch, drag: BlockDrag, left: Float, room: Float, dp: Float): DropTarget? {
    besidePicture(touch, drag)?.let { return it }
    amongWords(state, touch, drag, room, dp)?.let { return it }
    val gap = gapTarget(state, touch, drag) ?: return null
    if (drag.pointerX < 0f) return gap
    val row = touch.rows.firstOrNull { it.head.id == drag.id && !it.isMosaic } ?: return gap
    val picture = (row.head.kind as? BlockKind.Image)?.takeIf { it.isPlaced } ?: return gap
    val indent = gap.depth * 36 * dp
    val wide = room - indent
    val width = row.pictureSize(picture, KnownAspects[picture.attachment], wide / dp).first * dp
    if (width > wide * .94f) return gap
    // It stands where it is held, its middle under the finger; one that keeps to the sides at the nearer one.
    val from = left + if (touch.rightToLeft) 0f else indent
    val at = (drag.pointerX - from - width / 2) / (wide - width) * 100
    val side = if (row.keepsToSides) nearerSide(at) else pictureSide(at)
    return gap.copy(side = side, width = width, left = from + (wide - width) * side.share, part = (width / wide * 100).roundToInt())
}

/** A line's place next to a picture: between the words there, or the first of them where the line is held over the picture's middle. */
private fun amongWords(state: LazyListState, touch: RangeTouch, drag: BlockDrag, room: Float, dp: Float): DropTarget? {
    val line = touch.shown.firstOrNull { it.id == drag.id } ?: return null
    if (!line.kind.hasText || drag.group.isNotEmpty()) return null
    val item = state.layoutInfo.visibleItemsInfo.firstOrNull { drag.pointerY >= it.offset && drag.pointerY < it.offset + it.size } ?: return null
    val row = touch.rows.firstOrNull { it.head.id.value == item.key } ?: return null
    if (row.isMosaic || row.head.kind !is BlockKind.Image) return null
    val page = touch.root?.takeIf { it.isAttached } ?: return null
    val picture = drag.cells[row.head.id]?.takeIf { it.isAttached }?.let { page.localBoundingBoxOf(it, clipBounds = false) } ?: return null
    // Near its top and its foot the line goes over or under the picture.
    val rim = minOf(picture.height * .2f, 72f)
    if (drag.pointerY < picture.top + rim || drag.pointerY > picture.bottom - rim && row.beside.isEmpty()) return null
    // As the row will be with the line in it.
    val with = if (row.beside.isEmpty()) row.copy(beside = listOf(line)) else row
    val kind = row.head.kind as BlockKind.Image
    val wide = room / dp - row.head.depth * 36
    val x = when (with.linesPlace(kind, wide, with.pictureSize(kind, KnownAspects[kind.attachment], wide).first, touch.rightToLeft)) {
        LinesPlace.Left -> picture.left
        LinesPlace.Right -> picture.right
        LinesPlace.Under -> null
    }
    for (nested in row.beside) {
        if (nested.depth != row.head.depth + 1 || nested.id == drag.id) continue
        val at = touch.placeOf(nested.id) ?: continue
        if (drag.pointerY < at.center.y) return DropTarget(nested.id, at.top, row.head.depth, x = x, height = at.height)
    }
    // Under the picture the line shows where it will be: under the last of those there.
    if (x == null) return DropTarget(null, row.beside.lastOrNull { it.id != drag.id }?.let { touch.placeOf(it.id) }?.bottom ?: picture.bottom, row.head.depth, under = row.head.id)
    return DropTarget(null, picture.top, row.head.depth, x = x, height = picture.height, under = row.head.id)
}

/** The gap nearest the pointer, among the blocks on screen. */
private fun gapTarget(state: LazyListState, touch: RangeTouch, drag: BlockDrag): DropTarget? {
    val items = state.layoutInfo.visibleItemsInfo
    val shown = touch.rows.map { it.head }
    val byId = shown.associateBy { it.id.value }
    var lastBottom = 0f
    var lastIndex = -1
    for (item in items) {
        val block = byId[item.key as? String ?: continue] ?: continue
        if (drag.pointerY < item.offset + item.size / 2f) return DropTarget(block.id, item.offset.toFloat(), block.depth)
        lastBottom = (item.offset + item.size).toFloat()
        lastIndex = shown.indexOf(block)
    }
    if (lastIndex < 0) return null
    val next = shown.getOrNull(lastIndex + 1)
    return if (next == null) DropTarget(null, lastBottom, 0) else DropTarget(next.id, lastBottom, next.depth)
}

/**
 * What fills the note's width, close to the words around it. A line of text keeps room under it for its handle, so [under]
 * one there is nothing more to leave, and [over] one a little is added: the words then stand as far from it on both sides.
 */
private fun Modifier.snug(under: Boolean, over: Boolean) = layout { measurable, constraints ->
    val placed = measurable.measure(constraints)
    val less = if (under) UnderLine.dp.roundToPx() else 0
    layout(placed.width, placed.height - less + if (over) 4.dp.roundToPx() else 0) { placed.place(0, -less) }
}

/**
 * A block row with its handle: a grip in the row's margin, shown while the pointer is over the row, while the caret
 * is in it, or while it is dragged. On a phone it is a pill wide enough for a thumb, at the edge where Android's Back
 * begins: a finger that goes sideways first is going Back and feels nothing here. Tap it for what can be done with the
 * block; drag it up or down to move the block (with what is nested in it) elsewhere in the note; by touch, a long press
 * on the grip's place works even when it isn't shown. Screen readers get Move up and Move down instead, and a keyboard
 * Alt+Shift+Up and Down.
 */
@Composable
private fun DraggableBlock(
    block: Block,
    /** The way the line reads while it has no words. */
    reads: LayoutDirection,
    caretHere: Boolean,
    drag: BlockDrag,
    listState: LazyListState,
    pictures: PictureTools,
    readOnly: Boolean,
    sides: PaddingValues,
    selected: Boolean,
    /** Whether the row has a grip: pictures side by side are each carried by themselves. */
    gripped: Boolean,
    /** Whether several lines are selected together. */
    among: Boolean,
    /** Those lines, when this is one of them: they are moved together. */
    group: List<Block>?,
    /** Whether the selection begins and whether it ends here. */
    ends: Pair<Boolean, Boolean>?,
    gripSide: GripSide,
    touch: RangeTouch,
    onSelectAll: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val controller = pictures.controller
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val direction = LocalLayoutDirection.current
    val top = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val start = sides.calculateStartPadding(direction)
    val end = sides.calculateEndPadding(direction)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val dragging = drag.id == block.id
    // A block inside the one being dragged goes with it.
    val carried = drag.id != null && !dragging && (block.id in drag.group || block.parent != null && isNestedIn(controller, block.id, drag.id!!))
    // With several lines selected, the grips at the ends of the selection move them all.
    val visible = !readOnly && (dragging || if (among) ends != null && (ends.first || ends.second) else hovered || caretHere)
    // The grip is there from when it is first wanted until it has faded away: few lines ever have one on screen.
    val fading = remember { mutableStateOf(false) }
    val pinnable = LocalPinnableContainer.current
    Box(
        modifier
            .fillMaxWidth()
            .onPlaced { top[0] = it }
            .hoverable(hover)
            .graphicsLayer { alpha = if (dragging || carried) .4f else 1f }
            .semantics {
                val all = CustomAccessibilityAction(strings.selectAll) {
                    onSelectAll()
                    true
                }
                customActions = if (readOnly) {
                    listOf(all)
                } else {
                    listOf(
                        CustomAccessibilityAction(strings.moveUp) { controller.moveUp(block.id) },
                        CustomAccessibilityAction(strings.moveDown) { controller.moveDown(block.id) },
                        all,
                    )
                }
            },
    ) {
        val selection = LocalTextSelectionColors.current
        Box(Modifier.padding(sides).selectedWhole(selected, selection.backgroundColor)) { content() }
        // What has no words has its handles in the middle of its edges, where they are looked for.
        if (!block.kind.hasText && ends != null && touch.input == RangeInput.Touch) Box(Modifier.matchParentSize().wholeHandles(ends.first, ends.second, selection.handleColor))
        if (!readOnly && gripped) {
            // A wide margin (a large screen) takes the grip before the block, at its depth, where a pointer looks for
            // it. A phone's narrow margin holds it after the block instead, clear of checkboxes and bullets.
            val leading = start >= HandleWidth + 16.dp
            // It stands where the line ends, whichever way it reads, unless a side was chosen. The touch target reaches a
            // little over the end of the text; what is drawn stays in the margin. Where a line begins there is its checkbox
            // instead, which keeps its own taps.
            val toRight = if (block.kind.hasText) lineDirection(block.text, reads) == LayoutDirection.Ltr else direction == LayoutDirection.Ltr
            val onRight = when (gripSide) {
                GripSide.LineEnd -> toRight
                GripSide.Right -> true
                GripSide.Left -> false
            }
            val reach = if (onRight == toRight) 12.dp else 0.dp
            val width = if (leading) HandleWidth else maxOf(end, HandleWidth) + reach
            var menu by remember { mutableStateOf(false) }
            if (visible) {
                DisposableEffect(touch, block.id) { onDispose { touch.grips.remove(block.id) } }
                DisposableEffect(Unit) { onDispose { menu = false } }
            }
            Box(
                Modifier
                    .align(if (leading) Alignment.TopStart else if (onRight) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft)
                    .offset(x = if (leading) start + (block.depth * 36).dp - HandleWidth - 4.dp else 0.dp)
                    .size(width = width, height = 48.dp)
                    .then(if (visible) Modifier.onGloballyPositioned { touch.grips[block.id] = it } else Modifier)
                    .then(if (visible) Modifier.keepsTextFocus().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = strings.blockActions, role = Role.Button) { menu = true } else Modifier)
                    .pointerInput(block.id, visible, group?.size) {
                        var handle: PinnableContainer.PinnedHandle? = null
                        val start = { at: Offset ->
                            handle = pinnable?.pin()
                            val row = top[0]?.takeIf { it.isAttached }
                            val page = touch.root?.takeIf { it.isAttached }
                            drag.startOffset = if (row != null && page != null) page.localPositionOf(row, Offset.Zero).y else 0f
                            drag.scrolled = 0f
                            drag.startScrolled = 0f
                            drag.pointerY = drag.startOffset + at.y
                            drag.group = group?.map { it.id }.orEmpty()
                            drag.id = block.id
                            haptics.threshold()
                        }
                        val end = {
                            drag.drop(controller, haptics)
                            handle?.release()
                            handle = null
                        }
                        val cancel = {
                            drag.reset()
                            handle?.release()
                            handle = null
                        }
                        val move = { change: PointerInputChange ->
                            change.consume()
                            // The row scrolls with the note, so its own place now is where it began less what the
                            // drag has scrolled.
                            drag.pointerY = drag.startOffset - drag.scrolled + change.position.y
                        }
                        if (visible) {
                            detectUprightDrag(onStart = start, onEnd = end, onCancel = cancel, onMove = move)
                        } else {
                            detectDragGesturesAfterLongPress(onDragStart = start, onDragEnd = end, onDragCancel = cancel) { change, _ -> move(change) }
                        }
                    }
                    .semantics { if (visible) contentDescription = if (group != null) strings.moveSelection else strings.dragToMove },
                contentAlignment = if (leading) Alignment.Center else if (onRight) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft,
            ) {
                if (!visible && !fading.value) return@Box
                Grip(visible, fading, held = dragging || menu, leading, onRight)
                val picture = block.kind as? BlockKind.Image
                if (group != null) {
                    GroupMenu(controller, expanded = menu) { menu = false }
                } else if (picture == null) {
                    BlockMenu(controller, block, expanded = menu) { menu = false }
                } else if (menu) {
                    PictureMenu(block, picture, pictures, picture.width.takeIf { it > 0 } ?: 50) { menu = false }
                }
            }
        }
    }
}

/** The grip as it is drawn, coming and going as it is [visible]; [fading] says that it isn't gone yet. */
@Composable
private fun Grip(visible: Boolean, fading: MutableState<Boolean>, held: Boolean, leading: Boolean, onRight: Boolean) {
    val alpha = remember { Animatable(0f) }
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    LaunchedEffect(visible) {
        fading.value = true
        alpha.animateTo(if (visible) 1f else 0f, fade)
        if (!visible) fading.value = false
    }
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.graphicsLayer { this.alpha = alpha.value }) {
        if (leading) {
            Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        } else {
            Box(
                Modifier.absolutePadding(left = if (onRight) 0.dp else 2.dp, right = if (onRight) 2.dp else 0.dp).size(width = 24.dp, height = 42.dp).clip(MaterialTheme.shapes.medium)
                    .background(if (held) scheme.primaryContainer else scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = if (held) scheme.onPrimaryContainer else scheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** What can be done with all that is selected, from its grip. */
@Composable
private fun GroupMenu(controller: EditorController, expanded: Boolean, onDismiss: () -> Unit) {
    EditorBackHandler(enabled = expanded, onBack = onDismiss)
    val strings = SheafTheme.strings
    SheafMenu(expanded = expanded, onDismissRequest = onDismiss, offset = DpOffset((-8).dp, 4.dp), properties = PopupProperties(focusable = false)) {
        // The menu stays, as one step up is seldom enough.
        SheafMenuItem(text = { Text(strings.moveUp) }, leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null) }, onClick = { controller.moveChosen(up = true) })
        SheafMenuItem(text = { Text(strings.moveDown) }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null) }, onClick = { controller.moveChosen(up = false) })
        HorizontalDivider()
        val ink = MaterialTheme.colorScheme.error
        SheafMenuItem(
            text = { Text(strings.delete, color = ink) },
            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = ink) },
            onClick = {
                onDismiss()
                controller.range.delete()
            },
        )
    }
}

/** The way a line reads, by its words; one without any goes as [otherwise]. */
private fun lineDirection(text: String, otherwise: LayoutDirection): LayoutDirection = when (directionOf(text)) {
    TextDirection.Rtl -> LayoutDirection.Rtl
    TextDirection.Ltr -> LayoutDirection.Ltr
    else -> otherwise
}

/** What the handle's tap offers for [block], which is no picture. It takes no focus, so the caret and the keyboard stay where they are. */
@Composable
internal fun BlockMenu(controller: EditorController, block: Block, expanded: Boolean, onDismiss: () -> Unit) {
    EditorBackHandler(enabled = expanded, onBack = onDismiss)
    val strings = SheafTheme.strings
    SheafMenu(expanded = expanded, onDismissRequest = onDismiss, offset = DpOffset((-8).dp, 4.dp), properties = PopupProperties(focusable = false)) {
        val item = @Composable { label: String, icon: ImageVector, danger: Boolean, run: () -> Unit ->
            val ink = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            SheafMenuItem(
                text = { Text(label, color = ink) },
                leadingIcon = { Icon(icon, contentDescription = null, tint = ink) },
                onClick = {
                    onDismiss()
                    run()
                },
            )
        }
        val place = block.kind as? BlockKind.Place
        if (place != null) {
            val maps = LocalUriHandler.current
            val clipboard = LocalClipboardManager.current
            LocalPlaceTools.current.open?.let { open -> item(strings.changePlace, Icons.Rounded.EditLocationAlt, false) { open(block) } }
            item(strings.openInMaps, Icons.Rounded.Directions, false) { maps.openMaps(place, block.text) }
            item(strings.copyAddress, Icons.Outlined.ContentCopy, false) { clipboard.setText(AnnotatedString(listOf(block.text, place.address.ifBlank { coordinates(place.latitude, place.longitude) }).filter { it.isNotBlank() }.joinToString("\n"))) }
            HorizontalDivider()
        }
        item(strings.moveUp, Icons.Rounded.ArrowUpward, false) { controller.moveUp(block.id) }
        item(strings.moveDown, Icons.Rounded.ArrowDownward, false) { controller.moveDown(block.id) }
        HorizontalDivider()
        val export = LocalBlockExport.current
        if (export != null && block.kind.savesAlone) {
            SaveEntries(block, export, onDismiss)
            HorizontalDivider()
        }
        // The beginning of a selection that can grow over the lines around it, to move or copy them together.
        if (!block.kind.hasText) item(strings.selectBlock, Icons.Rounded.SelectAll, false) { controller.range.select(Caret(block.id, 0), Caret(block.id, 1)) }
        if (controller.canDuplicate(block.id)) item(strings.duplicateLine, Icons.Outlined.ContentCopy, false) { controller.duplicate(block.id) }
        item(strings.deleteLine, Icons.Outlined.Delete, true) { controller.delete(block.id) }
    }
}

/** Where the page ends, in window pixels: menus over the text stay above it, clear of the toolbar and the keyboard. */
internal val LocalPageFloor = staticCompositionLocalOf<() -> Int> { { Int.MAX_VALUE } }

/** What is left free under the line being written when the page gets shorter. */
private val CaretClearance = 16.dp

/** The margin a phone's page keeps at both ends of a line: the grip's width and a hair. */
internal val GripMargin = 27.dp

/** The margin around a picture on a phone, which needs no room for a grip. */
private val PictureSideMargin = 20.dp

/** The grip's width, in the margin before a block. */
private val HandleWidth = 24.dp

private fun isNestedIn(controller: EditorController, id: BlockId, ancestor: BlockId): Boolean =
    generateSequence(controller.block(id)?.parent) { controller.block(it)?.parent }.any { it == ancestor }

/**
 * Find marks every match with a faint wash of the current match's colour and the current one solidly (tertiary with
 * its own text colour, a pairing Material keeps well above 4.5:1), so a page of matches stays calm and the eye
 * goes to the current one first.
 */
internal const val FindMarkAlpha = .26f

/** The paper's rule colour, from the theme: a quiet outline. */
@Composable
internal fun paperColor(): Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f)

@Composable
private fun TitleField(
    title: String,
    controller: EditorController,
    style: androidx.compose.ui.text.TextStyle,
    reads: LayoutDirection,
    marks: List<FindMatch>,
    current: FindMatch?,
    focusNow: Boolean,
    readOnly: Boolean,
    onNext: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Without a name it stands with the app's own words around it, the date under it above all.
    val textStyle = style.copy(color = colors.onSurface).withDirectionOf(title, if (title.isEmpty()) LocalLayoutDirection.current else reads)
    val requester = remember { FocusRequester() }
    // The field keeps its own copy so the keyboard's state survives; the note is told of every change.
    var value by remember { mutableStateOf(title) }
    if (value != title && controller.content.value.title != value) value = title
    val shown = remember { ShownText(value) }
    shown.text = value
    val moment = LocalPageMoment.current
    LaunchedEffect(focusNow) {
        if (!focusNow) return@LaunchedEffect
        // The keyboard's own way in isn't laid over the page's.
        moment.awaitArrival()
        runCatching { requester.requestFocus() }
        controller.titleFocusConsumed()
    }
    val markColor = colors.tertiary.copy(alpha = FindMarkAlpha)
    val currentColor = colors.tertiary
    val onCurrent = colors.onTertiary
    BasicTextField(
        value = value,
        onValueChange = {
            val typed = it.replace('\n', ' ')
            // Another device's title may have arrived since the field was drawn.
            val now = controller.content.value.title
            val line = if (now == shown.text) typed else rebase(shown.text, typed, typed.length, now)?.text ?: now
            shown.text = typed
            value = line
            controller.setTitle(line)
        },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp).focusRequester(requester),
        readOnly = readOnly,
        textStyle = textStyle,
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onNext() }),
        visualTransformation = if (marks.isEmpty()) {
            androidx.compose.ui.text.input.VisualTransformation.None
        } else {
            androidx.compose.ui.text.input.VisualTransformation { text ->
                val marked = buildAnnotatedString {
                    append(text)
                    marks.forEach { m ->
                        if (m.end <= text.length) {
                            val on = m == current
                            addStyle(
                                SpanStyle(
                                    background = if (on) currentColor else markColor,
                                    color = if (on) onCurrent else Color.Unspecified,
                                ),
                                m.start,
                                m.end,
                            )
                        }
                    }
                }
                TransformedText(marked, OffsetMapping.Identity)
            }
        },
        decorationBox = { inner ->
            // Full width, so a line aligns to its own side (an Arabic title in an English note goes right).
            Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) {
                if (value.isEmpty() && !readOnly) {
                    Text(SheafTheme.strings.titlePlaceholder, style = textStyle.copy(color = colors.onSurfaceVariant.copy(alpha = .7f)))
                }
                inner()
            }
        },
    )
}

@Composable
private fun BlockRow(
    block: Block,
    reads: LayoutDirection,
    number: Int,
    controller: EditorController,
    settings: AppSettings,
    paint: PaintTicksState<BlockId>?,
    type: EditorType,
    caret: Caret?,
    requester: FocusRequester,
    placeholder: String?,
    marks: List<FindMatch>,
    current: FindMatch?,
    lines: Color?,
    collapsed: Boolean,
    onToggle: () -> Unit,
    pictures: PictureTools,
    readOnly: Boolean,
    touch: RangeTouch,
    part: RangePart?,
    ends: Pair<Boolean, Boolean>?,
    ranged: Boolean,
    asks: Boolean,
    modifier: Modifier,
) {
    // A nested block starts where its parent's text does after a checkbox or a chevron.
    val indent = (block.depth * 36).dp
    if (block.kind is BlockKind.Table) {
        TableBlock(block, block.kind as BlockKind.Table, controller, type, marks, current, readOnly, modifier.padding(start = indent))
        return
    }
    // A line's checkbox, bullet, number, chevron or quote bar sits on its own reading start: the right of an Arabic
    // line in an English note, the left of an English line in an Arabic one.
    val lineDirection = lineDirection(block.text, reads)
    CompositionLocalProvider(LocalLayoutDirection provides lineDirection) {
        when (val kind = block.kind) {
            BlockKind.Divider -> DividerRow(block, controller, readOnly, modifier.padding(start = indent))
            is BlockKind.Image -> Unit
            is BlockKind.Drawing -> DrawingRow(block, kind, controller, readOnly, modifier.padding(start = indent))
            is BlockKind.Place -> PlaceRow(block, kind, controller, pictures.attachmentPath, pictures.arrived, readOnly, modifier.padding(start = indent))
            is BlockKind.Audio -> SoundRow(block, kind, controller, pictures.attachmentPath, pictures.arrived, readOnly, modifier.padding(start = indent))
            else -> {
                val style = type.styleFor(kind)
                val field = @Composable { m: Modifier ->
                    BlockField(block, reads, kind, controller, caret, requester, placeholder, style, marks, current, lines, readOnly, touch, part, ends, ranged, asks, m)
                }
                val firstLine = with(LocalDensity.current) { style.lineHeight.toDp() }
                when (kind) {
                    is BlockKind.Todo -> Row(
                        modifier.fillMaxWidth().padding(start = indent).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        TodoBox(block, kind, controller, settings.checkedToBottom, readOnly, paint)
                        Column(Modifier.weight(1f)) {
                            field(Modifier.fillMaxWidth().padding(top = ((48.dp - firstLine) / 2).coerceAtLeast(0.dp), bottom = 4.dp))
                            // An empty box is nothing done, ticked or not.
                            if (settings.doneDates && block.text.isNotBlank()) DoneDate(block.id, kind, controller, readOnly)
                        }
                    }
                    BlockKind.Toggle -> Row(
                        modifier.fillMaxWidth().padding(start = indent).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        ToggleChevron(collapsed, onToggle)
                        field(Modifier.weight(1f).padding(top = ((48.dp - firstLine) / 2).coerceAtLeast(0.dp), bottom = 4.dp))
                    }
                    BlockKind.Callout -> Row(
                        modifier
                            .fillMaxWidth()
                            .padding(start = indent, top = 6.dp, bottom = 6.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.height(firstLine), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        field(Modifier.weight(1f))
                    }
                    is BlockKind.Code -> Box(
                        modifier
                            .fillMaxWidth()
                            .padding(start = indent, top = 6.dp, bottom = 6.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) { field(Modifier.fillMaxWidth()) }
                    BlockKind.Quote -> Box(
                        modifier
                            .fillMaxWidth()
                            .padding(start = indent, top = 4.dp, bottom = 4.dp)
                            .quoteBar(MaterialTheme.colorScheme.primary)
                            .padding(start = 16.dp),
                    ) { field(Modifier.fillMaxWidth()) }
                    else -> Row(
                        modifier.fillMaxWidth().padding(start = indent, top = type.spaceAbove(kind), bottom = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        ListMarker(block, number, controller, readOnly, style, firstLine)
                        field(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoBox(block: Block, kind: BlockKind.Todo, controller: EditorController, toBottom: Boolean, readOnly: Boolean, paint: PaintTicksState<BlockId>?) {
    val haptics = LocalHapticFeedback.current
    val strings = SheafTheme.strings
    val label = block.text.ifBlank { strings.checklist }
    // Ticking gives the box a small springy bounce, on the theme's expressive motion; unticking just settles.
    val bounce = remember { Animatable(1f) }
    var ticked by remember { mutableStateOf(kind.checked) }
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(kind.checked) {
        if (kind.checked && !ticked) {
            bounce.animateTo(1.18f, spring)
            bounce.animateTo(1f, spring)
        }
        ticked = kind.checked
    }
    // The box itself starts at the text margin; its 48 dp touch target reaches into the page margin.
    Box(Modifier.width(36.dp).height(48.dp).paintBox(paint, block.id).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }) {
        Checkbox(
            checked = paint?.shown(block.id, kind.checked) ?: kind.checked,
            // Read only: the box shows its state in full colour but doesn't respond.
            onCheckedChange = if (readOnly) {
                null
            } else {
                {
                    haptics.toggle(it)
                    controller.setChecked(block.id, it, toBottom)
                }
            },
            // The same 48 dp box whether it can be ticked or not, so a read-only list lines up like an editable one.
            modifier = Modifier.offset(x = (-8).dp).requiredSize(48.dp).semantics { contentDescription = label },
        )
    }
}

@Composable
private fun ToggleChevron(collapsed: Boolean, onToggle: () -> Unit) {
    val strings = SheafTheme.strings
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val angle by animateFloatAsState(if (collapsed) 0f else if (rtl) -90f else 90f)
    IconButton(
        onClick = onToggle,
        modifier = Modifier.width(36.dp).offset(x = (-12).dp).semantics {
            stateDescription = if (collapsed) strings.collapsed else strings.expanded
        },
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = if (collapsed) strings.expand else strings.collapse,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayer { rotationZ = angle },
        )
    }
}

/** What sits before a list item's text: a bullet or a number, centred on the first line. */
@Composable
private fun ListMarker(block: Block, number: Int, controller: EditorController, readOnly: Boolean, style: androidx.compose.ui.text.TextStyle, firstLine: Dp) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    when (block.kind) {
        BlockKind.Bullet -> Box(Modifier.width(28.dp).height(firstLine), contentAlignment = Alignment.Center) {
            val dot = Modifier.size(6.dp).clip(CircleShape)
            // Nested levels alternate a filled dot and a ring, so a level reads at a glance.
            Box(if (block.depth % 2 == 0) dot.background(color) else dot.border(1.5.dp, color, CircleShape))
        }
        is BlockKind.Numbered -> NumberMarker(block.id, number, controller, readOnly, style.copy(fontFeatureSettings = "tnum", color = color))
        else -> Unit
    }
}

@Composable
private fun DividerRow(block: Block, controller: EditorController, readOnly: Boolean, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp)
                .clickable(enabled = !readOnly, role = Role.Button, onClickLabel = SheafTheme.strings.divider) { menu = true },
            contentAlignment = Alignment.Center,
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        SheafMenu(expanded = menu, onDismissRequest = { menu = false }) {
            SheafMenuItem(
                text = { Text(SheafTheme.strings.delete) },
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                onClick = {
                    menu = false
                    controller.delete(block.id)
                },
            )
        }
    }
}

/**
 * A drawing in the note, at the note's width on its own paper; a tap opens it on the canvas. Ink takes the tone that
 * reads on this paper, so black ink shows light in a dark theme. A note only being read shows it without the tap.
 */
@Composable
private fun DrawingRow(block: Block, kind: BlockKind.Drawing, controller: EditorController, readOnly: Boolean, modifier: Modifier) {
    val strings = SheafTheme.strings
    val paper = MaterialTheme.colorScheme.surfaceContainerLowest
    val cache = remember(block.id) { HashMap<app.sheaf.core.model.Stroke, List<InkPiece>>() }
    val letters = rememberTextMeasurer(0)
    // In the note the drawing shows down to just below its lowest stroke, not the canvas's spare room below that.
    val height = remember(kind.strokes) { drawnHeight(kind.strokes) }
    val shape = MaterialTheme.shapes.large
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(shape)
            .background(paper)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = !readOnly, role = Role.Button, onClickLabel = strings.editDrawing) { controller.openDrawing(block.id) }
            .semantics { contentDescription = strings.drawingDescription(kind.strokes.size) },
    ) {
        val shown = maxWidth * (height.toFloat() / DrawingCanvas.WIDTH)
        Canvas(Modifier.fillMaxWidth().height(shown)) {
            drawInk(kind.strokes, size.width / DrawingCanvas.WIDTH, paper, letters, cache)
        }
        // On its own corner, since a drawing has no caret to bring out the block's handle.
        SaveBlockButton(block, Modifier.align(Alignment.TopEnd))
        if (kind.strokes.isEmpty()) {
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Draw, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    strings.drawing,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/** How much of a drawing's canvas, in canvas units, a note shows: down to its lowest ink and a margin. */
internal fun drawnHeight(strokes: List<app.sheaf.core.model.Stroke>): Int {
    var bottom = 0
    for (stroke in strokes) {
        for (i in 0 until stroke.pointCount) bottom = maxOf(bottom, stroke.y(i) + stroke.width)
    }
    return (bottom + DrawnMargin).coerceIn(DrawnMinHeight, DrawingCanvas.height(strokes))
}

private const val DrawnMargin = 80
private const val DrawnMinHeight = 560

@Composable
private fun BlockField(
    block: Block,
    reads: LayoutDirection,
    kind: BlockKind,
    controller: EditorController,
    caret: Caret?,
    requester: FocusRequester,
    placeholder: String?,
    style: androidx.compose.ui.text.TextStyle,
    marks: List<FindMatch>,
    current: FindMatch?,
    lines: Color?,
    readOnly: Boolean,
    touch: RangeTouch,
    part: RangePart?,
    /** With a selection across lines: whether it begins and whether it ends in this one. */
    ends: Pair<Boolean, Boolean>?,
    /** Whether the note has a selection of its own, in this line or not. */
    ranged: Boolean,
    /** Whether a menu at the caret belongs to this line. */
    asks: Boolean,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val checked = kind is BlockKind.Todo && kind.checked
    val textStyle = style.copy(
        color = when {
            checked -> colors.onSurfaceVariant
            kind == BlockKind.Callout -> colors.onSecondaryContainer
            else -> colors.onSurface
        },
        textDecoration = if (checked) TextDecoration.LineThrough else null,
    ).withDirectionOf(block.text, reads)

    // The engine holds the text; the field only keeps where the caret is and what the keyboard is composing.
    var selection by remember(block.id) { mutableStateOf(TextRange(block.text.length)) }
    var composition by remember(block.id) { mutableStateOf<TextRange?>(null) }
    var focused by remember { mutableStateOf(false) }
    var moved = false
    val shown = rememberShownText(block.id, block.text, { controller.block(block.id)?.text }) { edit ->
        selection = TextRange(edit.follow(selection.start), edit.follow(selection.end))
        // The keyboard starts the word it was composing again.
        composition = null
        moved = true
    }
    // Not when the caret is about to go somewhere it was asked to: a menu opened there would close.
    if (moved && caret?.block != block.id) SideEffect { if (focused) controller.onSelection(block.id, selection.start, selection.end) }
    val inline = InlineColors(
        code = colors.surfaceContainerHighest,
        highlight = colors.tertiaryContainer.copy(alpha = .7f),
        link = colors.primary,
        mark = colors.tertiary.copy(alpha = FindMarkAlpha),
        current = colors.tertiary,
        onCurrent = colors.onTertiary,
    )
    // Web and email addresses show as links as they are drawn; the note's text is not changed.
    val links = remember(block.spans) { if (kind is BlockKind.Code) emptyList() else findLinks(block.text, block.spans) }
    val annotated = remember(block.spans, inline, marks, current, links) { block.spans.annotated(inline, marks, current).withLinks(links, inline.link) }
    val length = annotated.length
    // While the note has a selection of its own the field keeps only a caret, where what is typed reaches it.
    val across = ends != null || ranged
    if (across) LaunchedEffect(Unit) {
        if (selection.collapsed) return@LaunchedEffect
        selection = TextRange(selection.end)
        if (focused) controller.onSelection(block.id, selection.end, selection.end)
    }
    val value = TextFieldValue(
        annotatedString = annotated,
        selection = TextRange((if (across) selection.end else selection.start).coerceIn(0, length), selection.end.coerceIn(0, length)),
        composition = composition?.takeIf { it.max <= length },
    )

    val moment = LocalPageMoment.current
    if (caret?.block == block.id) LaunchedEffect(caret) {
        moment.awaitArrival()
        selection = TextRange(caret.offset)
        composition = null
        // The row may not be attached yet on the frame it appears; it asks again when it is.
        runCatching { requester.requestFocus() }
        if (focused) controller.onSelection(block.id, caret.offset, caret.offset)
        controller.focusConsumed()
    }

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // Not read here: every line would be drawn a second time once it is laid out.
    val place = remember(block.id, touch) { FieldPlace().also { it.layout = Snapshot.withoutReadObservation { layout } } }
    DisposableEffect(place) {
        touch.place(block.id, place)
        onDispose { touch.forget(block.id, place) }
    }
    val clipboard = rememberTextClipboard()

    // When more of the page is covered (the format panel opens over it), the line being written comes out from under.
    val view = remember { BringIntoViewRequester() }
    val cover = LocalPageCover.current
    val room = with(LocalDensity.current) { CaretClearance.toPx() }
    if (focused) LaunchedEffect(cover) {
        var before = cover.bottom
        snapshotFlow { cover.bottom }.collectLatest { now ->
            val more = now > before
            before = now
            if (!more) return@collectLatest
            withFrameNanos { }
            val text = layout ?: return@collectLatest
            val at = text.getCursorRect(selection.end.coerceIn(0, text.layoutInput.text.length))
            view.bringIntoView(at.copy(bottom = at.bottom + room))
        }
    }

    // The "/" menu, the notes to link to or a sum's result, when one is open in this block.
    val menu = if (asks) rememberCaretMenu(controller, block.id, readOnly) else null

    // The link the caret is in, offered in a small bar; kept a moment after the field lets go of focus, so a click on
    // the bar itself still lands.
    val caretLink = links.firstOrNull { selection.collapsed && selection.start >= it.start && selection.start <= it.end }
    var shownLink by remember(block.id) { mutableStateOf<FoundLink?>(null) }
    if (focused || shownLink != null) LaunchedEffect(caretLink, focused, menu != null) {
        if (caretLink != null && focused && menu == null) {
            shownLink = caretLink
        } else {
            if (!focused) delay(400)
            shownLink = null
        }
    }
    BasicTextField(
        value = value,
        onValueChange = { new ->
            if (new.text == shown.text && touch.fieldSelected(block.id, new.selection, before = selection)) return@BasicTextField
            val stale = controller.block(block.id)?.text != shown.text
            val accepted = controller.onTextChange(block.id, new.text, new.selection.end, slashMatches = menu != null && menu.count > 0, shown = shown.text)
            // The field goes on from what it holds, whatever became of it in the note.
            if (accepted || stale) shown.text = new.text
            if (accepted) {
                selection = new.selection
                composition = new.composition
                controller.onSelection(block.id, new.selection.start, new.selection.end)
            }
        },
        modifier = modifier
            .bringIntoViewRequester(view)
            .opensLinks(links) { layout }
            .focusRequester(requester)
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused) {
                    controller.onSelection(block.id, selection.start, selection.end)
                } else {
                    controller.onBlur(block.id)
                }
            }
            .selectsWholeNote(SheafTheme.strings.selectAll, quiet = { touch.quiet }, onSelectAll = { touch.selectAll(RangeInput.Touch) })
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (touch.onKey(event, controller, block.id, selection, clipboard)) return@onPreviewKeyEvent true
                // A menu at the caret takes the arrows, Enter and Escape while it is open.
                if (menu != null && menu.onKey(event)) return@onPreviewKeyEvent true
                val shortcut = event.isCtrlPressed || event.isMetaPressed
                val inlineStyle = when (event.key) {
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
                    event.isAltPressed && event.isShiftPressed && (event.key == Key.DirectionUp || event.key == Key.DirectionDown) -> {
                        val moved = if (event.key == Key.DirectionUp) controller.moveUp(block.id) else controller.moveDown(block.id)
                        if (moved) controller.requestFocus(block.id, selection.start)
                        true
                    }
                    shortcut && inlineStyle != null -> {
                        // With only a caret, the style goes on what is typed next.
                        if (selection.collapsed) controller.toggleStyle(inlineStyle) else controller.toggleStyle(block.id, selection.min, selection.max, inlineStyle)
                        true
                    }
                    else -> false
                }
            },
        readOnly = readOnly,
        textStyle = textStyle,
        cursorBrush = SolidColor(if (across) Color.Transparent else colors.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        onTextLayout = {
            layout = it
            place.layout = it
        },
        decorationBox = { inner ->
            val selected = LocalTextSelectionColors.current
            // Full width, so each line aligns to its own side whatever the note's direction.
            Box(
                Modifier
                    .fillMaxWidth()
                    .onPlaced { place.at = it }
                    .then(
                        if (part == null || ends == null) {
                            Modifier
                        } else {
                            val byTouch = touch.input == RangeInput.Touch
                            Modifier.selectedPart(part, byTouch && ends.first, byTouch && ends.second, selected.backgroundColor, selected.handleColor) { layout }
                        },
                    )
                    .then(if (lines != null) Modifier.drawBehind { layout?.let { drawRules(it, lines) } } else Modifier),
                propagateMinConstraints = true,
            ) {
                if (placeholder != null && value.text.isEmpty()) {
                    Text(placeholder, style = textStyle.copy(color = colors.onSurfaceVariant.copy(alpha = .7f)))
                }
                inner()
                val link = shownLink
                val laidOut = if (menu != null || link != null) layout else null
                if (menu != null && laidOut != null) {
                    menu.Show(laidOut)
                } else if (link != null && laidOut != null) {
                    AtCaret(laidOut, link.start, preferAbove = true) { LinkBar(link) }
                }
            }
        },
    )
}

/**
 * A rule under every line of text, for lined paper: at the foot of the line, and never higher than the descenders
 * (g, p, y) reach, so the rule runs under the letters rather than through them at any text size. A heading's tight
 * line height can end above its descenders; the rule then sits just below them instead.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRules(layout: TextLayoutResult, color: Color) {
    val stroke = 1.dp.toPx()
    val fontSize = layout.layoutInput.style.fontSize
    val descent = if (fontSize.isSp) fontSize.toPx() * DescentRoom else 0f
    for (line in 0 until layout.lineCount) {
        val y = maxOf(layout.getLineBottom(line) - stroke, layout.getLineBaseline(line) + descent)
        drawRect(color, topLeft = Offset(-size.width, y), size = Size(size.width * 3, stroke))
    }
}

/** How far below the baseline descenders reach, as a share of the font size, with a hair of air: system fonts run 0.21 to 0.27. */
private const val DescentRoom = .3f

/**
 * Rules every [step] down an empty area, continuing the lined paper under the last block, and [past] its foot: the list
 * cuts them off at the page's own.
 */
private fun Modifier.ruled(color: Color, step: Dp, past: Dp): Modifier = drawBehind {
    val stroke = 1.dp.toPx()
    val gap = step.toPx()
    val foot = size.height + past.toPx()
    var y = gap - stroke
    while (y < foot) {
        // Past both margins, as the rules under the text run.
        drawRect(color, topLeft = Offset(-size.width, y), size = Size(size.width * 3, stroke))
        y += gap
    }
}

/**
 * Grid paper behind the whole list, moving with the text. The scroll offset is estimated from the item sizes
 * seen so far, which is exact once the items above have been on screen.
 */
private fun Modifier.paperGrid(state: LazyListState, color: Color, step: Dp, cover: PageCover): Modifier {
    val sizes = HashMap<Int, Int>()
    return drawBehind {
        state.layoutInfo.visibleItemsInfo.forEach { sizes[it.index] = it.size }
        val first = state.firstVisibleItemIndex
        var scrolled = state.firstVisibleItemScrollOffset.toFloat()
        for (i in 0 until first) scrolled += sizes[i] ?: 0
        val gap = step.toPx()
        val stroke = 1.dp.toPx()
        var x = (size.width / 2) % gap
        while (x < size.width) {
            drawRect(color, topLeft = Offset(x, 0f), size = Size(stroke, size.height))
            x += gap
        }
        // The first line of the note starts below what covers the page, and the squares go with it.
        var y = (cover.top % gap) - (scrolled % gap)
        if (y > 0f) y -= gap
        while (y < size.height) {
            drawRect(color, topLeft = Offset(0f, y), size = Size(size.width, stroke))
            y += gap
        }
    }
}

/** A bar on the reading-start side, which is the right in Arabic. */
private fun Modifier.quoteBar(color: Color): Modifier = drawBehind {
    val width = 4.dp.toPx()
    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
    drawRoundRect(color, topLeft = Offset(x, 0f), size = Size(width, size.height), cornerRadius = CornerRadius(width / 2))
}

/** Colours the inline styles and find marks use, from the theme. */
internal data class InlineColors(
    val code: Color,
    val highlight: Color,
    val link: Color,
    val mark: Color,
    val current: Color,
    val onCurrent: Color,
)

internal fun List<Span>.annotated(
    colors: InlineColors,
    marks: List<FindMatch> = emptyList(),
    current: FindMatch? = null,
): AnnotatedString = buildAnnotatedString {
    for (span in this@annotated) {
        if (span.styles.isEmpty()) {
            append(span.text)
        } else {
            val start = length
            append(span.text)
            addStyle(span.styles.toSpanStyle(colors), start, length)
        }
    }
    for (m in marks) {
        if (m.end > length) continue
        val on = m == current
        addStyle(
            SpanStyle(background = if (on) colors.current else colors.mark, color = if (on) colors.onCurrent else Color.Unspecified),
            m.start,
            m.end,
        )
    }
}

private fun Set<InlineStyle>.toSpanStyle(colors: InlineColors): SpanStyle {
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
                background = colors.code
            }
            InlineStyle.Highlight -> background = colors.highlight
            is InlineStyle.Link -> {
                color = colors.link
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
