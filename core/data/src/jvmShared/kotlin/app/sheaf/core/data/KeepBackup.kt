// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.EngineException
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** A note as Google Takeout writes it: one JSON file each, whatever language the folder's name is in. */
@Serializable
private class KeepNote(
    val title: String = "",
    val textContent: String = "",
    val listContent: List<Item> = emptyList(),
    val labels: List<Label> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val annotations: List<Annotation> = emptyList(),
    val color: String = "",
    val isTrashed: Boolean = false,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    // Every note has it, and hardly anything else does.
    val userEditedTimestampUsec: Long,
    val createdTimestampUsec: Long = 0,
) {
    @Serializable
    class Item(val text: String = "", val isChecked: Boolean = false)

    @Serializable
    class Label(val name: String = "")

    @Serializable
    class Attachment(val filePath: String = "", val mimetype: String = "")

    @Serializable
    class Annotation(val url: String = "", val title: String = "")

    val made: Long get() = ((if (createdTimestampUsec > 0) createdTimestampUsec else userEditedTimestampUsec) / 1000).coerceIn(Times)
}

/**
 * Someone's Google Keep, out of a Google Takeout zip. Titles, text, checklists, pictures, pins and colours come along;
 * a label becomes a hashtag, and archived notes go in a folder of their own. What was in Keep's trash stays there. A note
 * takes the day it was made in Keep as its date, by which it is also known if the same zip is brought in again.
 */
internal class KeepBackup private constructor(
    private val repository: NoteRepository,
    private val zip: ZipFile,
    private val files: List<Pair<String, KeepNote>>,
    private val pictures: Map<String, ZipEntry>,
    private val archive: String,
    here: Set<Pair<String, Long?>>,
    private val onClose: () -> Unit,
) : Backup {
    private val coming = files.filter { (_, note) -> (note.heading to note.made) !in here }

    override val summary = BackupSummary(
        createdAt = null,
        folder = null,
        notes = files.size,
        folders = if (files.any { it.second.isArchived }) 1 else 0,
        attachments = files.sumOf { (folder, note) -> note.attachments.count { picture(folder, it) != null } },
        coming = coming.size,
        fromKeep = true,
    )

    override suspend fun restore(progress: (Float) -> Unit): RestoreOutcome {
        var outcome = RestoreOutcome(same = files.size - coming.size)
        var archived: FolderId? = null
        coming.forEachIndexed { i, (folder, note) ->
            currentCoroutineContext().ensureActive()
            outcome = try {
                val id = bring(folder, note)
                if (note.isArchived) {
                    val into = archived ?: (repository.syncing { store -> store.listFolders().firstOrNull { it.parent == null && it.name == archive }?.id } ?: repository.createFolder(archive)).also { archived = it }
                    repository.moveNote(id, into)
                }
                outcome.copy(back = outcome.back + 1)
            } catch (_: EngineException) {
                outcome.copy(failed = outcome.failed + 1)
            }
            progress((i + 1) / coming.size.toFloat())
        }
        return outcome
    }

    private suspend fun bring(folder: String, note: KeepNote): NoteId {
        val blocks = buildList {
            for (attachment in note.attachments) {
                val entry = picture(folder, attachment) ?: continue
                val bytes = try {
                    repository.syncing { zip.read(entry, MAX_ATTACHMENT_BYTES) }
                } catch (_: IOException) {
                    continue
                }
                add(TemplateBlock(BlockKind.Image(repository.putAttachment(bytes, mimeTypeOf(entry.name))), ""))
            }
            if (note.textContent.isNotBlank()) note.textContent.trimEnd().lines().forEach { add(TemplateBlock(BlockKind.Paragraph, it)) }
            note.listContent.forEach { add(TemplateBlock(BlockKind.Todo(it.isChecked), it.text)) }
            // A page Keep remembered that the text doesn't name itself.
            note.annotations.filter { it.url.startsWith("http") && it.url !in note.textContent }.forEach { add(TemplateBlock(BlockKind.Paragraph, it.url)) }
            note.labels.map { it.name.trim().replace(Regex("\\s+"), "_") }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }
                ?.let { add(TemplateBlock(BlockKind.Paragraph, it.joinToString(" ") { tag -> "#$tag" })) }
        }
        val id = repository.createFromTemplate(NoteTemplate(note.heading, blocks.ifEmpty { listOf(TemplateBlock(BlockKind.Paragraph, "")) }), counted = false)
        repository.changeDetails(id) { it.copy(date = note.made, color = Colors[note.color]) }
        if (note.isPinned) repository.setPinned(id, true)
        return id
    }

    /** The picture beside the note; Takeout is not always true to the ending it wrote down. */
    private fun picture(folder: String, attachment: KeepNote.Attachment): ZipEntry? =
        if (attachment.mimetype.startsWith("image/")) pictures["$folder/${attachment.filePath.substringBeforeLast('.')}"] else null

    override fun close() {
        zip.close()
        onClose()
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        private val KeepNote.heading: String get() = title.trim().lineSequence().firstOrNull().orEmpty()

        private val Colors = mapOf(
            "RED" to "rose", "ORANGE" to "tangerine", "YELLOW" to "amber", "GREEN" to "green", "TEAL" to "teal",
            "BLUE" to "sky", "CERULEAN" to "indigo", "PURPLE" to "violet", "PINK" to "berry",
        )

        private fun mimeTypeOf(name: String) = when (name.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }

        /** Null when there isn't a note of Keep's in it. */
        suspend fun open(repository: NoteRepository, zip: ZipFile, archive: String, onClose: () -> Unit): KeepBackup? = repository.syncing { store ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
            fun folderOf(entry: ZipEntry) = entry.name.substringBeforeLast('/', "")
            var strangers = 0
            val notes = entries.filter { it.name.endsWith(".json", ignoreCase = true) }.mapNotNull { entry ->
                // A zip of some other app's files needn't be read to its end to know.
                if (strangers > 200) return@mapNotNull null
                val note = try {
                    json.decodeFromString(KeepNote.serializer(), zip.read(entry, MAX_TEXT_BYTES).decodeToString())
                } catch (_: SerializationException) {
                    null
                } catch (_: IOException) {
                    null
                }
                if (note == null) strangers++
                note?.let { folderOf(entry) to it }
            }
            if (notes.isEmpty()) return@syncing null
            val pictures = entries.filter { it.name.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "gif", "webp") }.associateBy { it.name.substringBeforeLast('.') }
            val here = store.listNotes(trashed = false).mapTo(HashSet()) { it.title to it.details.date }
            // The one changed last comes in last, so the list has them as Keep did.
            KeepBackup(repository, zip, notes.filterNot { it.second.isTrashed }.sortedBy { it.second.userEditedTimestampUsec }, pictures, archive, here, onClose)
        }
    }
}
