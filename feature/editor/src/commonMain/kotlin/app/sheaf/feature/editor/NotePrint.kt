// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.graphics.drawscope.Fill
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.CaptionStyle
import app.sheaf.core.model.CaptionPlace
import app.sheaf.core.model.CaptionLook
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as LineStyle
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.clock
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.DrawingCanvas
import kotlin.math.ceil
import kotlin.math.min

/**
 * A note as it goes onto paper: what [layoutNote] lays out for a PDF or a picture. [pictures] holds the images by
 * attachment hash; one missing (not synced to this device) prints as a quiet frame.
 */
internal class PrintNote(
    val title: String,
    val blocks: List<Block>,
    /** The line under the title: folder and date, already in the app's language. */
    val meta: String?,
    /** The app's language reads right to left: the title line and page numbers start on the right when empty. */
    val rightToLeft: Boolean,
    val pictures: Map<String, PrintPicture>,
    /** The typeface the note is set in; null for the system's own. */
    val family: FontFamily? = null,
    /** The pictures on its cover, by attachment hash. */
    val covers: List<String> = emptyList(),
    /** What stands under a to-do that was done at a time; null when it says nothing. */
    val doneLine: (Long) -> String? = { null },
    /** What a place or a recording is called when nobody named it. */
    val unnamed: (BlockKind) -> String = { "" },
)

/**
 * A picture for print: its [width] and [height] in pixels, known without decoding it, and [decode], which reads it
 * no bigger than the box it is given. It is decoded only while the page it is on is drawn, at the size it prints,
 * so a note with many large photos never holds more than one of them in memory.
 */
internal class PrintPicture(val width: Int, val height: Int, val decode: (maxWidth: Int, maxHeight: Int) -> ImageBitmap?) {
    companion object {
        /** A picture already in memory, drawn as it is. */
        fun of(bitmap: ImageBitmap) = PrintPicture(bitmap.width, bitmap.height) { _, _ -> bitmap }
    }
}

/** Paper sizes, in points (1/72 inch). Letter where it is the custom, A4 everywhere else. */
internal enum class Paper(val width: Float, val height: Float) {
    A4(595.28f, 841.89f),
    Letter(612f, 792f),
    ;

    companion object {
        /** The paper for a region code such as "US" or "SA". */
        fun forRegion(region: String?): Paper = if (region?.uppercase() in LetterRegions) Letter else A4

        private val LetterRegions = setOf("US", "CA", "MX", "PH", "CL", "CO", "VE", "GT", "CR", "PR", "PA", "DO", "SV", "NI", "BZ")
    }
}

/**
 * The page: [width] by [height] points with [margin] on every side, drawn at [unit] pixels per point. A [height] of
 * [Float.POSITIVE_INFINITY] is one tall page (a picture), [maxHeight] points at most.
 */
internal class PageSpec(
    val width: Float,
    val height: Float,
    val margin: Float,
    val unit: Float,
    val maxHeight: Float = Float.POSITIVE_INFINITY,
) {
    val contentWidth: Float get() = width - 2 * margin
}

/** A laid-out note: its [pages], each a list of placed pieces, ready to draw with [drawPage]. */
internal class PrintLayout(
    val spec: PageSpec,
    internal val pages: List<List<Placed>>,
    /** For a single tall page: its height in pixels. */
    val tallHeight: Float,
    /** Whether a tall page was cut short at [PageSpec.maxHeight]. */
    val cut: Boolean,
    private val measurer: TextMeasurer,
    private val footer: (page: Int, total: Int) -> TextLayoutResult?,
) {
    val pageCount: Int get() = pages.size

    /** Draws page [index] (from 0): white paper, the note, and the page number at the foot when there are pages. */
    fun drawPage(scope: DrawScope, index: Int) = with(scope) {
        drawRect(Color.White)
        val u = spec.unit
        val margin = spec.margin * u
        for (placed in pages[index]) {
            val piece = placed.piece
            // A nested block indents from the side its text starts: the right, for Arabic.
            val x = if (piece.rtl) 0f else piece.x
            translate(margin + x, margin + placed.y - placed.from) {
                clipRect(left = -x - margin, top = placed.from, right = size.width, bottom = placed.to) {
                    with(piece) { draw() }
                }
            }
        }
        // Ink goes over everything on the page, as it does in the note.
        for (placed in pages[index]) for (ink in placed.piece.ink) {
            if (placed.again) continue
            translate(margin, margin + placed.y - placed.from) {
                // A block split between pages has its ink split with it; only at the block's own ends does ink run out over what is around.
                val top = if (placed.from == 0f && ink.from == 0f) -size.height else placed.from
                val bottom = if (placed.to == placed.piece.height && !ink.goesOn) placed.to + size.height else placed.to
                clipRect(left = -margin, top = top, right = size.width, bottom = bottom) {
                    val (left, right) = ink.span ?: placed.piece.inkSpan ?: (0f to spec.contentWidth * u)
                    val page = InkPage(left, right, width = right + margin, dp = u * PRINT_PER_DP, pictures = placed.piece.pictures)
                    for ((place, strokes) in page.placed(ink.block)) {
                        translate(place.x, place.y - ink.from + ink.at) { drawInk(strokes, place.scale, Color.White, measurer) }
                    }
                }
            }
        }
        val foot = footer(index + 1, pages.size) ?: return@with
        drawText(foot, topLeft = Offset((size.width - foot.size.width) / 2, size.height - margin / 2 - foot.size.height / 2))
    }
}

/** One piece of the flow, [height] pixels tall, drawn from its own top-left at [x] in the content box. */
internal abstract class Piece(val x: Float, open val height: Float) {
    /** Space above it, unless it starts a page. */
    var before = 0f

    /** Where it may be split between pages, in its own pixels: line bottoms for text, nothing for a picture. */
    open val cuts: List<Float> get() = emptyList()

    /** How much of its top is drawn again on each page it goes on to: a table's header row. */
    open val repeats: Float get() = 0f

    /** Whether it reads right to left, so its indent [x] counts from the right. */
    open val rtl: Boolean get() = false

    /** What was written by hand over the block this piece shows. */
    var ink: List<PieceInk> = emptyList()

    /** Where the pictures it shows lie in it, for the ink over them. */
    open val pictures: Map<BlockId, PicturePlace> get() = emptyMap()

