// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlin.time.TimeSource

/** What became of a press on a note. */
internal enum class HoldEnd {
    /** It rested where it was until the finger lifted: the note is picked. */
    LetGo,

    /** The note went to another place in its list. */
    Carried,

    /** The platform's drag took it out of the list. */
    TakenOut,

    /** The platform wouldn't begin that drag. */
    Refused,

    /** The page scrolled, or the row was swiped, before it was a hold. */
    Scrolled,

    /** The finger went off the note before it was a hold. */
    LeftNote,
    SecondFinger,

    /** The system took the touch away. */
    Stopped,
}

/** The last press on a note that was a hold or nearly one, for the Developer page: how it went, and nothing of the note. */
internal data class HoldReport(val end: HoldEnd, val afterMs: Long, val early: Boolean, val moved: Float)

/** Kept only while the app runs. Every finger is heard on the one thread of the screen. */
internal object LastHold {
    var report by mutableStateOf<HoldReport?>(null)

    /** The platform wouldn't begin the drag the hold went on to. */
    fun refused() {
        report = report?.copy(end = HoldEnd.Refused)
    }
}

/**
 * One press on a note, from the finger's coming [down] on it. There is one answer to whether it is a hold, and it is the
 * note's own: whatever makes the row pick the note, which [holds] counts, makes this press one that carries it. A row may know
 * of a hold before the time for it is up (Android tells it of a firm press), and may still see one when the finger drifted
 * further than a scroll takes, askew, so that nothing scrolled.
 */
internal class NotePress(private val down: PointerInputChange, private val holds: () -> Int = { 0 }) {
    private val before = holds()
    private val began = TimeSource.Monotonic.markNow()
    private var heldAfter = -1L
    private var early = false

    /** Where the finger was when last heard of. */
    var at: Offset = down.position
        private set

    /** Whether the finger stays on the note, as [inside] says, for a hold. */
    suspend fun AwaitPointerEventScope.isHeld(inside: (Offset) -> Boolean): Boolean {
        val gone = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var end: HoldEnd? = null
            while (end == null) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (holds() != before) {
                    // The row has it, so the page mustn't scroll by this step.
                    event.changes.forEach { it.consume() }
                    break
                }
                val change = event.changes.firstOrNull { it.id == down.id }
                end = when {
                    change == null -> HoldEnd.Stopped
                    !change.pressed -> if (change.isConsumed) HoldEnd.Stopped else HoldEnd.LetGo
                    event.changes.size > 1 -> HoldEnd.SecondFinger
                    else -> null
                }
                if (end != null || change == null) break
                // Last of all, once the row, the page and a swipe have had it: the row lets go of a press for the same reasons.
                awaitPointerEvent(PointerEventPass.Final)
                at = change.position
                if (holds() != before) break
                end = if (change.isConsumed) HoldEnd.Scrolled else if (!inside(change.position)) HoldEnd.LeftNote else null
            }
            end
        }
        heldAfter = began.elapsedNow().inWholeMilliseconds
        early = holds() != before
        // A tap or a flick is no hold that failed.
        if (gone != null && heldAfter >= NEARLY_MS) end(gone, density)
        return gone == null
    }

    fun end(how: HoldEnd, density: Float) {
        LastHold.report = HoldReport(how, heldAfter, early, (at - down.position).getDistance() / density)
    }

    fun moved(to: Offset) {
        at = to
    }

    private companion object {
        const val NEARLY_MS = 200L
    }
}
