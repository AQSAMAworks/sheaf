// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch

/** Ways into the notes. Folders, tags and saved searches join this list once the engine keeps them. */
@Composable
fun LibraryScreen(notes: NoteRepository, onAllNotes: () -> Unit, onTrash: () -> Unit, onBack: () -> Unit) {
    val all by notes.notes.collectAsState(initial = emptyList())
    val trash by notes.trash.collectAsState(initial = emptyList())
    Column(Modifier.fillMaxSize().background(SheafTheme.colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        ScreenHeader("Library", onBack = onBack)
        Column(Modifier.padding(top = 8.dp)) {
            LibraryRow(Lucide.FileText, "All notes", all.size.toString(), onAllNotes)
            LibraryRow(Lucide.Trash2, "Trash", trash.size.toString(), onTrash)
        }
    }
}

@Composable
private fun LibraryRow(icon: ImageVector, label: String, count: String, onClick: () -> Unit) {
    val colors = SheafTheme.colors
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = SheafDimens.screenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
        Text(label, style = SheafTheme.typography.itemTitle, color = colors.ink, modifier = Modifier.weight(1f))
        Text(count, style = SheafTheme.typography.preview, color = colors.inkMuted)
        Icon(
            Lucide.ChevronRight,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp).graphicsLayer { if (mirrored) scaleX = -1f },
        )
    }
}

/** Notes moved to the trash: restore them, delete one for good, or empty the trash. Deleting asks first. */
@Composable
fun TrashScreen(notes: NoteRepository, onBack: () -> Unit) {
    val colors = SheafTheme.colors
    val list by notes.trash.collectAsState(initial = null)
    val now by rememberNow()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    Column(Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        ScreenHeader("Trash", onBack = onBack) {
            TextAction("Empty", onClick = { confirm = Confirm.EmptyTrash }, enabled = !list.isNullOrEmpty())
        }
        val current = list
        when {
            current == null -> Unit
            current.isEmpty() -> EmptyMessage("The trash is empty.")
            else -> LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
                items(current, key = { it.id.value }) { note ->
                    TrashRow(
                        note = note,
                        now = now,
                        onRestore = { scope.launch { notes.restore(note.id) } },
                        onDelete = { confirm = Confirm.DeleteOne(note.id, note.title) },
                    )
                }
            }
        }
    }

    confirm?.let { asking ->
        val (title, text) = when (asking) {
            Confirm.EmptyTrash -> "Empty the trash?" to "Every note in the trash is deleted for good. This can’t be undone."
            is Confirm.DeleteOne -> "Delete “${asking.title.ifBlank { "Untitled" }}”?" to
                "The note is deleted for good. This can’t be undone."
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = {
                TextAction("Delete", onClick = {
                    confirm = null
                    scope.launch {
                        when (asking) {
                            Confirm.EmptyTrash -> notes.emptyTrash()
                            is Confirm.DeleteOne -> notes.deleteForever(asking.id)
                        }
                    }
                })
            },
            dismissButton = { TextAction("Keep", onClick = { confirm = null }) },
            containerColor = colors.surface,
            titleContentColor = colors.ink,
            textContentColor = colors.inkSecondary,
        )
    }
}

private sealed interface Confirm {
    data object EmptyTrash : Confirm

    data class DeleteOne(val id: NoteId, val title: String) : Confirm
}

@Composable
private fun TrashRow(note: NoteSummary, now: Long, onRestore: () -> Unit, onDelete: () -> Unit) {
    val colors = SheafTheme.colors
    Column(Modifier.fillMaxWidth().padding(start = SheafDimens.screenPadding, end = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                Text(
                    note.title.ifBlank { "Untitled" },
                    style = SheafTheme.typography.itemTitle,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Edited ${relativeTime(note.updatedAt, now).lowercase()}${if (note.updatedAt < now - 60_000) " ago" else ""}",
                    style = SheafTheme.typography.label,
                    color = colors.inkMuted,
                )
            }
            TextAction("Restore", onRestore)
            TextAction("Delete", onDelete)
        }
        Hairline()
    }
}
