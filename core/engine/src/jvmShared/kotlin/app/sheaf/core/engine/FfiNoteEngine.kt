// SPDX-License-Identifier: GPL-3.0-or-later
// Compiled into both androidMain and jvmMain: the UniFFI bindings run on JNA on both.
package app.sheaf.core.engine

import app.sheaf.core.engine.ffi.Block as FfiBlock
import app.sheaf.core.engine.ffi.BlockKind as FfiKind
import app.sheaf.core.engine.ffi.CaptionLook as FfiCaptionLook
import app.sheaf.core.engine.ffi.CaptionPlace as FfiCaptionPlace
import app.sheaf.core.engine.ffi.CaptionStyle as FfiCaption
import app.sheaf.core.engine.ffi.Caret as FfiCaret
import app.sheaf.core.engine.ffi.Folder as FfiFolder
import app.sheaf.core.engine.ffi.FolderState as FfiFolderState
import app.sheaf.core.engine.ffi.Highlight as FfiHighlight
import app.sheaf.core.engine.ffi.InkColor as FfiInkColor
import app.sheaf.core.engine.ffi.InkFill as FfiInkFill
import app.sheaf.core.engine.ffi.InkOnBlock as FfiInkOnBlock
import app.sheaf.core.engine.ffi.InkTool as FfiInkTool
import app.sheaf.core.engine.ffi.InternalException
import app.sheaf.core.engine.ffi.LibraryCounts as FfiCounts
import app.sheaf.core.engine.ffi.LibraryState as FfiLibraryState
import app.sheaf.core.engine.ffi.NoteDetails as FfiDetails
import app.sheaf.core.engine.ffi.NoteChanges
import app.sheaf.core.engine.ffi.NoteDoc
import app.sheaf.core.engine.ffi.NoteSort as FfiSort
import app.sheaf.core.engine.ffi.NoteState as FfiNoteState
import app.sheaf.core.engine.ffi.NoteStore as FfiStore
import app.sheaf.core.engine.ffi.NoteSummary as FfiSummary
import app.sheaf.core.engine.ffi.NoteView as FfiView
import app.sheaf.core.engine.ffi.PictureLayout as FfiLayout
import app.sheaf.core.engine.ffi.PlacedLink as FfiPlacedLink
import app.sheaf.core.engine.ffi.RelatedBy as FfiRelatedBy
import app.sheaf.core.engine.ffi.RestorePlan as FfiRestorePlan
import app.sheaf.core.engine.ffi.Restored as FfiRestored
import app.sheaf.core.engine.ffi.SearchHit as FfiHit
import app.sheaf.core.engine.ffi.SheafException
import app.sheaf.core.engine.ffi.Stroke as FfiStroke
import app.sheaf.core.engine.ffi.Style as FfiStyle
import app.sheaf.core.engine.ffi.TableRow as FfiTableRow
import app.sheaf.core.engine.ffi.passwordKey as ffiPasswordKey
import app.sheaf.core.engine.ffi.raiseFault
import app.sheaf.core.engine.ffi.takeFault
import app.sheaf.core.engine.ffi.watchFaults
import app.sheaf.core.model.AttachmentInfo
import app.sheaf.core.model.Backlink
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.CaptionLook
import app.sheaf.core.model.CaptionPlace
import app.sheaf.core.model.CaptionStyle
import app.sheaf.core.model.Caret
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.FolderState
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkFill
import app.sheaf.core.model.InkOnBlock
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.LibraryState
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteState
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.OutgoingNote
import app.sheaf.core.model.PictureLayout
import app.sheaf.core.model.PictureSide
import app.sheaf.core.model.PlacedLink
import app.sheaf.core.model.RelatedBy
import app.sheaf.core.model.RelatedNotes
import app.sheaf.core.model.RestorePlan
import app.sheaf.core.model.Restored
import app.sheaf.core.model.SearchHit
import app.sheaf.core.model.Span
import app.sheaf.core.model.Stroke
import app.sheaf.core.model.SyncOutcome
import app.sheaf.core.model.TableRow
import app.sheaf.core.model.Tag
import app.sheaf.core.model.TextStyle
import kotlin.random.Random
import kotlin.random.nextULong

