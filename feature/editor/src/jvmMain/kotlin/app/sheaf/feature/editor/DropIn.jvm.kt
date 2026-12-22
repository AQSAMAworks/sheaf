// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.awtTransferable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.datatransfer.DataFlavor
import java.io.File

private val imageTypes = mapOf("png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif", "webp" to "image/webp")
private val textTypes = setOf("md", "markdown", "txt")

/** Files from the file manager (pictures, Markdown and text files) and text dragged from another app. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun rememberDropReader(): DropReader = remember {
    object : DropReader {
        override fun accepts(event: DragAndDropEvent): Boolean {
            val data = event.awtTransferable
            return data.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || data.isDataFlavorSupported(DataFlavor.stringFlavor)
        }

        override fun take(event: DragAndDropEvent): (suspend () -> Dropped)? {
            val data = event.awtTransferable
            val files = runCatching {
                if (data.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    (data.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>()
                } else {
                    null
                }
            }.getOrNull()
            if (files != null) {
                val usable = files.filter { it.extension.lowercase() in imageTypes || it.extension.lowercase() in textTypes }
                if (usable.isEmpty()) return null
                return {
                    withContext(Dispatchers.IO) {
                        val pictures = ArrayList<Pair<ByteArray, String>>()
                        val texts = ArrayList<String>()
                        for (file in usable) {
                            val extension = file.extension.lowercase()
                            runCatching {
                                when {
                                    extension in imageTypes && file.length() <= MaxDroppedImageBytes ->
                                        pictures += file.readBytes() to imageTypes.getValue(extension)
                                    extension in textTypes && file.length() <= MaxDroppedTextBytes -> texts += file.readText()
                                }
                            }
                        }
                        Dropped(pictures, texts)
                    }
                }
            }
            val text = runCatching { data.getTransferData(DataFlavor.stringFlavor) as? String }.getOrNull()
            if (text.isNullOrBlank() || text.length > MaxDroppedTextBytes) return null
            return { Dropped(emptyList(), listOf(text)) }
        }
    }
}