    /** From where to where across the page the piece's drawing runs, for ink that grows with it; null for text. */
    open val inkSpan: Pair<Float, Float>? get() = null

    /** A heading wants at least the start of what follows on the same page. */
    open val keepWithNext: Boolean get() = false

    /** The same piece drawn [height] pixels tall, for a picture or drawing that can shrink to end a page; null if it can't. */
    open fun shrunk(height: Float): Piece? = null

    abstract fun DrawScope.draw()
}

/**
 * [piece], from its own [from] to [to] pixels, at [y] pixels down the content box; [again] when that part has been
 * drawn on an earlier page.
 */
internal class Placed(val piece: Piece, val from: Float, val to: Float, val y: Float, val again: Boolean = false)

/**
 * The ink over [block], drawn with a piece whose top is [from] pixels under the block's. [goesOn] when another piece
 * carries the rest of it. In a piece that holds several, the block begins [at] pixels under its top, and its lines go over [span].
 */
internal class PieceInk(val block: Block, val from: Float = 0f, val goesOn: Boolean = false, val at: Float = 0f, val span: Pair<Float, Float>? = null)

/** Points on paper to one dp of the note on a screen: 11-point text for the screen's 16. */
private const val PRINT_PER_DP = 11f / 16f

/** The colours of the printed page: fixed, whatever the app's theme, so every export reads alike on white paper. */
internal object PrintInk {
    val text = Color(0xFF1C1B1F)
    val muted = Color(0xFF5B605D)
    val accent = Color(0xFF2F6B55)
    val rule = Color(0xFFD5D9D6)
    val code = Color(0xFFF1F3F2)
    val callout = Color(0xFFE5F0EA)
    val inlineCode = Color(0xFFE8ECEA)
    val highlight = Color(0xFFFFEFA0)
    val link = Color(0xFF1F5E8C)
}

private val PrintInline = InlineColors(
    code = PrintInk.inlineCode,
    highlight = PrintInk.highlight,
    link = PrintInk.link,
    mark = Color.Unspecified,
    current = Color.Unspecified,
    onCurrent = Color.Unspecified,
)

/**
 * Lays [note] out on [spec]'s pages, measuring text with [measurer] at [PageSpec.unit] pixels per point. Text is
 * real text in the platform's own shaping, so Arabic joins and runs right to left; each block takes the direction
 * of its first letter, like the editor. Blocks split between pages only between lines; pictures and drawings shrink
 * to fit a page rather than split.
 */
