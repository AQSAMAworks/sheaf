// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.motion.spring
import kotlinx.coroutines.flow.drop

/**
 * The bars over a note going out of the way as it is read on, and coming back as it is scrolled back. They move with the
 * finger, by as much as the page does, so nothing starts or stops on its own; let go of halfway they finish the way they were
 * going. The page itself is laid out as if they never moved.
 */
@Stable
internal class BarHiding(private val cover: PageCover, private val shadow: Float) : NestedScrollConnection {
    /** How far out of the way they are, 0 to 1. */
    var gone by mutableFloatStateOf(0f)
        private set

    /** How far a bar [height] pixels tall is moved out of the page now, its shadow with it. */
    fun away(height: Float): Float = gone * (height + shadow)

    /** Whether they may go: not while someone writes, draws or chooses with them. */
    var allowed = true
    private var going = false

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val way = maxOf(cover.top, cover.bottom) + shadow
        if (source != NestedScrollSource.UserInput && gone in listOf(0f, 1f)) return Offset.Zero
        if (!allowed || cover.top == 0 || consumed.y == 0f) return Offset.Zero
        gone = (gone - consumed.y / way).coerceIn(0f, 1f)
        going = consumed.y < 0f
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (gone > 0f && gone < 1f) settle(if (allowed && going) 1f else 0f)
        return Velocity.Zero
    }

    suspend fun settle(to: Float) {
        if (gone != to) AnimationState(gone).animateTo(to, spring(dampingRatio = 1f, stiffness = 500f)) { gone = value }
    }
}

/**
 * The bars' [BarHiding] for a note whose lines are in [list]. They come back when the note is at its start or its end, when the
 * caret goes somewhere, and as long as they are [needed].
 */
@Composable
internal fun BarHiding.Follow(controller: EditorController, list: LazyListState, needed: Boolean, enabled: Boolean) {
    val stay by rememberUpdatedState(needed || !enabled)
    allowed = !stay
    LaunchedEffect(this, stay) { if (stay) settle(0f) }
    LaunchedEffect(this, list) {
        snapshotFlow { !list.canScrollBackward || !list.canScrollForward }.collect { atEnd ->
            if (atEnd && !list.isScrollInProgress) settle(0f)
        }
    }
    LaunchedEffect(this, list) {
        // At either end once the page has come to rest.
        snapshotFlow { list.isScrollInProgress }.collect { moving -> if (!moving && (!list.canScrollBackward || !list.canScrollForward)) settle(0f) }
    }
    LaunchedEffect(this, controller) { controller.selection.drop(1).collect { if (it != null) settle(0f) } }
}

@Composable
internal fun rememberBarHiding(cover: PageCover): BarHiding {
    val shadow = with(LocalDensity.current) { 24.dp.toPx() }
    return remember(cover, shadow) { BarHiding(cover, shadow) }
}
