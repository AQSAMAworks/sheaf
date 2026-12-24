// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.designsystem.clock
import app.sheaf.core.engine.ffi.SoundReader
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class VoiceTest {
    private val folder = kotlin.io.path.createTempDirectory("voice").toFile()

    @AfterTest
    fun clean() {
        folder.deleteRecursively()
    }

    private fun tone(hz: Int, rate: Int, frames: Int, loud: Float = .5f) = ShortArray(frames) { (sin(2 * PI * hz * it / rate) * loud * 32767).toInt().toShort() }

    private fun File.samples(): Pair<Int, ShortArray> = SoundReader.open(path).use { reader ->
        val all = java.io.ByteArrayOutputStream()
        while (true) all.write(reader.next().also { if (it.isEmpty()) break })
        val bytes = all.toByteArray()
        reader.sampleRate().toInt() to ShortArray(bytes.size / 2).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
    }

    /** How often the sound goes up through nothing in a second: a tone's pitch. */
    private fun pitch(sound: ShortArray, rate: Int): Double = (1 until sound.size).count { sound[it - 1] < 0 && sound[it] >= 0 } * rate.toDouble() / sound.size

    private class FakeMicrophone(private val sound: ShortArray, private val then: ShortArray = ShortArray(0)) : Microphone {
        private var at = 0
        var closed = false

        override fun read(into: ByteArray): Int {
            Thread.sleep(1)
            val room = ByteBuffer.wrap(into).order(ByteOrder.LITTLE_ENDIAN)
            while (room.remaining() >= 2) room.putShort(if (at < sound.size) sound[at++] else 0)
            return into.size
        }

        override fun close() {
            closed = true
        }
    }

    @Test
    fun aRecordingIsAFileThatReadsBackAsWhatWasSaid() = runBlocking {
        val microphone = FakeMicrophone(tone(440, 16_000, 16_000))
        val recorder = DesktopVoiceRecorder { microphone }
        assertEquals(RecordingStart.Started, recorder.start())
        assertEquals(RecordingStart.Failed, recorder.start(), "one at a time")
        withTimeout(5_000) { recorder.now.first { (it?.elapsedMs ?: 0) >= 1_000 } }
        val made = assertNotNull(recorder.finish())
        assertNull(recorder.now.value)
        assertTrue(microphone.closed)
        assertEquals("audio/wav", made.mimeType)
        assertTrue(made.durationMs >= 1_000)
        assertEquals('z', made.levels.first())
        assertEquals("audio/wav", app.sheaf.core.data.mimeTypeOf(made.bytes))

        val (rate, sound) = folder.resolve("a.wav").apply { writeBytes(made.bytes) }.samples()
        assertEquals(16_000, rate)
        assertEquals(made.durationMs, sound.size * 1000L / rate)
        val second = sound.copyOf(16_000)
        assertEquals(440.0, pitch(second, rate), 5.0)
        val said = tone(440, 16_000, 16_000)
        assertTrue(second.indices.all { abs(second[it] - said[it]) < 700 }, "as loud as it was said, but for the steps of the format")
        assertNull(recorder.finish(), "there is nothing left to hand over")
    }

    @Test
    fun whileItRestsNothingIsKeptAndDiscardingLeavesNothing() = runBlocking {
        val recorder = DesktopVoiceRecorder { FakeMicrophone(tone(200, 16_000, 160_000)) }
        recorder.start()
        withTimeout(5_000) { recorder.now.first { (it?.elapsedMs ?: 0) >= 200 } }
        recorder.pause()
        val rested = withTimeout(5_000) { recorder.now.first { it?.paused == true } }!!.elapsedMs
        delay(60)
        assertEquals(rested, recorder.now.value?.elapsedMs)
        recorder.resume()
        withTimeout(5_000) { recorder.now.first { (it?.elapsedMs ?: 0) > rested } }
        recorder.discard()
        assertNull(recorder.now.value)
        assertNull(recorder.finish())
        assertEquals(RecordingStart.Started, recorder.start(), "and another can begin")
        recorder.discard()
        assertEquals(RecordingStart.Failed, DesktopVoiceRecorder { error("no microphone") }.start())
    }

    @Test
    fun levelsAreFewAndTheLoudestFillsTheHeight() {
        val meter = LevelMeter()
        assertEquals("", meter.levels())
        repeat(5_000) { meter.add(if (it in 2_000..2_100) .2f else .002f) }
        val levels = meter.levels()
        assertEquals(240, levels.length)
        assertEquals('z', levels.max())
        assertTrue(levels.first() == '0', "a quiet room is quiet")
        assertEquals(48, meter.recent().size)
        val quiet = LevelMeter().apply { repeat(10) { add(.007f) } }.levels()
        assertTrue(quiet.all { it < 'a' }, "hardly a sound isn't drawn as a shout: $quiet")
        assertEquals(1f, loudness(levels, 24).max())
        assertTrue(loudness("", 5).all { it == 0f })
    }

    @Test
    fun fasterIsShorterAndNoHigher() {
        for (channels in 1..2) for (speed in listOf(1f, 1.25f, 1.5f, 2f)) {
            val rate = 16_000
            val said = tone(300, rate, rate * 3).flatMap { s -> List(channels) { s } }.toShortArray()
            val tempo = Tempo(rate, channels).also { it.speed = speed }
            val heard = said.toList().chunked(1_024 * channels).flatMap { tempo.take(it.toShortArray()).toList() }.toShortArray()
            val frames = heard.size / channels
            assertEquals(3.0 / speed, frames.toDouble() / rate, .12, "at $speed")
            val left = ShortArray(frames) { heard[it * channels] }
            assertEquals(300.0, pitch(left, rate), 12.0, "at $speed")
            val strength = sqrt(left.sumOf { it.toDouble() * it } / left.size)
            assertTrue(strength > 32767 * .5 / sqrt(2.0) * .85, "no holes at $speed: $strength")
        }
    }

    private class FakeSpeaker(private val heard: AtomicInteger, private val channels: Int) : Speaker {
        override val unheard = 0

        override fun play(samples: ShortArray, goOn: () -> Boolean): Int {
            var at = 0
            while (at < samples.size && goOn()) {
                val some = minOf(160 * channels, samples.size - at)
                at += some
                heard.addAndGet(some / channels)
                Thread.sleep(1)
            }
            return at
        }

        override fun pause() = Unit
        override fun resume() = Unit
        override fun flush() = Unit
        override fun drain() = Unit
        override fun close() = Unit
    }

    @Test
    fun playingPausesSeeksAndEnds() = runBlocking {
        val file = folder.resolve("b.wav").apply { writeBytes(muLawWav(ByteArray(16_000 * 4) { muLaw(9_000) }, 16_000)) }
        val heard = AtomicInteger()
        val player = DesktopSoundPlayer { _, channels -> FakeSpeaker(heard, channels) }
        player.play("x", file.path)
        assertEquals(Playing("x", playing = true, speed = 1f), player.now.value)
        withTimeout(5_000) { while (player.positionMs() < 500) delay(2) }
        player.pause()
        assertEquals(false, player.now.value?.playing)
        delay(40)
        val at = player.positionMs()
        delay(40)
        assertEquals(at, player.positionMs())
        player.seek(3_000)
        assertEquals(3_000, player.positionMs(), "at once, though it rests")
        player.setSpeed(2f)
        player.resume()
        withTimeout(5_000) { player.now.first { it == null } }
        assertTrue(heard.get() < 16_000 * 2, "the middle was skipped")
        player.play("y", folder.resolve("gone.wav").path)
        assertEquals(true, withTimeout(5_000) { player.now.first { it?.playing == false } }?.failed)
        player.stop()
        assertNull(player.now.value)
    }

    @Test
    fun aPauseSwallowsNothing() = runBlocking {
        val file = folder.resolve("c.wav").apply { writeBytes(muLawWav(ByteArray(16_000 * 2) { muLaw(9_000) }, 16_000)) }
        val heard = AtomicInteger()
        val player = DesktopSoundPlayer { _, channels -> FakeSpeaker(heard, channels) }
        player.play("x", file.path)
        for (stop in 1..12) {
            withTimeout(5_000) { while (player.positionMs() < stop * 120) delay(1) }
            player.pause()
            delay(5)
            player.resume()
        }
        withTimeout(5_000) { player.now.first { it == null } }
        assertEquals(16_000 * 2, heard.get())
    }

    @Test
    fun clocksReadAsPeopleReadThem() {
        assertEquals("0:00", clock(0))
        assertEquals("0:07", clock(6_800))
        assertEquals("12:40", clock(760_000))
        assertEquals("1:02:09", clock(3_729_000))
    }
}
