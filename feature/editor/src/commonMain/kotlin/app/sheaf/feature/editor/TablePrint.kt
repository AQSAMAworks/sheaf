// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import app.sheaf.core.model.BlockKind

/** Below this many points a printed column's text and padding shrink with it, down to half. */
private const val RoomyColumn = 60f

/**
 * Lays [table] out for print at [width] pixels, its columns sharing the width. Many columns get smaller text rather
 * than running off the paper. [measure] lays text out in a column of the given width, from the side its first letter
 * (or the style) says.
 */
internal fun tablePiece(
    x: Float,
    width: Float,
    table: BlockKind.Table,
    spec: PageSpec,
    u: Float,
    uiDirection: TextDirection,
    body: TextStyle,
    measure: (AnnotatedString, TextStyle, Float) -> TextLayoutResult,
): Piece {
    val direction = tableDirection(table) ?: uiDirection
    val column = width / table.columns.size
    val scale = (column / u / RoomyColumn).coerceIn(.5f, 1f)
    val style = body.copy(
        fontSize = body.fontSize * .95f * scale,
        lineHeight = body.lineHeight * .95f * scale,
        textDirection = direction,
    )
    val pad = 7 * u * scale
    val rows = table.rows.mapIndexed { i, row ->
        val cellStyle = if (i == 0) style.copy(fontWeight = FontWeight.SemiBold) else style
        row.cells.map { measure(AnnotatedString(it), cellStyle, column - 2 * pad) }
    }
    val pageRoom = if (spec.height.isInfinite()) Float.POSITIVE_INFINITY else (spec.height - 2 * spec.margin) * u
    return TablePiece(x, width, column, pad, rows, direction == TextDirection.Rtl, pageRoom, u)
}

/** A table: hairlines, a tinted header and a rounded frame, splitting between pages only between its rows. */
private class TablePiece(
    x: Float,
    private val width: Float,
    private val column: Float,
    private val pad: Float,
    private val rows: List<List<TextLayoutResult>>,
    override val rtl: Boolean,
    pageRoom: Float,
    private val u: Float,
    /** The top of each row, and the foot of the last. */
    private val tops: List<Float> = rows.runningFold(0f) { y, row -> y + row.maxOf { it.size.height } + 2 * pad },
) : Piece(x, tops.last()) {
    // A row taller than a whole page has to split somewhere: between the lines of its longest cell.
    override val cuts: List<Float> = rows.flatMapIndexed { i, row ->
        val foot = tops[i + 1]
        // The header isn't left alone at the end of a page.
        if (i == 0 && rows.size > 1 && tops[2] <= pageRoom) return@flatMapIndexed emptyList()
        if (foot - tops[i] <= pageRoom) return@flatMapIndexed listOf(foot)
        val longest = row.maxBy { it.size.height }
        (0 until longest.lineCount - 1).map { tops[i] + pad + longest.getLineBottom(it) } + foot
    }

    // The header names the columns again on every page, unless it is so tall that it would crowd the rows out.
    override val repeats: Float = tops[1].takeIf { rows.size > 1 && it <= pageRoom / 4 } ?: 0f

    override fun DrawScope.draw() {
        val corner = CornerRadius(6 * u)
        val line = .75f * u
        val frame = Path().apply { addRoundRect(RoundRect(line / 2, line / 2, width - line / 2, height - line / 2, corner)) }
        clipPath(frame) { drawRect(PrintInk.code, size = Size(width, tops[1])) }
        for (y in tops.drop(1).dropLast(1)) drawRect(PrintInk.rule, Offset(0f, y - line / 2), Size(width, line))
        for (c in 1 until rows[0].size) drawRect(PrintInk.rule, Offset(column * c - line / 2, 0f), Size(line, height))
        drawPath(frame, PrintInk.rule, style = Stroke(line))
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, text ->
                val left = if (rtl) width - column * (c + 1) else column * c
                // Every cell of a column lines up on the table's start side, whatever language it is in.
                val edge = if (text.layoutInput.text.isEmpty()) 0f else (0 until text.lineCount).minOf { if (rtl) column - 2 * pad - text.getLineRight(it) else text.getLineLeft(it) }
                drawText(text, topLeft = Offset(left + pad + if (rtl) edge else -edge, tops[r] + pad))
            }
        }
    }
}
