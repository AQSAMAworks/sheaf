// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.Elapsed
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Backlink
import app.sheaf.core.model.Folder
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock

/** How many notes the menu after "[[" lists. */
internal const val NOTE_LINK_CHOICES = 6

/** What the editor needs of the other notes, given by the screen. */
internal class NoteLinks(
    /** The notes whose title matches what was typed, the best first. */
    val find: (query: String) -> Flow<List<NoteSummary>>,
    val summary: (NoteId) -> Flow<NoteSummary?>,
    val folders: Flow<List<Folder>>,
    /** The notes that link to this one. */
    val backlinks: Flow<List<Backlink>>,
    /** Makes a note with a title beside this one, and hands it over. */
    val create: (title: String, link: (NoteId) -> Unit) -> Unit,
    /** Opens a note, or says that it is gone. */
    val open: (NoteId) -> Unit,
)

/** Null where notes can't be linked, which leaves out the menu, the "/" menu's entry and "Linked from". */
internal val LocalNoteLinks = staticCompositionLocalOf<NoteLinks?> { null }

/** A choice after "[[": a [note], or, with none, a new one titled [title]. */
private class LinkChoice(val note: NoteSummary?, val title: String)

/** The [choices] found for [query]; those for an earlier query stay up until the next ones arrive. */
private class LinkChoices(val query: String, val choices: List<LinkChoice>)

/** The notes to link to after "[[", and a new note by the name typed when none has it. */
@Composable
internal fun rememberNoteLinkMenu(controller: EditorController, open: SlashQuery): CaretMenu? {
    val links = LocalNoteLinks.current ?: return null
    val found by produceState<LinkChoices?>(null, links, open.query) {
        val title = open.query.trim()
        links.find(title).collect { notes ->
            val new = if (title.isEmpty() || notes.any { it.title.trim().equals(title, ignoreCase = true) }) null else LinkChoice(null, title)
            value = LinkChoices(open.query, notes.map { LinkChoice(it, it.title) } + listOfNotNull(new))
        }
    }
    val pick: (LinkChoice) -> Unit = { choice ->
        val note = choice.note
        if (note != null) {
            controller.applyNoteLink(open, note.id, choice.title)
        } else {
            // Closed first, so a second Enter while the note is being made doesn't make another.
            controller.dismissSlash()
            links.create(choice.title) { controller.applyNoteLink(open, it, choice.title) }
        }
    }
    val fresh = found?.takeIf { it.query == open.query }
    // Enter pressed faster than the notes were found waits for them, so it never takes one found for an earlier query.
    var waiting by remember(open.query) { mutableStateOf(false) }
    LaunchedEffect(fresh, waiting) { if (waiting) fresh?.choices?.firstOrNull()?.let(pick) }
    return remember(controller, links, open.block, open.start, open.query, found) {
        val choices = found?.choices.orEmpty()
        CaretMenu(
            open.start,
            count = if (fresh == null) maxOf(1, choices.size) else choices.size,
            choose = { if (fresh == null) waiting = true else pick(choices[it]) },
            dismiss = controller::dismissSlash,
        ) { highlighted -> if (found != null) NoteLinkMenu(choices, highlighted, links.folders, pick) }
    }
}

@Composable
private fun NoteLinkMenu(choices: List<LinkChoice>, highlighted: Int, folders: Flow<List<Folder>>, onChoose: (LinkChoice) -> Unit) {
    val strings = SheafTheme.strings
    val names = folders.collectAsState(emptyList()).value.associate { it.id to it.name }
    val list = rememberLazyListState()
    LaunchedEffect(highlighted) { if (highlighted in choices.indices) list.animateScrollToItem(highlighted) }
    CaretMenuSurface(strings.linkToNote, width = 296.dp) {
        if (choices.isEmpty()) return@CaretMenuSurface CaretMenuNote(strings.noNotesToLink)
        LazyColumn(state = list, modifier = Modifier.heightIn(max = CaretMenuMaxHeight)) {
            itemsIndexed(choices, key = { _, choice -> choice.note?.id?.value ?: "new" }) { i, choice ->
                val note = choice.note
                if (note == null) {
                    CaretMenuRow(Icons.Rounded.Add, strings.createNoteTitled(choice.title), on = i == highlighted) { onChoose(choice) }
                } else {
                    val now = remember(note.updatedAt) { Clock.System.now().toEpochMilliseconds() }
                    // The folder's name keeps its own direction beside the date.
                    val folder = names[note.folder]?.let { "\u2068$it\u2069 · " }.orEmpty()
                    CaretMenuRow(
                        Icons.AutoMirrored.Rounded.StickyNote2,
                        choice.title,
                        on = i == highlighted,
                        supporting = folder + strings.editedAgo(Elapsed.between(note.updatedAt, now)),
                    ) { onChoose(choice) }
                }
            }
        }
    }
}

/** The link bar on a link to a note: the note's title as it is now, and Open. A note that is gone can't be opened. */
@Composable
internal fun NoteLinkBar(target: NoteId, links: NoteLinks) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    // Null until it is known whether the note is there.
    val found by produceState<Pair<NoteSummary?, Unit>?>(null, target, links) { links.summary(target).collect { value = it to Unit } }
    val note = (found ?: return).first
    Surface(
        onClick = { links.open(target) },
        enabled = note != null,
        color = colors.inverseSurface,
        contentColor = colors.inverseOnSurface,
        shape = MaterialTheme.shapes.extraLarge,
        shadowElevation = 4.dp,
    ) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.StickyNote2, contentDescription = null, modifier = Modifier.size(18.dp))
            Column(Modifier.padding(start = 10.dp).widthIn(max = 200.dp)) {
                Text(
                    if (note == null) strings.linkedNoteGone else note.title.ifBlank { strings.untitled },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = if (note == null) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note?.trashed == true) Text(strings.linkedNoteTrashed, style = MaterialTheme.typography.bodySmall)
            }
            if (note != null) {
                Text(
                    strings.openNote,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.inversePrimary,
                    modifier = Modifier.padding(start = 20.dp),
                )
            }
        }
    }
}

/**
 * Ctrl+click (Cmd+click on a Mac) on one of [links] opens it straight away, the way the link bar would; any other
 * press goes on to the text.
 */
internal fun Modifier.opensLinks(links: List<FoundLink>, layout: () -> TextLayoutResult?): Modifier = composed {
    val uri = LocalUriHandler.current
    val notes = LocalNoteLinks.current
    val open by rememberUpdatedState { link: FoundLink ->
        val note = linkedNote(link.target)
        when {
            note != null -> notes?.open?.invoke(note)
            link.opens -> runCatching { uri.openUri(link.target) }
        }
    }
    if (links.isEmpty()) return@composed this
    pointerInput(links) {
        awaitEachGesture {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Press) return@awaitEachGesture
            if (!event.keyboardModifiers.isCtrlPressed && !event.keyboardModifiers.isMetaPressed) return@awaitEachGesture
            val text = layout() ?: return@awaitEachGesture
            val at = event.changes.first().position
            val link = links.firstOrNull { link -> (link.start until link.end.coerceAtMost(text.layoutInput.text.length)).any { at in text.getBoundingBox(it) } }
                ?: return@awaitEachGesture
            event.changes.forEach { it.consume() }
            open(link)
        }
    }
}
