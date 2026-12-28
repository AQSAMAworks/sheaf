// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.model.PictureLayout
import app.sheaf.core.model.CaptionPlace
import androidx.compose.runtime.Immutable
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.PictureSide
import kotlin.math.ln

/** Between two pictures that stand together, in dp. */
internal const val MosaicGap = 4f

/** What a picture is taken to be, width over height, until its file has been looked at. */
private const val UnknownAspect = 4f / 3

/** Side by side on a screen only a strip of a panorama, or of a page of pictures, is cut, so it leaves its neighbours room. */
private val MosaicAspects = .4f..3f

/** Where nothing may be cut, as on paper, only what isn't a picture any more is held back. */
private val WholeAspects = .1f..12f

/**
 * One row of the page, which is one row of its list too: a single block, or [blocks] that are pictures side by side,
 * each as wide as its share ([aspects]) of the row's height. A picture that has words [beside] it has them in its row, and
 * pictures laid out as a [PictureLayout.Row] or a [PictureLayout.Stack] are all in one. Compared by its contents, so a page
 * laid out again draws only the rows that changed.
 */
@Immutable
internal data class PageRow(
    val blocks: List<Block>,
    val aspects: List<Float> = emptyList(),
    /** Whether the row begins, or ends, its group of pictures. */
    val opens: Boolean = true,
    val closes: Boolean = true,
    val layout: PictureLayout = PictureLayout.Grid,
    /** What is nested under the picture: it stands next to it. */
    val beside: List<Block> = emptyList(),
) {
    /** The block the row goes by in the list. */
    val head: Block get() = blocks.first()

    /** Whether the row belongs to pictures that stand together, though it may hold only one of them. */
    val isMosaic: Boolean get() = aspects.isNotEmpty()

    /** Whether its pictures move in it, as cards or in a strip that slides. */
    val moves: Boolean get() = isMosaic && (layout == PictureLayout.Row || layout == PictureLayout.Stack)

    /** Whether ink over its pictures is drawn with each of them: where they lie can't be told from the row alone. */
    val carriesInk: Boolean get() = moves || (head.kind as? BlockKind.Image)?.caption?.place == CaptionPlace.Above && head.text.isNotBlank() && !isMosaic

    /** Whether lines of the note stand next to its picture, or its caption does, so that it leaves them room. */
    val hasLinesBeside: Boolean get() = beside.isNotEmpty() || !isMosaic && head.captionStandsBeside

    /** Whether any of those lines says something. Only paper asks: on the page a picture never moves by what is written next to it. */
    val hasWordsBeside: Boolean get() = beside.any { !it.isEmptyLine } || !isMosaic && head.captionStandsBeside

    /** How wide its picture is and how tall, in a [room] in dp, when it doesn't share its row with others. */
    fun pictureSize(kind: BlockKind.Image, aspect: Float?, room: Float): Pair<Float, Float> = if (hasLinesBeside) besideSize(kind, aspect, room) else loneSize(kind, aspect, room)

    /** Whether its picture stands at one side or the other only: a caption that was asked to be beside it has to have room there. */
    val keepsToSides: Boolean get() = !isMosaic && head.captionStandsBeside

    /**
     * [kind] with the side it stands on in this row: where it was put, whatever the lines next to it say. One that was put
     * nowhere leaves them its room, and stands where reading starts.
     */
    fun standing(kind: BlockKind.Image, rightToLeft: Boolean): BlockKind.Image =
        if (keepsToSides || beside.isNotEmpty() && !kind.isPlaced) kind.copy(side = if (kind.side.leaves(rightToLeft)) PictureSide.Right else PictureSide.Left) else kind

    /** How far from the left of its [room] that picture stands, [width] wide. */
    fun pictureLeft(kind: BlockKind.Image, room: Float, width: Float, rightToLeft: Boolean): Float = (room - width) * standing(kind, rightToLeft).side.share

    /** Where the lines next to that picture go: on the side with more room, or under it when they would be squeezed there. */
    fun linesPlace(kind: BlockKind.Image, room: Float, width: Float, rightToLeft: Boolean): LinesPlace {
        val left = pictureLeft(kind, room, width, rightToLeft)
        val onLeft = standing(kind, rightToLeft).side.leaves(rightToLeft)
        val free = (if (onLeft) left else room - left - width) - BesideGap
        return when {
            // The widest picture at a side leaves just this much.
            !keepsToSides && free < minOf(BesideWords, room - besideMost(room) - BesideGap) - .5f -> LinesPlace.Under
            onLeft -> LinesPlace.Left
            else -> LinesPlace.Right
        }
    }

    /** The same row with what its pictures are called [now]. */
    inline fun saying(now: (Block) -> Block) = copy(blocks = blocks.map(now))

    operator fun contains(id: BlockId): Boolean = blocks.any { it.id == id } || beside.any { it.id == id }
}

/** Where the lines nested in a picture go, seen from it. */
internal enum class LinesPlace { Left, Right, Under }