internal fun layoutNote(
    note: PrintNote,
    spec: PageSpec,
    measurer: TextMeasurer,
    pageLabel: ((page: Int, total: Int) -> String)?,
    continues: String,
): PrintLayout {
    val u = spec.unit
    val width = spec.contentWidth * u
    val density = Density(u)
    val pieces = ArrayList<Piece>()
    val uiDirection = if (note.rightToLeft) TextDirection.Rtl else TextDirection.Ltr

    // Text fills its column, so a right-to-left line lines up on the right like the editor's.
    fun measure(text: AnnotatedString, style: TextStyle, maxWidth: Float, fill: Boolean = true): TextLayoutResult {
        val direction = directionOf(text.text) ?: style.textDirection.takeIf { it != TextDirection.Unspecified } ?: uiDirection
        val w = ceil(maxWidth).toInt().coerceAtLeast(1)
        return measurer.measure(
            text,
            style.copy(textDirection = direction, textAlign = TextAlign.Start),
            constraints = if (fill) Constraints.fixedWidth(w) else Constraints(maxWidth = w),
            density = density,
            layoutDirection = LayoutDirection.Ltr,
        )
    }

    val body = TextStyle(color = PrintInk.text, fontSize = 11.sp, lineHeight = 16.5.sp, fontFamily = note.family)

    // The title, the line under it, and a short accent rule that opens the note.
    if (note.title.isNotBlank()) {
        pieces += TextPiece(0f, measure(AnnotatedString(note.title), body.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold), width))
    }
    if (!note.meta.isNullOrBlank()) {
        pieces += TextPiece(0f, measure(AnnotatedString(note.meta), body.copy(color = PrintInk.muted, fontSize = 9.5.sp, lineHeight = 13.sp), width))
            .apply { before = 4 * u }
    }
    if (pieces.isNotEmpty()) {
        val rtl = (pieces.first() as TextPiece).rtl
        pieces += RulePiece(width, 10 * u, 2 * u, 28 * u, rtl, PrintInk.accent).apply { before = 6 * u }
    }

    // Pictures stand together on paper as they do on the screen.
    val shape = PageShape(width / u / PRINT_PER_DP, note.pictures.mapValues { (_, it) -> it.width.toFloat() / it.height }, paper = true)
    // Its cover comes first, all of it: paper can't be turned to the pictures that had no room.
    val covers = coverBlocks(note.covers)
    if (covers.isNotEmpty()) {
        val first = covers.first()
        val kind = first.kind as BlockKind.Image
        val whole = PicturePiece(0f, width, first.id, kind, note.pictures[kind.attachment], spec, u)
        val most = width * .75f
        val opens = mutableListOf(if (whole.height > most) whole.shrunk(most) ?: whole else whole)
        for (row in shape.rows(covers.drop(1))) {
            val rest = if (row.isMosaic) row else PageRow(row.blocks, listOf(note.pictures[(row.head.kind as BlockKind.Image).attachment]?.let { it.width.toFloat() / it.height } ?: 3f))
            opens += MosaicPiece(0f, width, rest, note, spec, u) { _, _ -> null }.apply { before = MosaicGap * PRINT_PER_DP * u }
        }
        pieces.firstOrNull()?.before = 14 * u
        pieces.addAll(0, opens)
    }

    // The empty lines a note was left on would only make another page.
    val blocks = note.blocks.dropLastWhile { it.kind == BlockKind.Paragraph && it.text.isBlank() && it.ink.isEmpty() }
    val numbers = listNumbers(blocks)
    val reads = NoteDirection(note.title, blocks, if (note.rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr)
    var previous: BlockKind? = null
    val under = body.copy(color = PrintInk.muted, fontSize = 9.sp, lineHeight = 12.sp)

    /** The caption of a picture in the look it was given, no wider than [w]; one [on] a picture keeps its size against it. */
    fun caption(block: Block, w: Float, on: Boolean): Said {
        val look = (block.kind as BlockKind.Image).caption
        val pad = if (look.look == CaptionLook.Band) 6 * u else 0f
        val size = (if (on) CaptionSizesOn else CaptionSizes)[look.size.coerceIn(0, 2)] * PRINT_PER_DP * if (on) 1f else 1.09f
        val style = under.copy(
            color = look.printed(on).let { if (look.look == CaptionLook.Band) it.against else it },
            fontSize = size.sp,
            lineHeight = (size * 1.35f).sp,
            fontWeight = if (look.size == 2) FontWeight.Bold else if (on || look.size == 1) FontWeight.SemiBold else FontWeight.Normal,
        )
        return Said(measure(AnnotatedString(block.text), style, w - 2 * pad, fill = false), look.look, look.printed(on), pad, u)
    }

    /** What shows [block] in a column [width] wide. */
    fun piece(block: Block, indent: Float, width: Float): Piece = when (val kind = block.kind) {
        is BlockKind.Heading -> {
            val size = when (kind.level) { 1 -> 17; 2 -> 14; else -> 12 }
            val style = body.copy(fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontWeight = if (kind.level == 3) FontWeight.SemiBold else FontWeight.Bold)
            TextPiece(indent, measure(block.printed(), style, width - indent), keep = true)
        }
        is BlockKind.Bullet, is BlockKind.Numbered, is BlockKind.Todo, BlockKind.Toggle -> {
            val marker = 16 * u
            val checked = kind is BlockKind.Todo && kind.checked
            val style = if (checked) body.copy(color = PrintInk.muted, textDecoration = TextDecoration.LineThrough) else body
            val text = measure(block.printed(), style.copy(textDirection = reads.of(block.id).asText()), width - indent - marker)
            val number = (kind as? BlockKind.Numbered)?.let { measure(AnnotatedString("${numbers[block.id] ?: 1}."), body.copy(color = PrintInk.muted), marker * 2, fill = false) }
            val done = (kind as? BlockKind.Todo)?.takeIf { it.checked && block.text.isNotBlank() }?.doneAt?.let(note.doneLine)
                ?.let { measure(AnnotatedString(it), under.copy(fontSize = 8.sp, lineHeight = 11.sp, textDirection = if (text.rtl()) TextDirection.Rtl else TextDirection.Ltr), width - indent - marker) }
            ListPiece(indent, width - indent, marker, text, kind, number, u, done)
        }
        BlockKind.Quote -> BoxPiece(indent, width - indent, measure(block.printed(), body.copy(color = Color(0xFF3B403D)), width - indent - 14 * u), u, bar = PrintInk.accent)
        BlockKind.Callout -> BoxPiece(indent, width - indent, measure(block.printed(), body, width - indent - 24 * u), u, fill = PrintInk.callout)
        is BlockKind.Code -> BoxPiece(
            indent,
            width - indent,
            measure(AnnotatedString(block.text), body.copy(fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, lineHeight = 14.sp, textDirection = TextDirection.Ltr), width - indent - 24 * u),
            u,
            fill = PrintInk.code,
        )
        BlockKind.Divider -> RulePiece(width - indent, 12 * u, .75f * u, width - indent, false, PrintInk.rule, x = indent)
        is BlockKind.Image -> {
            val picture = note.pictures[kind.attachment]
            PicturePiece(indent, width - indent, block.id, kind, picture, spec, u, caption(block, (width - indent) * (if (kind.width > 0) kind.width / 100f else 1f) - 16 * u, on = true).takeIf { block.text.isNotBlank() && kind.caption.place.isOnPicture })
        }
        is BlockKind.Drawing -> DrawingPiece(indent, width - indent, kind, spec, u, measurer)
        is BlockKind.Place -> {
            val name = body.copy(fontWeight = FontWeight.SemiBold)
            val room = width - indent - 24 * u
            PlacePiece(
                indent, width - indent, note.pictures[kind.map],
                measure(AnnotatedString(block.text.ifBlank { note.unnamed(kind) }), name, room),
                measure(AnnotatedString(kind.address.ifBlank { coordinates(kind.latitude, kind.longitude) }), under, room),
                u,
            )
        }
        is BlockKind.Audio -> SoundPiece(
            indent, width - indent, kind.levels,
            measure(AnnotatedString(block.text.ifBlank { note.unnamed(kind) }), body.copy(fontWeight = FontWeight.SemiBold), width - indent - 90 * u),
            measure(AnnotatedString(clock(kind.durationMs)), under.copy(textDirection = TextDirection.Ltr), 60 * u, fill = false),
            u,
        )
        is BlockKind.Table -> tablePiece(indent, width - indent, kind, spec, u, uiDirection, body) { t, style, w -> measure(t, style, w) }
        BlockKind.Paragraph -> TextPiece(indent, measure(block.printed(), body, width - indent))
    }

    /** Between a block and the one before it. */
    fun gap(kind: BlockKind, previous: BlockKind?): Float {
        val inList = kind is BlockKind.Bullet || kind is BlockKind.Numbered || kind is BlockKind.Todo
        return when {
            kind is BlockKind.Heading -> if (kind.level == 1) 16 else 12
            inList && (previous is BlockKind.Bullet || previous is BlockKind.Numbered || previous is BlockKind.Todo) -> 3
            else -> 8
        } * u
    }

    /** What is under a picture that stands alone, or over it. */
    fun captionOf(block: Block, piece: Piece, indent: Float, width: Float): Piece? {
        if (block.kind !is BlockKind.Image || block.text.isBlank() || (block.kind as BlockKind.Image).caption.place.isOnPicture) return null
        // Under the picture, wherever that stands.
        val over = piece as PicturePiece
        val room = minOf(width - indent, maxOf(over.width, 150 * u))
        val left = (over.left + over.width / 2 - room / 2).coerceIn(0f, width - indent - room)
        return CaptionPiece(indent + left, room, caption(block, room, on = false), keep = (block.kind as BlockKind.Image).caption.place == CaptionPlace.Above).apply { before = 4 * u }
    }

    for (row in shape.rows(blocks)) {
        val block = row.head
        val indent = block.depth * 18 * u
        val kind = block.kind
        if (row.hasWordsBeside) {
            val aspect = note.pictures[(kind as BlockKind.Image).attachment]?.let { it.width.toFloat() / it.height }
            val dp = PRINT_PER_DP * u
            val wide = besideSize(kind, aspect, (width - indent) / dp).first * dp
            val picture = PicturePiece(0f, wide, block.id, kind.copy(width = 0), note.pictures[kind.attachment], spec, u, caption(block, wide - 16 * u, on = true).takeIf { block.text.isNotBlank() && kind.caption.place.isOnPicture })
            val stands = row.pictureLeft(kind, width - indent, picture.width, note.rightToLeft)
            val place = row.linesPlace(kind, (width - indent) / dp, picture.width / dp, note.rightToLeft)
            val room = when (place) {
                LinesPlace.Left -> stands - BesideGap * dp
                LinesPlace.Right -> width - indent - stands - picture.width - BesideGap * dp
                LinesPlace.Under -> width - indent
            }
            val lines = ArrayList<Pair<Block, Piece>>()
            val words = buildList {
                if (block.captionStandsBeside) add(CaptionPiece(0f, room, caption(block, room, on = false), centred = false))
                var last: BlockKind? = null
                for (nested in row.beside) {
                    val inset = (nested.depth - block.depth - 1) * 18 * u
                    val shown = piece(nested, inset, room)
                    shown.before = gap(nested.kind, last)
                    lines += nested to shown
                    val said = captionOf(nested, shown, inset, room)
                    if (said != null && (nested.kind as BlockKind.Image).caption.place == CaptionPlace.Above) add(said)
                    add(shown)
                    if (said != null && (nested.kind as BlockKind.Image).caption.place != CaptionPlace.Above) add(said)
                    last = nested.kind
                }
            }
            val captioned = if (block.text.isBlank() || kind.caption.place != CaptionPlace.Above && kind.caption.place != CaptionPlace.Below) null else CaptionPiece(0f, picture.width, caption(block, picture.width, on = false))
            pieces += BesidePiece(indent, width - indent, picture, captioned, kind.caption.place == CaptionPlace.Above, words, stands, place, gap = BesideGap * dp).apply {
                before = 8 * u
                ink = (listOf(PieceInk(block)) + lines.map { (line, shown) -> PieceInk(line, at = topOf(shown), span = column) }).filter { it.block.ink.isNotEmpty() }
            }
            previous = kind
            continue
        }
        if (row.isMosaic) {
            pieces += MosaicPiece(indent, width - indent, row, note, spec, u) { picture, w -> caption(picture, w, on = (picture.kind as BlockKind.Image).caption.place.isOnPicture) }
                .apply {
                    before = (if (row.opens) 8f else MosaicGap * PRINT_PER_DP) * u
                    ink = row.blocks.filter { it.ink.isNotEmpty() }.map { PieceInk(it) }
                }
            previous = kind
            continue
        }
        val piece = piece(block, indent, width)
        val said = captionOf(block, piece, indent, width)
        piece.before = gap(kind, previous)
        if (said != null && (kind as BlockKind.Image).caption.place == CaptionPlace.Above) {
            said.before = piece.before
            piece.before = 4 * u
            pieces += said
        }
        pieces += piece
        previous = kind
        if (said != null && (kind as BlockKind.Image).caption.place != CaptionPlace.Above) pieces += said
        if (block.ink.isEmpty()) continue
        val span = piece.inkSpan ?: (0f to width)
        val page = InkPage(span.first, span.second, width = span.second + spec.margin * u, dp = u * PRINT_PER_DP, pictures = piece.pictures)
        val hangs = page.inkBottom(block) - piece.height
        // What was written below the last line gets the room it takes, and may go on to another page.
        val goesOn = block === blocks.last() && hangs > 0f
        piece.ink = listOf(PieceInk(block, goesOn = goesOn))
        if (goesOn) pieces += WrittenPiece(block, piece.height, hangs + 8 * u, page, u)
    }

    return paginate(pieces, spec, measurer, density, pageLabel, continues, measure = { t, st, w -> measure(t, st, w) }, uiRtl = note.rightToLeft)
}

