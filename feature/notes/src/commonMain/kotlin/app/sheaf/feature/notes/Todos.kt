// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.material3.ripple
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.indication
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.text
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.graphics.graphicsLayer
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.doneLine
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import kotlin.time.Clock
import app.sheaf.core.designsystem.motion.pop
import app.sheaf.core.designsystem.rememberPaintTicks
import app.sheaf.core.designsystem.paintTicks
import app.sheaf.core.designsystem.paintBox
import app.sheaf.core.designsystem.noteWash
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SelectedInk
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.toggle
import app.sheaf.core.designsystem.motion.sizeSpec
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.Folder
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.TodoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The to-dos ticked from the library while a list is on screen. A ticked one keeps its place, struck through, until
 * the list goes away, and its note keeps its card even with nothing left to do, so nothing jumps from under a
 * finger and a slip is undone by tapping again.
 */
@Stable
internal class TodoTicks(private val notes: NoteRepository, private val scope: CoroutineScope, private val toBottom: () -> Boolean) {
    /** The to-dos last read of each note, so a card that scrolls back in is whole at once. */
    val read = HashMap<NoteId, List<TodoItem>>()

    /** Notes with a to-do ticked a moment ago that is still on show in its card, though it may have been the last. */
    private val lingering = mutableStateMapOf<NoteId, Int>()

    /** When the notes ticked here were last edited before that: ticking a box in a list doesn't send its note to the top. */
    private val edited = mutableStateMapOf<NoteId, Long>()
    private var latest: Map<NoteId, Long> = emptyMap()

    /** When the last tick here in each note was through: one edited after that was written in, and goes by it. */
    private val through = HashMap<NoteId, Long>()

    /** The notes a tick is being written to, by how many. */
    private val writing = HashMap<NoteId, Int>()

    /** The edit [note] goes by in the list, when that isn't its last, [updatedAt]: one that only ticked a box here. */
    private fun before(note: NoteId, updatedAt: Long): Long? = edited[note]?.takeIf { note in writing || updatedAt <= (through[note] ?: Long.MAX_VALUE) }

    /** [list] with the notes ticked here where they were, in a list that goes by when notes were edited ([byEdit]). */
    fun steady(list: List<NoteSummary>, byEdit: Boolean): List<NoteSummary> {
        latest = list.associate { it.id to it.updatedAt }
        if (edited.isEmpty() || list.none { it.id in edited }) return list
        val kept = list.map { note -> before(note.id, note.updatedAt)?.let { note.copy(updatedAt = it) } ?: note }
        return if (byEdit) kept.sortedByDescending { it.updatedAt } else kept
    }

    /** The list is left for a note: from now on it goes by what was really edited last. */
    fun letGo() = edited.clear()

    /** Whether [note] shows to-dos on its card: some are left, or the last one was ticked just now. */
    fun onCard(note: NoteSummary): Boolean = note.id in lingering || note.openTodos > 0

    /** How often a tick was written here so far: what was read of a note while that changed is of no use to [heard]. */
    var writes = 0
        private set

    /**
     * [note] was read, and has these [items]. What was ticked here holds until the note says otherwise: unticked in its
     * editor or on another device, a to-do is open here too.
     */
    fun heard(note: NoteSummary, items: List<TodoItem>) {
        read[note.id] = items
        if (note.id !in writing) {
            items.filter { item -> touched[item.block].let { it != null && it != item.checked } }.forEach {
                touched.remove(it.block)
                settled.remove(it.block)
            }
        }
    }

    /** What each to-do touched here was last set to. */
    private val touched = mutableStateMapOf<BlockId, Boolean>()

    /** When those ticked here were ticked. */
    private val times = HashMap<BlockId, Long>()

    /** Each note's to-dos in the order they first came here, so one that moves in its note stays under the finger. */
    private val places = HashMap<NoteId, List<BlockId>>()

    /** The notes on show, in the order they first came: a note doesn't move up because it was just ticked. */
    var shown by mutableStateOf(emptyList<NoteSummary>())
        private set
    private val held = HashSet<NoteId>()

    /** To-dos ticked a moment ago and since let go by a pinned card, which has room for only what is next. */
    private val settled = mutableStateMapOf<BlockId, Unit>()

