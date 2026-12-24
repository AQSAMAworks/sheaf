// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.FittedLabel
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.contrastRatio
import app.sheaf.core.designsystem.noteFill
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.flow.drop
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.number
import kotlinx.datetime.yearMonth
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import app.sheaf.core.designsystem.motion.squish

/**
 * The top of the calendar, over the notes of the day or month it shows: the month's name, which opens the months of
 * the year; its days on a card, filled by how much was written on each and in the notes' own colours; and a line
 * that says what is listed under it, with the way back to today and a new note on the picked day.
 *
 * The month turns by a swipe, the buttons, Page Up and Page Down, and the wheel while [wheelTurns] (the list is at its
 * top, so the wheel isn't scrolling it). With the days focused the arrows walk along them, and Enter picks the whole
 * month again. [takeFocus] gives them the keyboard as the calendar opens, for a window with one.
 */
@Composable
internal fun CalendarLead(
    state: CalendarState,
    days: Map<LocalDate, List<NoteSummary>>,
    folders: Map<FolderId, Folder>,
    weekStart: Int,
    today: LocalDate,
    shown: Int,
    loaded: Boolean,
    onNewNote: () -> Unit,
    wheelTurns: () -> Boolean,
    takeFocus: Boolean,
    modifier: Modifier = Modifier,
) {
    val marks = remember(days, folders) { days.mapValues { (_, notes) -> dayMarks(notes, folders) } }
    Column(modifier.fillMaxWidth()) {
        CalendarTitle(state, today)
        AnimatedContent(
            targetState = state.choosing,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() },
            label = "calendar",
            modifier = Modifier.padding(horizontal = Gutter).clip(MaterialTheme.shapes.extraLarge).background(SheafTheme.extras.listContainer),
        ) { choosing ->
            if (choosing) YearPage(state, days, today) else MonthPager(state, marks, weekStart, today, wheelTurns, takeFocus)
        }
        ListedLine(state, today, shown, loaded, onNewNote)
    }
}

/** The month (or, with the months open, the year) as the page's title, and the buttons that turn it. */
@Composable
private fun CalendarTitle(state: CalendarState, today: LocalDate) {
    val strings = SheafTheme.strings
    val month = state.month(today)
    val step = if (state.choosing) 12 else 1
    val turn by animateFloatAsState(if (state.choosing) 180f else 0f, label = "months arrow")
    Row(Modifier.fillMaxWidth().padding(start = Gutter - 4.dp, end = Gutter - 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button, onClickLabel = if (state.choosing) strings.backToDays else strings.chooseMonth) { state.choosing = !state.choosing }
                    .semantics(mergeDescendants = true) {
                        heading()
                        stateDescription = if (state.choosing) strings.expanded else strings.collapsed
                    }
                    .testTag("calendar:month")
                    .heightIn(min = 48.dp)
                    .padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FittedLabel(
                    if (state.choosing) month.year.toString() else monthTitle(month, strings),
                    MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                    MaterialTheme.colorScheme.onSurface,
                    Modifier.weight(1f, fill = false),
                    smallest = 16.sp,
                )
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.graphicsLayer { rotationZ = turn })
            }
        }
        IconButton(onClick = { state.turnTo(state.page(today) - step) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = if (state.choosing) strings.previousYear else strings.previousMonth)
        }
        IconButton(onClick = { state.turnTo(state.page(today) + step) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = if (state.choosing) strings.nextYear else strings.nextMonth)
        }
    }
}

/** The height of a day, a touch target at least, growing with large text. */
@Composable
private fun dayHeight(): Dp = 48.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

