// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import app.sheaf.core.service.CoveredPart
import app.sheaf.core.service.ShakeSense
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Hears the phone being shaken while [start]ed. */
internal class Shaking(context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val sense = ShakeSense()

    fun start() {
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        sensors?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        if (sense.felt(sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH, event.timestamp / 1_000_000)) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}

/** What [activity] shows right now, as a JPEG small enough to send; null when Android won't give it. */
internal suspend fun pictureOf(activity: Activity): ByteArray? {
    val view = activity.window.peekDecorView()?.takeIf { it.width > 0 && it.height > 0 } ?: return null
    val whole = createBitmap(view.width, view.height)
    val got = suspendCancellableCoroutine { waiting ->
        runCatching { PixelCopy.request(activity.window, whole, { waiting.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper())) }
            .onFailure { waiting.resume(false) }
    }
    return if (got) withContext(Dispatchers.Default) { whole.small() } else null
}

/** The picture in [bytes], made small enough to send; null when it is no picture. */
internal suspend fun smallPicture(bytes: ByteArray): ByteArray? = withContext(Dispatchers.Default) {
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
    var step = 1
    while (maxOf(size.outWidth, size.outHeight) / (step * 2) >= LONG_SIDE) step *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = step })?.small()
}

/** The picture at [path] with [parts] of it painted black, so that nothing is left of what was there. */
internal suspend fun covered(path: String, parts: List<CoveredPart>): ByteArray? = withContext(Dispatchers.Default) {
    val picture = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inMutable = true }) ?: return@withContext null
    val black = Paint().apply { color = Color.BLACK }
    Canvas(picture).run {
        parts.forEach { drawRect(it.left * picture.width, it.top * picture.height, it.right * picture.width, it.bottom * picture.height, black) }
    }
    picture.small()
}

private const val LONG_SIDE = 1600

private fun Bitmap.small(): ByteArray {
    val share = LONG_SIDE / maxOf(width, height).toFloat()
    val fit = if (share < 1f) scale((width * share).toInt().coerceAtLeast(1), (height * share).toInt().coerceAtLeast(1)) else this
    return ByteArrayOutputStream().also { fit.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
}