/** A line with nothing on it yet. */
private val Block.isEmptyLine: Boolean get() = kind.hasText && text.isBlank() && ink.isEmpty()

internal val Block.captionStandsBeside: Boolean get() = (kind as? BlockKind.Image)?.caption?.place == CaptionPlace.Beside && text.isNotBlank()

/**
 * How a page [width] dp wide lays out its pictures, whose shapes are [aspects] by attachment. On [paper] every picture is
 * whole, and nothing slides or is turned over.
 */
internal class PageShape(val width: Float, val aspects: Map<String, Float>, private val paper: Boolean = false) {
    /**
     * [shown] as rows. Pictures that follow each other at one depth stand together, as the first of them says, except one that
     * was given a size or a side of its own, or has words beside it.
     */
    fun rows(shown: List<Block>): List<PageRow> = buildList {
        var at = 0
        while (at < shown.size) {
            val first = shown[at]
            var end = at + 1
            if (first.kind is BlockKind.Image && nests(shown, at)) {
                while (end < shown.size && shown[end].depth > first.depth) end++
                add(PageRow(listOf(first), beside = shown.subList(at + 1, end)))
                at = end
                continue
            }
            if (first.joins(first)) while (end < shown.size && first.joins(shown[end]) && !nests(shown, end)) end++
            if (end - at < 2) {
                add(PageRow(listOf(shown[at++])))
                continue
            }
            val run = shown.subList(at, end)
            at = end
            val layout = (first.kind as BlockKind.Image).layout
            val shapes = run.map { (aspects[(it.kind as BlockKind.Image).attachment] ?: UnknownAspect).coerceIn(if (paper) WholeAspects else MosaicAspects) }
            when {
                layout == PictureLayout.Column -> run.forEachIndexed { i, block -> add(PageRow(listOf(block), opens = i == 0, closes = i == run.lastIndex, layout = layout)) }
                layout != PictureLayout.Grid && !paper -> add(PageRow(run, shapes, layout = layout))
                else -> {
                    val rows = mosaicRows(shapes, width - run.first().depth * 36)
                    rows.forEachIndexed { i, row -> add(PageRow(run.slice(row), shapes.slice(row), opens = i == 0, closes = i == rows.lastIndex)) }
                }
            }
        }
    }

    private fun nests(shown: List<Block>, at: Int) = shown.getOrNull(at + 1).let { it != null && it.depth > shown[at].depth }

    private fun Block.joins(other: Block) = flows && other.flows && parent == other.parent && depth == other.depth

    /**
     * Where each picture lies in its row of [rows], for the ink over it, on a page whose pictures begin [left] pixels into
     * the view with [dp] pixels to one dp.
     */
    fun places(rows: List<PageRow>, left: Float, dp: Float, rightToLeft: Boolean): Map<BlockId, PicturePlace> = buildMap {
        rows.forEachIndexed { at, row ->
            if (row.head.kind !is BlockKind.Image || row.carriesInk) return@forEachIndexed
            val indent = row.head.depth * 36f
            val room = width - indent
            val from = if (rightToLeft) 0f else indent
            val top = pictureTop(row, under = rows.getOrNull(at - 1))
            fun place(block: Block, x: Float, w: Float, h: Float) {
                // The whole of the picture, though its cell may show only the middle of it.
                val shape = aspects[(block.kind as BlockKind.Image).attachment] ?: (w / h)
                val whole = maxOf(w, h * shape)
                put(block.id, PicturePlace(left + (from + x + (w - whole) / 2) * dp, (top + (h - whole / shape) / 2) * dp, whole * dp))
            }
            if (row.isMosaic) {
                val free = room - MosaicGap * (row.blocks.size - 1)
                val tall = free / row.aspects.sum()
                var x = 0f
                row.blocks.forEachIndexed { i, block ->
                    val w = tall * row.aspects[i]
                    place(block, if (rightToLeft) room - x - w else x, w, tall)
                    x += w + MosaicGap
                }
            } else {
                val kind = row.head.kind as BlockKind.Image
                val aspect = aspects[kind.attachment]
                val (w, h) = row.pictureSize(kind, aspect, room)
                place(row.head, row.pictureLeft(kind, room, w, rightToLeft), w, h)
            }
        }
    }
}

/** Whether a picture goes in rows with those beside it, rather than stand where someone put it. */
private val Block.flows: Boolean get() = (kind as? BlockKind.Image)?.isPlaced == false && !captionStandsBeside

/** How much of the room beside a picture is on its left. */
internal val PictureSide.share: Float get() = at / 100f

/** This picture put on [side], [part] hundredths of the page wide now. In the middle next to [lines] it has to have a width, or it was put nowhere. */
internal fun BlockKind.Image.putOn(side: PictureSide, part: Int, lines: Boolean): BlockKind.Image =
    copy(side = side, width = if (lines && width == 0 && side == PictureSide.Center) part.coerceIn(BlockKind.Image.WIDTHS) else width)

