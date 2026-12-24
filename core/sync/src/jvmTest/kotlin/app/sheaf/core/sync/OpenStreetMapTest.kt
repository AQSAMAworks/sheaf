// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.GeoPoint
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenStreetMapTest {
    private val asked = CopyOnWriteArrayList<String>()
    private val headers = CopyOnWriteArrayList<Map<String, List<String>>>()
    private var body = ByteArray(0)
    private var code = 200
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { call ->
            asked += call.requestURI.toString()
            headers += call.requestHeaders.toMap()
            call.responseHeaders.add("Cache-Control", "max-age=60")
            call.sendResponseHeaders(code, body.size.toLong())
            call.responseBody.use { it.write(body) }
        }
        start()
    }
    private val folder = Files.createTempDirectory("map").toFile()
    private val at = "http://127.0.0.1:${server.address.port}/".toHttpUrl()
    private fun map(pause: Long = 0) = OpenStreetMap(folder, at, at, pause)

    @AfterTest
    fun close() {
        server.stop(0)
        folder.deleteRecursively()
    }

    @Test
    fun aSquareIsAskedForOnceAndThenKept() = runBlocking {
        val map = map()
        body = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2, 3, 4, 5)
        assertContentEquals(body, map.tile(3, 4, 2))
        assertContentEquals(body, map.tile(3, 4, 2))
        assertEquals(listOf("/3/4/2.png"), asked)
        // Without a connection, what was kept still shows.
        server.stop(0)
        assertContentEquals(body, map.tile(3, 4, 2))
        assertNull(map.tile(3, 4, 3))
    }

    @Test
    fun onlyAPictureIsTakenForASquareAndNoneIsAskedForOffTheMap() = runBlocking {
        body = "<html>Sign in to the hotel's network</html>".encodeToByteArray()
        assertNull(map().tile(3, 4, 2))
        asked.clear()
        assertNull(map().tile(3, 8, 0))
        assertNull(map().tile(3, 0, -1))
        assertNull(map().tile(40, 0, 0))
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aSearchReadsNamesAddressesAndHowNearToLook() = runBlocking {
        body = """[{"lat":"48.8611","lon":"2.3380","name":"Louvre","display_name":"Louvre, Rue de Rivoli, Paris, France","junk":{"a":[1]},
            "address":{"road":"Rue de Rivoli","house_number":"99","suburb":"1st","city":"Paris","country":"France"},"boundingbox":["48.8590","48.8630","2.3300","2.3400"]},
            {"lat":"nowhere","lon":"2","name":"Broken"},
            {"lat":"46.6","lon":"1.9","name":"France","display_name":"France","address":{"country":"France"},"boundingbox":["41.3","51.1","-5.2","9.6"]}]""".encodeToByteArray()
        val found = assertNotNull(map().search(" louvre ", GeoPoint(48_000_000, 2_000_000), "ar"))
        assertEquals(listOf("Louvre", "France"), found.map { it.name })
        assertEquals("Rue de Rivoli 99, 1st, Paris, France", found[0].address)
        assertEquals(GeoPoint(48_861_100, 2_338_000), found[0].at)
        assertEquals("", found[1].address)
        assertTrue(found[0].zoom in 14..16, "a palace from a few streets away, not ${found[0].zoom}")
        assertTrue(found[1].zoom in 4..6, "a country whole, not ${found[1].zoom}")
        assertTrue("q=louvre&" in asked.single(), asked.single())
        assertEquals("ar", headers.single().entries.single { it.key.equals("Accept-Language", ignoreCase = true) }.value.single())
    }

    @Test
    fun aPointIsNamedByWhatIsNearestAndStaysWhereItIs() = runBlocking {
        body = """{"lat":"33.31","lon":"44.36","name":"","display_name":"شارع المتنبي، بغداد، العراق","address":{"road":"شارع المتنبي","city":"بغداد","country":"العراق"}}""".encodeToByteArray()
        val here = GeoPoint(33_315_000, 44_366_000)
        val found = assertNotNull(map().nameOf(here, 17, "ar"))
        assertEquals("شارع المتنبي", found.name)
        assertEquals("بغداد، العراق", found.address)
        assertEquals(here, found.at)
        body = """{"error":"Unable to geocode"}""".encodeToByteArray()
        assertNull(map().nameOf(here.copy(latitude = 1), 17, "ar"))
    }

    @Test
    fun namesAreAskedForNoFasterThanTheRulesAllow() = runBlocking {
        body = "[]".encodeToByteArray()
        val map = map(pause = 300)
        val start = System.nanoTime()
        repeat(3) { assertEquals(emptyList(), map.search("x$it", null, "en")) }
        assertTrue(System.nanoTime() - start >= 550_000_000)
        assertEquals(emptyList(), map.search("  ", null, "en"))
        assertEquals(3, asked.size)
        code = 503
        assertNull(map.search("y", null, "en"), "no answer isn't the same as no place")
    }
}
