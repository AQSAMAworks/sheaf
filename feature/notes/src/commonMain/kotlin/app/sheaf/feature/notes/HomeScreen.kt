// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search

/** Every note, most recently changed first, with the dock at the bottom where the thumb reaches. */
@Composable
fun HomeScreen(
    notes: NoteRepository,
    onOpen: (NoteId) -> Unit,
    onNew: () -> Unit,
    onSearch: () -> Unit,
    onLibrary: () -> Unit,
) {
    val colors = SheafTheme.colors
    val list by notes.notes.collectAsState(initial = null)
    val now by rememberNow()
    Column(Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        ScreenHeader("All notes", count = list?.size?.takeIf { it > 0 }?.toString())
        Box(Modifier.weight(1f)) {
            val current = list
            when {
                current == null -> Unit
                current.isEmpty() -> EmptyMessage("Nothing here yet. Tap + to write your first note.")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(current, key = { it.id.value }) { note ->
                        NoteRow(note, now) { onOpen(note.id) }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
        Dock(onNew = onNew, onSearch = onSearch, onLibrary = onLibrary)
    }
}

@Composable
internal fun NoteRow(note: NoteSummary, now: Long, onClick: () -> Unit) {
    val colors = SheafTheme.colors
    val type = SheafTheme.typography
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = SheafDimens.screenPadding),
    ) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    note.title.ifBlank { "Untitled" },
                    style = type.itemTitle,
                    color = if (note.title.isBlank()) colors.inkMuted else colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    relativeTime(note.updatedAt, now),
                    style = type.label,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            if (note.preview.isNotBlank()) {
                Text(
                    note.preview,
                    style = type.preview,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Hairline()
    }
}

/** New note, search and library: the same layout as the approved home mockup. */
@Composable
private fun Dock(onNew: () -> Unit, onSearch: () -> Unit, onLibrary: () -> Unit) {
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
                    .semantics { contentDescription = "New note" },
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
                Text("Search your notes", style = SheafTheme.typography.control, color = colors.inkMuted)
            }
            Box(
                Modifier
                    .size(SheafDimens.dockControl)
                    .clip(shapes.pill)
                    .background(colors.surface)
                    .border(SheafDimens.hairline, colors.border, shapes.pill)
                    .clickable(role = Role.Button, onClick = onLibrary)
                    .semantics { contentDescription = "Library" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.Folder, contentDescription = null, tint = colors.inkSecondary, modifier = Modifier.size(22.dp))
            }
        }
    }
}
