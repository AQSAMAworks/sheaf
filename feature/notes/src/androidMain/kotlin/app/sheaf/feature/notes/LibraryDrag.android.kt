// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import coil3.request.allowHardware
import coil3.request.ImageRequest
import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.provider.OpenableColumns
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Plain text, so any app that takes text can take the note; global, so the drag may leave Sheaf. */
internal actual fun noteTransferData(text: String, label: String, onEnd: () -> Unit): DragAndDropTransferData =
    DragAndDropTransferData(ClipData.newPlainText(label, text), flags = View.DRAG_FLAG_GLOBAL)

internal actual fun ImageRequest.Builder.drawnAnywhere(): ImageRequest.Builder = allowHardware(false)

@Composable
internal actual fun rememberDropReader(): DropReader {
    val context = LocalContext.current
    return remember(context) { AndroidDropReader(context) }
}

private class AndroidDropReader(private val context: Context) : DropReader {
    override fun accepts(event: DragAndDropEvent): Boolean {
        val description = event.toAndroidDragEvent().clipDescription ?: return false
        return description.hasMimeType("text/*") || description.hasMimeType(ClipDescription.MIMETYPE_TEXT_URILIST)
    }

    override fun read(event: DragAndDropEvent): (suspend () -> List<String>)? {
        val drag = event.toAndroidDragEvent()
        val clip = drag.clipData ?: return null
        // Another app's files are lent for the drop: the permission is asked for here and given back after reading.
        val permissions = context.findActivity()?.let { runCatching { it.requestDragAndDropPermissions(drag) }.getOrNull() }
        val texts = ArrayList<String>()
        val uris = ArrayList<Uri>()
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            val uri = item.uri
            if (uri != null) uris += uri else item.text?.toString()?.takeIf { it.isNotBlank() }?.let(texts::add)
        }
        if (texts.isEmpty() && uris.isEmpty()) {
            permissions?.release()
            return null
        }
        return {
            withContext(Dispatchers.IO) {
                try {
                    texts + uris.mapNotNull { readText(it) }
                } finally {
                    permissions?.release()
                }
            }
        }
    }

    private fun readText(uri: Uri): String? = runCatching {
        val resolver = context.contentResolver
        val type = resolver.getType(uri).orEmpty()
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }.orEmpty()
        if (!type.startsWith("text/") && !isNoteFile(name)) return null
        resolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader().use { reader ->
                val buffer = CharArray(MAX_DROPPED_CHARS)
                val read = reader.read(buffer)
                if (read <= 0) null else String(buffer, 0, read)
            }
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal actual fun DragAndDropEvent.placeInRoot(): Offset? = toAndroidDragEvent().let { Offset(it.x, it.y) }
