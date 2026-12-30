// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.model.AppBuild
import app.sheaf.core.model.BuildSource
import app.sheaf.core.model.UpdatePlan
import app.sheaf.core.sync.SyncException
import app.sheaf.core.sync.send
import app.sheaf.core.sync.syncHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** What `scripts/ship.py announce` writes. */
@Serializable
internal class Announced(
    val format: Int,
    val version: String,
    val code: Long,
    val rollout: Int = 100,
    val paused: Boolean = false,
    val notes: Map<String, String> = emptyMap(),
    val files: Map<String, AnnouncedFile>,
)

@Serializable
internal class AnnouncedFile(val url: String, val size: Long, val sha256: String)

/** The system's part: whether [file] can be put in the app's place, and doing it. */
interface UpdateInstaller {
    /** Whether Android would do it without asking the person. */
    val silent: Boolean

    /** Hands [file] to the system. True once it took it over; the app may end any moment then. False when it won't. */
    suspend fun install(file: File): Boolean
}

/**
 * Keeps a copy from GitHub up to date: asks about once a day, fetches over a connection that costs nothing, and holds the
 * file until it can be installed. What it reads is not trusted: the file has to have the size and SHA-256 that were
 * announced, may only come from GitHub, and Android refuses one that isn't signed with this app's key.
 */
