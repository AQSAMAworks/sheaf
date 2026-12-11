// SPDX-License-Identifier: GPL-3.0-or-later
// Compiled into both androidMain and jvmMain: the UniFFI bindings run on JNA on both.
package app.sheaf.core.engine

import app.sheaf.core.engine.ffi.NoteDoc
import app.sheaf.core.engine.ffi.SheafException
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Caret
import app.sheaf.core.model.Span
import app.sheaf.core.model.TextStyle
import kotlin.random.Random
import kotlin.random.nextULong
import app.sheaf.core.engine.ffi.Block as FfiBlock
import app.sheaf.core.engine.ffi.BlockKind as FfiKind
import app.sheaf.core.engine.ffi.Caret as FfiCaret
import app.sheaf.core.engine.ffi.Style as FfiStyle

actual fun noteEngine(): NoteEngine = FfiNoteEngine

private object FfiNoteEngine : NoteEngine {
    // Each open note gets a fresh random peer id, so two sessions never write under the same id.
    private fun peer(): ULong = Random.nextULong()

    override fun newNote(): NoteDocument = ffi { FfiNoteDocument(NoteDoc(peer())) }

    override fun open(snapshot: ByteArray, updates: List<ByteArray>): NoteDocument =
        ffi { FfiNoteDocument(NoteDoc.open(peer(), snapshot, updates)) }
}

private class FfiNoteDocument(private val doc: NoteDoc) : NoteDocument {
    override val title: String get() = ffi { doc.title() }

    override fun setTitle(title: String) = ffi { doc.setTitle(title) }

    override fun blocks(): List<Block> = ffi { doc.blocks().map { it.toModel() } }

    override fun block(id: BlockId): Block = ffi { doc.block(id.value).toModel() }

    override fun insertBlock(parent: BlockId?, index: Int, kind: BlockKind, text: String): BlockId =
        ffi { BlockId(doc.insertBlock(parent?.value, index.u(), kind.toFfi(), text)) }

    override fun deleteBlock(id: BlockId) = ffi { doc.deleteBlock(id.value) }

    override fun moveBlock(id: BlockId, parent: BlockId?, index: Int) =
        ffi { doc.moveBlock(id.value, parent?.value, index.u()) }

    override fun setKind(id: BlockId, kind: BlockKind) = ffi { doc.setKind(id.value, kind.toFfi()) }

    override fun insertText(id: BlockId, offset: Int, text: String) =
        ffi { doc.insertText(id.value, offset.u(), text) }

    override fun deleteText(id: BlockId, offset: Int, length: Int) =
        ffi { doc.deleteText(id.value, offset.u(), length.u()) }

    override fun addStyle(id: BlockId, start: Int, end: Int, style: TextStyle) =
        ffi { doc.addStyle(id.value, start.u(), end.u(), style.toFfi()) }

    override fun removeStyle(id: BlockId, start: Int, end: Int, style: TextStyle) =
        ffi { doc.removeStyle(id.value, start.u(), end.u(), style.toFfi()) }

    override fun splitBlock(id: BlockId, offset: Int): Caret = ffi { doc.splitBlock(id.value, offset.u()).toModel() }

    override fun mergeIntoPrevious(id: BlockId): Caret? = ffi { doc.mergeIntoPrevious(id.value)?.toModel() }

    override fun plainText(): String = ffi { doc.plainText() }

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
            is SheafException.InvalidArgument -> e.message
            is SheafException.Engine -> "document engine error: ${e.message}"
        }
        throw EngineException(message, e)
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
)

private fun FfiCaret.toModel() = Caret(BlockId(block), offset.toInt())

private fun FfiKind.toModel(): BlockKind = when (this) {
    FfiKind.Paragraph -> BlockKind.Paragraph
    is FfiKind.Heading -> BlockKind.Heading(level.toInt())
    FfiKind.Bullet -> BlockKind.Bullet
    FfiKind.Numbered -> BlockKind.Numbered
    is FfiKind.Todo -> BlockKind.Todo(checked)
    FfiKind.Quote -> BlockKind.Quote
    is FfiKind.Code -> BlockKind.Code(language)
    FfiKind.Toggle -> BlockKind.Toggle
    FfiKind.Callout -> BlockKind.Callout
    FfiKind.Divider -> BlockKind.Divider
    is FfiKind.Image -> BlockKind.Image(attachment)
}

private fun BlockKind.toFfi(): FfiKind = when (this) {
    BlockKind.Paragraph -> FfiKind.Paragraph
    is BlockKind.Heading -> FfiKind.Heading(level.toUByte())
    BlockKind.Bullet -> FfiKind.Bullet
    BlockKind.Numbered -> FfiKind.Numbered
    is BlockKind.Todo -> FfiKind.Todo(checked)
    BlockKind.Quote -> FfiKind.Quote
    is BlockKind.Code -> FfiKind.Code(language)
    BlockKind.Toggle -> FfiKind.Toggle
    BlockKind.Callout -> FfiKind.Callout
    BlockKind.Divider -> FfiKind.Divider
    is BlockKind.Image -> FfiKind.Image(attachment)
}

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