actual fun noteEngine(): NoteEngine = FfiNoteEngine

private object FfiNoteEngine : NoteEngine {
    init {
        watchFaults()
    }

    // Each open note gets a fresh random peer id, so two sessions never write under the same id.
    private fun peer(): ULong = Random.nextULong()

    override fun newNote(): NoteDocument = ffi { FfiNoteDocument(NoteDoc(peer())) }

    override fun open(snapshot: ByteArray, updates: List<ByteArray>): NoteDocument =
        ffi { FfiNoteDocument(NoteDoc.open(peer(), snapshot, updates)) }

    override fun openStore(directory: String): NoteStore = ffi { FfiNoteStore(FfiStore.open(directory), ::peer) }

    override fun passwordKey(password: String, salt: ByteArray, memoryKib: Int, rounds: Int): ByteArray? =
        if (memoryKib < 0 || rounds < 0) null else ffi { ffiPasswordKey(password, salt, memoryKib.toUInt(), rounds.toUInt()) }

    override fun breakOnPurpose() = ffi { raiseFault() }
}

private class FfiNoteStore(private val store: FfiStore, private val peer: () -> ULong) : NoteStore {
    override fun createNote(): NoteId = ffi { NoteId(store.createNote()) }

    override fun openNote(id: NoteId): NoteDocument = ffi { FfiNoteDocument(store.loadNote(id.value, peer())) }

    override fun saveNote(id: NoteId, document: NoteDocument): Boolean {
        val doc = (document as? FfiNoteDocument)?.doc
            ?: throw EngineException("saveNote takes a document from this engine")
        return ffi { store.saveNote(id.value, doc) }
    }

    override fun mergeRemote(id: NoteId, updates: ByteArray): Boolean = ffi { store.mergeRemote(id.value, updates) }

    override fun notesToSend(remote: String): List<NoteId> = ffi { store.notesToSend(remote).map(::NoteId) }

    override fun outgoingNote(id: NoteId): OutgoingNote? =
        ffi { store.outgoingNote(id.value)?.let { OutgoingNote(it.bytes, it.version, it.createdAt, it.updatedAt) } }

    override fun markSent(remote: String, id: NoteId, version: ByteArray) = ffi { store.markSent(remote, id.value, version) }

    override fun receiveNote(remote: String, id: NoteId, bytes: ByteArray, createdAt: Long, updatedAt: Long): Boolean =
        ffi { store.receiveNote(remote, id.value, bytes, createdAt, updatedAt) }

    override fun libraryState(): LibraryState = ffi {
        val state = store.libraryState()
        LibraryState(
            state.folders.map { FolderState(FolderId(it.id), it.name, it.parent?.let(::FolderId), it.position.toInt(), it.color, it.icon, it.createdAt, it.stamp, it.deleted) },
            state.notes.map { NoteState(NoteId(it.id), it.trashedAt, it.stamp, it.deleted) },
        )
    }

    override fun mergeLibrary(state: LibraryState): SyncOutcome = ffi {
        val outcome = store.mergeLibrary(
            FfiLibraryState(
                state.folders.map { it.toFfi() },
                state.notes.map { FfiNoteState(it.id.value, it.trashedAt, it.stamp, it.deleted) },
            ),
        )
        SyncOutcome(outcome.changed, outcome.deletedNotes.map(::NoteId))
    }

    override fun seenFiles(remote: String): Map<String, String> = ffi { store.seenFiles(remote) }

    override fun markSeen(remote: String, path: String, tag: String) = ffi { store.markSeen(remote, path, tag) }

    override fun forgetRemote(remote: String) = ffi { store.forgetRemote(remote) }

    override fun attachmentsToSend(): List<AttachmentInfo> =
        ffi { store.attachmentsToSend().map { AttachmentInfo(it.hash, it.mime, it.size.toLong()) } }

