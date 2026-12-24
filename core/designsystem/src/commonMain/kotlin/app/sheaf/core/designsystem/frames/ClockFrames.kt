// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Frames for a platform that says nothing of them: the time from one to the next. It asks for every frame while it
 * listens, so the window never rests meanwhile, and it can't tell where a late one lost its time. [scope] has the
 * window's frame clock.
 */
class ClockFrames(private val scope: CoroutineScope, private val refreshRate: () -> Float, override val device: List<Pair<String, String>>) : FrameSource {
    override val rate: Float get() = refreshRate()
    override val fastest: Float get() = rate

    override fun listen(onFrame: (Frame) -> Unit): () -> Unit {
        val job = scope.launch {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                // Half a tick of grace: a display's ticks are not to the nanosecond.
                if (now > last) onFrame(Frame(at = now, took = now - last, budget = (FrameTally.SECOND * 1.5f / rate).toLong()))
                last = now
            }
        }
        return job::cancel
    }
}
