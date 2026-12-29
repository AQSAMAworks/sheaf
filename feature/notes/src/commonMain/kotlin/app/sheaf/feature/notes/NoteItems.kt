// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.fadeIn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SelectedInk
import app.sheaf.core.designsystem.SelectedInkOnceSelected
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.Stamp
import app.sheaf.core.designsystem.clock
import app.sheaf.core.designsystem.noteColor
import app.sheaf.core.designsystem.noteWash
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteSummary
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import okio.Path.Companion.toPath

/** The time now in milliseconds, refreshed every minute so "5 min" and the trash countdown move on by themselves. */
@Composable
internal fun rememberNow(): State<Long> = produceState(Clock.System.now().toEpochMilliseconds()) {
    while (true) {
        delay(60_000)
        value = Clock.System.now().toEpochMilliseconds()
    }
}

internal const val DAY_MS = 86_400_000L

/** The corners of row [index] of [count] in a segmented group: round at the group's ends, tight between rows. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun segmentShapes(index: Int, count: Int): ListItemShapes = ListItemDefaults.shapes(
    shape = segmentCorners(index, count),
    selectedShape = PickedShape,
    // Pressed, a row rounds itself out of its group: it is already on its way to being a page of its own.
    pressedShape = PickedShape,
    focusedShape = PickedShape,
    hoveredShape = segmentCorners(index, count),
)

/** A row's own corners outside a list item (for the swipe background behind it). */
internal fun segmentCorners(index: Int, count: Int, round: Float = 0f): RoundedCornerShape {
    val outer = 24.dp
    // A row on its way out of its group, [round] from 0 to 1, has all of its corners become the group's own.
    val inner = lerp(6.dp, outer, round.coerceAtLeast(0f))
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * Rows are cards on the pane's tinted ground, washed with a note's own [color] if it has one; the open or picked note
 * takes the secondary tone.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rowColors(color: String? = null): ListItemColors = ListItemDefaults.segmentedColors(
    containerColor = noteWash(color),
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
)

/**
 * The colour a note's card is washed with: its own only. A folder's colour already marks each of its notes in the line
 * under them, and washing them all with it would leave a mixed list with no quiet card to stand out from; inside the
 * folder, the whole screen wears it instead.
 */
internal fun washColor(note: NoteSummary): String? = noteColor(note.details.color, folder = null)

/** What a note goes by in a list: its emoji, then its title or first line. */
internal fun noteName(note: NoteSummary, strings: SheafStrings): String =
    listOfNotNull(note.details.emoji?.takeIf(String::isNotBlank), note.headline.ifBlank { if (note.voiceMs > 0) strings.recording else strings.untitled }).joinToString(" ")

/** [name] after the note's emoji, for a title with its matches marked. */
internal fun withEmoji(note: NoteSummary, name: AnnotatedString): AnnotatedString {
    val emoji = note.details.emoji?.takeIf(String::isNotBlank) ?: return name
    return buildAnnotatedString {
        append("$emoji ")
        append(name)
    }
}

/** In place of a locked note's text. It shows even where previews are off, since it says what a tap will ask for. */
@Composable
internal fun LockedLine(modifier: Modifier = Modifier, ink: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Text(SheafTheme.strings.lockedPreview, style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 1)
    }
}

/** The day a note was given, for the line under it; null when it is only about when it was made. */
internal fun ownDay(note: NoteSummary, now: Long, zone: TimeZone, strings: SheafStrings): String? {
    val day = dayOf(note.details.date ?: return null, zone)
    return strings.stamp(Stamp.Date(day.day, day.month.number, day.year, thisYear = day.year == dayOf(now, zone).year))
}

/** The time of day a note is about, for the calendar, which says the day itself. */
internal fun timeOfDay(note: NoteSummary, zone: TimeZone, strings: SheafStrings): String {
    val at = Instant.fromEpochMilliseconds(note.date).toLocalDateTime(zone)
    return strings.stamp(Stamp.Time(at.hour, at.minute))
}

