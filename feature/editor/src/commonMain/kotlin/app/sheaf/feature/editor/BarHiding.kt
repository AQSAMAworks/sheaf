// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import kotlinx.coroutines.launch
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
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

    /** The same for the bar at the foot, which stays while it is [writing]'s own. */
    fun footAway(height: Float): Float = if (writing) 0f else away(height)

    /** How far out of the way the bar at the foot is. */
    val footGone: Float get() = if (writing) 0f else gone

    /** The keyboard is up: only the bar at the top goes, as someone writes on. */
    var writing by mutableStateOf(false)

    /** Whether they may go: not while someone draws or chooses with them. */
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
 * caret goes somewhere, and as long as they are [needed]. While the keyboard is up ([writing]) there is little room left, so
 * the one at the top goes as soon as something is written under it; reading back, or a tap on what is left of it, brings it back.
 */
@Composable
internal fun BarHiding.Follow(controller: EditorController, list: LazyListState, needed: Boolean, enabled: Boolean, writing: Boolean) {
    val stay by rememberUpdatedState(needed || !enabled)
    allowed = !stay
    LaunchedEffect(this, stay) { if (stay) settle(0f) }
    SideEffect { this.writing = writing }
    LaunchedEffect(this, writing) { if (!writing) settle(0f) }
    LaunchedEffect(this, controller, writing, enabled) {
        if (!writing || !enabled) return@LaunchedEffect
        // Words only: a line that is moved or ticked leaves it be.
        var before = controller.content.value.blocks
        controller.content.collect { now ->
            val line = controller.selection.value?.block
            val wrote = line != null && now.blocks !== before && before.firstOrNull { it.id == line }?.text.let { it != null && it != now.blocks.firstOrNull { b -> b.id == line }?.text }
            before = now.blocks
            if (wrote && gone < 1f && allowed && list.canScrollBackward && !list.isScrollInProgress) launch { settle(1f) }
        }
    }
    LaunchedEffect(this, list, writing) {
        snapshotFlow { !list.canScrollBackward || (!list.canScrollForward && !writing) }.collect { atEnd ->
            if (atEnd && !list.isScrollInProgress) settle(0f)
        }
    }
    LaunchedEffect(this, list, writing) {
        // At either end once the page has come to rest.
        snapshotFlow { list.isScrollInProgress }.collect { moving -> if (!moving && (!list.canScrollBackward || (!list.canScrollForward && !writing))) settle(0f) }
    }
    LaunchedEffect(this, controller) { controller.selection.drop(1).collect { if (it != null && !this@Follow.writing) settle(0f) } }
}

@Composable
internal fun rememberBarHiding(cover: PageCover): BarHiding {
    val shadow = with(LocalDensity.current) { 24.dp.toPx() }
    return remember(cover, shadow) { BarHiding(cover, shadow) }
}

/** Whether the keyboard is up, where a test says so; null asks the window. */
internal val LocalKeyboardUp = staticCompositionLocalOf<Boolean?> { null }