/** A block's text as printed: its styles, and web and email addresses shown as links. */
private fun Block.printed(): AnnotatedString = spans.annotated(PrintInline).withLinks(findLinks(text, spans), PrintInk.link)

private fun paginate(
    pieces: List<Piece>,
    spec: PageSpec,
    measurer: TextMeasurer,
    density: Density,
    pageLabel: ((Int, Int) -> String)?,
    continues: String,
    measure: (AnnotatedString, TextStyle, Float) -> TextLayoutResult,
    uiRtl: Boolean,
): PrintLayout {
    val u = spec.unit
    val footerStyle = TextStyle(color = PrintInk.muted, fontSize = 8.5.sp)
    val footer: (Int, Int) -> TextLayoutResult? = { page, total ->
        if (pageLabel == null || spec.height.isInfinite()) null else measurer.measure(pageLabel(page, total), footerStyle, density = density)
    }
    if (spec.height.isInfinite()) {
        // One tall page: everything in a column, stopped at the cap with a line saying the note goes on.
        val room = (spec.maxHeight - 2 * spec.margin) * u
        val placed = ArrayList<Placed>()
        var y = 0f
        var cut = false
        for ((i, piece) in pieces.withIndex()) {
            val top = if (i == 0) 0f else y + piece.before
            val left = room - 40 * u - top
            if (piece.height > left) {
                cut = true
                // What fits of a long table or paragraph is kept.
                val fits = piece.cuts.lastOrNull { it <= left }
                if (fits != null) {
                    placed += Placed(piece, 0f, fits, top)
                    y = top + fits
                }
                break
            }
            placed += Placed(piece, 0f, piece.height, top)
            y = top + piece.height
        }
        if (cut) {
            val note = TextPiece(0f, measure(AnnotatedString(continues), TextStyle(color = PrintInk.muted, fontSize = 10.sp, fontStyle = FontStyle.Italic), spec.contentWidth * u))
            placed += Placed(note, 0f, note.height, y + 16 * u)
            y += 16 * u + note.height
        }
        return PrintLayout(spec, listOf(placed), tallHeight = y + 2 * spec.margin * u, cut = cut, measurer = measurer, footer = footer)
    }

    val room = (spec.height - 2 * spec.margin) * u
    val pages = ArrayList<List<Placed>>()
    var page = ArrayList<Placed>()
    var y = 0f
    fun newPage() {
        pages += page
        page = ArrayList()
        y = 0f
    }
    for ((i, piece) in pieces.withIndex()) {
        var top = if (page.isEmpty()) 0f else y + piece.before
        // A heading goes over to the next page rather than end this one alone.
        if (piece.keepWithNext && page.isNotEmpty()) {
            val next = pieces.getOrNull(i + 1)
            val nextStart = next?.let { it.before + (it.cuts.firstOrNull() ?: it.height) } ?: 0f
            if (top + piece.height + nextStart > room) {
                newPage()
                top = 0f
            }
        }
        if (top + piece.height <= room) {
            page += Placed(piece, 0f, piece.height, top)
            y = top + piece.height
            continue
        }
        // A picture or drawing that nearly fits shrinks a little to use the page rather than leave a gap.
        val left = room - top
        if (page.isNotEmpty() && left >= piece.height * .65f && left >= room * .2f) {
            val smaller = piece.shrunk(left)
            if (smaller != null) {
                smaller.before = piece.before
                smaller.ink = piece.ink
                page += Placed(smaller, 0f, smaller.height, top)
                y = top + smaller.height
                continue
            }
        }
        // Too tall for what is left: split it between lines, or start it on a new page.
        var from = 0f
        // Goes over to the next page, under the piece's repeated top where there is room for more of it below.
        fun carryOn() {
            newPage()
            top = 0f
            val next = piece.cuts.firstOrNull { it > from } ?: piece.height
            if (piece.repeats > 0f && from >= piece.repeats && next - from <= room - piece.repeats) {
                page += Placed(piece, 0f, piece.repeats, 0f, again = true)
                top = piece.repeats
            }
        }
        while (from < piece.height) {
            val left = room - top
            if (piece.height - from <= left) {
                page += Placed(piece, from, piece.height, top)
                y = top + piece.height - from
                break
            }
            val cut = piece.cuts.lastOrNull { it > from && it - from <= left }
            when {
                cut != null -> {
                    page += Placed(piece, from, cut, top)
                    from = cut
                    carryOn()
                }
                page.isNotEmpty() -> {
                    newPage()
                    top = 0f
                }
                else -> {
                    // Not one line fits on an empty page (a very tall line): cut it where the page ends.
                    page += Placed(piece, from, from + left, 0f)
                    from += left
                    carryOn()
                }
            }
        }
    }
    if (page.isNotEmpty() || pages.isEmpty()) pages += page
    return PrintLayout(spec, pages, tallHeight = 0f, cut = false, measurer = measurer, footer = footer)
}

