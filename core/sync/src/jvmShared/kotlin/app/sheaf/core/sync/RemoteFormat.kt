// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.model.FolderId
import app.sheaf.core.model.FolderState
import app.sheaf.core.model.LibraryState
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteState
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer

/** The folder on the remote that is Sheaf's, and the version of what is in it. */
internal const val REMOTE_FOLDER = "Sheaf"
internal const val REMOTE_VERSION = "v1"

/** The newest version of a file's own format this app reads and writes. */
internal const val FILE_FORMAT = 1

/** The most a note's file may hold; the largest real ones are full of ink and stay far below. */
internal const val MAX_NOTE_BYTES = 64 * 1024 * 1024
internal const val MAX_LIBRARY_BYTES = 16 * 1024 * 1024

/** Above the largest picture the app takes in (25 MB), with room for a later version that takes more. */
internal const val MAX_ATTACHMENT_BYTES = 64 * 1024 * 1024

private val Id = Regex("[0-9a-f]{32}")
private val DeviceId = Regex("[0-9a-f]{16}")
private val Hash = Regex("[0-9a-f]{64}")

/** The names files have on the remote. A name that is none of these isn't Sheaf's, and is left alone. */
internal sealed interface RemoteName {
    val path: String

    data class Note(val id: NoteId, val device: String) : RemoteName {
        override val path get() = "notes/${id.value}_$device.sheaf"
    }

    data class Library(val device: String) : RemoteName {
        override val path get() = "library_$device.json"
    }

    data class Attachment(val hash: String) : RemoteName {
        override val path get() = "files/$hash"
    }

    /** What [device] was writing when it was interrupted. */
    data class Part(override val path: String, val device: String) : RemoteName

    companion object {
        fun parse(path: String): RemoteName? {
            val folder = path.substringBeforeLast('/', "")
            val name = path.substringAfterLast('/')
            val stem = name.substringBefore('.')
            val device = stem.substringAfterLast('_', "").takeIf(DeviceId::matches)
            return when {
                folder == "files" && Hash.matches(name) -> Attachment(name)
                device == null -> null
                name.endsWith(".part") && (folder.isEmpty() || folder == "notes" || folder == "files") -> Part(path, device)
                folder == "notes" && name == "${stem.substringBefore('_')}_$device.sheaf" && Id.matches(stem.substringBefore('_')) ->
                    Note(NoteId(stem.substringBefore('_')), device)
                folder.isEmpty() && name == "library_$device.json" -> Library(device)
                else -> null
            }
        }

        /** Where [device] writes [name] before it is whole. */
        fun part(name: RemoteName, device: String): String = when (name) {
            is Attachment -> "files/${name.hash}_$device.part"
            else -> name.path.substringBeforeLast('.') + ".part"
        }
    }
}

/** A file that isn't what its name says. */
internal class Damaged(cause: Throwable? = null) : Exception(cause)

/** A file from a version of Sheaf that writes a newer format. */
internal class NewerFormat : Exception()

private val json = Json { ignoreUnknownKeys = true }

/** Times from another device that are nonsense would sort a note out of sight; the latest is the year 9999. */
private val Times = 0L..253_402_300_799_999L

/** A note's file: what it is, a small header, then the note's whole history. */
internal class NoteFile(val createdAt: Long, val updatedAt: Long, val snapshot: ByteArray) {
    fun encode(): ByteArray {
        val header = json.encodeToString(Header.serializer(), Header(createdAt, updatedAt, snapshot.size)).encodeToByteArray()
        return ByteBuffer.allocate(PREFIX + header.size + snapshot.size)
            .put(Magic).putShort(FILE_FORMAT.toShort()).putInt(header.size).put(header).put(snapshot)
            .array()
    }

    /** [bytes] is the note's length; files written before it was have none. */
    @Serializable
    private class Header(val created: Long, val updated: Long, val bytes: Int? = null)

