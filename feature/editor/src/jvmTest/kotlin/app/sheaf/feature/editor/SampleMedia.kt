// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.FoundPlace
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.data.MapSource
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import kotlin.math.PI
import kotlin.math.sin

// Pictures, a map and sounds for the captures and tests, drawn here so none has to be kept or fetched.

private fun paint(argb: Long, alpha: Int = 255) = Paint().apply {
    color = argb.toInt()
    this.alpha = alpha
    isAntiAlias = true
}

/** A picture [w] by [h] of a landscape: [kind] picks which. */
internal fun landscape(kind: Int, w: Int, h: Int): ByteArray {
    val surface = Surface.makeRasterN32Premul(w, h)
    val c = surface.canvas
    val (width, height) = w.toFloat() to h.toFloat()
    val skies = listOf(
        intArrayOf(0xFF274690.toInt(), 0xFFF0A67A.toInt(), 0xFFF9DEB4.toInt()),
        intArrayOf(0xFF8EC5E8.toInt(), 0xFFD8ECF3.toInt(), 0xFFF6F1E4.toInt()),
        intArrayOf(0xFF3B2B4F.toInt(), 0xFFB9546A.toInt(), 0xFFF2B36F.toInt()),
        intArrayOf(0xFFBFD8D2.toInt(), 0xFFE8EDE3.toInt(), 0xFFFAF6EC.toInt()),
        intArrayOf(0xFF0E2A47.toInt(), 0xFF2F6D80.toInt(), 0xFFA9D6C9.toInt()),
    )
    val hills = listOf(0xFF1D2F4B, 0xFF4E7F62, 0xFF2A1C33, 0xFF6F8F7B, 0xFF0B2230)
    c.drawRect(Rect.makeWH(width, height), Paint().apply { shader = Shader.makeLinearGradient(0f, 0f, 0f, height * .8f, Gradient(Gradient.Colors(Array(3) { Color4f(skies[kind % 5][it]) }, null, FilterTileMode.CLAMP))) })
    c.drawCircle(width * (.25f + kind % 3 * .25f), height * .38f, minOf(width, height) * .09f, paint(0xFFFFF4D6))
    for (layer in 0..2) {
        val base = height * (.58f + layer * .14f)
        val ridge = PathBuilder().moveTo(0f, height)
        for (i in 0..60) {
            val x = width * i / 60
            ridge.lineTo(x, base - height * .09f * (sin(i / 60.0 * PI * (2.2 + layer) + kind * 1.7 + layer) + .5 * sin(i / 60.0 * PI * 7 + kind)).toFloat())
        }
        c.drawPath(ridge.lineTo(width, height).closePath().detach(), paint(hills[kind % 5], 120 + layer * 65))
    }
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 90)!!.bytes
}

/** A town made up for the captures: streets, a park and a river, in the colours of the real map. */
internal class SampleMap(private val names: List<FoundPlace> = emptyList()) : MapSource {
    override suspend fun tile(zoom: Int, x: Int, y: Int): ByteArray {
        val surface = Surface.makeRasterN32Premul(256, 256)
        val c = surface.canvas
        c.clear(0xFFF2EFE9.toInt())
        if (zoom < 8) {
            c.clear(0xFFAAD3DF.toInt())
            if ((x * 7 + y * 3) % 4 != 0) c.drawCircle(128f, 128f, 120f, paint(0xFFF2EFE9))
        } else {
            // Drawn in the map's own measure and moved, so the streets of one square go on in the next.
            c.translate(-(x % 4) * 256f, -(y % 4) * 256f)
            town(c)
        }
        return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    /** The same after 1024 points either way, so the town goes on without a seam. */
    private fun town(c: Canvas) {
        c.drawRect(Rect.makeXYWH(600f, 120f, 240f, 200f), paint(0xFFC8FACC))
        fun line(color: Long, wide: Float, path: Path) = c.drawPath(path, paint(color).apply { mode = PaintMode.STROKE; strokeWidth = wide })
        val step = 1024 / 12f
        for (i in 0..12) for (j in 0..12) c.drawRect(Rect.makeXYWH(i * step + 12, j * step + 14, 26f + (i % 12 * (j % 12)) % 3 * 12, 22f + (i % 12 + j % 12) % 3 * 10), paint(0xFFD9D0C9))
        for (i in -1..12) {
            line(0xFFFFFFFF, 7f, PathBuilder().moveTo(i * step, 0f).lineTo(i * step + step, 1024f).detach())
            line(0xFFFFFFFF, 7f, PathBuilder().moveTo(0f, i * step + step).lineTo(1024f, i * step).detach())
        }
        line(0xFFAAD3DF, 64f, PathBuilder().moveTo(-20f, 710f).lineTo(0f, 700f).cubicTo(260f, 570f, 420f, 860f, 640f, 700f).cubicTo(760f, 612f, 900f, 750f, 1024f, 700f).lineTo(1044f, 690f).detach())
        line(0xFFFCD6A4, 15f, PathBuilder().moveTo(0f, 300f).cubicTo(300f, 380f, 600f, 420f, 1024f, 300f).detach())
        line(0xFFF9B29C, 17f, PathBuilder().moveTo(380f, 0f).cubicTo(420f, 300f, 470f, 700f, 380f, 1024f).detach())
    }

    override suspend fun search(text: String, around: GeoPoint?, language: String): List<FoundPlace> = names
    override suspend fun nameOf(at: GeoPoint, zoom: Int, language: String): FoundPlace? = names.firstOrNull()?.copy(at = at)
}

/** How loud a sentence or two is, as a recording keeps it. */
internal val SpokenLevels: String = LevelMeter().apply {
    for (i in 0 until 240) {
        val phrase = sin(i / 240.0 * PI * 5).coerceAtLeast(0.0)
        add((.004 + phrase * (.25 + .5 * ((i * 37) % 11) / 11.0)).toFloat())
    }
}.levels()

internal class FakeRecorder : VoiceRecorder {
    override val now = MutableStateFlow<RecordingNow?>(null)
    var answer = RecordingStart.Started
    var made: Recorded? = Recorded(muLawWav(ByteArray(16_000) { muLaw(4_000) }, 16_000), "audio/wav", 34_000, SpokenLevels)

    override suspend fun start(): RecordingStart {
        if (answer == RecordingStart.Started) {
            val levels = SpokenLevels.map { it.digitToInt(36) / 35f }
            now.value = RecordingNow(34_000, paused = false, recent = levels.takeLast(70).take(60))
        }
        return answer
    }

    override fun pause() {
        now.value = now.value?.copy(paused = true)
    }

    override fun resume() {
        now.value = now.value?.copy(paused = false)
    }

    override suspend fun finish(): Recorded? = made.takeIf { now.value != null }.also { now.value = null }

    override fun discard() {
        now.value = null
    }
}

/** Plays nothing, and stands where it was put. */
internal class FakePlayer(var at: Long = 0) : SoundPlayer {
    override val now = MutableStateFlow<Playing?>(null)

    override fun play(key: String, path: String, fromMs: Long) {
        if (fromMs > 0) at = fromMs
        now.value = Playing(key, playing = true, speed = 1f)
    }

    override fun pause() {
        now.value = now.value?.copy(playing = false)
    }

    override fun resume() {
        now.value = now.value?.copy(playing = true)
    }

    override fun seek(ms: Long) {
        at = ms
    }

    override fun setSpeed(speed: Float) {
        now.value = now.value?.copy(speed = speed)
    }

    override fun stop() {
        now.value = null
    }

    override fun positionMs(): Long = at
}