/** Whether a picture has the lines next to it on its left, where it leaves more room; in the middle they go on from it as reading does. */
internal fun PictureSide.leaves(rightToLeft: Boolean): Boolean = if (this == PictureSide.Center) rightToLeft else at > 50

/** Between a picture and the words beside it, in dp. */
internal const val BesideGap = 12f

/** The least room words beside a picture have, in dp. */
private const val BesideWords = 120f

/** Where the whole of a picture lies, in pixels: its left edge at [x] in the view, its top [y] under its row's, [width] wide. */
internal data class PicturePlace(val x: Float, val y: Float, val width: Float)

/** Above the first row of a picture or a group, and under the last, in dp. */
internal const val PictureMargin = 8f

/** What a line of text leaves under itself, which a picture [under] it need not leave again, in dp. */
internal const val UnderLine = 8f

private fun pictureTop(row: PageRow, under: PageRow?): Float =
    (if (row.opens) PictureMargin else MosaicGap) - if (under?.head?.kind?.hasText == true) UnderLine else 0f

/** How tall a picture on its own may be, in dp, when it was given no size: over half of a phone's screen, and never all of it. */
private const val LoneHeight = 440f

/** Width over height of the narrowest picture shown whole: a long screenshot is cut to it. */
private const val NarrowestShape = .4f

/** What a picture on its own is taken to be until its file has been looked at. */
private const val LoneAspect = 1 / .6f

/**
 * The width and height, in dp, of a picture on its own in [room]: the width it was given, or all of it unless that would make
 * it taller than [LoneHeight], so an upright photo leaves room for words. Only a strip of a picture is cut.
 */
internal fun loneSize(kind: BlockKind.Image, aspect: Float?, room: Float): Pair<Float, Float> {
    val shown = loneShape(aspect, room)
    val width = when {
        // All of it can come out a hair over it.
        kind.width > 0 -> minOf(room * kind.width / 100, room)
        // One that would stop just short of the margins goes all the way: a hair's difference looks like a mistake.
        LoneHeight * shown > room * .9f -> room
        else -> LoneHeight * shown
    }
    return width to width / shown
}

private fun loneShape(aspect: Float?, room: Float) = (aspect ?: LoneAspect).coerceIn(NarrowestShape, maxOf(NarrowestShape, room / 96f))

/** How wide a picture may be, in dp, that leaves room for the lines beside it. */
internal fun besideMost(room: Float): Float = maxOf(room - BesideGap - BesideWords, room * .4f)

/** The same for a picture with words beside it: as wide as it was given while the words have room, or a little under half. */
internal fun besideSize(kind: BlockKind.Image, aspect: Float?, room: Float): Pair<Float, Float> {
    val shown = loneShape(aspect, room)
    val width = minOf(if (kind.width > 0) room * kind.width / 100 else minOf(room * .45f, LoneHeight * shown), besideMost(room))
    return width to width / shown
}

/** How tall the pictures of a strip are, in dp: all of them in [room] when they fit it, else so that the widest fits and the next one shows. */
internal fun stripHeight(aspects: List<Float>, room: Float): Float {
    val all = (room - MosaicGap * (aspects.size - 1)) / aspects.sum()
    return if (all >= 200f) minOf(all, 320f) else minOf(260f, room * .86f / aspects.max())
}

/** The size, in dp, of a card with a picture [aspect] wide in a stack [room] wide: whole, whatever the others are. */
internal fun cardSize(aspect: Float, room: Float): Pair<Float, Float> {
    val width = minOf(room * .8f, 420f, 340f * aspect)
    return width to width / aspect
}

/**
 * Splits pictures of these shapes, in their order, into rows [width] dp wide in which each is seen whole: a row is as
 * tall as makes its pictures fill it. Of all the ways to split them it takes the one whose rows come nearest to one
 * good height, so a row of three is never a strip and a tall one never stands alone while it has a neighbour.
 */
internal fun mosaicRows(aspects: List<Float>, width: Float): List<IntRange> {
    val good = (width * .55f).coerceIn(150f, 260f)
    val most = if (width < 600f) 4 else 5
    val best = FloatArray(aspects.size + 1) { if (it == 0) 0f else Float.MAX_VALUE }
    val from = IntArray(aspects.size + 1)
    for (end in 1..aspects.size) {
        // From the shortest row up, so of two ways as good the later rows hold more and the first pictures are larger.
        for (start in end - 1 downTo maxOf(0, end - most)) {
            val count = end - start
            var shapes = 0f
            for (i in start until end) shapes += aspects[i]
            val off = ln((width - MosaicGap * (count - 1)) / shapes / good)
            val cost = best[start] + off * off
            if (cost < best[end] - 1e-4f || best[end] == Float.MAX_VALUE) {
                best[end] = cost
                from[end] = start
            } else if (cost <= best[end] + 1e-4f && end == aspects.size) {
                from[end] = start
            }
        }
    }
    return buildList {
        var end = aspects.size
        while (end > 0) {
            add(0, from[end] until end)
            end = from[end]
        }
    }
}