    /**
     * [list] has the notes with something left to do. One whose last to-do was ticked here has left it and stays on show, as
     * it is in [library] now: it is all of the notes, or null while they aren't read yet.
     */
    fun take(list: List<NoteSummary>, library: List<NoteSummary>?) {
        val fresh = list.associateBy { it.id }
        val finished = library?.filter { it.id in held && it.openTodos + it.doneTodos > 0 }?.associateBy { it.id }
        val stay = shown.mapNotNull { old -> fresh[old.id] ?: if (finished == null) old.takeIf { it.id in held } else finished[old.id] }
        val known = stay.mapTo(HashSet()) { it.id }
        shown = stay + list.filter { it.id !in known }
    }

    /** [items] of [note] with those already on show where they were, and new ones after them. */
    fun inPlace(note: NoteId, items: List<TodoItem>): List<TodoItem> {
        val known = places[note]
        val order = if (known == null || note !in held) {
            items
        } else {
            val at = known.withIndex().associate { (i, id) -> id to i }
            items.sortedBy { at[it.block] ?: known.size }
        }
        places[note] = order.map { it.block }
        return order
    }

    fun done(item: TodoItem): Boolean = touched[item.block] ?: item.checked

    /** When [item] was done: as its note says, or as it was ticked here while the note doesn't say so yet. */
    fun doneAt(item: TodoItem): Long? = if (item.checked) item.doneAt else times[item.block]

    /** Whether [item] belongs in a list of what is left: still open, or ticked here just now. */
    fun shows(item: TodoItem): Boolean = !item.checked || item.block in touched

    /** The next [count] to-dos of a pinned card: one ticked on it stays struck through a moment, then makes room. */
    fun next(items: List<TodoItem>, count: Int): List<TodoItem> = items.filter { shows(it) && it.block !in settled }.take(count)

    fun set(note: NoteId, item: TodoItem, done: Boolean) = set(note, listOf(item), done)