    override fun attachmentsOf(notes: List<NoteId>): List<AttachmentInfo> =
        ffi { store.attachmentsOf(notes.map { it.value }).map { AttachmentInfo(it.hash, it.mime, it.size.toLong()) } }

    override fun prepareRestore(folders: List<FolderState>, notes: List<NoteId>): RestorePlan = ffi {
        val plan = store.prepareRestore(folders.map { it.toFfi() }, notes.map { it.value })
        RestorePlan(
            plan.folders.entries.associate { (was, now) -> FolderId(was) to FolderId(now) },
            plan.notes.entries.associate { (was, now) -> NoteId(was) to NoteId(now) },
        )
    }

    override fun restoreFromBackup(id: NoteId, bytes: ByteArray, createdAt: Long, updatedAt: Long, plan: RestorePlan): Restored = ffi {
        val now = FfiRestorePlan(
            plan.folders.entries.associate { (was, now) -> was.value to now.value },
            plan.notes.entries.associate { (was, now) -> was.value to now.value },
        )
        when (store.restoreFromBackup(id.value, bytes, createdAt, updatedAt, now)) {
            FfiRestored.ADDED -> Restored.Added
            FfiRestored.OUT_OF_TRASH -> Restored.OutOfTrash
            FfiRestored.MERGED -> Restored.Merged
            FfiRestored.SAME -> Restored.Same
        }
    }

    override fun missingAttachments(): List<String> = ffi { store.missingAttachments() }

    override fun exportNote(id: NoteId, since: ByteArray): ByteArray = ffi { store.exportNote(id.value, since) }

    override fun note(id: NoteId): NoteSummary? = ffi { store.note(id.value)?.toModel() }

    override fun listNotes(trashed: Boolean): List<NoteSummary> = ffi { store.listNotes(trashed).map { it.toModel() } }

    override fun listView(view: NoteView, sort: NoteSort): List<NoteSummary> =
        ffi { store.listView(view.toFfi(), sort.toFfi()).map { it.toModel() } }

    override fun libraryCounts(): LibraryCounts = ffi { store.libraryCounts().toModel() }

    override fun duplicateNote(id: NoteId): NoteId = ffi { NoteId(store.duplicateNote(id.value)) }

    override fun importMarkdown(markdown: String): NoteId = ffi { NoteId(store.importMarkdown(markdown)) }

    override fun exportMarkdown(id: NoteId): String = ffi { store.exportMarkdown(id.value) }

    override fun shareMarkdown(id: NoteId): String = ffi { store.shareMarkdown(id.value) }

    override fun setPinned(id: NoteId, pinned: Boolean) = ffi { store.setPinned(id.value, pinned) }

    override fun setDetails(id: NoteId, details: NoteDetails) = ffi { store.setDetails(id.value, details.toFfi()) }

    override fun moveNote(id: NoteId, folder: FolderId?) = ffi { store.moveNote(id.value, folder?.value) }

    override fun createFolder(name: String, parent: FolderId?): FolderId =
        ffi { FolderId(store.createFolder(name, parent?.value)) }

    override fun renameFolder(id: FolderId, name: String) = ffi { store.renameFolder(id.value, name) }

    override fun moveFolder(id: FolderId, parent: FolderId?) = ffi { store.moveFolder(id.value, parent?.value) }

    override fun placeFolder(id: FolderId, parent: FolderId?, index: Int) =
        ffi { store.placeFolder(id.value, parent?.value, index.coerceAtLeast(0).u()) }

    override fun setFolderLook(id: FolderId, color: String?, icon: String?) = ffi { store.setFolderLook(id.value, color, icon) }

    override fun deleteFolder(id: FolderId) = ffi { store.deleteFolder(id.value) }

    override fun listFolders(): List<Folder> = ffi { store.listFolders().map { it.toModel() } }

    override fun listTags(): List<Tag> = ffi { store.listTags().map { Tag(it.label, it.noteCount.toInt()) } }

