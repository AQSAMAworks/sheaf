// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.data.FoundPlace
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.data.MapSource
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A map whose squares are plain colours, by where they are, so a test can tell which is which. */
internal class ColouredMap(private val missing: Set<Pair<Int, Int>> = emptySet()) : MapSource {
    override suspend fun tile(zoom: Int, x: Int, y: Int): ByteArray? {
        if (x to y in missing) return null
        val square = Surface.makeRasterN32Premul(256, 256)
        square.canvas.clear(colorOf(x, y).toArgb())
        return square.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    override suspend fun search(text: String, around: GeoPoint?, language: String): List<FoundPlace>? = null
    override suspend fun nameOf(at: GeoPoint, zoom: Int, language: String): FoundPlace? = null

    companion object {
        fun colorOf(x: Int, y: Int) = Color(red = 40 + x % 5 * 40, green = 40 + y % 5 * 40, blue = 90)
    }
}

@OptIn(ExperimentalTestApi::class)
class MapViewTest {
    private val baghdad = GeoPoint(33_315_200, 44_366_100)

    private fun assertNear(expected: GeoPoint, actual: GeoPoint, within: Int = 2) =
        assertTrue(abs(expected.latitude - actual.latitude) <= within && abs(expected.longitude - actual.longitude) <= within, "$actual isn't $expected")

    @Test
    fun pointsGoToTheMapAndBack() {
        for (point in listOf(baghdad, GeoPoint(-33_856_800, 151_215_300), GeoPoint(0, 0), GeoPoint(64_146_600, -21_942_600))) {
            assertNear(point, pointAt(worldX(point.longitude), worldY(point.latitude)))
        }
        assertEquals(.5, worldX(0))
        assertEquals(.5, worldY(0), 1e-9)
        // The Brandenburg Gate, worked out with the other formula for the same map: (1 - asinh(tan(lat)) / π) / 2.
        assertEquals(70_406, (worldX(13_377_715) * (1 shl 17)).toInt())
        assertEquals(42_987, (worldY(52_516_280) * (1 shl 17)).toInt())
    }

    @Test
    fun comingNearerKeepsWhatIsUnderTheFinger() {
        val camera = MapCamera(baghdad, 12f)
        val finger = Offset(130f, -210f)
        fun under() = camera.x + finger.x / camera.world(256f) to camera.y + finger.y / camera.world(256f)
        val before = under()
        camera.zoomBy(3f, finger, 256f)
        assertEquals(before.first, under().first, 1e-9)
        assertEquals(before.second, under().second, 1e-9)
        camera.zoomBy(1_000_000f, Offset.Zero, 256f)
        assertEquals(MapCamera.Nearest, camera.zoom)
    }

    @Test
    fun theWorldIsRoundButHasATopAndABottom() {
        val camera = MapCamera(GeoPoint(0, 179_900_000), 4f)
        camera.pan(Offset(-200f, 0f), 256f)
        assertTrue(camera.at.longitude < -160_000_000, "past the date line, not off the map: ${camera.at}")
        camera.pan(Offset(0f, 1e9f), 256f)
        assertEquals(0.0, camera.y)
    }

    @Test
    fun theKeptMapHasThePlaceInItsMiddle() = runDesktopComposeUiTest(width = 10, height = 10) {
        // Compose can draw outside a window only once it has made one.
        setContent { }
        runBlocking { drawsThePlaceInItsMiddle() }
    }

    private suspend fun drawsThePlaceInItsMiddle() {
        val png = assertNotNull(mapPicture(ColouredMap(), baghdad, 16))
        val map = assertNotNull(decodePicture(png))
        assertEquals(KeptMap.width to KeptMap.height, map.width to map.height)
        val pixels = map.toPixelMap()
        val (x, y) = (worldX(baghdad.longitude) * (1 shl 16)).toInt() to (worldY(baghdad.latitude) * (1 shl 16)).toInt()
        assertEquals(ColouredMap.colorOf(x, y), pixels[KeptMap.width / 2, KeptMap.height / 2])
        assertEquals(ColouredMap.colorOf(x - 1, y), pixels[KeptMap.width / 2 - 256, KeptMap.height / 2])
        assertNull(mapPicture(ColouredMap(missing = setOf(x to y)), baghdad, 16), "a map with a hole isn't kept")
    }

    @Test
    fun placesAreWrittenAsNumbersEveryMapReads() {
        assertEquals("33.3152", degrees(33_315_200))
        assertEquals("-0.000015", degrees(-15))
        assertEquals("0", degrees(0))
        assertEquals("33.3152° N, 44.3661° E", coordinates(33_315_200, 44_366_100))
        assertEquals("33.8568° S, 151.2153° E", coordinates(-33_856_800, 151_215_300))
        assertEquals("https://www.openstreetmap.org/?mlat=33.3152&mlon=44.3661#map=16/33.3152/44.3661", webMapLink(baghdad, 16))
    }
}
