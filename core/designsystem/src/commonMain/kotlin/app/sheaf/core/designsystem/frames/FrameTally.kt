// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

import kotlin.math.max

/**
 * Counts frames. Only movement has a speed: a frame long after the one before it (a caret blinking, a tap on a still
 * page) begins a run of its own, so the pauses between them don't pass for slowness. A pause that a slow frame made
 * itself still counts against it.
 */
internal class FrameTally {
    private var frames = 0
    private var late = 0
    private var moved = 0
    private var moving = 0L
    private var worst = 0L
    private val took = IntArray(BUCKETS)
    private val lost = IntArray(FramePart.entries.size)

    fun clear() {
        frames = 0
        late = 0
        moved = 0
        moving = 0
        worst = 0
        took.fill(0)
        lost.fill(0)
    }

    /** [before] is the frame that came before it, wherever that was drawn. */
    fun add(frame: Frame, before: Frame?) {
        frames++
        worst = max(worst, frame.took)
        took[(frame.took / BUCKET).toInt().coerceIn(0, BUCKETS - 1)]++
        if (frame.late) {
            late++
            frame.slowestPart()?.let { lost[it.ordinal]++ }
        }
        if (before != null && follows(frame, before)) {
            moved++
            moving += frame.at - before.at
        }
    }

    fun stats(): FrameStats = FrameStats(
        frames = frames,
        late = late,
        rate = if (moving > 0) moved * SECOND / moving else 0f,
        typical = share(0.5f),
        slow = share(0.95f),
        worst = worst / MILLI,
        lost = FramePart.entries.associateWith { lost[it.ordinal] }.filterValues { it > 0 },
    )

    /** The time that this share of the frames took no longer than, in milliseconds. */
    private fun share(of: Float): Float {
        if (frames == 0) return 0f
        val wanted = max(1, kotlin.math.ceil(frames * of).toInt())
        var seen = 0
        for (i in took.indices) {
            seen += took[i]
            if (seen >= wanted) return if (i == BUCKETS - 1) worst / MILLI else (i + 1) * BUCKET / MILLI
        }
        return worst / MILLI
    }

    companion object {
        const val SECOND = 1_000_000_000f
        const val MILLI = 1_000_000f

        /** Times are kept to a quarter of a millisecond, up to 100. */
        private const val BUCKET = 250_000L
        private const val BUCKETS = 400

        /** Longer than this between two frames is a pause and not movement. */
        private const val PAUSE = 100_000_000L

        fun follows(frame: Frame, before: Frame): Boolean = frame.at - before.at in 1..max(PAUSE, before.took + before.budget * 2)
    }
}

private fun Frame.slowestPart(): FramePart? = when (val most = maxOf(app, draw, gpu)) {
    0L -> null
    app -> FramePart.App
    draw -> FramePart.Draw
    else -> if (most == gpu) FramePart.Gpu else null
}

/** How a stretch of frames went; the times are in milliseconds. */
data class FrameStats(
    val frames: Int = 0,
    /** Frames that weren't ready when the display wanted them. */
    val late: Int = 0,
    /** Frames a second while something moved; 0 when nothing did. */
    val rate: Float = 0f,
    /** Half of the frames took no longer than this. */
    val typical: Float = 0f,
    /** All but one in twenty took no longer than this. */
    val slow: Float = 0f,
    val worst: Float = 0f,
    /** What the late ones spent the most time on, where the platform says. */
    val lost: Map<FramePart, Int> = emptyMap(),
) {
    val lateShare: Float get() = if (frames == 0) 0f else late.toFloat() / frames

    /** What made the most frames late. */
    val cause: FramePart? get() = lost.maxByOrNull { it.value }?.key
}

/** What the numbers come to. */
enum class FrameVerdict {
    /** Too few frames to say. */
    Unknown,

    /** Every frame the display can show, or near it, and in time. */
    Smooth,

    /** Frames were in time, but the display showed fewer than it can. */
    HeldBack,

    /** Enough frames were late to be seen. */
    Uneven,
}

/** [fastest] is how many frames a second the display could show. */
fun FrameStats.verdict(fastest: Float): FrameVerdict = when {
    frames < ENOUGH -> FrameVerdict.Unknown
    lateShare > SEEN -> FrameVerdict.Uneven
    rate > 0f && rate < fastest * NEARLY -> FrameVerdict.HeldBack
    else -> FrameVerdict.Smooth
}

private const val ENOUGH = 20
private const val SEEN = 0.05f
private const val NEARLY = 0.85f
