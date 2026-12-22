// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/** Where things are, in root coordinates. The bar answers it from its layout; tests answer it with numbers. */
internal interface PeekGeometry {
    /** The item under [point]. With [strict], only the middle of an item counts, so a slanted slide up stays put. */
    fun itemAt(point: Offset, strict: Boolean = false): Int?

    /** The row of the open card under [point]. */
    fun rowAt(point: Offset): Int?

    /** [point] is on the open card, between its rows included. */
    fun onCard(point: Offset): Boolean

    /** The item has a card with something in it. */
    fun canPeek(item: Int): Boolean
}

/** What lifting the finger did. */
internal sealed interface PeekResult {
    data object None : PeekResult
    data class Select(val item: Int) : PeekResult
    data class OpenRow(val item: Int, val row: Int) : PeekResult
}

/** What a change should feel like. */
internal enum class PeekFeel { None, Tick, Hold }

/**
 * The state of a bottom bar that answers a tap, a slide and a hold with one finger that never leaves the glass:
 *
 * - tap: go there;
 * - slide along the bar: the highlight and a label follow the finger, letting go goes there, sliding off cancels;
 * - hold, or rest while sliding: the item's card opens above it without leaving the screen;
 * - slide up into the card: rows light up, letting go opens the row;
 * - let go on the item: the card stays, to be tapped at leisure.
 *
 * The rules live here, away from the drawing, so they can be tested with plain numbers.
 */
@Stable
class PeekNavState {
    /** A finger is on the bar. */
    var held by mutableStateOf(false)
        private set

    /** The item under the finger, or under it last while its card is open. */
    var target by mutableStateOf<Int?>(null)
        private set

    /** The finger has slid from the item it landed on, so the bar shows where it is. */
    var scrubbing by mutableStateOf(false)
        private set

    /** The item whose card is open. */
    var peeked by mutableStateOf<Int?>(null)
        private set

    /** The row of the open card under the finger. */
    var row by mutableStateOf<Int?>(null)
        private set

    /** A card is open: Back should close it before anything else. */
    val isOpen: Boolean get() = peeked != null

    /** Opens an item's card without a finger: TalkBack, a keyboard, a screenshot. */
    fun open(item: Int) {
        reset()
        target = item
        peeked = item
    }

    fun dismiss() = reset()

    private fun reset() {
        held = false
        target = null
        scrubbing = false
        peeked = null
        row = null
    }

    internal fun down(point: Offset, at: PeekGeometry): Boolean {
        val item = at.itemAt(point) ?: return false
        reset()
        held = true
        target = item
        return true
    }

    internal fun move(point: Offset, at: PeekGeometry): PeekFeel {
        if (!held) return PeekFeel.None
        val open = peeked
        if (open == null) {
            val item = at.itemAt(point)
            if (item == target) return PeekFeel.None
            target = item
            scrubbing = true
            return if (item == null) PeekFeel.None else PeekFeel.Tick
        }
        val over = at.rowAt(point)
        if (over != null) {
            if (over == row) return PeekFeel.None
            row = over
            return PeekFeel.Tick
        }
        row = null
        val item = at.itemAt(point, strict = true)
        if (item == null || item == open) return PeekFeel.None
        target = item
        // Along the bar with a card open, the cards follow the finger; an item without one only shows its label.
        scrubbing = true
        peeked = item.takeIf(at::canPeek)
        return PeekFeel.Tick
    }

    /** The finger has rested on [target] for the length of a long press. */
    internal fun rest(at: PeekGeometry): PeekFeel {
        val item = target
        if (!held || peeked != null || item == null || !at.canPeek(item)) return PeekFeel.None
        peeked = item
        return PeekFeel.Hold
    }

    internal fun up(point: Offset, at: PeekGeometry): PeekResult {
        if (!held) return PeekResult.None
        val open = peeked
        if (open == null) {
            val item = target
            reset()
            return if (item == null) PeekResult.None else PeekResult.Select(item)
        }
        val chosen = at.rowAt(point)
        when {
            chosen != null -> {
                reset()
                return PeekResult.OpenRow(open, chosen)
            }
            // Let go on the item or on the card's edge: the card stays for a tap. Anywhere else is a change of mind.
            at.itemAt(point) != null || at.onCard(point) -> {
                held = false
                scrubbing = false
                row = null
            }
            else -> reset()
        }
        return PeekResult.None
    }

    /** The system took the gesture away. */
    internal fun cancel() {
        if (held) reset()
    }
}
