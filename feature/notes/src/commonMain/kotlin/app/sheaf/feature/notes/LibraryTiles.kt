// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import app.sheaf.core.designsystem.motion.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import app.sheaf.core.model.SidebarItem
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag
import kotlinx.datetime.plus
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import app.sheaf.core.designsystem.motion.animateColorAsState
import androidx.compose.animation.core.Spring
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.FittedLabel
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import app.sheaf.core.designsystem.motion.squish

/** One tile of the drawer: a smart view and what is in it just now. */
private class Tile(
    val view: NoteView,
    val label: String,
    val detail: String,
    val drop: DropKey? = null,
    val picture: String? = null,
    /** How far along it is, 0 to 1, as a ring in the corner; null for none. */
    val progress: Float? = null,
)

/**
 * The smart views as tiles, two to a line, each saying what it holds rather than only its name: how far the to-dos
 * have come, what today holds in the calendar, what is pinned, the newest picture, what still needs a folder. Notes dragged onto Pinned or Not in a
 * folder land there. An odd one out takes the whole line. [items] are the ones to show, in order.
 */
@Composable
internal fun LibraryTiles(
    notes: NoteRepository,
    library: List<NoteSummary>,
    counts: LibraryCounts,
    current: NoteView?,
    hasFolders: Boolean,
    onSelect: (NoteView) -> Unit,
    modifier: Modifier = Modifier,
    items: List<SidebarItem> = SidebarItem.entries.filter { it.isTile },
) {
    val strings = SheafTheme.strings
    val now by rememberNow()
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = dayOf(now, zone)
    val all = remember(library, counts, current, hasFolders, strings, today) {
        val open = library.sumOf { it.openTodos }
        val done = library.sumOf { it.doneTodos }
        val pinned = library.filter { it.pinned }
        buildList {
            add(Tile(NoteView.All, strings.allNotes, strings.noteCount(counts.all)))
            add(
                Tile(
                    NoteView.Todos,
                    strings.todos,
                    if (open > 0) strings.leftToDo(open) else strings.allDone,
                    progress = if (open + done > 0) done.toFloat() / (open + done) else null,
                ),
            )
            add(Tile(NoteView.Calendar, strings.calendar, strings.notesToday(library.count { dayOf(it.date, zone) == today })))
            val names = pinned.filter { it.headline.isNotBlank() }.map { noteName(it, strings) }
            add(Tile(NoteView.Pinned, strings.pinnedSection, if (names.isEmpty()) strings.nothingPinned.takeIf { pinned.isEmpty() } ?: strings.noteCount(pinned.size) else names.joinToString(PREVIEW_SEPARATOR), drop = DropKey.Pinned))
            if (counts.pictures > 0 || current == NoteView.Pictures) {
                add(Tile(NoteView.Pictures, strings.picturesView, strings.noteCount(counts.pictures), picture = library.filter { it.thumbnail != null }.maxByOrNull { it.updatedAt }?.thumbnail))
            }
            if (hasFolders) {
                add(Tile(NoteView.Unfiled, strings.notInFolder, if (counts.unfiled > 0) strings.toFile(counts.unfiled) else strings.allDone, drop = DropKey.Unfiled))
            }
        }
    }
    val tiles = items.mapNotNull { item -> all.find { it.view == item.view } }
    if (tiles.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TileGap)) {
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                pair.forEach { tile -> TileCard(tile, notes, tile.view == current, alone = pair.size == 1, Modifier.weight(1f)) { onSelect(tile.view) } }
            }
        }
    }
}

private val TileGap = 8.dp

