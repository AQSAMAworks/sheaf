// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import coil3.compose.AsyncImage
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

/** One figure about the note over what it counts, read to a screen reader as one. */
@Composable
internal fun StatTile(figure: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(figure, style = MaterialTheme.typography.headlineSmall, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.headlineSmall.fontSize))
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
    }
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
