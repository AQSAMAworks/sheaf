// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The page going up with the keyboard, or with the format panel, so that the line being written stays in sight.
 *
 * It is one movement with one owner. The page keeps its size, and what comes up over its foot only counts as more of its
 * [cover]. As soon as that reaches the line, the page rises on it by just as much, as a picture ([push], read as the page is
 * placed): nothing is composed, no line is measured again, and it happens in the very frame the keyboard moves in, which a scroll asked for
 * from a coroutine is always late for. Once the cover rests, the same way is scrolled for good, which nobody can see.
 */
@Stable
internal class KeyboardRide(
    private val controller: EditorController,
    private val list: LazyListState,
    private val touch: RangeTouch,
    private val cover: PageCover,
    private val clearance: Int,
) {
    /** How much was covered when all was last at rest. */
    private var rest by mutableIntStateOf(cover.bottom)

    /** What the page is scrolled clear of while it rides: the rest is this ride's. */
    val settled: Int get() = minOf(rest, cover.bottom)

    /** How far up the page was last shown. */
    private var shown = 0f

    /** How far up the page is, in pixels. To be asked as it is placed. */
    fun push(): Float = wanted().also { shown = it }

    private fun wanted(): Float {
        val now = cover.bottom
        if (now <= rest) return 0f
        // What is under the page's foot moves with these too.
        list.firstVisibleItemScrollOffset
        val page = touch.root?.takeIf { it.isAttached } ?: return 0f
        val line = line(page) ?: return 0f
        // One that isn't in sight is left where it is: whoever scrolled away from it is reading something else.
        if (line.top > page.size.height || line.bottom < cover.top) return 0f
        return (line.bottom + clearance + cover.above - (page.size.height - now)).coerceIn(0f, now.toFloat())
    }

    /**
     * Where what is being written is in the page: all of its lines if they are few, else the one with the caret. How many are
     * few doesn't go by the room there is: that gets less on the way, and the page would jump from the one to the other.
     */
    private fun line(page: LayoutCoordinates): Rect? {
        val few = page.size.height / 4
        // A cell comes first: its table is what is selected in the note.
        cover.writtenIn?.takeIf { it.isAttached }?.let { return page.localBoundingBoxOf(it, clipBounds = false) }
        val selection = controller.selection.value ?: return null
        val field = touch.fieldOf(selection.block) ?: return null
        val at = field.at?.takeIf { it.isAttached }?.let { page.localBoundingBoxOf(it, clipBounds = false) } ?: return null
        if (at.height < few) return at
        val text = field.layout ?: return at
        return text.getCursorRect(selection.end.coerceIn(0, text.layoutInput.text.length)).translate(at.topLeft)
    }

    /** From here on the page is scrolled to where it was carried, which is where it was last seen. */
    private fun settle() {
        val by = if (cover.bottom > rest) shown else 0f
        rest = cover.bottom
        if (by > 0f) list.dispatchRawDelta(by)
    }

    suspend fun follow() = coroutineScope {
        launch {
            snapshotFlow { cover.bottom }.collectLatest { now ->
                if (now <= rest) {
                    rest = now
                } else {
                    // It rests when a frame or two bring nothing new.
                    repeat(REST_FRAMES) { withFrameNanos { } }
                    settle()
                }
            }
        }
        // A finger takes the page from where it is.
        launch { snapshotFlow { list.isScrollInProgress }.collect { if (it) settle() } }
    }
}

/** How many frames the cover has to stay as it is to be at rest. */
private const val REST_FRAMES = 3

/** Marks a field that is no line of the text (the title, a cell of a table), so that the page of [cover] rides clear of it too while it has the focus. */
internal fun Modifier.writtenIn(cover: PageCover): Modifier = this then WrittenInElement(cover)

private data class WrittenInElement(val cover: PageCover) : ModifierNodeElement<WrittenInNode>() {
    override fun create() = WrittenInNode(cover)

    override fun update(node: WrittenInNode) = node.move(cover)

    override fun InspectorInfo.inspectableProperties() {
        name = "writtenIn"
    }
}

private class WrittenInNode(private var cover: PageCover) : Modifier.Node(), FocusEventModifierNode {
    private var mine: LayoutCoordinates? = null

    fun move(to: PageCover) {
        if (to === cover) return
        val held = mine
        leave()
        cover = to
        if (held != null) enter()
    }

    override fun onFocusEvent(focusState: FocusState) = if (focusState.isFocused) enter() else leave()

    override fun onDetach() = leave()

    private fun enter() {
        mine = requireLayoutCoordinates().also { cover.writtenIn = it }
    }

    private fun leave() {
        if (mine != null && cover.writtenIn === mine) cover.writtenIn = null
        mine = null
    }
}
