// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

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
    /** What each to-do touched here was last set to. */
    private val touched = mutableStateMapOf<BlockId, Boolean>()

    /** Each note's to-dos in the order they first came here, so one that moves in its note stays under the finger. */
    private val places = HashMap<NoteId, List<BlockId>>()

    /** The notes on show, in the order they first came: a note doesn't move up because it was just ticked. */
    var shown by mutableStateOf(emptyList<NoteSummary>())
        private set
    private val held = HashSet<NoteId>()

    /** To-dos ticked a moment ago and since let go by a pinned card, which has room for only what is next. */
    private val settled = mutableStateMapOf<BlockId, Unit>()

    fun take(list: List<NoteSummary>) {
        val fresh = list.associateBy { it.id }
        val stay = shown.mapNotNull { old -> fresh[old.id] ?: old.takeIf { it.id in held } }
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

    /** Whether [item] belongs in a list of what is left: still open, or ticked here just now. */
    fun shows(item: TodoItem): Boolean = !item.checked || item.block in touched

    /** The next [count] to-dos of a pinned card: one ticked on it stays struck through a moment, then makes room. */
    fun next(items: List<TodoItem>, count: Int): List<TodoItem> = items.filter { shows(it) && it.block !in settled }.take(count)

    fun set(note: NoteId, item: TodoItem, done: Boolean) = set(note, listOf(item), done)

    /** Sets several to-dos of one note at once, as one step in its history. */
    fun set(note: NoteId, items: List<TodoItem>, done: Boolean) {
        val before = items.associate { it.block to touched[it.block] }
        items.forEach { touched[it.block] = done }
        held += note
        scope.launch {
            try {
                notes.tick(note, items.map { it.block }, done, toBottom())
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
            }
        }
    }
}

/** How long a to-do ticked on a pinned card stays there, struck through, before the next one takes its place. */
private const val SETTLE_MS = 1_200L

/** The to-dos of [note], read again whenever it changes; null until the first read. */
@Composable
internal fun rememberTodos(notes: NoteRepository, note: NoteSummary): List<TodoItem>? {
    var items by remember(note.id) { mutableStateOf<List<TodoItem>?>(null) }
    LaunchedEffect(note.id, note.updatedAt, note.openTodos, note.doneTodos) {
        items = try {
            notes.todos(note.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            items ?: emptyList()
        }
    }
    return items
}

/** One to-do to tick in place. The whole line is the target; [box] goes on its checkbox. */
@Composable
internal fun TodoLine(item: TodoItem, done: Boolean, onSet: (Boolean) -> Unit, modifier: Modifier = Modifier, maxLines: Int = 3, enabled: Boolean = true, gap: Dp = 12.dp, box: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .toggleable(done, enabled = enabled, role = Role.Checkbox) {
                haptics.toggle(it)
                onSet(it)
            }
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        Checkbox(checked = done, onCheckedChange = null, modifier = box.pop(done), colors = CheckboxDefaults.colors(uncheckedColor = colors.onSurfaceVariant))
        Text(
            item.text,
            style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
            color = if (done) SheafTheme.extras.checkedText else colors.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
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
) {
    // The outline and the badges lie outside the fill, so they keep the theme's own colour.
    val accent = MaterialTheme.colorScheme.primary
    SelectedInk(selected || active) {
        val strings = SheafTheme.strings
        val colors = MaterialTheme.colorScheme
        val items = rememberTodos(notes, note)?.let { all -> remember(all) { ticks.inPlace(note.id, all) } }?.filter(ticks::shows)
        var all by rememberSaveable(note.id.value) { mutableStateOf(false) }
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
            if (!items.isNullOrEmpty()) {
                // One past the limit shows as itself: a button standing for a single to-do would take its place.
                val folds = items.size > TODOS_FOLDED + 1
                val paint = if (onPaint != null && !selecting) rememberPaintTicks<BlockId>() else null
                Column(
                    Modifier.animateContentSize(sizeSpec())
                        // A longer hold on a card lifts the note.
                        .paintTicks(paint, isDone = { key -> items.any { it.block == key && ticks.done(it) } }, holdIsTaken = true) { keys, done ->
                            onPaint?.invoke(keys.mapNotNull { key -> items.firstOrNull { it.block == key } }, done)
                        }
                        .padding(start = 18.dp, end = 8.dp, bottom = 8.dp),
                ) {
                    (if (folds && !all) items.take(TODOS_FOLDED) else items).forEach { item ->
                        val done = ticks.done(item)
                        TodoLine(
                            item,
                            paint?.shown(item.block, done) ?: done,
                            onSet = { ticks.set(note.id, item, it) },
                            enabled = !selecting,
                            modifier = Modifier.padding(start = (item.depth * 20).dp),
                            box = Modifier.paintBox(paint, item.block),
                        )
                    }
                    if (folds) {
                        TextButton(onClick = { all = !all }) {
                            Text(if (all) strings.showFewer else strings.moreTodos(items.size - TODOS_FOLDED))
                        }
                    }
                }
            }
        }
    }
}

/** To-dos a card shows before it folds the rest. */
private const val TODOS_FOLDED = 6
