// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.data.WhereAmI
import app.sheaf.core.data.Whereabouts
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Asks the system where the phone is, once, when the person wants a place in a note. It asks the phone itself, never a
 * company's service, so it works on phones without one.
 */
internal class DeviceWhereabouts(private val context: Context, private val allow: suspend (List<String>) -> Boolean) : WhereAmI {
    override suspend fun find(): Whereabouts {
        // Android asks for both at once and lets the person give only the rough one, which is enough to start from.
        val asked = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (!allow(asked)) return Whereabouts.Denied
        val manager = context.getSystemService(LocationManager::class.java) ?: return Whereabouts.Unknown
        if (!LocationManagerCompat.isLocationEnabled(manager)) return Whereabouts.Unknown
        return look(manager)?.let { Whereabouts.Here(GeoPoint((it.latitude * 1e6).roundToInt(), (it.longitude * 1e6).roundToInt())) } ?: Whereabouts.Unknown
    }

    @SuppressLint("MissingPermission") // Asked for just before; one taken away since then only finds nothing.
    private suspend fun look(manager: LocationManager): Location? {
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val known = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.filter { it.ageMs < FRESH_MS }.minByOrNull { it.accuracy }
        if (known != null && known.accuracy <= NEAR_METRES) return known

        val answers = Channel<Location?>(Channel.UNLIMITED)
        val done = CancellationSignal()
        var best = known
        try {
            val asked = providers.count { provider ->
                runCatching { LocationManagerCompat.getCurrentLocation(manager, provider, done, ContextCompat.getMainExecutor(context)) { answers.trySend(it) } }.isSuccess
            }
            // The first that is near enough, or the nearest there is when the time is up.
            withTimeoutOrNull(WAIT_MS) {
                repeat(asked) {
                    val found = answers.receive() ?: return@repeat
                    if (best.let { it == null || found.accuracy < it.accuracy }) best = found
                    if (found.accuracy <= NEAR_METRES) return@withTimeoutOrNull
                }
            }
        } finally {
            done.cancel()
        }
        return best
    }

    private val Location.ageMs: Long get() = (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000

    private companion object {
        const val FRESH_MS = 2 * 60 * 1000L
        const val NEAR_METRES = 60f
        const val WAIT_MS = 12_000L
    }
}

/** Asks for what a recording or a place needs, at the moment it is needed. Made with its activity, as [DeviceUnlock] is. */
internal class MediaPermissions(private val activity: ComponentActivity, private val pending: () -> PendingPermission) {
    private val ask = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { pending().finish() }

    /** True once any of [permissions] is given. */
    suspend fun allow(permissions: List<String>): Boolean {
        val context = activity.applicationContext
        fun given() = permissions.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (given()) return true
        val answer = pending().start()
        ask.launch(permissions.toTypedArray())
        answer.await()
        return given()
    }
}
