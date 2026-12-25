// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the gauge shows: the last moments of movement, newest frame last. */
data class FrameLive(val rate: Int = 0, val worst: Int = 0, val recent: List<FrameMark> = emptyList())

/** One frame on the gauge: how much of its time it used (1 is all of it). */
data class FrameMark(val share: Float) {
    val late: Boolean get() = share > 1f
}

/** One finished test: when it was, how it went over all and place by place, and what the app was set to meanwhile. */
class FrameRun(
    val at: Long,
    val all: FrameStats,
    val places: Map<FramePlace, FrameStats>,
    val rate: Float,
    val fastest: Float,
    val setup: List<Pair<String, String>>,
)

/**
 * Watches the frames of [source] while someone wants to know: the gauge over the app, or a test. Counting a frame redraws
 * nothing; what the interface reads ([live], [runs]) changes only in [publish] and [finish].
 */
@Stable
class FrameWatch(val source: FrameSource) {
    private val lock = Any()
    private var listeners = 0
    private var stop: (() -> Unit)? = null

    private var before: Frame? = null
    private val recent = ArrayDeque<Frame>()
    private var fresh = false

    private var testing = false
    private val all = FrameTally()
    private val places = FramePlace.entries.map { FrameTally() }

    /** Where the app is now. A test that goes through several places says itself which it means, in [during]. */
    @Volatile
    var place: FramePlace = FramePlace.Library

    @Volatile
    private var held: FramePlace? = null

    var live by mutableStateOf(FrameLive())
        private set

    /** The tests made since the app started, newest first. */
    val runs = mutableStateListOf<FrameRun>()

    /** A test is going on. */
    var running by mutableStateOf(false)
        private set

    /** Starts listening, until what is returned is run. Several may listen at once. */
    fun listen(): () -> Unit {
        if (listeners++ == 0) stop = source.listen(::take)
        var done = false
        return {
            if (!done) {
                done = true
                if (--listeners == 0) {
                    stop?.invoke()
                    stop = null
                }
            }
        }
    }

    private fun take(frame: Frame) = frameSync(lock) {
        val last = before
        before = frame
        val moving = last != null && FrameTally.follows(frame, last)
        // A frame alone after a pause may be the gauge's own, showing the last count: it is no news, or the gauge
        // would keep itself awake.
        if (moving || frame.late) fresh = true
        if (!moving) recent.clear()
        recent.addLast(frame)
        while (recent.size > MARKS) recent.removeFirst()
        if (testing) {
            all.add(frame, last)
            places[(held ?: place).ordinal].add(frame, last)
        }
    }

    /** Brings [live] up to date, if anything has moved since. */
    fun publish() {
        val next = frameSync(lock) {
            if (!fresh || recent.size < 2) return@frameSync null
            fresh = false
            val time = recent.last().at - recent.first().at
            if (time <= 0) return@frameSync null
            FrameLive(
                rate = ((recent.size - 1) * FrameTally.SECOND / time + 0.5f).toInt(),
                worst = (recent.maxOf { it.took } / FrameTally.MILLI + 0.5f).toInt(),
                recent = recent.map { FrameMark((it.took.toFloat() / it.budget).coerceIn(0f, 3f)) },
            )
        } ?: return
        live = next
    }

    /** Counts every frame drawn while [block] runs, and keeps the run unless it was cut short. [setup] describes the app. */
    suspend fun test(now: () -> Long, setup: List<Pair<String, String>>, block: suspend () -> Unit) {
        frameSync(lock) {
            all.clear()
            places.forEach { it.clear() }
            before = null
            testing = true
        }
        running = true
        val quit = listen()
        try {
            block()
            finish(now(), setup)
        } finally {
            quit()
            frameSync(lock) { testing = false }
            held = null
            running = false
        }
    }

    /** What is drawn while [block] runs belongs to [place], whatever the app shows on the way. */
    suspend fun during(place: FramePlace, block: suspend () -> Unit) {
        held = place
        try {
            block()
        } finally {
            held = null
        }
    }

    private fun finish(at: Long, setup: List<Pair<String, String>>) {
        val (overall, byPlace) = frameSync(lock) {
            all.stats() to FramePlace.entries.associateWith { places[it.ordinal].stats() }.filterValues { it.frames > 0 }
        }
        val run = FrameRun(
            at = at,
            all = overall,
            places = byPlace,
            rate = source.rate,
            fastest = source.fastest,
            setup = setup,
        )
        runs.add(0, run)
        while (runs.size > KEPT) runs.removeAt(runs.lastIndex)
    }

    private companion object {
        /** How many frames the gauge looks back over. */
        const val MARKS = 48

        /** How many tests stay to compare with. */
        const val KEPT = 6
    }
}

/**
 * A run as text, to send to whoever looks into it. The same words in every language, since it is for them and not for
 * the person: figures and the app's settings, and nothing out of the notes.
 */
fun FrameRun.report(version: String, device: List<Pair<String, String>>): String = buildString {
    appendLine("Sheaf ${version.ifBlank { "(development)" }}: smoothness")
    (device + ("display" to "${rate.rounded()} Hz now, up to ${fastest.rounded()} Hz") + setup).forEach { (name, value) -> appendLine("$name: $value") }
    appendLine()
    appendLine(listOf("place", "fps", "frames", "late", "p50 ms", "p95 ms", "worst ms", "late in").joinToString(" | "))
    (listOf("all" to all) + places.map { (place, stats) -> place.name.lowercase() to stats }).forEach { (name, stats) ->
        appendLine(
            listOf(
                name,
                stats.rate.rounded(),
                stats.frames,
                "${stats.late} (${(stats.lateShare * 100).rounded()}%)",
                stats.typical.tenths(),
                stats.slow.tenths(),
                stats.worst.tenths(),
                stats.lost.entries.joinToString(" ") { (part, count) -> "${part.name.lowercase()} $count" }.ifEmpty { "-" },
            ).joinToString(" | "),
        )
    }
}.trimEnd()

private fun Float.rounded(): Int = (this + 0.5f).toInt()

private fun Float.tenths(): String = (this * 10 + 0.5f).toInt().let { "${it / 10}.${it % 10}" }