    companion object {
        private val Magic = "SHEAF\u0000".encodeToByteArray()
        private val PREFIX = Magic.size + 2 + 4
        private const val MAX_HEADER = 64 * 1024

        fun decode(bytes: ByteArray): NoteFile {
            if (bytes.size < PREFIX) throw Damaged()
            val buffer = ByteBuffer.wrap(bytes)
            if (!ByteArray(Magic.size).also(buffer::get).contentEquals(Magic)) throw Damaged()
            val format = buffer.short.toInt() and 0xFFFF
            if (format > FILE_FORMAT) throw NewerFormat()
            val length = buffer.int
            if (format == 0 || length !in 0..minOf(MAX_HEADER, buffer.remaining())) throw Damaged()
            val header = try {
                json.decodeFromString(Header.serializer(), ByteArray(length).also(buffer::get).decodeToString())
            } catch (e: SerializationException) {
                throw Damaged(e)
            }
            // Cut short by an upload that broke off, where the storage shows such a file.
            if (header.bytes != null && header.bytes != buffer.remaining()) throw Damaged()
            return NoteFile(header.created.coerceIn(Times), header.updated.coerceIn(Times), ByteArray(buffer.remaining()).also(buffer::get))
        }
    }
}

/** A device's folders, trash and deletions, as text with one meaning per field. */
internal object LibraryFile {
    fun encode(state: LibraryState): ByteArray = json.encodeToString(
        Library.serializer(),
        Library(
            FILE_FORMAT,
            state.folders.map { Folder(it.id.value, it.name, it.parent?.value, it.position, it.color, it.icon, it.createdAt, it.stamp, it.deleted) },
            state.notes.map { Note(it.id.value, it.trashedAt, it.stamp, it.deleted) },
        ),
    ).encodeToByteArray()

    /** Reads what another device wrote. A row that makes no sense is left out, so it can't hold up the others. */
    fun decode(bytes: ByteArray): LibraryState {
        val text = bytes.decodeToString()
        val library = try {
            if (json.decodeFromString(Version.serializer(), text).format > FILE_FORMAT) throw NewerFormat()
            json.decodeFromString(Library.serializer(), text)
        } catch (e: SerializationException) {
            throw Damaged(e)
        }
        return LibraryState(
            library.folders.filter { Id.matches(it.id) && it.stamp in Times && (it.deleted || it.name.isFolderName()) }.map {
                FolderState(
                    FolderId(it.id), it.name, it.parent?.takeIf(Id::matches)?.let(::FolderId), it.position.coerceAtLeast(0),
                    it.color?.takeIf(LookName::matches), it.icon?.takeIf(LookName::matches), it.created.coerceIn(Times), it.stamp, it.deleted,
                )
            },
            library.notes.filter { Id.matches(it.id) && it.stamp in Times }
                .map { NoteState(NoteId(it.id), it.trashed?.coerceIn(Times), it.stamp, it.deleted) },
        )
    }

    /** The store's own rules for a folder's name and look (`folder_name` and `folder_look` in `store.rs`). */
    private fun String.isFolderName() = isNotBlank() && codePointCount(0, length) <= 100

    private val LookName = Regex("[A-Za-z0-9_-]{1,32}")

    @Serializable
    private class Version(val format: Int)

    @Serializable
    private class Library(val format: Int, val folders: List<Folder> = emptyList(), val notes: List<Note> = emptyList())

    @Serializable
    private class Folder(
        val id: String,
        val name: String = "",
        val parent: String? = null,
        val position: Int = 0,
        val color: String? = null,
        val icon: String? = null,
        val created: Long = 0,
        val stamp: Long,
        val deleted: Boolean = false,
    )

    @Serializable
    private class Note(val id: String, val trashed: Long? = null, val stamp: Long, val deleted: Boolean = false)
}

/** The kind of picture [bytes] hold. The remote names a file by its content alone, so the content has to say. */
internal fun mimeTypeOf(bytes: ByteArray): String {
    fun at(offset: Int, text: String) = bytes.size >= offset + text.length && text.indices.all { bytes[offset + it] == text[it].code.toByte() }
    return when {
        at(1, "PNG\r\n") -> "image/png"
        bytes.size > 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "image/jpeg"
        at(0, "GIF8") -> "image/gif"
        at(0, "RIFF") && at(8, "WEBP") -> "image/webp"
        at(0, "BM") -> "image/bmp"
        at(4, "ftypavif") -> "image/avif"
        at(4, "ftyphei") || at(4, "ftypmif1") -> "image/heic"
        at(0, "%PDF") -> "application/pdf"
        else -> "application/octet-stream"
    }
}
