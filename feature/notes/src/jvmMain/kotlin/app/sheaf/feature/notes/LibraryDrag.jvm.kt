// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import coil3.request.ImageRequest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.DragAndDropTransferable
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Component
import java.awt.datatransfer.StringSelection
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.io.File
import java.net.URI

/** Plain text on the system's drag, so a text editor, a browser or a file manager can take the note. */
@OptIn(ExperimentalComposeUiApi::class)
internal actual fun noteTransferData(text: String, label: String, onEnd: () -> Unit): DragAndDropTransferData =
    DragAndDropTransferData(
        transferable = DragAndDropTransferable(StringSelection(text)),
        supportedActions = listOf(DragAndDropTransferAction.Copy, DragAndDropTransferAction.Move),
        onTransferCompleted = { onEnd() },
    )

internal actual fun ImageRequest.Builder.drawnAnywhere(): ImageRequest.Builder = this

@Composable
internal actual fun rememberDropReader(): DropReader = remember { DesktopDropReader }

@OptIn(ExperimentalComposeUiApi::class)
private object DesktopDropReader : DropReader {
    override fun accepts(event: DragAndDropEvent): Boolean = when (val data = runCatching { event.dragData() }.getOrNull()) {
        is DragData.Text -> true
        is DragData.FilesList -> runCatching { data.readFiles().any { isNoteFile(it) } }.getOrDefault(false)
        else -> false
    }

    override fun read(event: DragAndDropEvent): (suspend () -> List<String>)? = when (val data = runCatching { event.dragData() }.getOrNull()) {
        is DragData.Text -> {
            val text = runCatching { data.readText() }.getOrNull()
            text?.takeIf { it.isNotBlank() }?.let { { listOf(it) } }
        }
        is DragData.FilesList -> {
            val files = runCatching { data.readFiles() }.getOrDefault(emptyList()).filter { isNoteFile(it) }
            if (files.isEmpty()) {
                null
            } else {
                {
                    withContext(Dispatchers.IO) {
                        files.mapNotNull { name ->
                            runCatching {
                                val file = if (name.startsWith("file:")) File(URI(name)) else File(name)
                                file.reader().use { reader ->
                                    val buffer = CharArray(MAX_DROPPED_CHARS)
                                    val read = reader.read(buffer)
                                    if (read <= 0) null else String(buffer, 0, read)
                                }
                            }.getOrNull()?.takeIf { it.isNotBlank() }
                        }
                    }
                }
            }
        }
        else -> null
    }
}

@OptIn(ExperimentalComposeUiApi::class)
internal actual fun DragAndDropEvent.placeInRoot(): Offset? {
    val event = nativeEvent
    val at = (event as? DropTargetDragEvent)?.location ?: (event as? DropTargetDropEvent)?.location ?: return null
    // The system's points, which a dense display has several pixels to.
    val component: Component? = (event as? DropTargetEvent)?.dropTargetContext?.component
    val scale = component?.graphicsConfiguration?.defaultTransform?.scaleX?.toFloat() ?: 1f
    return Offset(at.x * scale, at.y * scale)
}
