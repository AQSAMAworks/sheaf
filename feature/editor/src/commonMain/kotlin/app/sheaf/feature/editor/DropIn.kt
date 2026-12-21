// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.draganddrop.DragAndDropEvent

/** What was dropped onto a note from outside the app: [pictures] as bytes and MIME type, and [texts]. */
internal class Dropped(val pictures: List<Pair<ByteArray, String>>, val texts: List<String>)

/** Reads drops from other apps (Android) or the file manager (desktop). */
internal interface DropReader {
    /** Whether [event] carries a picture, a text or Markdown file, or text. */
    fun accepts(event: DragAndDropEvent): Boolean

    /**
     * Takes what [event] carries while the drop is happening (the platform grants access only then) and returns
     * the reading itself, to run off the main thread; null when there is nothing usable. Files past the size caps
     * are left out.
     */
    fun take(event: DragAndDropEvent): (suspend () -> Dropped)?
}

@Composable
internal expect fun rememberDropReader(): DropReader

/** The largest picture taken in, as when picking one. */
internal const val MaxDroppedImageBytes = 25 * 1024 * 1024

/** The most text a dropped file may hold. */
internal const val MaxDroppedTextBytes = 5 * 1024 * 1024