    override fun catchUpSearch(): Int = ffi { store.catchUpSearch().toInt() }

    override fun rebuildSearch(): Int = ffi { store.rebuildSearch().toInt() }

    override fun search(query: String, limit: Int): List<SearchHit> =
        ffi { store.search(query, limit.coerceAtLeast(1).u()).map { it.toModel() } }

    override fun backlinks(id: NoteId): List<Backlink> =
        ffi { store.backlinks(id.value).map { Backlink(NoteId(it.id), it.title, it.snippet, it.link.toRange()) } }

    override fun linkTargets(query: String, exclude: NoteId, limit: Int): List<NoteSummary> =
        ffi { store.linkTargets(query, exclude.value, limit.u()).map { it.toModel() } }

    override fun noteLinks(): List<NoteLink> =
        ffi { store.mapLinks().map { NoteLink(NoteId(it.from), NoteId(it.to), it.snippet, it.link.toRange()) } }

    override fun relatedNotes(perNote: Int): List<RelatedNotes> = ffi {
        store.relatedNotes(perNote.coerceAtLeast(0).u()).map { found ->
            val by = when (val why = found.by) {
                is FfiRelatedBy.Named -> RelatedBy.Named(why.snippet, why.at.toRange())
                is FfiRelatedBy.Shared -> RelatedBy.Shared(why.tags, why.words)
            }
            RelatedNotes(NoteId(found.from), NoteId(found.to), by, found.score)
        }
    }

    override fun trashNote(id: NoteId) = ffi { store.trashNote(id.value) }

    override fun restoreNote(id: NoteId) = ffi { store.restoreNote(id.value) }

    override fun deleteNote(id: NoteId) = ffi { store.deleteNote(id.value) }

    override fun purgeTrash(olderThanMillis: Long): Int = ffi { store.purgeTrash(olderThanMillis).toInt() }

    override fun discardNote(id: NoteId): Boolean = ffi { store.discardNote(id.value) }

    override fun removeEmptyNotes(createdBeforeMillis: Long, keep: Set<NoteId>): List<NoteId> =
        ffi { store.removeEmptyNotes(createdBeforeMillis, keep.map { it.value }).map(::NoteId) }

    override fun setting(key: String): String? = ffi { store.getSetting(key) }

    override fun setSetting(key: String, value: String) = ffi { store.setSetting(key, value) }

    override fun setSettings(values: Map<String, String>) = ffi { store.setSettings(values) }

    override fun allSettings(): Map<String, String> = ffi { store.allSettings() }

    override fun putAttachment(bytes: ByteArray, mimeType: String): String = ffi { store.putAttachment(bytes, mimeType) }

    override fun attachmentPath(hash: String): String? = store.attachmentPath(hash)

    override fun removeUnusedAttachments(): Int = ffi { store.removeUnusedAttachments().toInt() }

    override fun close() = store.close()
}

private class FfiNoteDocument(val doc: NoteDoc) : NoteDocument {
    override val title: String get() = ffi { doc.title() }

    override fun setTitle(title: String) = ffi { doc.setTitle(title) }

    override val pinned: Boolean get() = ffi { doc.pinned() }

    override fun setPinned(pinned: Boolean) = ffi { doc.setPinned(pinned) }

    override val folder: FolderId? get() = ffi { doc.folder()?.let(::FolderId) }

    override fun setFolder(folder: FolderId?) = ffi { doc.setFolder(folder?.value) }

    override val details: NoteDetails get() = ffi { doc.details().toModel() }

    override fun setDetails(details: NoteDetails) = ffi { doc.setDetails(details.toFfi()) }

    override val canUndo: Boolean get() = ffi { doc.canUndo() }

    override val canRedo: Boolean get() = ffi { doc.canRedo() }

    override fun undo(): Boolean = ffi { doc.undo() }

    override fun redo(): Boolean = ffi { doc.redo() }

    override fun newUndoStep() = ffi { doc.newUndoStep() }

    override fun tags(): List<String> = ffi { doc.tags() }