@Composable
private fun TileCard(tile: Tile, notes: NoteRepository, selected: Boolean, alone: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val extras = SheafTheme.extras
    val over = tile.drop != null && isDropHovered(tile.drop)
    val grow by animateFloatAsState(if (over) 1.05f else 1f, spring(0.6f, Spring.StiffnessMediumLow), label = "tile")
    val fill by animateColorAsState(if (over) extras.dropTarget else if (selected) colors.secondaryContainer else extras.listContainer, label = "tile colour")
    val onPicture = tile.picture != null && !over
    val ink = if (onPicture) Color.White else if (over) extras.onDropTarget else if (selected) colors.onSecondaryContainer else colors.onSurface
    val quiet = if (onPicture) Color.White.copy(alpha = 0.86f) else if (over || selected) ink else colors.onSurfaceVariant
    Box(
        modifier
            .then(if (tile.drop != null) Modifier.noteDropTarget(tile.drop) else Modifier)
            .squish(tilt = 3f)
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .clip(MaterialTheme.shapes.large)
            .background(fill)
            .selectable(selected, role = Role.Tab, onClick = onClick),
    ) {
        if (onPicture) {
            NoteThumbnail(notes, tile.picture, size = null, modifier = Modifier.matchParentSize())
            Shade()
        }
        val icon = @Composable { Icon(viewIcon(tile.view, null, selected), contentDescription = null, tint = if (onPicture || over || selected) ink else colors.primary, modifier = Modifier.size(22.dp)) }
        val name = @Composable { mod: Modifier -> FittedLabel(tile.label, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), ink, mod) }
        val detail = @Composable { FittedLabel(tile.detail, MaterialTheme.typography.bodySmall, quiet, smallest = 10.5.sp) }
        // An odd tile out has the whole line, so it says it all on one.
        if (alone) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                icon()
                name(Modifier.weight(1f))
                detail()
            }
            return@Box
        }
        Column(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                icon()
                Spacer(Modifier.weight(1f))
                if (tile.progress != null) {
                    val turned by animateFloatAsState(tile.progress, label = "to-dos done")
                    CircularProgressIndicator(progress = { turned }, modifier = Modifier.size(22.dp), color = if (over || selected) ink else colors.primary, trackColor = quiet.copy(alpha = 0.24f), strokeWidth = 3.dp, gapSize = 2.dp)
                } else if (selected && onPicture) {
                    // On a picture the selected tile can't change colour, so it is marked.
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White))
                }
            }
            Spacer(Modifier.height(8.dp))
            name(Modifier)
            detail()
        }
    }
}

/** Darkens a picture enough for white words over it. */
@Composable
private fun BoxScope.Shade() {
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.34f), 1f to Color.Black.copy(alpha = 0.66f))))
}

/** One day of this week, and the notes about it, newest first. */
internal data class WeekDay(val date: LocalDate, val notes: List<NoteSummary>)

/** The seven days of the week [now] is in, from its first day [weekStart] (1 Monday to 7) on. */
internal fun weekDays(library: List<NoteSummary>, now: Long, zone: TimeZone, weekStart: Int): List<WeekDay> {
    val first = weekOf(dayOf(now, zone), weekStart)
    val byDay = notesByDay(library, zone)
    return List(7) { first.plus(DatePeriod(days = it)) }.map { WeekDay(it, byDay[it].orEmpty()) }
}

/**
 * This week as bars, as tall as the day was busy; the days are the calendar's, so both count the same notes. A finger
 * slid along them moves from day to day, and the notes of the day under it show below, so "what did I write on Tuesday"
 * is one slide and one tap. A tap picks a day too. The day folds away as easily as it opened: its foot is pulled up or
 * tapped, the same day is tapped again, or (the drawer's part) anything outside the strip is. The line over the bars
 * opens the calendar, on the picked day if there is one ([onCalendar], in days since 1970).
 *
 * [picked] is the open day, 0 to 6 from the week's first, or null.
 */
@Composable
internal fun WeekStrip(
    library: List<NoteSummary>,
    picked: Int?,
    onPick: (Int?) -> Unit,
    onOpen: (NoteId) -> Unit,
    onCalendar: (Long?) -> Unit,
    weekStart: Int,
    modifier: Modifier = Modifier,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val now by rememberNow()
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = dayOf(now, zone)
    val days = remember(library, today, weekStart) { weekDays(library, now, zone, weekStart) }
    val most = days.maxOf { it.notes.size }.coerceAtLeast(1)
    val slideTo by rememberUpdatedState { day: Int ->
        if (picked != day) {
            onPick(day)
            haptics.tick()
        }
    }
    val name = { day: WeekDay -> dayName(day.date, today, strings) }
    Column(modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(SheafTheme.extras.listContainer)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = strings.openCalendar) { onCalendar(picked?.let { days[it].date.toEpochDays() }) }
                .testTag("week:calendar")
                .heightIn(min = 48.dp)
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                picked?.let { name(days[it]) } ?: strings.yourWeek,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Text(
                strings.noteCount(picked?.let { days[it].notes.size } ?: days.sumOf { it.notes.size }),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 12.dp).pointerInput(rtl) {
                val at = { x: Float ->
                    val slot = (x / (size.width / 7f)).toInt().coerceIn(0, 6)
                    if (rtl) 6 - slot else slot
                }
                detectHorizontalDragGestures(onDragStart = { slideTo(at(it.x)) }) { change, _ ->
                    change.consume()
                    slideTo(at(change.position.x))
                }
            },
        ) {
            days.forEachIndexed { index, day ->
                val on = picked == index
                val isToday = day.date == today
                val share by animateFloatAsState(day.notes.size.toFloat() / most, spring(0.7f, Spring.StiffnessMediumLow), label = "day")
                val bar by animateColorAsState(if (on || (picked == null && isToday)) colors.primary else colors.primary.copy(alpha = if (picked == null) 0.42f else 0.24f), label = "day colour")
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onPick(index.takeIf { !on }) }
                        .semantics(mergeDescendants = true) {
                            contentDescription = strings.calendarHolds(name(day), strings.noteCount(day.notes.size), isToday)
                            selected = on
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.height(WeekBar), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.width(20.dp).height(if (day.notes.isEmpty()) 5.dp else 10.dp + (WeekBar - 10.dp) * share).clip(CircleShape).background(if (day.notes.isEmpty() && !on) colors.outlineVariant else bar))
                    }
                    Text(
                        strings.weekdayLetter(day.date.dayOfWeek.isoDayNumber),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isToday || on) FontWeight.Bold else FontWeight.Medium),
                        color = if (on || isToday) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        OpenDay(picked, onFold = { onPick(null) }) { index -> DayNotes(days[index], onOpen, onCalendar) }
    }
}