    /** Sets several to-dos of one note at once, as one step in its history. */
    fun set(note: NoteId, items: List<TodoItem>, done: Boolean) {
        val before = items.associate { it.block to touched[it.block] }
        items.forEach { touched[it.block] = done }
        if (done) items.forEach { times[it.block] = Clock.System.now().toEpochMilliseconds() }
        held += note
        latest[note]?.let { if (before(note, it) == null) edited[note] = it }
        writing[note] = (writing[note] ?: 0) + 1
        writes++
        scope.launch {
            lingering[note] = (lingering[note] ?: 0) + 1
            try {
                try {
                    through[note] = notes.tick(note, items.map { it.block }, done, toBottom())
                } finally {
                    writes++
                    val more = (writing[note] ?: 1) - 1
                    if (more > 0) writing[note] = more else writing.remove(note)
                }
                if (done) {
                    delay(SETTLE_MS)
                    items.forEach { if (touched[it.block] == true) settled[it.block] = Unit }
                } else {
                    items.forEach { settled.remove(it.block) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // It didn't take, so it doesn't show as done.
                before.forEach { (block, was) -> if (was == null) touched.remove(block) else touched[block] = was }
            } finally {
                val left = (lingering[note] ?: 1) - 1
                if (left > 0) lingering[note] = left else lingering.remove(note)
            }
        }
    }
}

/** How long a to-do ticked on a pinned card stays there, struck through, before the next one takes its place. */
private const val SETTLE_MS = 1_200L

/** The to-dos of [note], read again whenever it changes; null until the first read. */
@Composable
internal fun rememberTodos(notes: NoteRepository, note: NoteSummary, ticks: TodoTicks? = null): List<TodoItem>? {
    var items by remember(note.id) { mutableStateOf(ticks?.read?.get(note.id)) }
    LaunchedEffect(note.id, note.updatedAt, note.openTodos, note.doneTodos) {
        try {
            var writes: Int?
            do {
                writes = ticks?.writes
                val fresh = notes.todos(note.id)
                items = fresh
            } while (writes != ticks?.writes)
            items?.let { ticks?.heard(note, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (items == null) items = emptyList()
        }
    }
    return items
}

/**
 * The next [count] to-dos of [note] under its title in a list, ticked right there. The lines have their room before the
 * note is read, so nothing below them moves.
 */
@Composable
internal fun CardTodos(note: NoteSummary, notes: NoteRepository, ticks: TodoTicks, count: Int, enabled: Boolean, modifier: Modifier = Modifier) {
    val items = rememberTodos(notes, note, ticks)?.let { all -> remember(all) { ticks.inPlace(note.id, all) } }?.let { ticks.next(it, count) }
    Column(modifier.fillMaxWidth()) {
        if (items == null) {
            Spacer(Modifier.height(CompactTodo * minOf(count, note.openTodos)))
        } else {
            items.forEach { item ->
                key(item.block) {
                    TodoLine(item, ticks.done(item), onSet = { ticks.set(note.id, item, it) }, maxLines = 1, enabled = enabled, gap = 10.dp, compact = true)
                }
            }
        }
    }
}

/** How tall a to-do is on a card, where several share little room. */
private val CompactTodo = 40.dp

/**
 * One to-do to tick in place. The whole line is the target; [box] goes on its checkbox. A [compact] one stands on a card that
 * opens its note when tapped, so there only the box ticks, with the room around it, and its words are the card's.
 */
@Composable
internal fun TodoLine(item: TodoItem, done: Boolean, onSet: (Boolean) -> Unit, modifier: Modifier = Modifier, maxLines: Int = 3, enabled: Boolean = true, gap: Dp = 12.dp, box: Modifier = Modifier, compact: Boolean = false, doneAt: Long? = null) {
    val haptics = LocalHapticFeedback.current
    val set = { on: Boolean ->
        haptics.toggle(on)
        onSet(on)
    }
    if (compact) {
        Box(modifier.fillMaxWidth()) {
            TodoWords(item, done, maxLines, gap, box, Modifier.heightIn(min = CompactTodo), compact = true, doneAt)
            if (enabled) {
                // The press shows round the box and not on the words, which open the note.
                val touch = remember { MutableInteractionSource() }
                Box(Modifier.size(CompactTodo + 8.dp, CompactTodo).toggleable(done, touch, indication = null, role = Role.Checkbox, onValueChange = set).semantics { text = AnnotatedString(item.text) })
                Box(Modifier.size(20.dp, CompactTodo).indication(touch, ripple(bounded = false, radius = 20.dp)))
            }
        }
    } else {
        TodoWords(item, done, maxLines, gap, box, modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).toggleable(done, enabled = enabled, role = Role.Checkbox, onValueChange = set).heightIn(min = 48.dp), compact = false, doneAt)
    }
}

@Composable
private fun TodoWords(item: TodoItem, done: Boolean, maxLines: Int, gap: Dp, box: Modifier, modifier: Modifier, compact: Boolean, doneAt: Long?) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        Checkbox(checked = done, onCheckedChange = null, modifier = box.pop(done), colors = CheckboxDefaults.colors(uncheckedColor = colors.onSurfaceVariant))
        Column(Modifier.weight(1f)) {
            Text(
                item.text,
                style = (if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge).copy(textDecoration = if (done) TextDecoration.LineThrough else null).ownWay(LocalLayoutDirection.current),
                color = if (done) SheafTheme.extras.checkedText else colors.onSurface,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (done && doneAt != null) {
                Text(SheafTheme.strings.doneLine(doneAt), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** How far a checklist has come: a small ring and "1/4". */
@Composable
internal fun TodoProgress(done: Int, total: Int, modifier: Modifier = Modifier, ink: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val strings = SheafTheme.strings
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = strings.todosDone(done, total) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CircularProgressIndicator(
            progress = { if (total == 0) 0f else done.toFloat() / total },
            modifier = Modifier.size(16.dp),
            // From the text beside it, so the ring shows whole on any card, with nothing done as well.
            trackColor = ink.copy(alpha = .28f),
            strokeWidth = 2.5.dp,
            gapSize = 2.dp,
        )
        Text(strings.todoProgress(done, total), style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
    }
}

/** The To-dos view: a card for each note with something left to do, its open to-dos ticked right there. */
internal fun LazyListScope.todoCards(
    ticks: TodoTicks,
    card: @Composable LazyItemScope.(NoteSummary) -> Unit,
) {
    items(ticks.shown, key = { it.id.value }, contentType = { "todos" }) { note -> card(note) }
}

/**
 * A note's to-dos on a card. With [onPaint] a slide down its boxes ticks several at once, and [onPaint] gets the ones to
 * set (the `PaintTicks` experiment).
 */
@Composable
internal fun TodoCard(
    note: NoteSummary,
    notes: NoteRepository,
    ticks: TodoTicks,
    folder: Folder?,
    selecting: Boolean,
    selected: Boolean,
    active: Boolean,
    onOpen: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPaint: ((List<TodoItem>, Boolean) -> Unit)? = null,
    /** Whether a done one says when it was done. */
    dates: Boolean,
) {
    // The outline and the badges lie outside the fill, so they keep the theme's own colour.
    val accent = MaterialTheme.colorScheme.primary
    SelectedInk(selected || active) {
        val strings = SheafTheme.strings
        val colors = MaterialTheme.colorScheme
        val every = rememberTodos(notes, note, ticks)?.let { all -> remember(all) { ticks.inPlace(note.id, all) } }
        val items = every?.filter(ticks::shows)
        val finished = every?.filterNot(ticks::shows)?.sortedByDescending { it.doneAt ?: 0L }.orEmpty()
        var past by rememberSaveable(note.id.value) { mutableStateOf(false) }
        var all by rememberSaveable(note.id.value) { mutableStateOf(false) }
        var room by rememberSaveable(note.id.value) { mutableStateOf(DONE_SHOWN) }
        val highlighted = selected || active
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = if (highlighted) colors.secondaryContainer else noteWash(washColor(note)),
                contentColor = if (highlighted) colors.onSecondaryContainer else colors.onSurface,
            ),
            border = if (selecting && selected) BorderStroke(2.dp, accent) else null,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(role = Role.Button, onClick = onOpen, onLongClick = onLongClick, onLongClickLabel = strings.noteActions)
                    .semantics(mergeDescendants = true) {
                        if (selecting) stateDescription = if (selected) strings.selected else strings.notSelected
                    }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    selecting -> SelectionMark(selected)
                    folder != null -> FolderGlyph(folder, selected = true)
                    else -> Icon(Icons.AutoMirrored.Outlined.Notes, contentDescription = null, tint = colors.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    Text(noteName(note, strings), style = rowTitleStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (folder != null) {
                        Text(folder.name, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                TodoProgress(note.doneTodos, note.openTodos + note.doneTodos)
            }
            if (!items.isNullOrEmpty() || finished.isNotEmpty()) {
                val open = items.orEmpty()
                // One past the limit shows as itself: a button standing for a single to-do would take its place.
                val folds = open.size > TODOS_FOLDED + 1
                val paint = if (onPaint != null && !selecting) rememberPaintTicks<BlockId>() else null
                Column(
                    Modifier.animateContentSize(sizeSpec())
                        // A longer hold on a card lifts the note.
                        .paintTicks(paint, isDone = { key -> open.any { it.block == key && ticks.done(it) } }, holdIsTaken = true) { keys, done ->
                            onPaint?.invoke(keys.mapNotNull { key -> open.firstOrNull { it.block == key } }, done)
                        }
                        .padding(start = 18.dp, end = 8.dp, bottom = 8.dp),
                ) {
                    (if (folds && !all) open.take(TODOS_FOLDED) else open).forEach { item ->
                        val done = ticks.done(item)
                        TodoLine(
                            item,
                            paint?.shown(item.block, done) ?: done,
                            onSet = { ticks.set(note.id, item, it) },
                            enabled = !selecting,
                            modifier = Modifier.padding(start = (item.depth * 20).dp),
                            box = Modifier.paintBox(paint, item.block),
                            doneAt = if (dates) ticks.doneAt(item) else null,
                        )
                    }
                    if (folds) {
                        TextButton(onClick = { all = !all }) {
                            Text(if (all) strings.showFewer else strings.moreTodos(open.size - TODOS_FOLDED))
                        }
                    }
                    // What is done, latest first, with the day of each: to look back on, or to take a tick away.
                    if (finished.isNotEmpty()) {
                        val turn by animateFloatAsState(if (past) 180f else 0f, label = "past")
                        TextButton(onClick = { past = !past }) {
                            Text(strings.doneCount(finished.size))
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(18.dp).graphicsLayer { rotationZ = turn })
                        }
                        if (past) finished.take(room).forEach { item ->
                            TodoLine(item, ticks.done(item), onSet = { ticks.set(note.id, item, it) }, enabled = !selecting, modifier = Modifier.padding(start = (item.depth * 20).dp), doneAt = item.doneAt.takeIf { dates })
                        }
                        if (past && finished.size > room) TextButton(onClick = { room += DONE_SHOWN }) { Text(strings.moreTodos(finished.size - room)) }
                    }
                }
            }
        }
    }
}

/** Done to-dos a card opens to at a time: enough to look back on. */
private const val DONE_SHOWN = 30

/** To-dos a card shows before it folds the rest. */
private const val TODOS_FOLDED = 6
