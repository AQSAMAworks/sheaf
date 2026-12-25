// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.Process
import android.view.Display
import android.view.FrameMetrics
import android.view.View
import android.view.Window
import androidx.core.content.ContextCompat
import app.sheaf.core.designsystem.frames.Frame
import app.sheaf.core.designsystem.frames.FrameSource
import kotlin.math.roundToLong

/** What Android says of every frame [activity]'s window shows. */
internal class DeviceFrames(private val activity: Activity) : FrameSource {
    private val display: Display get() = ContextCompat.getDisplayOrDefault(activity)
    private val power: PowerManager? by lazy { activity.getSystemService(Context.POWER_SERVICE) as? PowerManager }

    override val rate: Float get() = display.refreshRate
    override val fastest: Float get() = maxOf(display.fastestMode()?.refreshRate ?: 0f, rate)

    // A display with one speed has nothing to ask for.
    override val canAskForFastest: Boolean get() = display.sameSizeModes().map { it.refreshRate.roundToLong() }.distinct().size > 1

    override val device: List<Pair<String, String>>
        get() = listOf(
            "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "batterySaver" to if (power?.isPowerSaveMode == true) "on" else "off",
        )

    override fun listen(onFrame: (Frame) -> Unit): () -> Unit {
        val window = activity.window
        // Collect FrameMetrics on a dedicated low-priority thread so monitoring never steals main-thread budget at 120fps.
        val thread = HandlerThread("sheaf-frames", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        val handler = Handler(thread.looper)
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            // The window's first frame has its opening in it.
            if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return@OnFrameMetricsAvailableListener
            onFrame(metrics.toFrame(rate))
        }
        window.addOnFrameMetricsAvailableListener(listener, handler)
        // A window that has gone has let its listeners go already, and says so by throwing.
        return {
            runCatching { window.removeOnFrameMetricsAvailableListener(listener) }
            thread.quitSafely()
        }
    }
}

private fun FrameMetrics.toFrame(rate: Float): Frame {
    fun sum(vararg ids: Int): Long = ids.sumOf { getMetric(it).coerceAtLeast(0) }
    val newer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val tick = (1_000_000_000f / rate).roundToLong()
    return Frame(
        at = getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP),
        took = getMetric(FrameMetrics.TOTAL_DURATION),
        budget = if (newer) getMetric(FrameMetrics.DEADLINE).takeIf { it > 0 } ?: tick else tick,
        app = sum(
            FrameMetrics.UNKNOWN_DELAY_DURATION,
            FrameMetrics.INPUT_HANDLING_DURATION,
            FrameMetrics.ANIMATION_DURATION,
            FrameMetrics.LAYOUT_MEASURE_DURATION,
            FrameMetrics.DRAW_DURATION,
        ),
        draw = sum(FrameMetrics.SYNC_DURATION, FrameMetrics.COMMAND_ISSUE_DURATION, FrameMetrics.SWAP_BUFFERS_DURATION),
        gpu = if (newer) sum(FrameMetrics.GPU_DURATION) else 0,
    )
}

private fun Display.sameSizeModes(): List<Display.Mode> {
    val now = mode
    return supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
}

private fun Display.fastestMode(): Display.Mode? = sameSizeModes().maxByOrNull { it.refreshRate }

/**
 * Asks for the display's fastest mode at the size it has now (locking 120Hz+ where supported), or leaves the speed
 * to the system. Sets [WindowManager.LayoutParams.preferredDisplayModeId], `preferredRefreshRate`, disables Android 15+
 * adaptive frame-rate power throttling, and votes for the exact target refresh rate on [Window.getDecorView].
 */
internal fun Activity.askForFullRate(on: Boolean) {
    val fastest = if (on) ContextCompat.getDisplayOrDefault(this).fastestMode() else null
    val bestId = fastest?.modeId ?: 0
    val bestRate = fastest?.refreshRate ?: 0f
    val now = window.attributes
    if (now.preferredDisplayModeId != bestId || now.preferredRefreshRate != bestRate) {
        now.preferredDisplayModeId = bestId
        now.preferredRefreshRate = bestRate
        window.attributes = now
    }
    // Android 15+ Adaptive Refresh Rate (ARR) drops slow animations to 60Hz unless explicitly opted out and voted high.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        window.isFrameRatePowerSavingsBalanced = !on
        window.decorView.requestedFrameRate = if (on && bestRate > 0f) bestRate else View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
    }
}
