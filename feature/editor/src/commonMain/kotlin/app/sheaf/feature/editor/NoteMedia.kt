// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.MapSource
import app.sheaf.core.data.WhereAmI

/** Takes a picture that was chosen or taken: its bytes and MIME type. */
typealias TakePicture = suspend (bytes: ByteArray, mimeType: String) -> Unit

/**
 * What the platform brings into a note besides text. The editor offers only what is here: a desktop has no camera, and
 * a capture harness has nothing at all.
 */
class NoteMedia(
    /** Asks for any number of pictures and hands them over one by one, in the order they were chosen. */
    val choosePictures: (suspend (TakePicture) -> Unit)? = null,
    /** Opens the camera, and hands over what it took. */
    val photograph: (suspend (TakePicture) -> Unit)? = null,
    val recorder: VoiceRecorder? = null,
    val player: SoundPlayer? = null,
    val maps: MapSource? = null,
    /** Null where the device can't know, as most desktops can't. */
    val whereAmI: WhereAmI? = null,
) {
    companion object {
        val None = NoteMedia()
    }
}