/** The gutter every block of a pane starts at: the search bar, the title, chips, headings and the rows' edges. */
internal val Gutter: Dp = 16.dp

/** A picked or unpicked mark, leading a row while notes are being picked. */
@Composable
internal fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.primary) {
    Icon(
        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * The mark of a [picked] note, on the outer corner of its row or card. It lies over the corner rather than beside the
 * words, so nothing on the page moves aside when picking begins or ends; what isn't picked simply has none.
 */
@Composable
internal fun BoxScope.PickedBadge(picked: Boolean) {
    // Every row of a list is ready for one, and hardly any ever has it.
    val before = remember { picked }
    var wanted by remember { mutableStateOf(picked) }
    if (picked) wanted = true
    if (!wanted) return
    AnimatedVisibility(
        // A picked row that is scrolled back to has its badge already.
        remember { MutableTransitionState(before) }.apply { targetState = picked },
        Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-7).dp),
        enter = scaleIn(spring(dampingRatio = 0.5f, stiffness = 520f), initialScale = 0.3f) + fadeIn(tween(80)),
        exit = scaleOut(tween(130), targetScale = 0.4f) + fadeOut(tween(130)),
    ) {
        val colors = MaterialTheme.colorScheme
        Box(Modifier.size(28.dp).background(colors.surface, CircleShape).padding(2.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
        }
    }
}

/** The gap between rows of a segmented group. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val SegmentGap: Dp get() = ListItemDefaults.SegmentedGap

/** A list subheader: "Pinned", "Today", "Previous 7 days". */
@Composable
internal fun SectionHeader(text: String, modifier: Modifier = Modifier, inset: Dp = Gutter, top: Dp = 20.dp, bottom: Dp = 8.dp) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(start = inset, end = inset, top = top, bottom = bottom).semantics { heading() },
    )
}