    /** The blocks as they last were; the engine says what is different since then. */
    private var known: List<Block> = emptyList()

    /** Only what changed since the last call is read, and what didn't is the same [Block] as before. */
    @Synchronized
    override fun blocks(): List<Block> = ffi {
        val changes = doc.changes()
        if (changes.blocks.isNotEmpty() || changes.lines.isNotEmpty() || changes.gone > 0u) known = known.with(changes)
        known
    }

    private fun List<Block>.with(changes: NoteChanges): List<Block> {
        val fresh = changes.blocks.associateTo(HashMap()) { BlockId(it.id) to it.toModel() }
        val from = changes.from.toInt()
        val to = from + changes.gone.toInt()
        val stood = subList(from, to).associateBy { it.id }
        val now = ArrayList<Block>(size - (to - from) + changes.lines.size)
        for (i in 0 until from) this[i].let { now += fresh[it.id] ?: it }
        for (line in changes.lines) BlockId(line).let { now += fresh[it] ?: stood.getValue(it) }
        for (i in to until size) this[i].let { now += fresh[it.id] ?: it }
        return now
    }

    override fun block(id: BlockId): Block = ffi { doc.block(id.value).toModel() }

    override fun insertBlock(parent: BlockId?, index: Int, kind: BlockKind, text: String): BlockId =
        ffi { BlockId(doc.insertBlock(parent?.value, index.u(), kind.toFfi(), text)) }

    override fun deleteBlock(id: BlockId) = ffi { doc.deleteBlock(id.value) }

    override fun moveBlock(id: BlockId, parent: BlockId?, index: Int) =
        ffi { doc.moveBlock(id.value, parent?.value, index.u()) }

    override fun setKind(id: BlockId, kind: BlockKind) = ffi { doc.setKind(id.value, kind.toFfi()) }

    override fun tick(id: BlockId, checked: Boolean, now: Long) = ffi { doc.tick(id.value, checked, now) }

    override fun setDoneAt(id: BlockId, at: Long?) = ffi { doc.setDoneAt(id.value, at) }

    override fun tickDates(id: BlockId): List<Long> = ffi { doc.tickDates(id.value) }

    override fun changeStrokes(id: BlockId, gone: Collection<String>, put: List<Stroke>): List<String> =
        ffi { doc.changeStrokes(id.value, gone.toList(), put.map { it.toFfi() }) }

    override fun changeInk(id: BlockId, gone: Collection<String>, put: List<Stroke>): List<String> =
        ffi { doc.changeInk(id.value, gone.toList(), put.map { it.toFfi() }) }

    override fun changeWithInk(id: BlockId, kind: BlockKind, gone: Collection<String>, put: List<Stroke>): List<String> =
        ffi { doc.changeWithInk(id.value, kind.toFfi(), gone.toList(), put.map { it.toFfi() }) }

    override fun addStroke(id: BlockId, stroke: Stroke): String = ffi { doc.addStroke(id.value, stroke.toFfi()) }

    override fun eraseStrokes(id: BlockId, strokes: Collection<String>): Int =
        ffi { doc.eraseStrokes(id.value, strokes.toList()).toInt() }

    override fun clearDrawing(id: BlockId) = ffi { doc.clearDrawing(id.value) }

    override fun addInk(id: BlockId, stroke: Stroke): String = ffi { doc.addInk(id.value, stroke.toFfi()) }

    override fun eraseInk(ink: List<InkOnBlock>): Int =
        ffi { doc.eraseInk(ink.map { FfiInkOnBlock(it.block.value, it.strokes) }).toInt() }

    override fun clearInk() = ffi { doc.clearInk() }

    override fun setTableCell(id: BlockId, row: String, column: String, text: String) =
        ffi { doc.setTableCell(id.value, row, column, text) }

    override fun fillTable(id: BlockId, row: String, column: String, values: List<List<String>>) = ffi { doc.fillTable(id.value, row, column, values) }

    override fun insertTableRow(id: BlockId, index: Int): String = ffi { doc.insertTableRow(id.value, index.u()) }

