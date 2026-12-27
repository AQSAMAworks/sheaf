// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.FoundPlace
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.data.MapSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * OpenStreetMap's own map and its search, Nominatim. Both are run by volunteers for everyone, so this keeps their rules:
 * it says which app is asking, keeps every square it was given for as long as it was told to ([cacheDir], [CacheBytes]
 * at most), looks up a name only when asked to and not at each letter, and never more than one a second.
 */
class OpenStreetMap internal constructor(cacheDir: File?, private val tiles: HttpUrl, private val names: HttpUrl, private val pause: Long) : MapSource {
    constructor(cacheDir: File) : this(cacheDir, "https://tile.openstreetmap.org/".toHttpUrl(), "https://nominatim.openstreetmap.org/".toHttpUrl(), 1_000)

    // Made when a map is first looked at: most times the app opens, none is.
    private val http by lazy {
        syncHttpClient().newBuilder()
            .apply { if (cacheDir != null) cache(Cache(cacheDir, CacheBytes)) }
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /** Deletes every square of the map that was kept. It touches the disk, so not on the main thread. */
    fun forget() {
        runCatching { http.cache?.evictAll() }
    }

    private val turn = Mutex()
    private var asked: TimeMark? = null

    override suspend fun tile(zoom: Int, x: Int, y: Int): ByteArray? {
        if (zoom !in 0..MaxZoom || x !in 0 until (1 shl zoom) || y !in 0 until (1 shl zoom)) return null
        val url = tiles.newBuilder().addPathSegments("$zoom/$x/$y.png").build()
        fun request(build: Request.Builder.() -> Unit = {}) = Request.Builder().url(url).header("User-Agent", Agent).apply(build).build()
        // An old map is better than none: without a connection, what was kept is shown however old it is.
        return picture(request()) ?: if (http.cache != null) picture(request { cacheControl(CacheControl.FORCE_CACHE) }) else null
    }

    private suspend fun picture(request: Request): ByteArray? = answer(request, MaxTileBytes)?.takeIf { it.size > 8 && it[0] == 0x89.toByte() && it[1] == 'P'.code.toByte() }

    override suspend fun search(text: String, around: GeoPoint?, language: String): List<FoundPlace>? {
        val asked = text.trim().take(200)
        if (asked.isEmpty()) return emptyList()
        val found = ask("search", language) {
            addQueryParameter("q", asked)
            addQueryParameter("limit", "8")
            if (around != null) {
                // A nudge, not a limit: half a degree around where the map is.
                val (lat, lon) = around.latitude / 1e6 to around.longitude / 1e6
                addQueryParameter("viewbox", "${lon - .5},${lat + .5},${lon + .5},${lat - .5}")
            }
        } ?: return null
        val places = runCatching { json.decodeFromString<List<Named>>(found) }.getOrNull() ?: return null
        return places.take(8).mapNotNull { it.place() }.distinctBy { it.name to it.address }
    }

    override suspend fun nameOf(at: GeoPoint, zoom: Int, language: String): FoundPlace? {
        val found = ask("reverse", language) {
            addQueryParameter("lat", (at.latitude / 1e6).toString())
            addQueryParameter("lon", (at.longitude / 1e6).toString())
            addQueryParameter("zoom", zoom.coerceIn(3, 18).toString())
        } ?: return null
        // It is what stands nearest; the place stays where the person put it.
        return runCatching { json.decodeFromString<Named>(found) }.getOrNull()?.place()?.copy(at = at)
    }

    private suspend fun ask(what: String, language: String, build: HttpUrl.Builder.() -> Unit): String? = turn.withLock {
        asked?.let { delay((pause.milliseconds - it.elapsedNow()).coerceIn(0.seconds, 5.seconds)) }
        asked = TimeSource.Monotonic.markNow()
        val url = names.newBuilder().addPathSegment(what).addQueryParameter("format", "jsonv2").addQueryParameter("addressdetails", "1").apply(build).build()
        answer(Request.Builder().url(url).header("User-Agent", Agent).header("Accept-Language", language).build(), MaxAnswerBytes)?.decodeToString()
    }

    private suspend fun answer(request: Request, limit: Int): ByteArray? = try {
        http.send(request, limit).takeIf { it.ok }?.body
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    @Serializable
    private class Named(
        val lat: String = "",
        val lon: String = "",
        val name: String = "",
        val display_name: String = "",
        val address: Map<String, String> = emptyMap(),
        val boundingbox: List<String> = emptyList(),
    ) {
        fun place(): FoundPlace? {
            val latitude = lat.toDoubleOrNull()?.takeIf { abs(it) <= 85 } ?: return null
            val longitude = lon.toDoubleOrNull()?.takeIf { abs(it) <= 180 } ?: return null
            val street = listOfNotNull(first("road", "pedestrian", "footway", "path"), first("house_number")).joinToString(" ")
            val town = first("city", "town", "village", "municipality", "county")
            val called = name.ifBlank { street }.ifBlank { display_name.substringBefore(',') }.trim().take(200)
            val where = listOfNotNull(street, first("neighbourhood", "suburb", "city_district", "quarter"), town, first("country"))
                .filter { it.isNotBlank() && it != called }.distinct().joinToString(if (display_name.any { it == '،' }) "، " else ", ")
            if (called.isEmpty()) return null
            return FoundPlace(called, where.take(300), GeoPoint((latitude * 1e6).roundToInt(), (longitude * 1e6).roundToInt()), nearness())
        }

        private fun first(vararg keys: String): String? = keys.firstNotNullOfOrNull { address[it]?.trim()?.ifEmpty { null } }

        /** How near the map comes so that the whole of the place is seen: a street from close by, a country from afar. */
        private fun nearness(): Int {
            val sides = boundingbox.mapNotNull { it.toDoubleOrNull() }.takeIf { it.size == 4 } ?: return 16
            val span = maxOf((sides[1] - sides[0]) * 1.6, sides[3] - sides[2]).takeIf { it > 0 } ?: return 17
            return floor(log2(360 / span) + 0.6).toInt().coerceIn(3, 17)
        }
    }

    private companion object {
        const val Agent = "Sheaf"
        const val MaxZoom = 19
        const val CacheBytes = 60L * 1024 * 1024
        const val MaxTileBytes = 1024 * 1024
        const val MaxAnswerBytes = 512 * 1024
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    }
}
