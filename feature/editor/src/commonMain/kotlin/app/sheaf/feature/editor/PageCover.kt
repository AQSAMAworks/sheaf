// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * How much of a note's page the controls floating over it cover, in pixels from its top and from its foot. The note
 * scrolls under them, but it starts below the first, ends above the second, and the line being written never hides
 * under either. It is read while the page is laid out or placed, so a panel growing over the page or a keyboard coming up
 * recomposes nothing.
 */
@Stable
class PageCover {
    var top by mutableIntStateOf(0)

    /** The controls at the foot, the system's bar under them included. */
    var tools by mutableIntStateOf(0)

    /** How far the keyboard reaches over the system's bar at the foot; the controls stand on it. */
    val keyboard: Int get() = keyboardNow()
    internal var keyboardNow: () -> Int by mutableStateOf({ 0 })

    /** What floats over the page's foot on a large screen, which what is written stays clear of too. */
    var above by mutableIntStateOf(0)

    /** Keeps the room at the page's foot as it is: the page is going, and its keyboard with it. */
    var held by mutableStateOf<Int?>(null)

    /** The field with the focus where no line of the text has it: the title, a cell of a table. */
    internal var writtenIn: LayoutCoordinates? = null

    val bottom: Int get() = tools + keyboard
}

/** The cover of the page around a block, for the line being written in it. */
internal val LocalPageCover = staticCompositionLocalOf { PageCover() }

/** Starts the note's first item below what covers the top of the page. */
internal fun Modifier.below(cover: PageCover): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height + cover.top) { placeable.place(0, cover.top) }
}

/** [base]'s top and foot, with room under the last line for what covers the foot of the page. */
internal class CoveredPadding(private val base: PaddingValues, private val cover: PageCover, private val density: Density) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = 0.dp
    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = 0.dp
    override fun calculateTopPadding(): Dp = base.calculateTopPadding()
    override fun calculateBottomPadding(): Dp = base.calculateBottomPadding() + with(density) { (cover.held ?: cover.bottom).toDp() }
}

/** Brings what is asked for (the caret, a cell of a table) into the part of the page that can be seen. */
@OptIn(ExperimentalFoundationApi::class)
internal class CoveredView(private val whole: BringIntoViewSpec, private val cover: PageCover, private val foot: () -> Int = { cover.bottom }) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        whole.calculateScrollDistance(offset - cover.top, size, containerSize - cover.top - foot())
}
