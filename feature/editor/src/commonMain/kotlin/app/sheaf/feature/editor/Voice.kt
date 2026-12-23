// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import kotlinx.coroutines.flow.StateFlow
import kotlin.math.log10

/** A recording stops by itself at this size, so it always fits what sync and backups carry (64 MB). */
const val MaxRecordingBytes: Long = 60L * 1024 * 1024

/** The microphone. One recording at a time, for the whole app. */
interface VoiceRecorder {
    /** The recording being made; null when there is none. */
    val now: StateFlow<RecordingNow?>

    /** Starts recording, asking for the microphone first where that is needed. */
    suspend fun start(): RecordingStart

    fun pause()

    fun resume()

    /** Ends the recording and hands it over; null when there was none, or nothing was heard. */
    suspend fun finish(): Recorded?

    fun discard()
}

enum class RecordingStart { Started, Denied, Failed }

/** A recording as it is being made: how long it is, and how loud its last moments were, 0 to 1, newest last. */
data class RecordingNow(val elapsedMs: Long, val paused: Boolean, val recent: List<Float>, val full: Boolean = false)

/**
 * A finished recording. [levels] draws its loudness, as a note keeps it. [letGo] is called once the note has it: until then
 * the recorder keeps whatever file it is in.
 */
class Recorded(val bytes: ByteArray, val mimeType: String, val durationMs: Long, val levels: String, val letGo: () -> Unit = {})

/** Plays recordings, one at a time: starting one stops the other. */
interface SoundPlayer {
    /** What is loaded, whether or not it is playing just now; null when nothing is. */
    val now: StateFlow<Playing?>

    /** Plays the file at [path] from [fromMs]. [key] is what [now] calls it by. */
    fun play(key: String, path: String, fromMs: Long = 0)

    fun pause()

    fun resume()

    fun seek(ms: Long)

    fun setSpeed(speed: Float)

    fun stop()

    /** Where the loaded recording is, asked for each frame while it plays. */
    fun positionMs(): Long
}

/** [failed] when the file can't be played on this device. */
data class Playing(val key: String, val playing: Boolean, val speed: Float, val failed: Boolean = false)

/** The speeds a recording steps through: speech stays clear up to twice. */
internal val PlayingSpeeds = listOf(1f, 1.25f, 1.5f, 2f)

/** Gathers how loud a recording is, about twenty times a second, for the bar that shows it live and for the note. */
class LevelMeter {
    private var heard = FloatArray(1024)
    private var count = 0

    /** Adds the loudest [amplitude], 0 to 1, since the last time. */
    fun add(amplitude: Float) {
        if (count == heard.size) heard = heard.copyOf(count * 2)
        heard[count++] = loud(amplitude)
    }

    /** The last [n] levels. */
    fun recent(n: Int = 48): List<Float> = (maxOf(0, count - n) until count).map { heard[it] }

    /**
     * The whole recording in at most [Kept] steps, each `0` to `z`. The loudest is drawn full height, so what was
     * said quietly has a shape too, unless there was hardly a sound.
     */
    fun levels(): String {
        if (count == 0) return ""
        val steps = minOf(Kept, count)
        val most = (0 until count).maxOf { heard[it] }.coerceAtLeast(.25f)
        return buildString {
            for (step in 0 until steps) {
                var level = 0f
                for (i in step * count / steps until maxOf(step * count / steps + 1, (step + 1) * count / steps)) level = maxOf(level, heard[i])
                append((level / most * 35).toInt().coerceIn(0, 35).toString(36))
            }
        }
    }

    private companion object {
        const val Kept = 240

        /** Ears hear in decibels: 45 of them, from a quiet room to the loudest there is, fill the height. */
        fun loud(amplitude: Float): Float = if (amplitude <= 0f) 0f else ((20 * log10(amplitude.coerceAtMost(1f)) + 45) / 45).coerceIn(0f, 1f)
    }
}
