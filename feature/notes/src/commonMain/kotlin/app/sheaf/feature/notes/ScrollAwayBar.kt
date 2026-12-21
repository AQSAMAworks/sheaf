// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt

/**
 * A bar over a list that leaves as the list scrolls on and comes back as soon as it scrolls back, wherever the list
 * is (the "enter always" pattern): on a phone the search bar gives its room to the notes while reading down, and
 * is one small flick away. While the bar moves it takes the scroll, so it and the list move with the finger as one.
 * The new-note button follows it out and back ([showing]).
 *
 * [canScroll] says whether the list can scroll at all: a short list that fits keeps its bar.
 */
@Stable
internal class ScrollAwayBar(private val canScroll: () -> Boolean) {
    /** How far the bar is pushed up, from 0 (all there) down to [limit] (all gone), in pixels. */
    var offset by mutableFloatStateOf(0f)
        private set

    /** Minus the bar's height, from its last layout. */
    private var limit by mutableFloatStateOf(0f)

    /** Off while searching or picking notes: the bar is then the thing in use. Turning it off brings the bar back. */
    var enabled by mutableStateOf(false)

    /** At least half of the bar shows. */
    val showing: Boolean get() = offset >= limit / 2f

    fun reset() {
        offset = 0f
    }

    /** Moves the bar by [delta] pixels (negative to hide), within its height; returns how far it moved. */
    fun scrollBy(delta: Float): Float {
        val before = offset
        offset = (offset + delta).coerceIn(limit, 0f)
        return offset - before
    }

    internal fun measured(height: Int) {
        limit = -height.toFloat()
        if (offset < limit) offset = limit
    }

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!enabled || available.y == 0f || !canScroll()) return Offset.Zero
            return Offset(0f, scrollBy(available.y))
        }
    }
}

/** Lays the bar out [ScrollAwayBar.offset] higher and that much shorter, so what sits under it moves up too. */
internal fun Modifier.scrollAway(bar: ScrollAwayBar): Modifier = clipToBounds().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    bar.measured(placeable.height)
    val shift = bar.offset.roundToInt()
    layout(placeable.width, (placeable.height + shift).coerceAtLeast(0)) { placeable.place(0, shift) }
}
