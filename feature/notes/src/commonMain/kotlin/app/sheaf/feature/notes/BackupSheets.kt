// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.BackupContents
import app.sheaf.core.data.BackupSummary
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Offers a backup of one folder, from that folder's menu. Null where backups can't be made. */
val LocalFolderBackup = staticCompositionLocalOf<((FolderId) -> Unit)?> { null }

/**
 * Asks what to back up: everything, or one of [folders] with those in it, starting at [start]. [contents] says what a
 * choice comes to, and [canUnlock] whether locked notes can go along. While [progress] isn't null the backup is being
 * made, and the sheet shows how far it is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackUpSheet(
    folders: List<Folder>,
    start: FolderId?,
    canUnlock: Boolean,
    contents: suspend (FolderId?) -> BackupContents?,
    progress: Float?,
    onSave: (FolderId?) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = SheafTheme.strings
    var chosen by remember { mutableStateOf(start) }
    val holds by produceState<BackupContents?>(null, chosen) { value = contents(chosen) }
    BackupSheet(strings.backUp, strings.makingBackup, progress, onDismiss) {
        Text(strings.backUpAbout, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp))
        val tree = remember(folders) { folderTree(folders) }
        if (tree.isNotEmpty()) {
            val list = rememberLazyListState((tree.indexOfFirst { it.folder.id == start } - 1).coerceAtLeast(0))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(top = 12.dp), state = list) {
                item(key = "all") {
                    PickerRow(Icons.Outlined.Inventory2, strings.everything, depth = 0, chosen = chosen == null) { chosen = null }
                }
                items(tree, key = { it.folder.id.value }) { (folder, depth) ->
                    PickerRow(Icons.Outlined.FolderOpen, folder.name, depth, chosen = folder.id == chosen, folder = folder) { chosen = folder.id }
                }
            }
            HorizontalDivider()
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val held = holds
            val locked = held?.notes.orEmpty().count { it.details.locked }
            // Room for the line before it is counted, so the button doesn't move under a finger.
            Fact(Icons.Outlined.Description, held?.run { strings.backupHolds(notes.size - if (canUnlock) 0 else locked, this.folders.size, attachments.size, bytes) } ?: " ")
            if (locked > 0) Fact(Icons.Outlined.Lock, if (canUnlock) strings.lockedGoAlong(locked) else strings.lockedStayOut(locked))
            Button(onClick = { onSave(chosen) }, enabled = held != null && held.notes.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) {
                Text(strings.saveBackup)
            }
        }
    }
}

/** Says what a backup that was picked holds and does, before it is taken back. */
@Composable
fun RestoreSheet(summary: BackupSummary, progress: Float?, onRestore: () -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    BackupSheet(if (summary.fromKeep) strings.importKeep else if (summary.markdownOnly) strings.restoreMarkdown else strings.restoreBackup, strings.restoringBackup, progress, onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            summary.createdAt?.let { made ->
                val day = remember(made) { Instant.fromEpochMilliseconds(made).toLocalDateTime(TimeZone.currentSystemDefault()).date }
                Fact(Icons.Outlined.Event, strings.backupMade(strings.calendarDay(day.dayOfWeek.ordinal + 1, day.day, day.month.ordinal + 1, day.year)))
            }
            summary.folder?.let { Fact(Icons.Outlined.FolderOpen, strings.backupOfFolder(it)) }
            Fact(Icons.Outlined.Description, strings.backupHolds(summary.notes, summary.folders, summary.attachments))
            if (summary.markdownOnly) {
                Fact(Icons.Outlined.CreateNewFolder, strings.restoreMarkdownBrings)
            } else {
                Fact(Icons.Outlined.SettingsBackupRestore, strings.backupBrings(summary.coming, summary.notes))
            }
            Fact(Icons.Outlined.Shield, strings.restoreKeeps)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(strings.cancel) }
            Button(onClick = onRestore, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(strings.restoreAction) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupSheet(title: String, working: String, progress: Float?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val strings = SheafTheme.strings
    val busy by rememberUpdatedState(progress != null)
    // A swipe or a tap outside, meant for nothing in particular, doesn't stop work; Cancel does.
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !busy })
    SheafSheet(onDismissRequest = { if (!busy) onDismiss() }, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp).semantics { heading() },
            )
            if (progress == null) {
                content()
            } else {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text(working, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) { Text(strings.cancel) }
                    Spacer(Modifier.size(4.dp))
                }
            }
        }
    }
}

@Composable
private fun Fact(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}