/** Room for the ink that hangs [height] pixels below the note's last block, [from] pixels under that block's top. */
private class WrittenPiece(block: Block, from: Float, height: Float, page: InkPage, u: Float) : Piece(0f, height) {
    init {
        ink = listOf(PieceInk(block, from))
    }

    private val span = page.left to page.right
    override val inkSpan get() = span
    override val pictures = page.pictures

    /** Between the written lines: wherever no stroke crosses. */
    override val cuts: List<Float> = run {
        val taken = page.placed(block).flatMap { (place, strokes) ->
            strokes.map { s ->
                val ys = (0 until s.pointCount).map { s.y(it) }
                (place.y + (ys.min() - s.width) * place.scale - from)..(place.y + (ys.max() + s.width) * place.scale - from)
            }
        }
        generateSequence(4 * u) { it + 4 * u }.takeWhile { it < height }.filter { y -> taken.none { y in it } }.toList()
    }

    override fun DrawScope.draw() = Unit
}

/** Plain text: a paragraph, a heading, the title. */
private class TextPiece(x: Float, val text: TextLayoutResult, keep: Boolean = false) : Piece(x, text.size.height.toFloat()) {
    private val keeps = keep
    override val keepWithNext: Boolean get() = keeps
    override val rtl: Boolean = text.rtl()
    override val cuts: List<Float> = text.lineBottoms()

    override fun DrawScope.draw() {
        drawText(text)
    }
}

private fun TextLayoutResult.lineBottoms(offset: Float = 0f): List<Float> = (0 until lineCount).map { getLineBottom(it) + offset }

private fun TextLayoutResult.rtl(): Boolean = layoutInput.text.isNotEmpty() && getParagraphDirection(0) == ResolvedTextDirection.Rtl

