// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

/**
 * Plays speech faster without making it squeak: it lays short slices of the sound over each other, each taken where it
 * fits best onto the one before, and leaves out what lies between. Samples of [channels] channels, one after another.
 */
internal class Tempo(rate: Int, private val channels: Int) {
    /** How much faster; 1 passes the sound through. */
    var speed = 1f

    // In frames: a slice, how much two of them share, and how far around its place a better fit is looked for.
    private val slice = rate * 45 / 1000
    private val shared = rate * 10 / 1000
    private val search = rate * 14 / 1000

    private var waiting = ShortArray(0)
    private val tail = ShortArray(shared * channels)
    private var started = false
    private var owed = 0.0

    /** Frames taken in and not yet given out, at the speed they were taken in. */
    val waitingFrames: Int get() = waiting.size / channels

    fun clear() {
        waiting = ShortArray(0)
        started = false
        owed = 0.0
    }

    /** What [samples] sound like at [speed]; what isn't enough for a slice yet waits for the next. */
    fun take(samples: ShortArray): ShortArray {
        if (speed == 1f && waiting.isEmpty()) return samples
        waiting += samples
        val made = ArrayList<ShortArray>()
        var from = 0
        val skip = speed * (slice - shared)
        while (waitingFrames - from >= maxOf(slice + search, skip.toInt() + 1)) {
            val at = from + if (started) bestFit(from) else 0
            val out = ShortArray((slice - shared) * channels)
            for (i in 0 until shared * channels) {
                val new = waiting[at * channels + i]
                val share = (i / channels).toFloat() / shared
                out[i] = if (started) (tail[i] * (1 - share) + new * share).toInt().toShort() else new
            }
            waiting.copyInto(out, shared * channels, (at + shared) * channels, (at + slice - shared) * channels)
            waiting.copyInto(tail, 0, (at + slice - shared) * channels, (at + slice) * channels)
            made += out
            started = true
            owed += skip
            val whole = owed.toInt()
            owed -= whole
            from += whole
        }
        waiting = waiting.copyOfRange(from * channels, waiting.size)
        return ShortArray(made.sumOf { it.size }).also { all ->
            var at = 0
            for (part in made) {
                part.copyInto(all, at)
                at += part.size
            }
        }
    }

    /** Where, in the search window after [from], the sound goes on most like the end of the last slice. */
    private fun bestFit(from: Int): Int {
        var best = 0
        var most = Double.NEGATIVE_INFINITY
        // Every other frame of every other place: near enough for speech, and a quarter of the work.
        for (offset in 0 until search step 2) {
            var alike = 0.0
            var size = 1.0
            for (i in 0 until shared step 2) {
                val a = tail[i * channels].toDouble()
                val b = waiting[(from + offset + i) * channels].toDouble()
                alike += a * b
                size += b * b
            }
            val score = alike / kotlin.math.sqrt(size)
            if (score > most) {
                most = score
                best = offset
            }
        }
        return best
    }
}