/**
 * The part under the bars that opens for a [picked] day. It follows a finger that pulls its foot up, and lets go of the
 * day once it is pulled far enough or quickly enough; one day gives way to another without closing in between.
 */
@Composable
private fun OpenDay(picked: Int?, onFold: () -> Unit, day: @Composable (Int) -> Unit) {
    val strings = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    // How much of it shows, 0 to 1.
    val open = remember { Animatable(if (picked == null) 0f else 1f) }
    var height by remember { mutableIntStateOf(0) }
    LaunchedEffect(picked == null) { open.animateTo(if (picked == null) 0f else 1f, spatial) }
    // Kept while it folds away, when no day is picked any more.
    val last = remember { mutableStateOf(picked) }.also { state -> if (picked != null) state.value = picked }.value ?: return
    if (picked == null && open.value <= 0.001f && !open.isRunning) return
    Column(
        Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
            val placed = measurable.measure(constraints)
            height = placed.height
            layout(placed.width, (placed.height * open.value.coerceAtLeast(0f)).roundToInt()) { placed.place(0, 0) }
        }.graphicsLayer { alpha = (open.value * 1.4f - 0.4f).coerceIn(0f, 1f) },
    ) {
        AnimatedContent(last, transitionSpec = { fadeIn(tween(160, 40)) togetherWith fadeOut(tween(90)) using SizeTransform(clip = true) }, label = "day") { day(it) }
        Box(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .draggable(
                    rememberDraggableState { by -> scope.launch { if (height > 0) open.snapTo((open.value + by / height).coerceIn(0f, 1f)) } },
                    Orientation.Vertical,
                    onDragStopped = { speed -> if (open.value < FOLD_FROM || speed < -FOLD_SPEED) onFold() else open.animateTo(1f, spatial) },
                )
                .clickable(role = Role.Button, onClickLabel = strings.foldDay, onClick = onFold)
                .semantics { contentDescription = strings.foldDay },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
    }
}

/** What a day of the week holds: its first notes, and the way to the rest in the calendar. */
@Composable
private fun DayNotes(day: WeekDay, onOpen: (NoteId) -> Unit, onCalendar: (Long?) -> Unit) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        if (day.notes.isEmpty()) {
            Text(strings.nothingThatDay, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp))
        }
        day.notes.take(DAY_NOTES).forEach { note ->
            Row(
                Modifier.fillMaxWidth().squish().clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { onOpen(note.id) }.heightIn(min = 44.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (note.details.locked) {
                    Icon(Icons.Rounded.Lock, contentDescription = strings.lockedPreview, tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
                } else {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(colors.primary))
                }
                Text(noteName(note, strings), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        if (day.notes.size > DAY_NOTES) {
            Text(strings.moreNotes(day.notes.size - DAY_NOTES), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClickLabel = strings.openCalendar) { onCalendar(day.date.toEpochDays()) }.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 8.dp, vertical = 10.dp))
        }
    }
}

/**
 * Runs [onTap] for a tap anywhere in this but on [except]. Nothing is taken from what was tapped: it still gets its
 * tap. A scroll or a hold is not a tap.
 */
internal fun Modifier.onTapOutside(except: () -> LayoutCoordinates?, onTap: () -> Unit): Modifier = composed {
    val inside by rememberUpdatedState(except)
    val tapped by rememberUpdatedState(onTap)
    var here by remember { mutableStateOf<LayoutCoordinates?>(null) }
    onPlaced { here = it }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
            val from = here?.takeIf { it.isAttached } ?: return@awaitEachGesture
            val kept = inside()?.takeIf { it.isAttached }?.let { from.localBoundingBoxOf(it) }
            if (kept?.contains(up.position) != true) tapped()
        }
    }
}

/** Pulled up to less than this much of itself, an open day folds away when let go. */
private const val FOLD_FROM = 0.7f

/** Or at this speed, in pixels a second, however far. */
private const val FOLD_SPEED = 600f

/** The tallest bar of the week. */
private val WeekBar = 40.dp

/** The notes a picked day lists. */
private const val DAY_NOTES = 4
