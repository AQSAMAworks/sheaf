// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

/** The kind of picture or sound [bytes] hold, for a file that comes from outside: its content says, whatever it was called. */
fun mimeTypeOf(bytes: ByteArray): String {
    fun at(offset: Int, text: String) = bytes.size >= offset + text.length && text.indices.all { bytes[offset + it] == text[it].code.toByte() }
    return when {
        at(1, "PNG\r\n") -> "image/png"
        bytes.size > 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "image/jpeg"
        at(0, "GIF8") -> "image/gif"
        at(0, "RIFF") && at(8, "WEBP") -> "image/webp"
        at(0, "RIFF") && at(8, "WAVE") -> "audio/wav"
        at(0, "BM") -> "image/bmp"
        at(4, "ftypavif") -> "image/avif"
        at(4, "ftyphei") || at(4, "ftypmif1") -> "image/heic"
        // Android's recorder calls its files by one of these.
        listOf("M4A", "mp4", "isom", "3gp").any { at(4, "ftyp$it") } -> "audio/mp4"
        at(0, "%PDF") -> "application/pdf"
        else -> "application/octet-stream"
    }
}

/** How a file of [mimeType] ends its name, dot and all; nothing for a type it doesn't know. */
fun endingOf(mimeType: String): String = when (mimeType) {
    "image/png" -> ".png"
    "image/jpeg" -> ".jpg"
    "image/gif" -> ".gif"
    "image/webp" -> ".webp"
    "image/bmp" -> ".bmp"
    "image/avif" -> ".avif"
    "image/heic" -> ".heic"
    "audio/mp4" -> ".m4a"
    "audio/wav" -> ".wav"
    "application/pdf" -> ".pdf"
    else -> ""
}