/** A list item: its bullet, number, checkbox or toggle mark on the side its text starts. */
private class ListPiece(
    x: Float,
    private val width: Float,
    private val marker: Float,
    private val text: TextLayoutResult,
    private val kind: BlockKind,
    private val number: TextLayoutResult?,
    private val u: Float,
    /** When it was done, under it. */
    private val done: TextLayoutResult?,
) : Piece(x, text.size.height + (done?.size?.height ?: 0).toFloat()) {
    override val rtl = text.rtl() || (text.layoutInput.text.isEmpty() && text.layoutInput.style.textDirection == TextDirection.Rtl)

    // The date never goes to a page of its own.
    override val cuts: List<Float> = text.lineBottoms().let { if (done == null) it else it.dropLast(1) }

    override fun DrawScope.draw() {
        val textX = if (rtl) width - marker - text.size.width else marker
        drawText(text, topLeft = Offset(textX, 0f))
        done?.let { drawText(it, topLeft = Offset(if (rtl) width - marker - it.size.width else marker, text.size.height.toFloat())) }
        // The mark sits centred on the first line.
        val lineMid = if (text.lineCount > 0) (text.getLineTop(0) + text.getLineBottom(0)) / 2 else height / 2
        val markCenter = if (rtl) width - marker / 2 else marker / 2
        when (kind) {
            is BlockKind.Bullet -> drawCircle(PrintInk.text, radius = 2.2f * u, center = Offset(markCenter - (if (rtl) -2 else 2) * u, lineMid))
            is BlockKind.Numbered -> {
                val n = number ?: return
                // The same gap between the number and the text on either side.
                val nx = if (rtl) width - marker + 4 * u else marker - 4 * u - n.size.width
                drawText(n, topLeft = Offset(nx, lineMid - n.size.height / 2f))
            }
            is BlockKind.Todo -> {
                val side = 9.5f * u
                val left = markCenter - side / 2 - (if (rtl) -1 else 1) * u
                val top = lineMid - side / 2
                if (kind.checked) {
                    drawRoundRect(PrintInk.accent, Offset(left, top), Size(side, side), CornerRadius(2 * u))
                    val tick = Path().apply {
                        moveTo(left + side * .22f, top + side * .52f)
                        lineTo(left + side * .42f, top + side * .72f)
                        lineTo(left + side * .78f, top + side * .30f)
                    }
                    drawPath(tick, Color.White, style = LineStyle(width = 1.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else {
                    drawRoundRect(PrintInk.muted, Offset(left, top), Size(side, side), CornerRadius(2 * u), style = LineStyle(width = .9f * u))
                }
            }
            BlockKind.Toggle -> {
                // A small down-pointing triangle: the toggle prints open, with what it holds below.
                val s = 3.2f * u
                val path = Path().apply {
                    moveTo(markCenter - s, lineMid - s * .6f)
                    lineTo(markCenter + s, lineMid - s * .6f)
                    lineTo(markCenter, lineMid + s * .7f)
                    close()
                }
                drawPath(path, PrintInk.muted)
            }
            else -> Unit
        }
    }
}

/** A quote (a bar on its reading-start side), a callout or code (a tinted, rounded box). */
private class BoxPiece(
    x: Float,
    private val width: Float,
    private val text: TextLayoutResult,
    private val u: Float,
    private val fill: Color? = null,
    private val bar: Color? = null,
) : Piece(x, text.size.height + (if (fill != null) 20 * u else 4 * u)) {
    private val padTop = if (fill != null) 10 * u else 2 * u
    override val rtl = text.rtl()
    override val cuts: List<Float> = text.lineBottoms(padTop)

    override fun DrawScope.draw() {
        if (fill != null) drawRoundRect(fill, size = Size(width, height), cornerRadius = CornerRadius(6 * u))
        if (bar != null) {
            val w = 2.5f * u
            drawRoundRect(bar, topLeft = Offset(if (rtl) width - w else 0f, 0f), size = Size(w, height), cornerRadius = CornerRadius(w / 2))
        }
        val inset = if (fill != null) 12 * u else 14 * u
        val tx = if (rtl) width - inset - text.size.width else inset
        drawText(text, topLeft = Offset(tx, padTop))
    }
}

/** A rule: the short accent under the title, or a divider across the page. */
private class RulePiece(
    private val width: Float,
    room: Float,
    private val thickness: Float,
    private val length: Float,
    private val fromRight: Boolean,
    private val color: Color,
    x: Float = 0f,
) : Piece(x, room) {
    override fun DrawScope.draw() {
        val left = if (fromRight) width - length else 0f
        drawRoundRect(color, topLeft = Offset(left, (height - thickness) / 2), size = Size(length, thickness), cornerRadius = CornerRadius(thickness / 2))
    }
}

/**
 * Pixels a picture is decoded at for each pixel it covers on the page: at least two per point, so a PDF page drawn
 * at one pixel per point (Android's) still prints its pictures sharply, about 1,000 pixels across the column.
 */
private fun pictureDetail(u: Float): Float = maxOf(1f, 2f / u)

/** A picture at the content width, or smaller to fit a page; a frame when the picture isn't on this device. */
private class PicturePiece(
    x: Float,
    private val room: Float,
    private val block: BlockId,
    private val kind: BlockKind.Image,
    private val picture: PrintPicture?,
    private val spec: PageSpec,
    private val u: Float,
    /** Its caption when that is written on it. */
    private val said: Said? = null,
    height: Float = pictureHeight(kind.printWidth(room), picture, spec, u),
) : Piece(x, height) {
    override fun shrunk(height: Float): Piece? = picture?.let { PicturePiece(x, room, block, kind, it, spec, u, said, height) }

    /** How wide it stands: less than it was given when it had to be made shorter. */
    val width: Float = kind.printWidth(room).let { most -> picture?.let { it.width * min(most / it.width, height / it.height) } ?: most }

    /** How far into its room it stands. */
    val left: Float = (room - width) * kind.side.share

    override val pictures: Map<BlockId, PicturePlace> get() = mapOf(block to PicturePlace(x + left, 0f, width))

    override fun DrawScope.draw() {
        val source = picture
        val w = width
        val detail = pictureDetail(u)
        // Decoded now, at the size it prints, and let go once the page is drawn.
        val image = source?.decode(ceil(w * detail).toInt().coerceAtLeast(1), ceil(height * detail).toInt().coerceAtLeast(1))
        if (image == null) {
            drawRoundRect(PrintInk.rule, topLeft = Offset(left, 0f), size = Size(width, height), cornerRadius = CornerRadius(6 * u), style = LineStyle(width = u))
            return
        }
        drawImage(image, dstOffset = IntOffset(left.toInt(), 0), dstSize = IntSize(w.toInt(), height.toInt()), filterQuality = FilterQuality.High)
        said?.drawOver(this, kind.caption.place, left, w, height)
    }
}

/** How wide on paper a picture that was given a width stands in [room]. */
private fun BlockKind.Image.printWidth(room: Float): Float = if (width > 0) room * width / 100 else room

/** A caption measured for paper, [pad] pixels inside the band behind it when it has one. */
private class Said(val text: TextLayoutResult, private val look: CaptionLook, private val band: Color, private val pad: Float, private val u: Float) {
    val width: Float = text.size.width + 2 * pad
    val height: Float = text.size.height + pad

    /** Draws it with its top left corner at [at]. A blurred shadow is none in a PDF, so a glow is a rim round the letters. */
    fun draw(scope: DrawScope, at: Offset) = with(scope) {
        val ink = text.layoutInput.style.color
        val place = at + Offset(pad, pad / 2)
        when (look) {
            CaptionLook.Plain -> Unit
            CaptionLook.Band -> drawRoundRect(band, at, Size(width, height), CornerRadius(4 * u))
            CaptionLook.Shadow -> drawText(text, color = ink.against.copy(alpha = .55f), topLeft = place + Offset(.7f * u, .9f * u))
            CaptionLook.Halo -> drawText(text, color = ink.against.copy(alpha = .8f), topLeft = place, drawStyle = LineStyle(width = 2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // The platform's paint keeps the last style it was given, so the letters themselves ask to be filled.
        drawText(text, color = ink, topLeft = place, drawStyle = Fill)
    }

    /** Draws it on a picture [w] by [h] at [left], where its [place] says. */
    fun drawOver(scope: DrawScope, place: CaptionPlace, left: Float, w: Float, h: Float) {
        val rim = 6 * u
        val y = when (place) {
            CaptionPlace.Top -> rim
            CaptionPlace.Middle -> (h - height) / 2
            else -> h - height - rim
        }
        scope.clipRect(left, 0f, left + w, h) { draw(this, Offset(left + (w - width) / 2, y.coerceAtLeast(0f))) }
    }
}

/** The colour of a caption on white paper, or [on] a picture: its letters', or its band's when it has one. */
private fun CaptionStyle.printed(on: Boolean): Color = when {
    on -> colorOn()
    color == InkColor.Ink -> if (look == CaptionLook.Plain && size == 0) PrintInk.muted else PrintInk.text
    color == InkColor.Paper -> if (look == CaptionLook.Plain) PrintInk.muted else Color.White
    else -> Color(Ink.argb(color, darkPaper = false))
}

/** A caption outside of its picture: centred on it, or at the head of the words beside it. */
private class CaptionPiece(x: Float, private val width: Float, private val said: Said, private val centred: Boolean = true, keep: Boolean = false) : Piece(x, said.height) {
    override val rtl = !centred && said.text.rtl()
    override val keepWithNext = keep

    override fun DrawScope.draw() = said.draw(this, Offset(if (centred) (width - said.width) / 2 else if (rtl) width - said.width else 0f, 0f))
}

/** A picture that stands [left] into its room with [words] of the note next to it, in their [place]. What is longer than the picture goes on under it. */
private class BesidePiece(x: Float, private val width: Float, private val picture: PicturePiece, private val said: Piece?, private val saidOver: Boolean, private val words: List<Piece>, private val left: Float, place: LinesPlace, gap: Float) : Piece(x, 0f) {
    /** The picture with what is said over or under it. */
    private val stands = picture.height + (said?.height ?: 0f)
    private val tops = buildList {
        var y = if (place == LinesPlace.Under) stands + gap else 0f
        words.forEachIndexed { i, piece ->
            if (i > 0) y += piece.before
            add(y)
            y += piece.height
        }
        add(y)
    }
    private val top = if (saidOver) said?.height ?: 0f else 0f
    override val height = maxOf(stands, tops.last())

    /** Never through the picture; past its foot, wherever its words may be. */
    override val cuts: List<Float> = words.flatMapIndexed { i, piece -> (piece.cuts + piece.height).map { it + tops[i] } }.filter { it >= stands && it < height }.let { if (it.isEmpty()) it else (it + height) }

    private val from = if (place == LinesPlace.Right) left + picture.width + gap else 0f

    /** From where to where its words go. */
    val column: Pair<Float, Float> = x + from to x + if (place == LinesPlace.Left) left - gap else width

    fun topOf(word: Piece): Float = tops[words.indexOf(word)]

    override val pictures: Map<BlockId, PicturePlace> =
        picture.pictures.mapValues { (_, at) -> at.copy(x = x + left + at.x, y = at.y + top) } + words.flatMap { it.pictures.entries }.associate { (id, at) -> id to at.copy(x = x + from + at.x) }

    override fun DrawScope.draw() {
        translate(left = left, top = top) { with(picture) { draw() } }
        said?.let { translate(left = left, top = if (saidOver) 0f else picture.height) { with(it) { draw() } } }
        words.forEachIndexed { i, piece -> translate(from + if (piece.rtl) 0f else piece.x, tops[i]) { with(piece) { draw() } } }
    }
}

/** A row of pictures side by side, each over its own caption. */
private class MosaicPiece(
    x: Float,
    private val width: Float,
    private val row: PageRow,
    private val note: PrintNote,
    spec: PageSpec,
    private val u: Float,
    measure: (Block, Float) -> Said?,
) : Piece(x, 0f) {
    private val gap = MosaicGap * PRINT_PER_DP * u
    private val tall = ((width - gap * (row.blocks.size - 1)) / row.aspects.sum()).let { if (spec.height.isInfinite()) it else min(it, (spec.height - 2 * spec.margin) * u * .8f) }
    private val captions = row.blocks.mapIndexed { i, block -> if (block.text.isBlank()) null else measure(block, (tall * row.aspects[i] - 8 * u).coerceAtLeast(30 * u)) }
    private val on = row.blocks.map { (it.kind as BlockKind.Image).caption.place.isOnPicture }
    override val height = tall + (captions.indices.maxOfOrNull { i -> captions[i]?.height?.takeIf { !on[i] } ?: 0f } ?: 0f).let { if (it > 0) it + 6 * u else 0f }

    /** Each picture's left edge. In a right-to-left app the first stands on the right, as it does on the screen. */
    private val lefts = buildList {
        // Made shorter to fit a page, they stand in the middle of it.
        var at = (width - tall * row.aspects.sum() - gap * (row.blocks.size - 1)).coerceAtLeast(0f) / 2
        for (aspect in row.aspects) {
            val w = tall * aspect
            add(if (note.rightToLeft) width - at - w else at)
            at += w + gap
        }
    }

    override val pictures: Map<BlockId, PicturePlace> = buildMap {
        row.blocks.forEachIndexed { i, block ->
            val w = tall * row.aspects[i]
            val shape = note.pictures[(block.kind as BlockKind.Image).attachment]?.let { it.width.toFloat() / it.height } ?: row.aspects[i]
            val whole = maxOf(w, tall * shape)
            put(block.id, PicturePlace(x + lefts[i] + (w - whole) / 2, (tall - whole / shape) / 2, whole))
        }
    }

    override fun DrawScope.draw() {
        val detail = pictureDetail(u)
        row.blocks.forEachIndexed { i, block ->
            val w = tall * row.aspects[i]
            val left = lefts[i]
            val picture = note.pictures[(block.kind as BlockKind.Image).attachment]
            val image = picture?.let { it.decode(ceil(maxOf(w, tall * it.width / it.height) * detail).toInt(), ceil(maxOf(tall, w * it.height / it.width) * detail).toInt()) }
            if (image == null) {
                drawRoundRect(PrintInk.rule, topLeft = Offset(left, 0f), size = Size(w, tall), cornerRadius = CornerRadius(4 * u), style = LineStyle(width = u))
            } else {
                drawFilling(image, left, w, tall)
            }
            captions[i]?.let { if (on[i]) it.drawOver(this, (block.kind as BlockKind.Image).caption.place, left, w, tall) else it.draw(this, Offset(left + (w - it.width) / 2, tall + 4 * u)) }
        }
    }
}

/** [image] over all of a box [w] by [h] at [left], its middle kept and its sides cut where the shapes differ. */
private fun DrawScope.drawFilling(image: ImageBitmap, left: Float, w: Float, h: Float) {
    val scale = min(image.width / w, image.height / h)
    val cutW = (w * scale).toInt().coerceIn(1, image.width)
    val cutH = (h * scale).toInt().coerceIn(1, image.height)
    drawImage(
        image,
        srcOffset = IntOffset((image.width - cutW) / 2, (image.height - cutH) / 2),
        srcSize = IntSize(cutW, cutH),
        dstOffset = IntOffset(left.toInt(), 0),
        dstSize = IntSize(ceil(w).toInt(), ceil(h).toInt()),
        filterQuality = FilterQuality.High,
    )
}

/** A place: its map with a pin on it, when the note keeps one, over its name and where it is. */
private class PlacePiece(
    x: Float,
    private val width: Float,
    private val map: PrintPicture?,
    private val name: TextLayoutResult,
    private val address: TextLayoutResult,
    private val u: Float,
) : Piece(x, (if (map == null) 0f else width * MapShape) + name.size.height + address.size.height + 22 * u) {
    override val rtl = name.rtl()

    override fun DrawScope.draw() {
        val mapHeight = if (map == null) 0f else width * MapShape
        val round = CornerRadius(6 * u)
        if (map != null) {
            val detail = pictureDetail(u)
            val image = map.decode(ceil(width * detail).toInt(), ceil(width * detail * map.height / map.width).toInt())
            val outline = Path().apply { addRoundRect(RoundRect(0f, 0f, width, mapHeight, topLeftCornerRadius = round, topRightCornerRadius = round)) }
            clipPath(outline) { if (image != null) drawFilling(image, 0f, width, mapHeight) else drawRect(PrintInk.code, size = Size(width, mapHeight)) }
            drawPin(Offset(width / 2, mapHeight / 2), 15 * u, PrintInk.accent, Color.White)
        }
        drawRoundRect(PrintInk.rule, size = Size(width, height), cornerRadius = round, style = LineStyle(width = .75f * u))
        drawText(name, topLeft = Offset(12 * u, mapHeight + 9 * u))
        drawText(address, topLeft = Offset(12 * u, mapHeight + 11 * u + name.size.height))
    }
}

/** A recording, which paper can only name: its length and the shape of its sound. */
private class SoundPiece(
    x: Float,
    private val width: Float,
    private val levels: String,
    private val name: TextLayoutResult,
    private val length: TextLayoutResult,
    private val u: Float,
) : Piece(x, name.size.height + 46 * u) {
    override val rtl = name.rtl()

    override fun DrawScope.draw() {
        drawRoundRect(PrintInk.rule, size = Size(width, height), cornerRadius = CornerRadius(6 * u), style = LineStyle(width = .75f * u))
        drawText(name, topLeft = Offset(if (rtl) width - 12 * u - name.size.width else 12 * u, 10 * u))
        drawText(length, topLeft = Offset(if (rtl) 12 * u else width - 12 * u - length.size.width, 10 * u + (name.size.height - length.size.height) / 2f))
        translate(12 * u, name.size.height + 16 * u) { drawLevels(levels, Size(width - 24 * u, 20 * u), PrintInk.accent, 2 * u) }
    }
}

private fun pictureHeight(width: Float, picture: PrintPicture?, spec: PageSpec, u: Float): Float {
    if (picture == null) return 60 * u
    val natural = width * picture.height / picture.width
    val pageRoom = if (spec.height.isInfinite()) natural else (spec.height - 2 * spec.margin) * u * .7f
    return min(natural, pageRoom)
}

/** A drawing in its light inks on the white page, down to its lowest stroke, framed by a hairline. */
private class DrawingPiece(
    x: Float,
    private val width: Float,
    private val kind: BlockKind.Drawing,
    private val spec: PageSpec,
    private val u: Float,
    private val measurer: TextMeasurer,
    height: Float = drawingHeight(width, kind, spec, u),
) : Piece(x, height) {
    override fun shrunk(height: Float): Piece = DrawingPiece(x, width, kind, spec, u, measurer, height)

    override val inkSpan: Pair<Float, Float>
        get() {
            val w = DrawingCanvas.WIDTH * min(width / DrawingCanvas.WIDTH, height / drawnHeight(kind.strokes))
            return x + (width - w) / 2 to x + (width + w) / 2
        }

    override fun DrawScope.draw() {
        val canvasHeight = drawnHeight(kind.strokes)
        val scale = min(width / DrawingCanvas.WIDTH, height / canvasHeight)
        val w = DrawingCanvas.WIDTH * scale
        translate(left = (width - w) / 2) {
            drawRoundRect(PrintInk.rule, size = Size(w, height), cornerRadius = CornerRadius(6 * u), style = LineStyle(width = .75f * u))
            clipRect(0f, 0f, w, height) {
                drawInk(kind.strokes, scale, Color.White, measurer)
            }
        }
    }
}

private fun drawingHeight(width: Float, kind: BlockKind.Drawing, spec: PageSpec, u: Float): Float {
    val natural = width * drawnHeight(kind.strokes) / DrawingCanvas.WIDTH
    val pageRoom = if (spec.height.isInfinite()) natural else (spec.height - 2 * spec.margin) * u * .8f
    return min(natural, pageRoom)
}

/** Draws page [index] of [layout] into a new bitmap of [width] by [height] pixels. */
internal fun PrintLayout.pageBitmap(index: Int, width: Int, height: Int): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(Density(spec.unit), LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
        drawPage(this, index)
    }
    return bitmap
}