/**
 * One note in a list: its title, the start of its text, then a line that always starts with the time and goes on
 * with its checklist progress, folder and tags, with the note's first picture at the end. The time has the same
 * place on every row, with or without a picture, so the eye finds it without looking. A picked row is outlined and has
 * the mark of it on its corner. The pin sits at the end of the title's line, so the title always
 * starts where the text under it does. Without [onLongClick] a long press does nothing (search results).
 *
 * [tight] is a narrow pane at a large font size: the title keeps to one line, the text gets three, and the picture
 * moves under the text as a short band rather than taking a column beside it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteRow(
    note: NoteSummary,
    notes: NoteRepository,
    index: Int,
    count: Int,
    time: String,
    folderName: String?,
    showPreview: Boolean,
    selecting: Boolean,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    titleText: AnnotatedString? = null,
    previewText: AnnotatedString? = null,
    tight: Boolean = false,
    folder: Folder? = null,
    day: String? = null,
    /** Being carried about, off the page. */
    lifted: Boolean = false,
    /** Its next to-dos, to tick here, in place of the start of its text. */
    todos: (@Composable () -> Unit)? = null,
) {
    // The outline and the badges lie outside the fill, so they keep the theme's own colour.
    val accent = MaterialTheme.colorScheme.primary
    val highlighted = selected || active
    Box(modifier.squish()) {
        val strings = SheafTheme.strings
        val colors = MaterialTheme.colorScheme
        val direction = LocalLayoutDirection.current
        NoteSheet(
            index = index,
            count = count,
            picked = highlighted,
            fill = noteWash(washColor(note)),
            pickedFill = colors.secondaryContainer,
            lifted = lifted,
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = if (onLongClick != null) strings.noteActions else null,
            modifier = (if (selecting && selected) Modifier.border(2.dp, accent, PickedShape) else Modifier).semantics {
                if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
            },
        ) {
            SelectedInkOnceSelected(highlighted) {
                val inked = MaterialTheme.colorScheme
                val ink = if (highlighted) inked.onSecondaryContainer else inked.onSurface
                val lines = if (tight) 1 else 2
                val name: @Composable (Modifier) -> Unit = { mod ->
                    if (titleText != null) {
                        Text(withEmoji(note, titleText), mod, color = ink, style = rowTitleStyle(), maxLines = lines, overflow = TextOverflow.Ellipsis)
                    } else {
                        Text(noteName(note, strings), mod, color = ink, style = rowTitleStyle(), maxLines = lines, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (note.pinned) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        name(Modifier.weight(1f))
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = strings.pinned,
                            tint = inked.primary,
                            modifier = Modifier.padding(top = 3.dp).size(16.dp),
                        )
                    }
                } else {
                    name(Modifier.fillMaxWidth())
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (note.details.locked) {
                        LockedLine()
                    } else if (todos != null) {
                        todos()
                    } else {
                        val body = MaterialTheme.typography.bodyMedium.ownWay(direction)
                        val most = if (tight) 3 else 2
                        // A note that is all recording isn't one with nothing in it.
                        val start = supporting ?: when {
                            !showPreview -> ""
                            note.underHeadline.isNotBlank() -> rowPreview(note.underHeadline, note.tags)
                            note.voiceMs > 0 -> ""
                            else -> strings.noAdditionalText
                        }
                        if (previewText != null) {
                            if (previewText.isNotEmpty()) Text(previewText, style = body, color = inked.onSurfaceVariant, maxLines = most, overflow = TextOverflow.Ellipsis)
                        } else if (start.isNotEmpty()) {
                            Text(start, style = body, color = inked.onSurfaceVariant, maxLines = most, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (tight) NotePicture(notes, note, Modifier.fillMaxWidth().height(72.dp), squares = 2)
                    NoteMeta(note, folderName, strings, time = time, folder = folder, day = day)
                }
                note.thumbnail?.takeIf { !tight }?.let { hash ->
                    if (note.covers.size > 1) NotePicture(notes, note, Modifier.size(86.dp, 56.dp), squares = 2) else NoteThumbnail(notes, hash, 56.dp)
                }
            }
        }
        PickedBadge(selecting && selected)
    }
}

/**
 * A note's title in a list or a card: a clear step above the text under it, by weight as well as size (semibold,
 * where titleMedium's own medium weight reads close to the body at large font sizes). The rest stays the theme's
 * titleMedium, with its tuning for Arabic.
 */
@Composable
internal fun rowTitleStyle(): TextStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold).ownWay(LocalLayoutDirection.current)

/** For someone's own words in a list: read their own way, so a cut or a full stop falls at their end, and stood at the side the list begins on. */
internal fun TextStyle.ownWay(page: LayoutDirection): TextStyle = copy(textDirection = TextDirection.Content, textAlign = if (page == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left)

/** The most tags a row tries to fit under a note; the rest are counted in "+N". */
internal const val MAX_ROW_TAGS = 4

/**
 * The [day] a note was given, how long it speaks, checklist progress, folder and tags under a note, when it has any. Tags are never cut: as many whole tags as
 * fit follow the folder, then "+N" counts the rest. When not one tag fits after the folder, the tags take a line
 * of their own, so a count never stands for tags without one of them showing.
 */
@Composable
internal fun NoteMeta(note: NoteSummary, folderName: String?, strings: SheafStrings, time: String? = null, folder: Folder? = null, day: String? = null) {
    val total = note.openTodos + note.doneTodos
    if (total == 0 && note.voiceMs == 0L && folderName == null && note.tags.isEmpty() && time == null && day == null) return
    val colors = MaterialTheme.colorScheme
    val tagStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
    val tagColor = SheafTheme.extras.tagText
    val tags = note.tags.take(MAX_ROW_TAGS)
    val hiddenCounts = (0..tags.size).map { note.tags.size - it }.filter { it > 0 }.distinct()
    Layout(
        contents = listOf(
            {
                if (time != null) Text(time, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
                if (day != null) MetaLabel(Icons.Outlined.CalendarToday, day, colors.onSurfaceVariant)
                if (note.voiceMs > 0) MetaLabel(Icons.Rounded.Mic, clock(note.voiceMs), colors.onSurfaceVariant, strings.recording)
                if (total > 0) {
                    if (note.openTodos == 0) {
                        MetaLabel(Icons.Rounded.CheckBox, strings.todoProgress(total, total), colors.primary, strings.todosDone(total, total))
                    } else {
                        TodoProgress(note.doneTodos, total)
                    }
                }
                // The folder keeps its own icon and colour here too, so a note's place shows at a glance.
                if (folderName != null) MetaLabel(folderIcon(folder), folderName, folderTint(folder), modifier = Modifier.widthIn(max = 140.dp))
            },
            {
                tags.forEach { tag ->
                    Text(strings.tag(tag), style = tagStyle, color = tagColor, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            },
            {
                hiddenCounts.forEach { n ->
                    Text(
                        strings.moreTags(n),
                        style = tagStyle,
                        color = tagColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = strings.moreTagsDescription(n) },
                    )
                }
            },
        ),
    ) { (leading, tagItems, more), constraints ->
        val gap = 10.dp.roundToPx()
        val lineGap = 4.dp.roundToPx()
        val max = constraints.maxWidth
        var used = 0
        val first = leading.map { item ->
            val room = (max - used - if (used > 0) gap else 0).coerceAtLeast(0)
            item.measure(Constraints(maxWidth = room)).also { used += it.width + if (used > 0) gap else 0 }
        }
        // Widths decide what shows; each label is then measured once, at the room it gets.
        val tagWidths = tagItems.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val moreWidths = more.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val fit = fitTags(used, tagWidths, gap, max) { hidden ->
            moreWidths.getOrNull(hiddenCounts.indexOf(note.tags.size - tags.size + hidden))
        }
        val hidden = note.tags.size - fit.shown
        val counter = if (hidden > 0) more.getOrNull(hiddenCounts.indexOf(hidden))?.measure(Constraints()) else null
        val counterRoom = counter?.let { it.width + gap } ?: 0
        var x = if (fit.ownLine) 0 else used
        val shownTags = tagItems.take(fit.shown).map { item ->
            val room = (max - x - (if (x > 0) gap else 0) - counterRoom).coerceAtLeast(0)
            item.measure(Constraints(maxWidth = room)).also { x += it.width + if (x > 0) gap else 0 }
        }
        val tail = shownTags + listOfNotNull(counter)
        val lines = if (fit.ownLine) listOf(first, tail) else listOf(first + tail)
        fun widthOf(line: List<androidx.compose.ui.layout.Placeable>) = line.sumOf { it.width } + gap * (line.size - 1).coerceAtLeast(0)
        val heights = lines.map { line -> line.maxOfOrNull { it.height } ?: 0 }
        val height = heights.sum() + lineGap * (lines.size - 1)
        layout(lines.maxOf { widthOf(it) }.coerceAtMost(max), height) {
            var y = 0
            lines.forEachIndexed { i, line ->
                var lineX = 0
                line.forEach { placeable ->
                    placeable.placeRelative(lineX, y + (heights[i] - placeable.height) / 2)
                    lineX += placeable.width + gap
                }
                y += heights[i] + lineGap
            }
        }
    }
}

/** How many tags show under a note, and whether they start a line of their own after the folder's line. */
internal data class TagFit(val shown: Int, val ownLine: Boolean)

/**
 * Fits a note's candidate tags (their [widths]) after [used] pixels of other labels, as [fittingTags] does, but
 * never leaves every tag out: when none fits after the other labels, the tags take a line of their own; when not
 * even one fits a whole line, the first shows anyway (shortened only then, as the line's sole tag).
 */
internal fun fitTags(used: Int, widths: List<Int>, gap: Int, max: Int, counterWidth: (leftOut: Int) -> Int?): TagFit {
    if (widths.isEmpty()) return TagFit(0, ownLine = false)
    val inline = fittingTags(used, widths, gap, max, counterWidth)
    if (inline > 0) return TagFit(inline, ownLine = false)
    if (used == 0) return TagFit(1, ownLine = false)
    return TagFit(fittingTags(0, widths, gap, max, counterWidth).coerceAtLeast(1), ownLine = true)
}

/**
 * How many of the tags (their [widths], in order) fit on a line after [used] pixels of other labels, with a
 * [gap] before each, leaving room for the "+N" label that counts the rest when any are left out. [counterWidth]
 * gives that label's width for a number of left-out candidates (null when none is needed beyond the list).
 * Never fewer than none; the counter alone always shows when tags are left out.
 */
internal fun fittingTags(used: Int, widths: List<Int>, gap: Int, max: Int, counterWidth: (leftOut: Int) -> Int?): Int {
    for (k in widths.size downTo 0) {
        var total = used
        for (i in 0 until k) total += widths[i] + if (total > 0) gap else 0
        val counter = counterWidth(widths.size - k)
        if (counter != null) total += counter + if (total > 0) gap else 0
        if (total <= max) return k
    }
    return 0
}

@Composable
internal fun MetaLabel(icon: ImageVector, text: String, tint: Color, description: String? = null, modifier: Modifier = Modifier, ink: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(
        modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A note's first picture, decoded at the size it is shown. */
@Composable
internal fun NoteThumbnail(notes: NoteRepository, hash: String, size: Dp?, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.medium) {
    val path by produceState<String?>(null, hash) { value = runCatching { notes.attachmentPath(hash) }.getOrNull() }
    val context = LocalPlatformContext.current
    val px = with(LocalDensity.current) { (size ?: 240.dp).roundToPx() }
    val request = remember(path, px) {
        path?.let { ImageRequest.Builder(context).data(it.toPath()).size(px).build() }
    }
    val base = if (size != null) modifier.size(size) else modifier
    Box(base.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (request != null) {
            AsyncImage(
                model = request,
                // Decoration inside a row or card whose title already names the note; "Picture" would only be noise.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                // Without a size, the picture fills whatever box the caller gives it (a card's 4:3, a row's band).
                modifier = if (size != null) Modifier.size(size) else Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * What a note shows of its pictures before it is opened, over all of [modifier]'s box: its first, or with several on its
 * cover, that one large and the others as small squares down its side.
 */
@Composable
internal fun NotePicture(notes: NoteRepository, note: NoteSummary, modifier: Modifier = Modifier, squares: Int = 3) {
    val first = note.thumbnail ?: return
    val rest = note.covers.drop(1)
    if (rest.isEmpty()) return NoteThumbnail(notes, first, size = null, modifier = modifier)
    BoxWithConstraints(modifier) {
        val gap = 3.dp
        val small = MaterialTheme.shapes.extraSmall
        val count = minOf(rest.size, squares)
        // Two squares fill a low box; where there is room for a third the column stays narrow.
        val side = ((maxHeight - gap * (count - 1)) / count).coerceIn(maxWidth * .22f, maxWidth * .38f)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            NoteThumbnail(notes, first, size = null, modifier = Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(side).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                for (i in 0 until count) {
                    val more = if (i == count - 1) rest.size - count else 0
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        NoteThumbnail(notes, rest[i], size = null, modifier = Modifier.fillMaxSize(), shape = small)
                        if (more > 0) {
                            Box(Modifier.fillMaxSize().clip(small).background(Color.Black.copy(alpha = .45f)), contentAlignment = Alignment.Center) {
                                Text(SheafTheme.strings.moreCovers(more), color = Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A note in the gallery: its picture if it has one, then the title, the start of its text and when it changed.
 * A [wide] card (the gallery's one column beside a note) crops its picture to 16:9, so it doesn't fill the pane.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GalleryCard(
    note: NoteSummary,
    notes: NoteRepository,
    time: String,
    folderName: String?,
    selecting: Boolean,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    folder: Folder? = null,
    day: String? = null,
    /** While the notes are being arranged, a handle has the pin's corner. */
    handle: Boolean = false,
    /** Its next to-dos, to tick here, in place of the start of its text. */
    todos: (@Composable () -> Unit)? = null,
) {
    // The outline and the badges lie outside the fill, so they keep the theme's own colour.
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.squish(tilt = CardLean)) {
        SelectedInk(selected || active) {
            val strings = SheafTheme.strings
            val colors = MaterialTheme.colorScheme
            val highlighted = selected || active
            Card(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.largeIncreased)
                    .combinedClickable(
                        role = Role.Button,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onLongClickLabel = strings.noteActions,
                    )
                    .semantics(mergeDescendants = true) {
                        if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
                    },
                shape = MaterialTheme.shapes.largeIncreased,
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        highlighted -> colors.secondaryContainer
                        else -> noteWash(washColor(note))
                    },
                    contentColor = if (highlighted) colors.onSecondaryContainer else colors.onSurface,
                ),
                // While picking, a picked card is outlined too, so picked and not picked differ by more than a tint.
                border = if (selecting && selected) BorderStroke(2.dp, accent) else null,
            ) {
                // The card takes its cell's whole width, so the badges sit in its corners in either direction.
                Box(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth()) {
                        NotePicture(notes, note, Modifier.fillMaxWidth().aspectRatio(if (wide) 16f / 9f else 4f / 3f))
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Without a picture the badges sit over the title's line: it keeps clear of them.
                            val overTitle = note.thumbnail == null
                            Text(
                                noteName(note, strings),
                                style = rowTitleStyle(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(end = if (overTitle && (note.pinned || handle)) BadgeClearance else 0.dp),
                            )
                            val preview = rowPreview(note.underHeadline, note.tags)
                            if (note.details.locked) {
                                LockedLine()
                            } else if (todos != null) {
                                todos()
                            } else if (preview.isNotBlank()) {
                                Text(
                                    preview,
                                    style = MaterialTheme.typography.bodySmall.ownWay(LocalLayoutDirection.current),
                                    color = colors.onSurfaceVariant,
                                    maxLines = if (note.thumbnail != null) 3 else 7,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            // The time leads the meta line here too, as on every list row.
                            NoteMeta(note, folderName, strings, time, folder = folder, day = day)
                        }
                    }
                    if (handle) {
                        CardBadge(Modifier.align(Alignment.TopEnd)) {
                            Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    } else if (note.pinned) {
                        CardBadge(Modifier.align(Alignment.TopEnd)) {
                            Icon(Icons.Rounded.PushPin, contentDescription = strings.pinned, tint = accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        PickedBadge(selecting && selected)
    }
}

/** How far a card leans, in degrees, towards the corner it is pressed at. */
private const val CardLean = 2.5f

/** Room a card's title leaves for a corner badge: the badge's 32dp and its 8dp inset, less the card's padding. */
private val BadgeClearance = 28.dp

@Composable
private fun CardBadge(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.padding(8.dp).size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** What a list shows beside a note: the time of its last edit (or of its creation, when sorted that way). */
internal fun noteTime(note: NoteSummary, byCreated: Boolean, now: Long, zone: TimeZone, strings: SheafStrings): String =
    strings.stamp(stamp(if (byCreated) note.createdAt else note.updatedAt, now, zone))

/** The name of a note's folder, for the hint under it; null in that folder's own list. */
internal fun folderLabel(note: NoteSummary, folders: Map<FolderId, Folder>, hideFolder: FolderId?): String? =
    note.folder?.takeIf { it != hideFolder }?.let { folders[it]?.name }