@Composable
private fun MonthPager(
    state: CalendarState,
    marks: Map<LocalDate, DayMarks>,
    weekStart: Int,
    today: LocalDate,
    wheelTurns: () -> Boolean,
    takeFocus: Boolean,
) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val page = state.page(today)
    val pager = remember { PagerState(page) { MONTH_PAGES } }
    val now by rememberUpdatedState(today)
    // A swipe turns the calendar as soon as the pager knows where it will land; anything else turns the pager.
    LaunchedEffect(pager) {
        snapshotFlow { pager.targetPage }.drop(1).collect { to ->
            if (to != state.page(now)) {
                haptics.tick()
                state.turnTo(to)
            }
        }
    }
    LaunchedEffect(page) { if (pager.targetPage != page) pager.animateScrollToPage(page) }

    // The keyboard's place is drawn once a key is used, not after a click.
    var keyed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Once as the calendar opens, and not each time it scrolls back into sight.
        if (takeFocus && !state.greeted) state.takeKeys()
        state.greeted = true
    }
    fun key(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        when (event.key) {
            Key.DirectionLeft -> state.step(if (rtl) 1 else -1, today)
            Key.DirectionRight -> state.step(if (rtl) -1 else 1, today)
            Key.DirectionUp -> state.step(-7, today)
            Key.DirectionDown -> state.step(7, today)
            Key.MoveHome -> state.pick(today)
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> state.pick(if (state.day == null) state.cursor(today) else null)
            else -> return false
        }
        keyed = true
        return true
    }

    val height = dayHeight()
    val turns by rememberUpdatedState(wheelTurns)
    val turnBy by rememberUpdatedState { months: Int -> state.turnTo(state.page(today) + months) }
    Column(
        Modifier
            .fillMaxWidth()
            .focusRequester(state.keys)
            .onFocusChanged {
                state.focused = it.isFocused
                if (!it.isFocused) keyed = false
            }
            .onKeyEvent { key(it) }
            .focusable()
            .semantics { contentDescription = monthTitle(state.month(today), strings) }
            .testTag("calendar:days")
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var gathered = 0f
                    var turned = 0L
                    var scrolled = 0L
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Scroll) continue
                        val now = event.changes.first().uptimeMillis
                        val by = event.changes.fold(androidx.compose.ui.geometry.Offset.Zero) { sum, change -> sum + change.scrollDelta }
                        if (abs(by.x) > abs(by.y)) continue // sideways, the pager's own
                        if (!turns()) {
                            scrolled = now
                            continue
                        }
                        event.changes.forEach { it.consume() }
                        // The wheel that has just brought the list to its top goes on turning for a moment: not a wish to leave the month.
                        if (now - scrolled < WHEEL_REST_MS) {
                            scrolled = now
                            continue
                        }
                        gathered += by.y
                        if (abs(gathered) >= 1f && now - turned >= WHEEL_TURN_MS) {
                            turnBy(if (gathered > 0) 1 else -1)
                            turned = now
                            gathered = 0f
                        }
                    }
                }
            }
            .padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        // Every day says its own weekday aloud, so the letters over them are for the eye alone.
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clearAndSetSemantics { }) {
            weekdays(weekStart).forEach { weekday ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(strings.weekdayLetter(weekday), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        HorizontalPager(
            state = pager,
            key = { it },
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().layout { measurable, constraints ->
                // Four to six weeks: the card grows and shrinks with the finger rather than jumping once the month has turned.
                val at = pager.currentPage + pager.currentPageOffsetFraction
                val from = floor(at).toInt()
                val rows = { month: Int -> monthWeeks(pageMonth(month), weekStart).size }
                val tall = rows(from) + (rows(from + 1) - rows(from)) * (at - from)
                val px = (height.toPx() * tall).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, px))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
        ) { shown ->
            val month = pageMonth(shown)
            val weeks = remember(month, weekStart) { monthWeeks(month, weekStart) }
            Column(Modifier.fillMaxWidth()) {
                weeks.forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            if (date == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                DayCell(
                                    date = date,
                                    marks = marks[date],
                                    today = date == today,
                                    picked = date == state.day,
                                    atKeys = keyed && state.focused && date == state.cursor(today),
                                    label = strings.calendarHolds(dayName(date, today, strings), strings.noteCount(marks[date]?.count ?: 0), date == today),
                                    height = height,
                                ) {
                                    keyed = false
                                    state.pick(date.takeIf { it != state.day })
                                    state.takeKeys()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** How long the wheel must have rested from scrolling the list before it turns months, and how often it then does. */
private const val WHEEL_REST_MS = 400L
private const val WHEEL_TURN_MS = 180L

private val DayShape = RoundedCornerShape(16.dp)

/**
 * One day. It is filled the more strongly the more notes it holds, in bands of their colours when they have any, and
 * shows the emoji of one under its number. Today is outlined, and the picked day is solid.
 */
@Composable
private fun RowScope.DayCell(
    date: LocalDate,
    marks: DayMarks?,
    today: Boolean,
    picked: Boolean,
    atKeys: Boolean,
    label: String,
    height: Dp,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val card = SheafTheme.extras.listContainer
    val strength = fillStrength(marks?.count ?: 0)
    val own = marks?.colors.orEmpty().mapNotNull { noteFill(it) }
    val fills = when {
        picked -> listOf(colors.primary)
        marks == null -> emptyList()
        else -> own.ifEmpty { listOf(colors.primaryContainer) }.map { it.copy(alpha = strength).compositeOver(card) }
    }
    val ink = when {
        picked -> colors.onPrimary
        fills.any { contrastRatio(colors.onSurface, it) < 4.5 } -> colors.onPrimaryContainer
        today -> colors.primary.takeIf { ink -> fills.all { contrastRatio(ink, it) >= 4.5 } } ?: colors.onSurface
        marks == null -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    val press = remember { MutableInteractionSource() }
    // The whole cell answers a finger; the fill stops short of it, so neighbours stay apart. Keys walk the days as one.
    Box(
        Modifier
            .weight(1f)
            .height(height)
            .squish(depth = 2.dp)
            .focusProperties { canFocus = false }
            .selectable(picked, interactionSource = press, indication = null, role = Role.Button, onClick = onClick)
            .dayLabel(label)
            .testTag("day:$date")
            .padding(2.dp)
            .clip(DayShape)
            .then(if (fills.isEmpty()) Modifier else Modifier.background(bands(fills)))
            .then(if (today && !picked) Modifier.border(2.dp, colors.primary, DayShape) else Modifier)
            .then(if (atKeys && !(today && !picked)) Modifier.border(3.dp, colors.tertiary, DayShape) else Modifier)
            .indication(press, ripple()),
        contentAlignment = Alignment.Center,
    ) {
        val weight = if (today || picked) FontWeight.Bold else if (marks != null) FontWeight.SemiBold else FontWeight.Normal
        if (marks?.emoji == null) {
            Text(date.day.toString(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = weight), color = ink, maxLines = 1)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(date.day.toString(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = weight, lineHeight = 13.sp), color = ink, maxLines = 1)
                Text(marks.emoji, fontSize = 17.sp, lineHeight = 21.sp, maxLines = 1)
            }
        }
    }
}

/** The number and the emoji are said as part of the day's own [label]. */
private fun Modifier.dayLabel(label: String): Modifier = semantics(mergeDescendants = true) { contentDescription = label }

/** [colors] side by side in equal bands with clean edges, like the edges of a few sheets held together. */
private fun bands(colors: List<Color>): Brush {
    if (colors.size == 1) return SolidColor(colors.single())
    val width = 1f / colors.size
    return Brush.horizontalGradient(*colors.flatMapIndexed { i, color -> listOf(i * width to color, (i + 1) * width to color) }.toTypedArray())
}

/** The twelve months of a year, each filled by how much it holds, under a strip of the years to go straight to one. */
@Composable
private fun YearPage(state: CalendarState, days: Map<LocalDate, List<NoteSummary>>, today: LocalDate) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val card = SheafTheme.extras.listContainer
    val shown = state.month(today)
    val counts = remember(days) { days.entries.groupBy({ it.key.yearMonth }, { it.value.size }).mapValues { it.value.sum() } }
    val written = remember(days) { days.keys.mapTo(HashSet()) { it.year } }
    // A month is measured against the fullest one of its year: what makes a day full is nothing to a month.
    val most = (1..12).maxOf { counts[YearMonth(shown.year, it)] ?: 0 }.coerceAtLeast(1)
    val years = rememberLazyListState((shown.year - FIRST_YEAR - 2).coerceAtLeast(0))
    LaunchedEffect(shown.year) {
        val at = shown.year - FIRST_YEAR
        val seen = years.layoutInfo.visibleItemsInfo
        if (seen.isNotEmpty() && (at <= seen.first().index || at >= seen.last().index)) years.animateScrollToItem((at - 2).coerceAtLeast(0))
    }
    Column(Modifier.fillMaxWidth().padding(8.dp).testTag("calendar:year"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyRow(state = years, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            items(LAST_YEAR - FIRST_YEAR + 1, key = { it }) { index ->
                val year = FIRST_YEAR + index
                val on = year == shown.year
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 64.dp)
                        .squish()
                        .clip(CircleShape)
                        .background(if (on) colors.secondaryContainer else Color.Transparent)
                        .selectable(on, role = Role.Tab) { state.turnTo(monthPage(YearMonth(year, shown.month.number))) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        year.toString(),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (on || year in written) FontWeight.Bold else FontWeight.Normal),
                        color = if (on) colors.onSecondaryContainer else if (year in written) colors.onSurface else colors.onSurfaceVariant,
                    )
                }
            }
        }
        (1..12).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { number ->
                    val month = YearMonth(shown.year, number)
                    val count = counts[month] ?: 0
                    val on = month == shown
                    val now = month == today.yearMonth
                    val fill = if (on) colors.primary else if (count == 0) card else colors.primaryContainer.copy(alpha = 0.35f + 0.65f * count / most).compositeOver(card)
                    val ink = if (on) colors.onPrimary else if (contrastRatio(colors.onSurface, fill) >= 4.5) colors.onSurface else colors.onPrimaryContainer
                    Column(
                        Modifier
                            .weight(1f)
                            .squish()
                            .clip(DayShape)
                            .background(fill)
                            .then(if (now && !on) Modifier.border(2.dp, colors.primary, DayShape) else Modifier)
                            .selectable(on, role = Role.Button) {
                                state.turnTo(monthPage(month))
                                state.choosing = false
                                // The keyboard goes on from the days of the month it chose.
                                state.greeted = false
                            }
                            .semantics(mergeDescendants = true) { contentDescription = strings.calendarHolds(monthTitle(month, strings), strings.noteCount(count), today = false) }
                            .heightIn(min = 60.dp)
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        FittedLabel(strings.monthName(number), MaterialTheme.typography.labelLarge, ink)
                        if (count > 0) Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = ink)
                    }
                }
            }
        }
    }
}

/** What the notes under the calendar are: the picked day by name, or how many the month has. */
@Composable
private fun ListedLine(state: CalendarState, today: LocalDate, shown: Int, loaded: Boolean, onNewNote: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val day = state.day
    val away = state.month(today) != today.yearMonth || (day != null && day != today)
    Row(
        Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter - 4.dp, top = 8.dp).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            if (day != null) FittedLabel(dayName(day, today, strings), MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), colors.onSurface, Modifier.semantics { heading() }, smallest = 12.sp)
            // Nothing is said of the notes before they have been read.
            val line = when {
                !loaded -> ""
                shown > 0 -> strings.noteCount(shown)
                day != null -> strings.nothingThatDay
                else -> strings.nothingThisMonth
            }
            Text(line, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        AnimatedVisibility(away, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
            TextButton(
                onClick = {
                    state.pick(today)
                    state.takeKeys()
                },
                modifier = Modifier.testTag("calendar:today"),
            ) { Text(strings.goToToday, maxLines = 1) }
        }
        if (day != null) {
            FilledTonalIconButton(onClick = onNewNote, modifier = Modifier.testTag("calendar:new")) {
                Icon(Icons.Rounded.Add, contentDescription = strings.newNoteOnDay)
            }
        }
    }
}
