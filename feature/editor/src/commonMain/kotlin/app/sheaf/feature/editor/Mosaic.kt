// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Immutable
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import kotlin.math.ln

/** Between two pictures that stand together, in dp. */
internal const val MosaicGap = 4f

/** What a picture is taken to be, width over height, until its file has been looked at. */
private const val UnknownAspect = 4f / 3

/** A strip of a panorama or a tall screenshot is cut to these, so it leaves its neighbours room. */
private val MosaicAspects = .5f..2.6f

/**
 * One row of the page, which is one row of its list too: a single block, or [blocks] that are pictures side by side,
 * each as wide as its share ([aspects]) of the row's height. Compared by its contents, so a page laid out again draws only
 * the rows that changed.
 */
@Immutable
internal data class PageRow(
    val blocks: List<Block>,
    val aspects: List<Float> = emptyList(),
    /** Whether the row begins, or ends, its group of pictures. */
    val opens: Boolean = true,
    val closes: Boolean = true,
) {
    /** The block the row goes by in the list. */
    val head: Block get() = blocks.first()

    /** Whether the row belongs to pictures that stand together, though it may hold only one of them. */
    val isMosaic: Boolean get() = aspects.isNotEmpty()

    /** The same row with what its pictures are called [now]. */
    inline fun saying(now: (Block) -> Block) = copy(blocks = blocks.map(now))

    operator fun contains(id: BlockId): Boolean = blocks.any { it.id == id }
}

/** How a page [width] dp wide lays out its pictures, whose shapes are [aspects] by attachment. */
internal class PageShape(val width: Float, val aspects: Map<String, Float>, private val together: Boolean = true) {
    /**
     * [shown] as rows. Pictures that follow each other at one depth stand together, except one written over, which
     * keeps the page's width so its marks stay where they were made; while the page is being written over ([together]
     * is off) all of them do.
     */
    fun rows(shown: List<Block>): List<PageRow> = buildList {
        var at = 0
        while (at < shown.size) {
            var end = at + 1
            if (together && shown[at].joins(shown[at])) while (end < shown.size && shown[at].joins(shown[end])) end++
            if (end - at < 2) {
                add(PageRow(listOf(shown[at++])))
                continue
            }
            val run = shown.subList(at, end)
            val shapes = run.map { (aspects[(it.kind as BlockKind.Image).attachment] ?: UnknownAspect).coerceIn(MosaicAspects) }
            val rows = mosaicRows(shapes, width - run.first().depth * 36)
            rows.forEachIndexed { i, row -> add(PageRow(run.slice(row), shapes.slice(row), opens = i == 0, closes = i == rows.lastIndex)) }
            at = end
        }
    }

    private fun Block.joins(other: Block) =
        kind is BlockKind.Image && other.kind is BlockKind.Image && ink.isEmpty() && other.ink.isEmpty() && parent == other.parent && depth == other.depth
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