class Updater internal constructor(
    private val folder: File,
    private val build: AppBuild,
    private val source: HttpUrl?,
    /** This device's processors, best first, as Android names them. */
    private val abis: List<String>,
    private val installer: UpdateInstaller,
    private val plan: () -> UpdatePlan,
    private val mayFetch: () -> Boolean,
    private val now: () -> Long,
    private val trusted: (HttpUrl) -> Boolean,
    client: () -> OkHttpClient,
) : Updates {
    constructor(folder: File, build: AppBuild, source: String, abis: List<String>, installer: UpdateInstaller, plan: () -> UpdatePlan, mayFetch: () -> Boolean) :
        this(folder, build, source.toHttpUrlOrNull(), abis, installer, plan, mayFetch, System::currentTimeMillis, ::isGitHub, ::syncHttpClient)

    // Large files over slow connections: only a pause ends one.
    private val http by lazy { client().newBuilder().callTimeout(0, TimeUnit.SECONDS).build() }
    private val json = Json { ignoreUnknownKeys = true }
    private val turn = Mutex()
    private val current = MutableStateFlow<UpdateState>(UpdateState.Unknown)
    override val state: StateFlow<UpdateState> = current.asStateFlow()
    private var found: Pair<UpdateOffer, AnnouncedFile>? = null

    /** Where the versions for this copy are announced. A preview, whatever it was made of, is followed by the next nightly. */
    private val channel: String
        get() = when {
            build.source == BuildSource.Preview -> "nightly.json"
            plan().betas ?: build.trial -> "beta.json"
            else -> "stable.json"
        }

    /** Looks when a day has passed, if that is wanted. For each time the app comes to the front. */
    suspend fun lookIfDue() {
        if (!plan().check || source == null) return
        val last = withContext(Dispatchers.IO) { runCatching { File(folder, "asked").readText().toLong() }.getOrDefault(0) }
        // A clock that was set back would otherwise wait for that day to come again.
        if (now() - last in 0 until DAY_MS && current.value !is UpdateState.Unknown) return
        if (now() - last in 0 until DAY_MS) return known()
        look(asked = false)
    }

    /** What the last look found, for an app that was opened again since. */
    private suspend fun known() = turn.withLock {
        val told = withContext(Dispatchers.IO) { runCatching { json.decodeFromString(Announced.serializer(), File(folder, "told").readText()) }.getOrNull() }
        settle(told, asked = false)
    }

    override suspend fun look() = look(asked = true)

    private suspend fun look(asked: Boolean) = turn.withLock {
        val place = source ?: return@withLock
        if (asked) current.value = UpdateState.Checking
        val told = withContext(Dispatchers.IO) {
            try {
                val url = place.newBuilder().addPathSegment(channel).build()
                val reply = http.send(Request.Builder().url(url).header("User-Agent", "Sheaf").build(), limit = 256 * 1024)
                when {
                    reply.ok -> json.decodeFromString(Announced.serializer(), reply.text).also {
                        folder.mkdirs()
                        File(folder, "told").writeText(reply.text)
                        File(folder, "asked").writeText(now().toString())
                    }
                    // Nothing was announced yet.
                    reply.code == 404 -> null
                    else -> throw IOException("answered ${reply.code}")
                }
            } catch (_: SyncException) {
                return@withContext null.also { if (asked) current.value = UpdateState.Failed(UpdateProblem.Offline) }
            } catch (_: IOException) {
                return@withContext null.also { if (asked) current.value = UpdateState.Failed(UpdateProblem.Offline) }
            } catch (_: IllegalArgumentException) {
                // Not in a form this version knows.
                return@withContext null
            }
        }
        if (told == null && current.value is UpdateState.Failed) return@withLock
        settle(told, asked)
    }

    private suspend fun settle(told: Announced?, asked: Boolean) {
        val file = told?.takeIf { it.format == 1 && it.code > build.code && !it.paused && (asked || lot() < it.rollout) }?.fileFor()
        if (told == null || file == null) {
            found = null
            withContext(Dispatchers.IO) { downloads().forEach(File::delete) }
            current.value = UpdateState.Newest
            return
        }
        val offer = UpdateOffer(told.version, told.code, file.size, told.notes)
        found = offer to file
        when {
            withContext(Dispatchers.IO) { ready(offer, file) } != null -> current.value = UpdateState.Ready(offer)
            mayFetch() -> fetch(offer, file)
            else -> current.value = UpdateState.Offered(offer)
        }
    }

    private fun Announced.fileFor(): AnnouncedFile? {
        val one = if (abis.firstOrNull() == "arm64-v8a") files["arm64"] else null
        return (one ?: files["universal"])?.takeIf { it.size in 1..MOST_BYTES && Sha.matches(it.sha256) && it.url.toHttpUrlOrNull()?.let(trusted) == true }
    }

    /** This copy's place in the line for a version that goes to some first: 0 to 99, drawn once. */
    private suspend fun lot(): Int = withContext(Dispatchers.IO) {
        val kept = File(folder, "lot")
        runCatching { kept.readText().toInt() }.getOrNull() ?: Random.nextInt(100).also {
            folder.mkdirs()
            kept.writeText("$it")
        }
    }

    override suspend fun fetch() = turn.withLock { found?.let { (offer, file) -> fetch(offer, file) } ?: Unit }

    private suspend fun fetch(offer: UpdateOffer, file: AnnouncedFile) {
        current.value = UpdateState.Coming(offer, 0f)
        current.value = withContext(Dispatchers.IO) {
            folder.mkdirs()
            downloads().forEach(File::delete)
            val half = File(folder, "half$ENDING")
            try {
                download(file, half) { current.value = UpdateState.Coming(offer, it) }
                if (half.length() != file.size || half.sha256() != file.sha256) return@withContext UpdateState.Failed(UpdateProblem.Damaged, offer)
                if (!half.renameTo(place(offer))) throw IOException("wasn't kept")
                UpdateState.Ready(offer)
            } catch (_: IOException) {
                UpdateState.Failed(UpdateProblem.Offline, offer)
            } finally {
                half.delete()
            }
        }
    }

    /** GitHub answers with where the file is, on another of its hosts; that one step is followed, and no other. */
    private suspend fun download(file: AnnouncedFile, to: File, progress: (Float) -> Unit) {
        val job = kotlin.coroutines.coroutineContext
        var url = file.url.toHttpUrlOrNull() ?: throw IOException("no address")
        repeat(3) {
            http.newCall(Request.Builder().url(url).header("User-Agent", "Sheaf").build()).execute().use { reply ->
                if (reply.code in setOf(301, 302, 303, 307, 308)) {
                    url = reply.header("Location")?.let(url::resolve)?.takeIf(trusted) ?: throw IOException("led elsewhere")
                    return@repeat
                }
                if (!reply.isSuccessful) throw IOException("answered ${reply.code}")
                to.outputStream().use { out ->
                    val input = reply.body.byteStream()
                    val buffer = ByteArray(128 * 1024)
                    var done = 0L
                    while (true) {
                        job.ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        done += n
                        if (done > file.size) throw IOException("longer than announced")
                        out.write(buffer, 0, n)
                        progress(done / file.size.toFloat())
                    }
                }
                return
            }
        }
        throw IOException("led round in circles")
    }

    override suspend fun install() = turn.withLock {
        val (offer, file) = found ?: return@withLock
        val ready = withContext(Dispatchers.IO) { ready(offer, file) } ?: return@withLock fetch(offer, file)
        current.value = UpdateState.Installing(offer)
        if (!installer.install(ready)) current.value = UpdateState.Failed(UpdateProblem.Refused, offer)
    }

    /** The person said no to the system's question, or Android couldn't. The file is kept for another time. */
    fun refused(byThePerson: Boolean) {
        val offer = found?.first ?: return
        current.value = if (byThePerson) UpdateState.Ready(offer) else UpdateState.Failed(UpdateProblem.Refused, offer)
    }

    /**
     * Installs what is ready while the app is out of sight, where nobody is asked and that is wanted. Never in the place of a
     * pull request's build: someone put it there to try it.
     */
    suspend fun installQuietly() {
        if (build.source == BuildSource.Preview && !build.nightly) return
        if (plan().byItself && installer.silent && current.value is UpdateState.Ready) install()
    }

    private fun place(offer: UpdateOffer) = File(folder, "sheaf-${offer.code}$ENDING")

    /** The file, if it is here and still whole. */
    private fun ready(offer: UpdateOffer, file: AnnouncedFile): File? = place(offer).takeIf { it.length() == file.size && it.sha256() == file.sha256 }

    private fun downloads(): List<File> = folder.listFiles { f -> f.name.endsWith(ENDING) }.orEmpty().toList()

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val MOST_BYTES = 300L * 1024 * 1024
        const val ENDING = ".apk"
        val Sha = Regex("[0-9a-f]{64}")
    }
}

private fun isGitHub(url: HttpUrl): Boolean = url.isHttps && (url.host == "github.com" || url.host.endsWith(".githubusercontent.com"))

internal fun File.sha256(): String = inputStream().use { input ->
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(128 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        digest.update(buffer, 0, n)
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}
