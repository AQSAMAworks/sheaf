// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.EngineException
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.FolderState
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/*
 * A backup is a zip with two copies of the same notes:
 *
 *   Markdown/<folder>/<title>.md   for people, and for other apps
 *   attachments/<hash>.<ending>    the pictures, which both copies use
 *   notes/<id>.loro                each note's whole document, with its history
 *   backup.json                    the folders, the notes' times, and someone's own order of them
 *
 * Restoring reads the last two and the pictures. The file may come from anywhere, so nothing in it is believed: names
 * are never used as paths, sizes are capped as they are read, a picture has to be what its hash says, and the store
 * checks the ids, names and documents (`backup.rs`).
 */

private const val BACKUP_FORMAT = 1
private const val LISTING = "backup.json"
private const val NOTES = "notes/"
private const val ATTACHMENTS = "attachments/"
private const val READABLE = "Markdown"

private const val MAX_LISTING_BYTES = 16 * 1024 * 1024
private const val MAX_NOTE_BYTES = 64 * 1024 * 1024
private const val MAX_ATTACHMENT_BYTES = 64 * 1024 * 1024
private const val MAX_TEXT_BYTES = 5 * 1024 * 1024

private val Id = Regex("[0-9a-f]{32}")
private val Hash = Regex("[0-9a-f]{64}")

/** The latest is the year 9999; a time that is nonsense would sort a note out of sight. */
private val Times = 0L..253_402_300_799_999L

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private class Version(val format: Int)

@Serializable
private class Listing(
    val format: Int,
    val app: String = "",
    val created: Long,
    /** The one folder this is a backup of. */
    val folder: String? = null,
    val folders: List<ListedFolder> = emptyList(),
    val notes: List<ListedNote> = emptyList(),
    val order: List<String> = emptyList(),
)

@Serializable
private class ListedFolder(
    val id: String,
    val name: String,
    val parent: String? = null,
    val position: Int = 0,
    val color: String? = null,
    val icon: String? = null,
    val created: Long = 0,
)

@Serializable
private class ListedNote(val id: String, val created: Long = 0, val updated: Long = 0)

