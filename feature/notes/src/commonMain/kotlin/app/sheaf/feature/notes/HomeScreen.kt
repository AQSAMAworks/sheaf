// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteView
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search

/**
 * Every note, pinned ones first, with chips to narrow the list to notes with to-dos or a hashtag, and the dock at
 * the bottom where the thumb reaches. A long press on a note pins, moves or trashes it.
 */
@Composable
fun HomeScreen(
    notes: NoteRepository,
    onOpen: (NoteId) -> Unit,
    onNew: () -> Unit,
    onSearch: () -> Unit,
    onLibrary: () -> Unit,
) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    var filter by rememberSaveable { mutableStateOf(ALL) }
    val view = when {
        filter == TODOS -> NoteView.Todos
        filter.startsWith(TAG) -> NoteView.Tagged(filter.removePrefix(TAG))
        else -> NoteView.All
    }
    val list by remember(view) { notes.view(view) }.collectAsState(initial = null)
    val tags by notes.tags.collectAsState(initial = emptyList())
    // A tag that no note carries any more can't stay selected.
    if (filter.startsWith(TAG) && tags.isNotEmpty() && tags.none { it.label.equals(filter.removePrefix(TAG), ignoreCase = true) }) {
        filter = ALL
    }
    val chips = buildList {
        add(ALL to strings.filterAll)
        add(TODOS to strings.todos)
        tags.take(MAX_TAG_CHIPS).forEach { add("$TAG${it.label}" to strings.tag(it.label)) }
    }

    Column(Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        ScreenHeader(strings.allNotes, count = list?.size?.takeIf { it > 0 && view == NoteView.All }?.toString())
        Box(Modifier.weight(1f)) {
            val current = list
            when {
                current == null -> Unit
                current.isEmpty() && view == NoteView.All -> EmptyMessage(strings.homeEmpty)
                else -> NoteList(notes, current, onOpen, pinnedFirst = view == NoteView.All) {
                    if (tags.isNotEmpty() || view != NoteView.All || current.any { it.openTodos > 0 }) {
                        item(key = "filters") { FilterChips(chips, filter) { filter = it } }
                    }
                    if (current.isEmpty()) {
                        item(key = "empty") {
                            EmptyMessage(if (view == NoteView.Todos) strings.noTodosLeft else strings.noNotesWithTag)
                        }
                    }
                }
            }
        }
        Dock(onNew = onNew, onSearch = onSearch, onLibrary = onLibrary)
    }
}

private const val ALL = "all"
private const val TODOS = "todos"
private const val TAG = "tag:"
private const val MAX_TAG_CHIPS = 8

/** New note, search and library: the same layout as the approved home mockup. */
@Composable
private fun Dock(onNew: () -> Unit, onSearch: () -> Unit, onLibrary: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val shapes = SheafTheme.shapes
    Column(Modifier.fillMaxWidth().background(colors.background)) {
        Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(SheafDimens.fab)
                    .clip(shapes.fab)
                    .background(colors.accent)
                    .clickable(role = Role.Button, onClick = onNew)
                    .semantics { contentDescription = strings.newNote },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.Plus, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(26.dp))
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(SheafDimens.dockControl)
                    .clip(shapes.pill)
                    .background(colors.surface)
                    .border(SheafDimens.hairline, colors.border, shapes.pill)
                    .clickable(role = Role.Button, onClick = onSearch)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Lucide.Search, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(20.dp))
                Text(strings.searchYourNotes, style = SheafTheme.typography.control, color = colors.inkMuted)
            }
            Box(
                Modifier
                    .size(SheafDimens.dockControl)
                    .clip(shapes.pill)
                    .background(colors.surface)
                    .border(SheafDimens.hairline, colors.border, shapes.pill)
                    .clickable(role = Role.Button, onClick = onLibrary)
                    .semantics { contentDescription = strings.library },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.Folder, contentDescription = null, tint = colors.inkSecondary, modifier = Modifier.size(22.dp))
            }
        }
    }
}
