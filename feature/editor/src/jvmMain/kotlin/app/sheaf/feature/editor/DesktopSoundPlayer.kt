// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.engine.ffi.SoundReader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/** Plays recordings on a desktop: the core reads the file, Java's sound line plays it. */
class DesktopSoundPlayer internal constructor(private val open: (rate: Int, channels: Int) -> Speaker) : SoundPlayer {
    constructor() : this(::SystemSpeaker)

    private val _now = MutableStateFlow<Playing?>(null)
    override val now: StateFlow<Playing?> = _now.asStateFlow()

    @Volatile
    private var turn: Turn? = null
    private var speed = 1f

    override fun play(key: String, path: String, fromMs: Long) {
        turn?.end()
        _now.value = Playing(key, playing = true, speed = speed)
        turn = Turn(key, path, fromMs).also { it.start() }
    }

    override fun pause() = change { it.paused = true }

    override fun resume() = change { it.paused = false }

    override fun seek(ms: Long) {
        turn?.goTo(ms)
    }

    override fun setSpeed(speed: Float) {
        this.speed = speed
        _now.value = _now.value?.copy(speed = speed)
    }

    override fun stop() {
        turn?.end()
        turn = null
        _now.value = null
    }

    override fun positionMs(): Long = turn?.position() ?: 0

    private fun change(how: (Turn) -> Unit) {
        val turn = turn ?: return
        synchronized(turn.lock) {
            how(turn)
            turn.lock.notifyAll()
        }
        _now.value = _now.value?.copy(playing = !turn.paused)
    }

    /** One recording being played, on a thread of its own: reading waits for the line to have room. */
    private inner class Turn(private val key: String, private val path: String, from: Long) : Thread("sound-player") {
        val lock = Object()

        @Volatile
        var paused = false

        @Volatile
        private var ended = false

        @Volatile
        private var wanted: Long? = from.takeIf { it > 0 }

        @Volatile
        private var at = from

        init {
            isDaemon = true
        }

        fun end() {
            synchronized(lock) {
                ended = true
                lock.notifyAll()
            }
        }

        fun goTo(ms: Long) {
            synchronized(lock) {
                wanted = ms
                at = ms
                lock.notifyAll()
            }
        }

        fun position(): Long = wanted ?: at

        override fun run() {
            val played = runCatching { SoundReader.open(path).use(::playThrough) }
            if (this !== turn || ended) return
            turn = null
            _now.value = if (played.isSuccess) null else Playing(key, playing = false, speed = speed, failed = true)
        }

        private fun playThrough(reader: SoundReader) {
            val rate = reader.sampleRate().toInt()
            val channels = reader.channels().toInt()
            val tempo = Tempo(rate, channels)
            open(rate, channels).use { speaker ->
                var read = position() * rate / 1000
                // What a pause came in the middle of: the first thing heard when it goes on.
                var rest = ShortArray(0)
                while (!ended) {
                    synchronized(lock) {
                        if (paused) speaker.pause()
                        while (paused && !ended && wanted == null) lock.wait()
                        if (!paused) speaker.resume()
                    }
                    if (ended) return speaker.flush()
                    wanted?.let { ms ->
                        speaker.flush()
                        tempo.clear()
                        reader.seek(ms.toUInt())
                        read = ms * rate / 1000
                        at = ms
                        rest = ShortArray(0)
                        // Unless it was dragged on while this was looking for the place.
                        synchronized(lock) { if (wanted == ms) wanted = null }
                    }
                    if (paused) continue
                    if (tempo.speed != speed) {
                        tempo.clear()
                        tempo.speed = speed
                    }
                    if (rest.isEmpty()) {
                        val piece = reader.next()
                        if (piece.isEmpty()) return speaker.drain()
                        val samples = ShortArray(piece.size / 2)
                        ByteBuffer.wrap(piece).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
                        read += samples.size / channels
                        rest = tempo.take(samples)
                    }
                    rest = rest.copyOfRange(speaker.play(rest) { !ended && !paused && wanted == null }, rest.size)
                    at = ((read - tempo.waitingFrames - (rest.size / channels + speaker.unheard) * speed) * 1000 / rate).toLong().coerceAtLeast(0)
                }
            }
        }
    }
}

/** What a recording is played on: 16-bit samples, taken as fast as they are heard. */
internal interface Speaker : AutoCloseable {
    /** Frames taken and not heard yet. */
    val unheard: Int

    /** Takes [samples], stopping early when it should no longer [goOn]. Returns how many it took. */
    fun play(samples: ShortArray, goOn: () -> Boolean): Int

    fun pause()

    fun resume()

    fun flush()

    fun drain()
}

private class SystemSpeaker(rate: Int, private val channels: Int) : Speaker {
    private val line: SourceDataLine = AudioFormat(rate.toFloat(), 16, channels, true, false).let { format ->
        AudioSystem.getSourceDataLine(format).apply {
            // A fifth of a second ahead: safe from gaps, and pausing still feels immediate.
            open(format, rate / 5 * channels * 2)
            start()
        }
    }

    override val unheard: Int get() = (line.bufferSize - line.available()) / (channels * 2)

    override fun play(samples: ShortArray, goOn: () -> Boolean): Int {
        val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { asShortBuffer().put(samples) }.array()
        val piece = line.format.frameRate.toInt() / 50 * channels * 2
        var at = 0
        while (at < bytes.size && goOn()) {
            val written = line.write(bytes, at, minOf(piece, bytes.size - at))
            if (written <= 0) break
            at += written
        }
        return at / 2
    }

    override fun pause() = line.stop()

    override fun resume() {
        if (!line.isActive) line.start()
    }

    override fun flush() = line.flush()

    override fun drain() = line.drain()

    override fun close() = line.close()
}
