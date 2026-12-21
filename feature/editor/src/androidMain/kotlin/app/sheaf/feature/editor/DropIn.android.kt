// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Pictures and text from another app (split screen, a desktop window, a tablet's taskbar). Access to the content it
 * offers is granted for this drop only and let go once read.
 */
@Composable
internal actual fun rememberDropReader(): DropReader {
    val context = LocalContext.current
    return remember(context) {
        object : DropReader {
            override fun accepts(event: DragAndDropEvent): Boolean {
                val description = event.toAndroidDragEvent().clipDescription ?: return false
                return (0 until description.mimeTypeCount).any {
                    val type = description.getMimeType(it)
                    type.startsWith("image/") || type.startsWith("text/")
                }
            }

            override fun take(event: DragAndDropEvent): (suspend () -> Dropped)? {
                val drag = event.toAndroidDragEvent()
                val clip = drag.clipData ?: return null
                val permissions = context.activity()?.requestDragAndDropPermissions(drag)
                val items = (0 until clip.itemCount).map { clip.getItemAt(it) }
                val resolver = context.contentResolver
                return {
                    withContext(Dispatchers.IO) {
                        try {
                            val pictures = ArrayList<Pair<ByteArray, String>>()
                            val texts = ArrayList<String>()
                            for (item in items) {
                                val uri = item.uri
                                if (uri != null) {
                                    val type = runCatching { resolver.getType(uri) }.getOrNull().orEmpty()
                                    when {
                                        type.startsWith("image/") -> resolver.readAtMost(uri, MaxDroppedImageBytes)?.let { pictures += it to type }
                                        type.startsWith("text/") -> resolver.readAtMost(uri, MaxDroppedTextBytes)?.let { texts += it.decodeToString() }
                                    }
                                } else {
                                    item.text?.toString()?.takeIf { it.isNotBlank() && it.length <= MaxDroppedTextBytes }?.let { texts += it }
                                }
                            }
                            Dropped(pictures, texts)
                        } finally {
                            permissions?.release()
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** The bytes behind [uri], or null when there are more than [limit] or it can't be read. */
private fun ContentResolver.readAtMost(uri: Uri, limit: Int): ByteArray? = runCatching {
    openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > limit) return@runCatching null
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    }
}.getOrNull()
