// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FrameWatchTest {
    private val ms = 1_000_000L
    private val tick = 1_000_000_000L / 120

    private fun tally(frames: List<Frame>): FrameStats {
        val tally = FrameTally()
        frames.forEachIndexed { i, frame -> tally.add(frame, frames.getOrNull(i - 1)) }
        return tally.stats()
    }

    /** [count] frames, one every [every], each taking [took]. */
    private fun run(count: Int, every: Long = tick, took: Long = 4 * ms, from: Long = 0) =
        List(count) { Frame(at = from + it * every, took = took, budget = tick) }

    @Test
    fun aSteadyRunHasTheDisplaysOwnSpeed() {
        val stats = tally(run(240))
        assertEquals(120f, stats.rate, 0.5f)
        assertEquals(0, stats.late)
        assertEquals(FrameVerdict.Smooth, stats.verdict(120f))
    }

    @Test
    fun aRestIsNotSlowness() {
        // Two runs with two seconds of nothing between them.
        val stats = tally(run(120) + run(120, from = 3_000 * ms))
        assertEquals(120f, stats.rate, 1f)
    }

    @Test
    fun aPauseTheAppMadeItselfCounts() {
        // One frame took 300 ms, and nothing could be shown meanwhile.
        val stuck = Frame(at = 60 * tick, took = 300 * ms, budget = tick)
        val stats = tally(run(60) + stuck + run(60, from = stuck.at + 300 * ms))
        assertTrue(stats.rate < 100f, "was ${stats.rate}")
        assertEquals(300f, stats.worst)
        assertEquals(1, stats.late)
    }

    @Test
    fun framesInTimeOnASlowDisplayAreHeldBackNotLate() {
        val stats = tally(run(120, every = tick * 2))
        assertEquals(60f, stats.rate, 0.5f)
        assertEquals(FrameVerdict.HeldBack, stats.verdict(120f))
        assertEquals(FrameVerdict.Smooth, stats.verdict(60f))
    }

    @Test
    fun lateFramesSayWhatHeldThem() {
        val slow = List(20) { Frame(at = (100 + it * 2) * tick, took = 14 * ms, budget = tick, app = 2 * ms, draw = 3 * ms, gpu = 9 * ms) }
        val stats = tally(run(100) + slow)
        assertEquals(20, stats.late)
        assertEquals(FramePart.Gpu, stats.cause)
        assertEquals(FrameVerdict.Uneven, stats.verdict(120f))
        assertEquals(null, tally(run(10, took = 14 * ms)).cause, "nothing is blamed where the platform doesn't say")
    }

    @Test
    fun theTimesMostFramesTakeAreTheirMiddleAndTheirSlowEnd() {
        val stats = tally(run(90, took = 4 * ms) + run(10, took = 20 * ms, from = 90 * tick))
        assertEquals(4f, stats.typical, 0.3f)
        assertEquals(20f, stats.slow, 0.3f)
    }

    private class Hand : FrameSource {
        override val rate = 120f
        override val fastest = 120f
        var give: ((Frame) -> Unit)? = null

        override fun listen(onFrame: (Frame) -> Unit): () -> Unit {
            give = onFrame
            return { give = null }
        }
    }

    @Test
    fun itListensOnlyWhileSomeoneAsks() {
        val hand = Hand()
        val watch = FrameWatch(hand)
        val one = watch.listen()
        val two = watch.listen()
        one()
        one()
        assertTrue(hand.give != null, "ending one twice doesn't end the other")
        two()
        assertEquals(null, hand.give)
    }

    @Test
    fun theGaugesOwnFrameIsNoNews() {
        val hand = Hand()
        val watch = FrameWatch(hand)
        watch.listen()
        run(40).forEach { hand.give!!(it) }
        watch.publish()
        val shown = watch.live
        assertEquals(120, shown.rate)
        // Showing that drew one frame, a while after the last. It must not make the gauge draw again.
        hand.give!!(Frame(at = 39 * tick + 250 * ms, took = 3 * ms, budget = tick))
        watch.publish()
        assertTrue(shown === watch.live)
    }

    @Test
    fun aReportHasFiguresAndNoVerdictOfItsOwn() {
        val run = FrameRun(0, tally(run(240)), mapOf(FramePlace.Library to tally(run(240))), 120f, 120f, listOf("glass" to "clear"))
        val text = run.report("1.2", listOf("device" to "A phone"))
        assertTrue("device: A phone" in text && "glass: clear" in text && "display: 120 Hz now, up to 120 Hz" in text, text)
        assertTrue("library | 120 | 240 | 0 (0%) | " in text, text)
        assertFalse(text.endsWith("\n"))
    }
}
