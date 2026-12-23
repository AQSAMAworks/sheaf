// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.motion.animateDpAsState
import app.sheaf.core.designsystem.motion.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.drop
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.designsystem.tick
import kotlin.math.roundToInt

/** [this] with the item at [from] taken out and put back in at [to]. */
internal fun <T> List<T>.moved(from: Int, to: Int): List<T> = if (from == to) this else toMutableList().apply { add(to, removeAt(from)) }

/** A row of a short list being carried: which one, and how far down the list it is. The others make room as it goes. */
@Stable
internal class RowsReorder<T>(items: List<T>) {
    /** The rows as they stand now, in the middle of a drag too. */
    var order by mutableStateOf(items)
        private set
    var carried by mutableStateOf<T?>(null)
        private set

    /** Where the carried row's top is, in rows from the list's top. */
    var at by mutableFloatStateOf(0f)
        private set
    private var before = items

    fun reset(items: List<T>) {
        if (carried == null) order = items
    }

    fun lift(item: T) {
        before = order
        at = order.indexOf(item).toFloat()
        carried = item
    }

    /** Carries the row on by [rows]; returns whether it changed places with another. */
    fun carry(rows: Float): Boolean {
        val item = carried ?: return false
        at = (at + rows).coerceIn(0f, order.lastIndex.toFloat())
        val from = order.indexOf(item)
        val to = at.roundToInt()
        if (from == to) return false
        order = order.moved(from, to)
        return true
    }

    /** Puts the row down where it is; returns the new order when it is one. */
    fun putDown(): List<T>? {
        carried = null
        return order.takeIf { it != before }
    }

    /** Leaves everything where it was. */
    fun cancel() {
        carried = null
        order = before
    }

    /** One place [up] or down without a drag, for a screen reader or a keyboard; null at the end of the list. */
    fun step(item: T, up: Boolean): List<T>? {
        val from = order.indexOf(item)
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in order.indices) return null
        order = order.moved(from, to)
        return order
    }
}

/**
 * A short list whose rows, all [rowHeight] tall, are put in order by hand: at once by the handle, which [row] places
 * with the modifier it is given, or by a hold anywhere on the row. [onOrder] gets the new order as the row is let go.
 */
@Composable
internal fun <T : Any> ReorderRows(items: List<T>, rowHeight: Dp, onOrder: (List<T>) -> Unit, modifier: Modifier = Modifier, row: @Composable (item: T, lifted: Boolean, handle: Modifier) -> Unit) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val rows = remember { RowsReorder(items) }
    remember(items) { rows.reset(items) }
    val tall = with(LocalDensity.current) { rowHeight.toPx() }
    val ordered by rememberUpdatedState(onOrder)
    Box(modifier.fillMaxWidth().height(rowHeight * rows.order.size)) {
        rows.order.forEachIndexed { index, item ->
            key(item) {
                val lifted = rows.carried == item
                val top by animateFloatAsState(
                    if (lifted) rows.at else index.toFloat(),
                    if (lifted) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "row",
                )
                val rise by animateDpAsState(if (lifted) 6.dp else 0.dp, label = "lift")
                val gesture = { hold: Boolean ->
                    Modifier.pointerInput(item, tall, hold) {
                        val start = { _: Offset ->
                            haptics.threshold()
                            rows.lift(item)
                        }
                        val end = {
                            haptics.drop()
                            rows.putDown()?.let(ordered)
                            Unit
                        }
                        if (hold) {
                            detectDragGesturesAfterLongPress(start, end, rows::cancel) { change, by ->
                                change.consume()
                                if (rows.carry(by.y / tall)) haptics.tick()
                            }
                        } else {
                            detectDragGestures(start, end, rows::cancel) { change, by ->
                                change.consume()
                                if (rows.carry(by.y / tall)) haptics.tick()
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .offset { IntOffset(0, (top * tall).roundToInt()) }
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            shadowElevation = rise.toPx()
                            scaleX = 1f + 0.02f * (rise / 6.dp)
                            scaleY = scaleX
                        }
                        .then(gesture(true))
                        .semantics {
                            customActions = buildList {
                                if (index > 0) add(CustomAccessibilityAction(strings.moveUp) { rows.step(item, up = true)?.let(ordered) != null })
                                if (index < rows.order.lastIndex) add(CustomAccessibilityAction(strings.moveDown) { rows.step(item, up = false)?.let(ordered) != null })
                            }
                        },
                ) { row(item, lifted, gesture(false)) }
            }
        }
    }
}
