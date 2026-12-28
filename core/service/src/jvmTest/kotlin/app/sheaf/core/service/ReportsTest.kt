// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.model.AppBuild
import app.sheaf.core.model.BuildSource
import app.sheaf.core.model.Feature
import app.sheaf.core.model.Sharing
import app.sheaf.core.sync.syncHttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportsTest {
    private val folder: File = Files.createTempDirectory("sheaf-reports").toFile()
    private val build = AppBuild(BuildSource.GitHub, "0.2.0-beta.3", 261228360, "8a8e8b7", "40")
    private val box = CrashBox(File(folder, "crashes"), build)
    private val facts = DeviceFacts("Android", "16", "samsung/SM-S928B", 12, "IQ", "ar")

    private fun sender(server: LocalServer) =
        // The rule that it is https is for the real one; this is the same class behind it.
        ReportSender(File(folder, "reports"), ReportPlace("https://127.0.0.1", "phc_test"), build, box, { facts }, { 1_798_459_200_000 }) {
            syncHttpClient().newBuilder().addInterceptor { chain ->
                val to = chain.request().url
                chain.proceed(chain.request().newBuilder().url("${server.address}${to.encodedPath}").build())
            }.build()
        }

    private fun taking() = LocalServer { _, _, _ -> LocalServer.Answer(200, "{\"status\":1}") }

    @Test
    fun nothingIsCountedOrSentBeforeAnAnswer() = runTest {
        taking().use { server ->
            val sender = sender(server)
            sender.count("visit", mapOf("seconds" to 5))
            box.keep(CrashKind.Kotlin, IllegalStateException("secret words"))
            assertTrue(sender.send())
            assertEquals(0, server.asked.size)
            // Nor later: what was done before the answer was never written down.
            sender.allow(Sharing(usage = true, crashes = false))
            sender.send()
            assertEquals(0, server.asked.size)
        }
    }

    @Test
    fun whatIsSentIsWhatThePersonCanRead() = runTest {
        taking().use { server ->
            val sender = sender(server)
            sender.allow(Sharing(usage = true, crashes = true))
            sender.count("visit", mapOf("seconds" to 61, "did_new_note" to 2, "theme" to "Dark", "nothing" to null))
            assertTrue(sender.send())
            val body = Json.parseToJsonElement(server.asked.single().text).jsonObject
            assertEquals("/batch/", server.asked.single().path)
            assertEquals("phc_test", body.getValue("api_key").jsonPrimitive.content)
            val event = body.getValue("batch").jsonArray.single().jsonObject
            val said = event.getValue("properties").jsonObject
            assertEquals("false", said.getValue("\$process_person_profile").jsonPrimitive.content)
            assertEquals("true", said.getValue("\$geoip_disable").jsonPrimitive.content)
            assertEquals("IQ", said.getValue("country").jsonPrimitive.content)
            // Everything but the made-up name of this copy is shown, word for word.
            val shown = sender.sent.value.single()
            assertEquals("visit", shown.name)
            assertEquals(said.keys.map { it.removePrefix("$") }.toSet() - "distinct_id", shown.says.map { it.first }.toSet())
            assertTrue("seconds" to "61" in shown.says)
        }
    }

    @Test
    fun aCopyIsForgottenWhenBothAreOff() = runTest {
        taking().use { server ->
            val sender = sender(server)
            suspend fun name(): String {
                sender.allow(Sharing(usage = true, crashes = true))
                sender.count("visit", emptyMap())
                sender.send()
                return Json.parseToJsonElement(server.asked.last().text).jsonObject.getValue("batch").jsonArray.first().jsonObject.getValue("properties").jsonObject.getValue("distinct_id").jsonPrimitive.content
            }
            val first = name()
            assertEquals(first, name())
            sender.count("visit", emptyMap())
            sender.allow(Sharing(usage = false, crashes = false))
            val before = server.asked.size
            sender.send()
            assertEquals(before, server.asked.size)
            assertNotEquals(first, name())
        }
    }

    @Test
    fun whatCouldntGoGoesLater() = runTest {
        taking().use { server ->
            val sender = sender(server)
            sender.allow(Sharing(usage = true, crashes = true))
            sender.count("visit", mapOf("seconds" to 1))
            box.keep(CrashKind.Kotlin, IllegalStateException())
            server.up = false
            assertFalse(sender.send())
            server.up = true
            assertTrue(sender.send())
            assertEquals(2, Json.parseToJsonElement(server.asked.single().text).jsonObject.getValue("batch").jsonArray.size)
            assertEquals(emptyList(), box.waiting())
        }
    }

    @Test
    fun onlyTheAppsOwnWordsGetIn() {
        usageEvent("visit", mapOf("theme" to "Dark", "model" to "samsung/SM-S928B", "n" to 3, "on" to true, "feature" to Feature.NewNote), 0)
        for (wrong in listOf("Dear diary", "ملاحظة", "a".repeat(41), "two\nlines")) {
            assertFailsWith<IllegalArgumentException>(wrong) { usageEvent("visit", mapOf("theme" to wrong), 0) }
        }
        assertFailsWith<IllegalArgumentException> { usageEvent("visit", mapOf("My note" to 1), 0) }
        assertFailsWith<IllegalArgumentException> { usageEvent("visit", mapOf("list" to listOf(1)), 0) }
    }

    @Test
    fun aCrashNeverQuotesANote() = runTest {
        box.trail.step("on:note")
        box.fault = { if (it is IllegalStateException) "crates/sheaf-core/src/doc.rs:120" else null }
        box.keep(CrashKind.Kotlin, RuntimeException("in \"Dear diary\"", IllegalStateException("Dear diary")), "main")
        val kept = File(folder, "crashes").walk().filter { it.isFile }.single().readText()
        assertFalse("diary" in kept)
        val report = box.waiting().single()
        assertFalse("diary" in report.text())
        assertEquals(listOf("on:note"), report.steps)
        assertEquals(listOf("java.lang.RuntimeException", "java.lang.IllegalStateException"), report.causes.map { it.type })
        assertEquals(CrashFrame("rust", "panic", "crates/sheaf-core/src/doc.rs", 120, native = true), report.causes.last().frames.first())

        taking().use { server ->
            val sender = sender(server)
            // Asked for by hand, it goes even while reports are off.
            sender.allow(Sharing(usage = false, crashes = false))
            assertTrue(sender.sendCrashes())
            val event = Json.parseToJsonElement(server.asked.single().text).jsonObject.getValue("batch").jsonArray.single().jsonObject
            assertEquals("\$exception", event.getValue("event").jsonPrimitive.content)
            val thrown = event.getValue("properties").jsonObject.getValue("\$exception_list").jsonArray
            assertEquals("IllegalStateException", thrown.last().jsonObject.getValue("type").jsonPrimitive.content)
            val frames = thrown.last().jsonObject.getValue("stacktrace").jsonObject.getValue("frames").jsonArray
            assertEquals("panic", frames.last().jsonObject.getValue("function").jsonPrimitive.content)
            assertEquals("261228360-github", frames.first().jsonObject.getValue("map_id").jsonPrimitive.content)
        }
    }

    @Test
    fun theSameFailureIsKeptOnceAndFewAreKept() {
        repeat(3) { box.handled(IllegalStateException()) }
        assertEquals(1, box.waiting().size)
        repeat(30) { i -> box.keep(CrashKind.Kotlin, IllegalStateException(), after = i.toLong()) }
        assertEquals(10, box.waiting().size)
    }

    @Test
    fun aVisitIsTalliedAndStartsAnew() {
        var now = 1_000L
        val tally = UsageTally(Trail()) { now }
        assertNull(tally.end())
        tally.begin()
        repeat(3) { tally.did(Feature.NewNote) }
        tally.on("note")
        repeat(100) { i -> tally.frame(if (i < 5) 40_000_000 else 5_000_000, 8_000_000) }
        listOf(50L, 10, 30).forEach(tally::openedNote)
        now = 62_000
        val said = tally.end()!!
        assertEquals(61L, said["seconds"])
        assertEquals(3, said["did_new_note"])
        assertEquals(50, said["late_permille_note"])
        assertEquals(30L, said["open_note_ms"])
        usageEvent("visit", said, 0)
        assertNull(tally.end())
    }

    @Test
    fun aTombstoneSaysWhereItBroke() {
        fun ByteArrayOutputStream.varint(value: Long) {
            var v = value
            while (v >= 0x80) {
                write((v and 0x7F or 0x80).toInt())
                v = v ushr 7
            }
            write(v.toInt())
        }
        fun message(build: ByteArrayOutputStream.() -> Unit) = ByteArrayOutputStream().apply(build).toByteArray()
        fun ByteArrayOutputStream.number(field: Int, value: Long) { varint(field * 8L); varint(value) }
        fun ByteArrayOutputStream.bytes(field: Int, value: ByteArray) { varint(field * 8L + 2); varint(value.size.toLong()); write(value) }
        fun thread(id: Long, function: String) = message {
            number(1, id)
            bytes(2, message {
                number(1, id)
                bytes(4, message { number(1, 0x1234); bytes(4, function.encodeToByteArray()); bytes(6, "/data/app/x/libsheaf_core.so".encodeToByteArray()); bytes(8, "abcdef".encodeToByteArray()) })
            })
        }
        val whole = message {
            number(6, 77)
            bytes(10, message { bytes(2, "SIGSEGV".encodeToByteArray()); bytes(4, "SEGV_MAPERR".encodeToByteArray()) })
            bytes(14, "Dear diary".encodeToByteArray())
            bytes(16, thread(5, "waiting"))
            bytes(16, thread(77, ""))
        }
        val cause = readTombstone(whole.inputStream())!!
        assertEquals("SIGSEGV SEGV_MAPERR", cause.type)
        assertEquals(CrashFrame("libsheaf_core.so", "0x1234", "libsheaf_core.so@abcdef+0x1234", native = true), cause.frames.single())
        assertNull(readTombstone("not a tombstone".byteInputStream()))
    }

    @Test
    fun aFreezeSaysWhereTheMainThreadStood() {
        val text = """
            ----- pid 1 at 2026-12-28 -----
            "Signal Catcher" daemon prio=10
              at wrong.Thread.run(Wrong.java:1)

            "main" prio=5 tid=1 Native
              | group="main" sCount=1
              native: #00 pc 000000000004f2dc  /apex/com.android.runtime/lib64/bionic/libc.so (syscall+28)
              at app.sheaf.core.data.NoteRepository.open(NoteRepository.kt:300)
              - waiting to lock <0x1> (a java.lang.Object)
              at android.os.Handler.dispatchMessage(Handler.java:106)

            "other" prio=5
              at other.Thread.run(Other.java:1)
        """.trimIndent()
        val cause = readFreeze(text.byteInputStream())!!
        assertEquals(
            listOf(
                CrashFrame("libc.so", "syscall", "libc.so", native = true),
                CrashFrame("app.sheaf.core.data.NoteRepository", "open", "NoteRepository.kt", 300),
                CrashFrame("android.os.Handler", "dispatchMessage", "Handler.java", 106),
            ),
            cause.frames,
        )
    }

    @Test
    fun aBuildSaysItsDay() {
        assertEquals(Triple(2026, 12, 28), build.day)
        assertNull(build.copy(code = 1).day)
        assertTrue(build.trial)
        assertFalse(build.copy(version = "0.2.0").trial)
    }
}
