// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.folderIcon
import app.sheaf.core.model.Folder
import app.sheaf.core.model.NoteSummary
import coil3.compose.AsyncImage
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

/** Note info: when the note was made and last edited, how long it is, and where it is filed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteInfoSheet(
    content: NoteRepository.NoteContent,
    summary: NoteSummary?,
    folder: Folder?,
    onDismiss: () -> Unit,
) {
    val strings = SheafTheme.strings
    val stats = noteStats(content.title, content.blocks)
    // Open at once to its full height (a short list never needs a half-open stop that hides its last rows), and
    // the rows scroll when large text makes them taller than the window.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            strings.noteInfo,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            // How long the note is, as three figures side by side; then when it was written and where it is filed.
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val tile = Modifier.weight(1f).fillMaxHeight()
                StatTile(stats.words.toString(), strings.words, tile)
                StatTile(stats.characters.toString(), strings.characters, tile)
                StatTile(strings.minutesShort(readingMinutes(stats.words)), strings.readingTime, tile)
            }
            summary?.let {
                InfoRow(Icons.Outlined.EditCalendar, strings.created, strings.dateTime(it.createdAt))
                InfoRow(Icons.Outlined.Update, strings.lastEdited, strings.dateTime(it.updatedAt))
            }
            InfoRow(folderIcon(folder?.icon), strings.folder, folder?.name ?: strings.noFolder, tint = folderAccent(folder))
            InfoRow(Icons.Outlined.Tag, strings.tags, summary?.tags?.takeIf { it.isNotEmpty() }?.joinToString("  ") { strings.tag(it) } ?: strings.noTags)
        }
        Spacer(Modifier.padding(bottom = 16.dp).windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/** One figure about the note over what it counts, read to a screen reader as one. */
@Composable
private fun StatTile(figure: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(figure, style = MaterialTheme.typography.headlineSmall, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.headlineSmall.fontSize))
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = tint) },
        overlineContent = { Text(label) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.padding(horizontal = 8.dp),
    ) { Text(value, style = MaterialTheme.typography.bodyLarge) }
}

/** Whole minutes to read [words] at an easy 220 a minute; 0 for a note read in under half of one. */
internal fun readingMinutes(words: Int): Int = (words / 220f).roundToInt()

/** A time as "December 11, 2026 at 10:31 PM", in this device's time zone. */
internal fun SheafStrings.dateTime(millis: Long): String {
    val time = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault())
    return editedStamp(time.day, time.month.number, time.year, time.hour, time.minute)
}

/** A picture on its own, over a dark backdrop, with close and delete. */
@Composable
internal fun PictureViewer(
    attachment: String,
    attachmentPath: suspend (String) -> String?,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val strings = SheafTheme.strings
    val path by produceState<String?>(null, attachment) { value = attachmentPath(attachment) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // A picture viewer keeps its backdrop dark in either theme, as photos read best on black.
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            path?.let {
                AsyncImage(
                    model = it,
                    contentDescription = strings.picture,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }
            val onImage = IconButtonDefaults.iconButtonColors(contentColor = Color.White)
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss, colors = onImage) { Icon(Icons.Rounded.Close, contentDescription = strings.close) }
                Spacer(Modifier.weight(1f))
                // A note in the trash is only read, so its pictures can't be deleted from it.
                if (onDelete != null) {
                    IconButton(onClick = onDelete, colors = onImage) { Icon(Icons.Rounded.Delete, contentDescription = strings.deletePicture) }
                }
            }
        }
    }
}