    override fun deleteTableRow(id: BlockId, row: String) = ffi { doc.deleteTableRow(id.value, row) }

    override fun moveTableRow(id: BlockId, row: String, index: Int) = ffi { doc.moveTableRow(id.value, row, index.u()) }

    override fun insertTableColumn(id: BlockId, index: Int): String = ffi { doc.insertTableColumn(id.value, index.u()) }

    override fun deleteTableColumn(id: BlockId, column: String) = ffi { doc.deleteTableColumn(id.value, column) }

    override fun moveTableColumn(id: BlockId, column: String, index: Int) =
        ffi { doc.moveTableColumn(id.value, column, index.u()) }

    override fun insertText(id: BlockId, offset: Int, text: String) =
        ffi { doc.insertText(id.value, offset.u(), text) }

    override fun deleteText(id: BlockId, offset: Int, length: Int) =
        ffi { doc.deleteText(id.value, offset.u(), length.u()) }

    override fun addStyle(id: BlockId, start: Int, end: Int, style: TextStyle) =
        ffi { doc.addStyle(id.value, start.u(), end.u(), style.toFfi()) }

    override fun removeStyle(id: BlockId, start: Int, end: Int, style: TextStyle) =
        ffi { doc.removeStyle(id.value, start.u(), end.u(), style.toFfi()) }

    override fun linkNote(target: NoteId, title: String): PlacedLink? =
        ffi { doc.linkNote(target.value, title)?.let { PlacedLink(BlockId(it.block), it.start.toInt(), it.end.toInt(), it.added) } }

    override fun unlinkNote(target: NoteId, placed: PlacedLink): Boolean =
        ffi { doc.unlinkNote(target.value, FfiPlacedLink(placed.block.value, placed.start.u(), placed.end.u(), placed.added)) }

    override fun splitBlock(id: BlockId, offset: Int): Caret = ffi { doc.splitBlock(id.value, offset.u()).toModel() }

    override fun mergeIntoPrevious(id: BlockId): Caret? = ffi { doc.mergeIntoPrevious(id.value)?.toModel() }

    override fun plainText(): String = ffi { doc.plainText() }

    override fun toMarkdown(): String = ffi { doc.toMarkdown() }

    override fun toSharedMarkdown(): String = ffi { doc.toSharedMarkdown() }

    override fun appendMarkdown(markdown: String) = ffi { doc.appendMarkdown(markdown) }

    override fun exportSnapshot(): ByteArray = ffi { doc.exportSnapshot() }

    override fun exportUpdates(since: ByteArray): ByteArray = ffi { doc.exportUpdates(since) }

    override fun version(): ByteArray = ffi { doc.version() }

    override fun import(bytes: ByteArray) = ffi { doc.import(bytes) }

    override fun close() = doc.close()
}

private inline fun <T> ffi(block: () -> T): T =
    try {
        block()
    } catch (e: SheafException) {
        val message = when (e) {
            is SheafException.UnknownBlock -> "no block with id ${e.id}"
            is SheafException.UnknownNote -> "no note with id ${e.id}"
            is SheafException.Storage -> "storage error: ${e.reason}"
            is SheafException.InvalidArgument -> e.reason
            is SheafException.Engine -> "document engine error: ${e.reason}"
        }
        throw EngineException(message, e)
    } catch (e: InternalException) {
        // What it says may quote a note, so it goes no further: only where it was.
        throw EngineException("the core broke", fault = takeFault() ?: "unknown")
    }

private fun Int.u(): UInt {
    if (this < 0) throw EngineException("negative offset or index: $this")
    return toUInt()
}

private fun FfiBlock.toModel() = Block(
    id = BlockId(id),
    parent = parent?.let(::BlockId),
    depth = depth.toInt(),
    kind = kind.toModel(),
    spans = spans.map { span -> Span(span.text, span.styles.mapTo(LinkedHashSet()) { it.toModel() }) },
    ink = ink.map { it.toModel() },
)

