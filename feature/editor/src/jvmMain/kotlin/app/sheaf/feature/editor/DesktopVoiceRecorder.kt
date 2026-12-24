// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.TargetDataLine
import kotlin.math.abs

/**
 * Records from the desktop's microphone into a WAV of μ-law samples, 16 kHz and one channel: Java has no encoder of its
 * own, every player reads this, and an hour of it is 55 MB.
 */
class DesktopVoiceRecorder internal constructor(private val open: () -> Microphone) : VoiceRecorder {
    constructor() : this(::SystemMicrophone)

    private val _now = MutableStateFlow<RecordingNow?>(null)
    override val now: StateFlow<RecordingNow?> = _now.asStateFlow()

    // Starting waits for the recording before it to be handed over.
    private val turn = Mutex()

    @Volatile
    private var take: Take? = null

    override suspend fun start(): RecordingStart = turn.withLock {
        if (take != null) return RecordingStart.Failed
        withContext(Dispatchers.IO) {
            val microphone = runCatching(open).getOrNull() ?: return@withContext RecordingStart.Failed
            _now.value = RecordingNow(0, paused = false, recent = emptyList())
            take = Take(microphone).also { it.start() }
            RecordingStart.Started
        }
    }

    override fun pause() {
        take?.paused = true
    }

    override fun resume() {
        take?.paused = false
    }

    override suspend fun finish(): Recorded? = turn.withLock {
        val made = take ?: return null
        take = null
        val kept = withContext(Dispatchers.IO) { made.end() }
        _now.value = null
        kept
    }

    override fun discard() {
        val made = take ?: return
        take = null
        _now.value = null
        made.stopping = true
    }

    private inner class Take(private val microphone: Microphone) : Thread("voice-recorder") {
        @Volatile
        var paused = false

        @Volatile
        var stopping = false
        private val sound = ByteArrayOutputStream()
        private val meter = LevelMeter()

        init {
            isDaemon = true
        }

        override fun run() {
            // A twentieth of a second at a time, which is also how often the levels move.
            val piece = ByteArray(Rate / 20 * 2)
            microphone.use {
                while (!stopping) {
                    val read = it.read(piece)
                    if (read <= 0) break
                    if (!paused && sound.size() < MaxRecordingBytes) take(piece, read)
                    val elapsed = sound.size() * 1000L / Rate
                    if (this === take) _now.value = RecordingNow(elapsed, paused, meter.recent(), full = sound.size() >= MaxRecordingBytes)
                }
            }
        }

        private fun take(piece: ByteArray, read: Int) {
            val samples = ByteBuffer.wrap(piece, 0, read).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            var peak = 0
            while (samples.hasRemaining()) {
                val sample = samples.get().toInt()
                peak = maxOf(peak, abs(sample))
                sound.write(muLaw(sample).toInt())
            }
            meter.add(peak / 32768f)
        }

        /** Everything said up to now, once the last piece is in. */
        fun end(): Recorded? {
            stopping = true
            join(2_000)
            val bytes = sound.toByteArray()
            return if (bytes.isEmpty()) null else Recorded(muLawWav(bytes, Rate), "audio/wav", bytes.size * 1000L / Rate, meter.levels())
        }
    }

    internal companion object {
        const val Rate = 16_000
    }
}

/** Where a recording comes from: 16-bit samples, waited for as they are read. */
internal interface Microphone : AutoCloseable {
    fun read(into: ByteArray): Int
}

private class SystemMicrophone : Microphone {
    private val line: TargetDataLine = AudioFormat(DesktopVoiceRecorder.Rate.toFloat(), 16, 1, true, false).let { format ->
        AudioSystem.getTargetDataLine(format).apply {
            open(format)
            start()
        }
    }

    override fun read(into: ByteArray): Int = line.read(into, 0, into.size)

    override fun close() {
        line.stop()
        line.close()
    }
}

/** One 16-bit sample in the eight bits of G.711's μ-law: fine steps where it is quiet, coarse ones where it is loud. */
internal fun muLaw(sample: Int): Byte {
    val size = minOf(abs(sample), 32_635) + 132
    val step = 7 - (Integer.numberOfLeadingZeros(size) - 17).coerceIn(0, 7)
    val rest = size shr (step + 3) and 0xF
    return ((if (sample < 0) 0x80 else 0) or (step shl 4) or rest).inv().toByte()
}

/** A WAV file of one channel of μ-law [samples]. */
internal fun muLawWav(samples: ByteArray, rate: Int): ByteArray {
    val pad = samples.size and 1
    val file = ByteBuffer.allocate(58 + samples.size + pad).order(ByteOrder.LITTLE_ENDIAN)
    file.put("RIFF".toByteArray()).putInt(50 + samples.size + pad).put("WAVE".toByteArray())
    // A format that isn't plain PCM says how much more it has to say (nothing), and how many samples there are.
    file.put("fmt ".toByteArray()).putInt(18).putShort(7).putShort(1).putInt(rate).putInt(rate).putShort(1).putShort(8).putShort(0)
    file.put("fact".toByteArray()).putInt(4).putInt(samples.size)
    file.put("data".toByteArray()).putInt(samples.size).put(samples)
    return file.array()
}
