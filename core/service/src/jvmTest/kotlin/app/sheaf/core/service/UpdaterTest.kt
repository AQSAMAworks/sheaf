// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.model.AppBuild
import app.sheaf.core.model.BuildSource
import app.sheaf.core.model.UpdatePlan
import app.sheaf.core.sync.syncHttpClient
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class UpdaterTest {
    private val folder: File = Files.createTempDirectory("sheaf-updates").toFile()
    private val apk = ByteArray(300_000) { it.toByte() }
    private var told = mapOf("beta" to 200L)
    private var served = apk
    private var extra = ""
    private var elsewhere: String? = null
    private var now = 1_000_000_000_000L
    private var plan = UpdatePlan()
    private var wifi = true
    private val installed = ArrayList<File>()
    private var takes = true
    private var silent = true

    private val server: LocalServer = LocalServer { path, _, _ ->
        when {
            path.endsWith(".json") -> told[path.substringAfterLast('/').removeSuffix(".json")]?.let { LocalServer.Answer(200, announced(it)) } ?: LocalServer.Answer(404)
            path == "/download" -> LocalServer.Answer(302, headers = mapOf("Location" to (elsewhere ?: "/real")))
            else -> LocalServer.Answer(200, served)
        }
    }

    private fun announced(code: Long): String {
        val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
        return """{"format":1,"version":"0.3.0","code":$code,"notes":{"en":"Faster","ar":"أسرع"}$extra,
            "files":{"arm64":{"url":"${server.address}/download","size":${apk.size},"sha256":"$sha"}}}"""
    }

    @AfterTest
    fun close() = server.close()

    private fun updater(code: Long = 100, version: String = "0.2.0-beta.1", from: BuildSource = BuildSource.GitHub) = Updater(
        folder, AppBuild(from, version, code), "${server.address}/updates".toHttpUrl(), listOf("arm64-v8a"),
        object : UpdateInstaller {
            override val silent get() = this@UpdaterTest.silent
            override suspend fun install(file: File) = takes.also { installed += file }
        },
        { plan }, { wifi }, { now }, { it.host == "127.0.0.1" }, ::syncHttpClient,
    )

    @Test
    fun fetchesChecksAndInstalls() = runTest {
        val updater = updater()
        updater.lookIfDue()
        val ready = assertIs<UpdateState.Ready>(updater.state.value)
        assertEquals("أسرع", ready.offer.news("ar"))
        assertEquals("Faster", ready.offer.news("fr"))
        updater.installQuietly()
        assertTrue(installed.single().readBytes().contentEquals(apk))
        // Opened again the same day, it knows without asking or fetching.
        val asked = server.asked.size
        val again = updater()
        again.lookIfDue()
        assertIs<UpdateState.Ready>(again.state.value)
        assertEquals(asked, server.asked.size)
    }

    @Test
    fun aFileThatIsNotTheOneAnnouncedIsNeverInstalled() = runTest {
        for (wrong in listOf(apk.copyOf().also { it[5] = 9 }, apk + 1, apk.copyOf(100))) {
            served = wrong
            val updater = updater()
            updater.look()
            assertIs<UpdateState.Failed>(updater.state.value)
            assertEquals(emptyList(), folder.listFiles { f -> f.name.endsWith(".apk") }!!.toList())
        }
    }

    @Test
    fun itIsNotLedElsewhere() = runTest {
        elsewhere = "https://example.com/other.apk"
        val updater = updater()
        updater.look()
        assertEquals(UpdateProblem.Offline, assertIs<UpdateState.Failed>(updater.state.value).why)
    }

    @Test
    fun whatIsOlderHeldBackOrNotForThisCopyIsNotOffered() = runTest {
        updater(code = 200).also { it.look() }.let { assertEquals(UpdateState.Newest, it.state.value) }
        extra = ",\"paused\":true"
        updater().also { it.look() }.let { assertEquals(UpdateState.Newest, it.state.value) }
        extra = ",\"rollout\":0"
        updater().also { it.lookIfDue() }.let { assertEquals(UpdateState.Newest, it.state.value) }
        // Someone who asks by hand needn't wait for their turn.
        updater().also { it.look() }.let { assertIs<UpdateState.Ready>(it.state.value) }
    }

    @Test
    fun aStableCopyHearsOfBetasOnlyWhenItWants() = runTest {
        updater(version = "0.2.0").also { it.look() }.let { assertEquals(UpdateState.Newest, it.state.value) }
        plan = UpdatePlan(betas = true)
        updater(version = "0.2.0").also { it.look() }.let { assertIs<UpdateState.Ready>(it.state.value) }
    }

    @Test
    fun aPreviewTakesTheNextNightlyButNeverQuietlyInPlaceOfAPullRequest() = runTest {
        updater(version = "0.2.0-nightly.20261230", from = BuildSource.Preview).also { it.look() }.let { assertEquals(UpdateState.Newest, it.state.value) }
        told = mapOf("nightly" to 200L)
        for ((version, count) in listOf("0.2.0-pr42.20261230" to 0, "0.2.0-nightly.20261230" to 1)) {
            val updater = updater(version = version, from = BuildSource.Preview)
            updater.look()
            assertIs<UpdateState.Ready>(updater.state.value)
            updater.installQuietly()
            assertEquals(count, installed.size)
        }
    }

    @Test
    fun itWaitsForWifiAndForThePerson() = runTest {
        wifi = false
        val updater = updater()
        updater.lookIfDue()
        assertIs<UpdateState.Offered>(updater.state.value)
        updater.fetch()
        assertIs<UpdateState.Ready>(updater.state.value)
        plan = UpdatePlan(byItself = false)
        updater.installQuietly()
        assertEquals(0, installed.size)
        takes = false
        updater.install()
        assertEquals(UpdateProblem.Refused, assertIs<UpdateState.Failed>(updater.state.value).why)
    }

    @Test
    fun itAsksOnceADayAndNotAtAllWhenTurnedOff() = runTest {
        plan = UpdatePlan(check = false)
        updater().lookIfDue()
        assertEquals(0, server.asked.size)
        plan = UpdatePlan()
        updater().lookIfDue()
        now += 23 * 60 * 60 * 1000
        updater().lookIfDue()
        assertEquals(1, server.asked.count { it.path.endsWith("beta.json") })
        now += 2 * 60 * 60 * 1000
        updater().lookIfDue()
        assertEquals(2, server.asked.count { it.path.endsWith("beta.json") })
    }
}