private fun FfiDetails.toModel() = NoteDetails(color, font, paper, emoji, date, locked, remindAt, covers, coverLook)

private fun FolderState.toFfi() =
    FfiFolderState(id.value, name, parent?.value, position.coerceAtLeast(0).u(), color, icon, createdAt, stamp, deleted)

private fun NoteDetails.toFfi() = FfiDetails(color, font, paper, emoji, date, locked, remindAt, covers, coverLook)

private fun FfiCaret.toModel() = Caret(BlockId(block), offset.toInt())


private fun FfiSummary.toModel() = NoteSummary(
    id = NoteId(id),
    title = title,
    preview = preview,
    createdAt = createdAt,
    updatedAt = updatedAt,
    trashed = trashed,
    pinned = pinned,
    folder = folder?.let(::FolderId),
    tags = tags,
    openTodos = openTodos.toInt(),
    doneTodos = doneTodos.toInt(),
    trashedAt = trashedAt,
    thumbnail = thumbnail,
    wordCount = wordCount.toInt(),
    voiceMs = voiceMs.toLong(),
    arrivedAt = arrivedAt,
    details = details.toModel(),
)

private fun FfiCounts.toModel() = LibraryCounts(
    all = all.toInt(),
    pinned = pinned.toInt(),
    todos = todos.toInt(),
    unfiled = unfiled.toInt(),
    trash = trash.toInt(),
    pictures = pictures.toInt(),
)

private fun NoteSort.toFfi(): FfiSort = when (this) {
    NoteSort.Edited, NoteSort.Manual -> FfiSort.EDITED
    NoteSort.Created -> FfiSort.CREATED
    NoteSort.Title -> FfiSort.TITLE
}

private fun FfiFolder.toModel() =
    Folder(FolderId(id), name, parent?.let(::FolderId), noteCount.toInt(), position = position.toInt(), color = color, icon = icon)

private fun NoteView.toFfi(): FfiView = when (this) {
    NoteView.All -> FfiView.All
    NoteView.Pinned -> FfiView.Pinned
    NoteView.Unfiled -> FfiView.Unfiled
    is NoteView.InFolder -> FfiView.InFolder(id.value)
    is NoteView.Tagged -> FfiView.Tagged(tag)
    NoteView.Todos -> FfiView.Todos
    NoteView.Trash -> FfiView.Trash
    NoteView.Pictures -> FfiView.Pictures
    // The calendar takes every note and lays them out by day itself.
    NoteView.Calendar -> FfiView.All
}

private fun FfiHighlight.toRange() = start.toInt() until end.toInt()

private fun FfiHit.toModel() = SearchHit(
    id = NoteId(id),
    title = title,
    titleHighlights = titleHighlights.map { it.toRange() },
    snippet = snippet,
    snippetHighlights = snippetHighlights.map { it.toRange() },
    updatedAt = updatedAt,
)

private fun FfiKind.toModel(): BlockKind = when (this) {
    FfiKind.Paragraph -> BlockKind.Paragraph
    is FfiKind.Heading -> BlockKind.Heading(level.toInt())
    FfiKind.Bullet -> BlockKind.Bullet
    is FfiKind.Numbered -> BlockKind.Numbered(start?.toInt(), goesOn)
    is FfiKind.Todo -> BlockKind.Todo(checked, doneAt)
    FfiKind.Quote -> BlockKind.Quote
    is FfiKind.Code -> BlockKind.Code(language)
    FfiKind.Toggle -> BlockKind.Toggle
    FfiKind.Callout -> BlockKind.Callout
    FfiKind.Divider -> BlockKind.Divider
    is FfiKind.Image -> BlockKind.Image(
        attachment,
        width.toInt(),
        PictureSide(side.toInt()),
        PictureLayout.entries[layout.ordinal],
        CaptionStyle(CaptionPlace.entries[caption.place.ordinal], CaptionLook.entries[caption.look.ordinal], InkColor.entries[caption.color.ordinal], caption.size.toInt()),
        original,
        cut,
    )
    is FfiKind.Drawing -> BlockKind.Drawing(strokes.map { it.toModel() })
    is FfiKind.Table -> BlockKind.Table(columns, rows.map { TableRow(it.id, it.cells) })
    is FfiKind.Place -> BlockKind.Place(latitude, longitude, zoom.toInt(), address, attachment)
    is FfiKind.Audio -> BlockKind.Audio(attachment, durationMs.toLong(), levels)
}