/** Writes a backup of what [request] says to [out], and closes it. */
suspend fun NoteRepository.writeBackup(
    out: OutputStream,
    request: BackupRequest,
    now: Long = System.currentTimeMillis(),
    progress: (Float) -> Unit = {},
): BackupWritten = withContext(Dispatchers.IO) {
    // What is typed and not saved yet belongs in it.
    flushAll().join()
    val contents = contentsOf(request)
    ZipOutputStream(out.buffered()).use { zip ->
        fun put(name: String, bytes: ByteArray, time: Long) {
            zip.putNextEntry(ZipEntry(name).also { it.time = time })
            zip.write(bytes)
            zip.closeEntry()
        }

        val steps = (contents.notes.size + contents.attachments.size).coerceAtLeast(1)
        var done = 0
        val endings = contents.attachments.associate { it.hash to endingOf(it.mimeType) }
        val readable = ReadableCopy(contents, request.untitled, endings)
        val listed = ArrayList<ListedNote>()
        // The oldest first, so that notes changed at the same moment keep their order when they are taken back.
        for (note in contents.notes.asReversed()) {
            currentCoroutineContext().ensureActive()
            // One deleted meanwhile is left out.
            val whole = syncing { it.outgoingNote(note.id) } ?: continue
            put("$NOTES${note.id.value}.loro", whole.bytes, whole.updatedAt)
            put(readable.path(note.id), readable.text(note.id, exportMarkdown(note.id)).encodeToByteArray(), whole.updatedAt)
            listed += ListedNote(note.id.value, whole.createdAt, whole.updatedAt)
            progress(++done / steps.toFloat())
        }
        for (picture in contents.attachments) {
            currentCoroutineContext().ensureActive()
            val file = attachmentPath(picture.hash)?.let(::File)
            if (file != null) {
                syncing {
                    zip.putNextEntry(ZipEntry("$ATTACHMENTS${picture.hash}${endings[picture.hash]}").also { it.time = now })
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            progress(++done / steps.toFloat())
        }
        val listing = Listing(
            BACKUP_FORMAT,
            "Sheaf",
            now,
            request.folder?.value,
            contents.folders.map { ListedFolder(it.id.value, it.name, it.parent?.value, it.position, it.color, it.icon, it.createdAt) },
            listed,
            contents.order.map { it.value },
        )
        put(LISTING, json.encodeToString(Listing.serializer(), listing).encodeToByteArray(), now)
        BackupWritten(listed.size, contents.leftOut)
    }
}

/** Where each note's Markdown goes, by folder and title, and what its links and pictures are called from there. */
private class ReadableCopy(contents: BackupContents, untitled: String, private val endings: Map<String, String>) {
    private val paths = HashMap<NoteId, List<String>>()

    init {
        val here = contents.folders.mapTo(HashSet()) { it.id }
        val inside = contents.folders.groupBy { it.parent?.takeIf(here::contains) }
        val notes = contents.notes.groupBy { it.folder?.takeIf(here::contains) }
        fun walk(folder: FolderId?, at: List<String>) {
            val folders = inside[folder].orEmpty()
            safeNames(folders.map { it.name }, untitled).forEachIndexed { i, name -> walk(folders[i].id, at + name) }
            val beside = notes[folder].orEmpty()
            exportFileNames(beside.map { it.title }, untitled).forEachIndexed { i, name -> paths[beside[i].id] = at + name }
        }
        walk(null, listOf(READABLE))
    }

    fun path(id: NoteId): String = paths.getValue(id).joinToString("/")

    fun text(id: NoteId, markdown: String): String {
        val from = paths.getValue(id).dropLast(1)
        val up = "../".repeat(from.size)
        return markdown
            .replace(Picture) { m -> endings[m.groupValues[1]]?.let { "](<$up$ATTACHMENTS${m.groupValues[1]}$it>)" } ?: m.value }
            .replace(Link) { m ->
                val to = paths[NoteId(m.groupValues[1])] ?: return@replace m.value
                val shared = from.zip(to).takeWhile { (a, b) -> a == b }.size
                "](<" + "../".repeat(from.size - shared) + to.drop(shared).joinToString("/") + ">)"
            }
    }

    private companion object {
        val Picture = Regex("""]\(sheaf:([0-9a-f]{64})\)""")
        val Link = Regex("""]\(sheaf://note/([0-9a-f]{32})\)""")
    }
}

private fun endingOf(mimeType: String): String = when (mimeType) {
    "image/png" -> ".png"
    "image/jpeg" -> ".jpg"
    "image/gif" -> ".gif"
    "image/webp" -> ".webp"
    "image/bmp" -> ".bmp"
    "image/avif" -> ".avif"
    "image/heic" -> ".heic"
    "application/pdf" -> ".pdf"
    else -> ""
}

/**
 * Opens [file], a backup or any other zip with Markdown files in it, such as an export from another app. [onClose] runs
 * once it is closed, or when it can't be opened.
 */
suspend fun NoteRepository.openBackup(file: File, onClose: () -> Unit = {}): Backup {
    var zip: ZipFile? = null
    try {
        val opened = syncing {
            try {
                ZipFile(file).also { zip = it }
            } catch (e: IOException) {
                throw BackupException(BackupProblem.NotABackup, e)
            }
        }
        return if (opened.getEntry(LISTING) != null) SheafBackup.open(this, opened, onClose) else MarkdownBackup.open(this, opened, onClose)
    } catch (e: Throwable) {
        zip?.close()
        onClose()
        throw e
    }
}

private class SheafBackup(
    private val repository: NoteRepository,
    private val zip: ZipFile,
    listing: Listing,
    private val pictures: Map<String, ZipEntry>,
    coming: Int,
    private val onClose: () -> Unit,
) : Backup, BackupSource {
    override val folders = listing.folders.filter { Id.matches(it.id) }.distinctBy { it.id }.map {
        FolderState(FolderId(it.id), it.name, it.parent?.takeIf(Id::matches)?.let(::FolderId), it.position, it.color, it.icon, it.created.coerceIn(Times), stamp = 0, deleted = false)
    }
    override val notes = notesOf(listing)
    override val order = listing.order.filter(Id::matches).map(::NoteId)
    override val summary = BackupSummary(
        createdAt = listing.created.coerceIn(Times),
        folder = listing.folder?.let { id -> listing.folders.firstOrNull { it.id == id }?.name },
        notes = notes.size,
        folders = folders.size,
        attachments = pictures.size,
        coming = coming,
    )

    override fun document(id: NoteId): ByteArray? = zip.getEntry("$NOTES${id.value}.loro")?.let { zip.read(it, MAX_NOTE_BYTES) }

    override fun attachment(hash: String): ByteArray? = pictures[hash]?.let { zip.read(it, MAX_ATTACHMENT_BYTES) }

    override suspend fun restore(progress: (Float) -> Unit) = repository.restore(this, progress)

    override fun close() {
        zip.close()
        onClose()
    }

    companion object {
        private fun notesOf(listing: Listing) = listing.notes.filter { Id.matches(it.id) }.distinctBy { it.id }
            .map { BackupNote(NoteId(it.id), it.created.coerceIn(Times), it.updated.coerceIn(Times)) }

        suspend fun open(repository: NoteRepository, zip: ZipFile, onClose: () -> Unit): SheafBackup = repository.syncing { store ->
            val listing = try {
                val text = zip.read(zip.getEntry(LISTING), MAX_LISTING_BYTES).decodeToString()
                if (json.decodeFromString(Version.serializer(), text).format > BACKUP_FORMAT) throw BackupException(BackupProblem.Newer)
                json.decodeFromString(Listing.serializer(), text)
            } catch (e: SerializationException) {
                throw BackupException(BackupProblem.NotABackup, e)
            } catch (e: IOException) {
                throw BackupException(BackupProblem.NotABackup, e)
            }
            val pictures = zip.entries().asSequence()
                .filter { it.name.startsWith(ATTACHMENTS) }
                .associateBy { it.name.removePrefix(ATTACHMENTS).substringBefore('.') }
                .filterKeys(Hash::matches)
            // With no folders this only asks.
            val ids = notesOf(listing).map { it.id }
            val plan = store.prepareRestore(emptyList(), ids)
            val here = store.listNotes(trashed = false).mapTo(HashSet()) { it.id }
            SheafBackup(repository, zip, listing, pictures, ids.count { (plan.notes[it] ?: it) !in here }, onClose)
        }
    }
}

/** A zip of Markdown files: each becomes a note, in folders named as the ones it lay in. */
private class MarkdownBackup(
    private val repository: NoteRepository,
    private val zip: ZipFile,
    private val files: List<ZipEntry>,
    private val onClose: () -> Unit,
) : Backup {
    override val summary = BackupSummary(
        createdAt = null,
        folder = null,
        notes = files.size,
        folders = files.map { it.name.substringBeforeLast('/', "") }.filter { it.isNotEmpty() }.distinct().size,
        attachments = 0,
        coming = files.size,
    )

    override suspend fun restore(progress: (Float) -> Unit): RestoreOutcome {
        var outcome = RestoreOutcome()
        // The same words are already a note here: this zip was restored before, or was made here.
        val here = repository.syncing { store -> store.listNotes(trashed = false).mapTo(HashSet()) { digest(store.exportMarkdown(it.id)) } }
        val folders = HashMap<String, FolderId?>()
        suspend fun folder(path: String): FolderId? = if (path.isEmpty()) null else folders.getOrPut(path) {
            val parent = folder(path.substringBeforeLast('/', ""))
            // As the store takes a folder's name.
            val name = path.substringAfterLast('/').split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").take(MAX_FOLDER_NAME)
            if (name.isEmpty()) {
                parent
            } else {
                repository.syncing { store -> store.listFolders().firstOrNull { it.parent == parent && it.name == name }?.id } ?: repository.createFolder(name, parent)
            }
        }
        files.forEachIndexed { i, entry ->
            currentCoroutineContext().ensureActive()
            outcome = try {
                val text = repository.syncing { zip.read(entry, MAX_TEXT_BYTES) }.decodeToString().removePrefix("\uFEFF")
                if (text.isBlank() || digest(text) in here) {
                    outcome.copy(same = outcome.same + 1)
                } else {
                    val id = repository.importMarkdown(text)
                    folder(entry.name.substringBeforeLast('/', ""))?.let { repository.moveNote(id, it) }
                    outcome.copy(back = outcome.back + 1)
                }
            } catch (_: IOException) {
                outcome.copy(failed = outcome.failed + 1)
            } catch (_: EngineException) {
                outcome.copy(failed = outcome.failed + 1)
            }
            progress((i + 1) / files.size.toFloat())
        }
        return outcome
    }

    override fun close() {
        zip.close()
        onClose()
    }

    companion object {
        private const val MAX_FOLDER_NAME = 100

        private fun digest(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.trim().encodeToByteArray()).joinToString("") { "%02x".format(it) }

        suspend fun open(repository: NoteRepository, zip: ZipFile, onClose: () -> Unit): MarkdownBackup {
            val files = repository.syncing {
                zip.entries().asSequence().filter { entry ->
                    val parts = entry.name.split('/')
                    // Hidden files, and what a Mac adds to every zip, aren't anybody's notes.
                    !entry.isDirectory && parts.none { it.startsWith(".") || it == "__MACOSX" } &&
                        parts.last().substringAfterLast('.', "").lowercase() in setOf("md", "markdown", "txt")
                }.toList()
            }
            if (files.isEmpty()) throw BackupException(BackupProblem.NotABackup)
            return MarkdownBackup(repository, zip, files, onClose)
        }
    }
}

/** [entry]'s bytes, at most [limit] of them: what it says of its own size is not to be trusted. */
private fun ZipFile.read(entry: ZipEntry, limit: Int): ByteArray {
    if (entry.size > limit) throw IOException("An entry is too large")
    return getInputStream(entry).use { it.readUpTo(limit) }
}

private fun InputStream.readUpTo(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        if (out.size() + n > limit) throw IOException("An entry is too large")
        out.write(buffer, 0, n)
    }
}
