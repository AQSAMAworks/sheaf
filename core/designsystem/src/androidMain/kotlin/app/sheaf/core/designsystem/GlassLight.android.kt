// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo

/**
 * Listens to gravity at the screen's own pace while the window is in front, and not at all when the person has turned
 * animations off.
 */
@Composable
internal actual fun rememberGlassLight(active: Boolean): State<Float> {
    val light = remember { mutableFloatStateOf(RestingLight) }
    // Kept while a menu has the window's focus, so the light goes on from where it was.
    val tilt = remember { TiltLight() }
    val context = LocalContext.current
    val view = LocalView.current
    val listening = active && LocalWindowInfo.current.isWindowFocused
    DisposableEffect(context, view, listening) {
        val manager = if (listening && ValueAnimator.areAnimatorsEnabled()) context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager else null
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // The sensor's axes stay with the device; the light's go with the screen, which may be on its side.
                val (x, y) = event.values
                val moved = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> tilt.feel(-y, x)
                    Surface.ROTATION_180 -> tilt.feel(-x, -y)
                    Surface.ROTATION_270 -> tilt.feel(y, -x)
                    else -> tilt.feel(x, y)
                }
                if (moved) light.floatValue = tilt.angle
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager?.unregisterListener(listener) }
    }
    return light
}