private fun BlockKind.toFfi(): FfiKind = when (this) {
    BlockKind.Paragraph -> FfiKind.Paragraph
    is BlockKind.Heading -> FfiKind.Heading(level.toUByte())
    BlockKind.Bullet -> FfiKind.Bullet
    is BlockKind.Numbered -> FfiKind.Numbered(start?.u(), goesOn)
    is BlockKind.Todo -> FfiKind.Todo(checked, doneAt)
    BlockKind.Quote -> FfiKind.Quote
    is BlockKind.Code -> FfiKind.Code(language)
    BlockKind.Toggle -> FfiKind.Toggle
    BlockKind.Callout -> FfiKind.Callout
    BlockKind.Divider -> FfiKind.Divider
    is BlockKind.Image -> FfiKind.Image(
        attachment,
        width.coerceIn(0, 100).toUByte(),
        side.at.toUByte(),
        FfiLayout.entries[layout.ordinal],
        FfiCaption(FfiCaptionPlace.entries[caption.place.ordinal], FfiCaptionLook.entries[caption.look.ordinal], FfiInkColor.entries[caption.color.ordinal], caption.size.coerceIn(0, 2).toUByte()),
        original,
        cut,
    )
    is BlockKind.Drawing -> FfiKind.Drawing(strokes.map { it.toFfi() })
    is BlockKind.Table -> FfiKind.Table(columns, rows.map { FfiTableRow(it.id, it.cells) })
    is BlockKind.Place -> FfiKind.Place(latitude, longitude, zoom.toUByte(), address, map)
    is BlockKind.Audio -> FfiKind.Audio(attachment, durationMs.coerceIn(0, UInt.MAX_VALUE.toLong()).toUInt(), levels)
}

private fun FfiStroke.toModel() = Stroke(
    id = id,
    tool = InkTool.entries[tool.ordinal],
    color = InkColor.entries[color.ordinal],
    width = width.toInt(),
    points = points.toIntArray(),
    pressure = pressure.takeIf { it.isNotEmpty() },
    fill = InkFill.entries[fill.ordinal],
    dashed = dashed,
    text = text,
)

private fun Stroke.toFfi() = FfiStroke(
    id = id,
    tool = FfiInkTool.entries[tool.ordinal],
    color = FfiInkColor.entries[color.ordinal],
    width = width.coerceIn(1, 400).toUShort(),
    points = points.toList(),
    pressure = pressure ?: ByteArray(0),
    fill = FfiInkFill.entries[fill.ordinal],
    dashed = dashed,
    text = text,
)

private fun FfiStyle.toModel(): TextStyle = when (this) {
    FfiStyle.Bold -> TextStyle.Bold
    FfiStyle.Italic -> TextStyle.Italic
    FfiStyle.Underline -> TextStyle.Underline
    FfiStyle.Strikethrough -> TextStyle.Strikethrough
    FfiStyle.Code -> TextStyle.Code
    FfiStyle.Highlight -> TextStyle.Highlight
    is FfiStyle.Link -> TextStyle.Link(url)
}

private fun TextStyle.toFfi(): FfiStyle = when (this) {
    TextStyle.Bold -> FfiStyle.Bold
    TextStyle.Italic -> FfiStyle.Italic
    TextStyle.Underline -> FfiStyle.Underline
    TextStyle.Strikethrough -> FfiStyle.Strikethrough
    TextStyle.Code -> FfiStyle.Code
    TextStyle.Highlight -> FfiStyle.Highlight
    is TextStyle.Link -> FfiStyle.Link(url)
}
