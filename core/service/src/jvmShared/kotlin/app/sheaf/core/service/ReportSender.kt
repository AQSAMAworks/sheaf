// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.model.AppBuild
import app.sheaf.core.model.Sharing
import app.sheaf.core.sync.SyncException
import app.sheaf.core.sync.send
import app.sheaf.core.sync.syncHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.time.Instant
import java.util.UUID

/** Where reports go: a PostHog project. [key] is its public one, which can only add to it. */
class ReportPlace(val host: String, val key: String) {
    val set: Boolean get() = key.isNotEmpty() && host.startsWith("https://")
}

/** What a report says of the device: how it is made, not whose it is. */
class DeviceFacts(
    val system: String,
    val systemVersion: String,
    /** `samsung/SM-S928B`. */
    val model: String,
    /** Memory in whole gigabytes. */
    val memoryGb: Int,
    /** The country as two letters, from the network or the region that is set. Nothing nearer is known or asked. */
    val country: String,
    val language: String,
)

/**
 * Sends the usage numbers and crash reports a person agreed to, and keeps what it sent where they can read it.
 *
 * Until they have answered ([Sharing] holds null) nothing is counted, let alone sent. Their copy is known by a number it
 * made up, which is thrown away when they turn both off. PostHog is told to keep no profile of a person and to look up no
 * place from the address; the country it is told is the one in [DeviceFacts].
 */
class ReportSender internal constructor(
    private val folder: File,
    private val place: ReportPlace,
    private val build: AppBuild,
    private val crashes: CrashBox,
    private val device: () -> DeviceFacts,
    private val now: () -> Long,
    client: () -> OkHttpClient,
) : SharedReports {
    constructor(folder: File, place: ReportPlace, build: AppBuild, crashes: CrashBox, device: () -> DeviceFacts) :
        this(folder, place, build, crashes, device, System::currentTimeMillis, ::syncHttpClient)

    // Most starts of the app send nothing in their first seconds.
    private val http by lazy(client)
    private val json = Json { ignoreUnknownKeys = true }
    private val turn = Mutex()
    private val facts by lazy(device)

    private val queue = File(folder, "waiting.jsonl")
    private val past = File(folder, "sent.jsonl")
    private val name = File(folder, "name")

    @Volatile private var sharing = Sharing()

    private val shown = MutableStateFlow<List<SentReport>>(emptyList())
    override val sent: StateFlow<List<SentReport>> = shown.asStateFlow()
    override val offered: Boolean get() = place.set

    private val broken = MutableStateFlow<String?>(null)
    override val crash: StateFlow<String?> = broken.asStateFlow()

    /** Reads what was sent before, and whether the app broke since. */
    suspend fun open() = withContext(Dispatchers.IO) {
        turn.withLock { shown.value = past.events().asReversed().map { it.asSent() } }
        lookAtCrashes()
    }

    /** Only what ended the app is worth a question; what went wrong behind the screen isn't. */
    private fun lookAtCrashes() {
        broken.value = if (place.set) crashes.waiting().lastOrNull { it.kind != CrashKind.Handled }?.text() else null
    }

    override suspend fun sendCrash(): Boolean = send(crashesToo = true)

    override suspend fun dropCrash() = withContext(Dispatchers.IO) {
        crashes.forget(crashes.waiting())
        lookAtCrashes()
    }

    /** What the person lets through from now on. Taking it back also forgets what still waited, and the made-up number. */
    suspend fun allow(sharing: Sharing) {
        this.sharing = sharing
        if (sharing.usage == true) return
        withContext(Dispatchers.IO) {
            turn.withLock {
                queue.delete()
                if (sharing.crashes != true) name.delete()
            }
        }
    }

    /** Counts something, if that is wanted. Nothing happens here that anyone could wait for. */
    suspend fun count(event: String, properties: Map<String, Any?>) {
        val made = usageEvent(event, properties, now())
        if (sharing.usage != true || !place.set) return
        withContext(Dispatchers.IO) {
            turn.withLock {
                folder.mkdirs()
                queue.appendText(json.encodeToString(ReportEvent.serializer(), made) + "\n")
                val all = queue.readLines()
                if (all.size > MOST_WAITING) queue.writeText(all.takeLast(MOST_WAITING).joinToString("\n", postfix = "\n"))
            }
        }
    }

    /** Sends what waits. Whatever can't go now goes another time. */
    suspend fun send(): Boolean = send(crashesToo = sharing.crashes == true)

    private suspend fun send(crashesToo: Boolean): Boolean {
        if (!place.set) return false
        return withContext(Dispatchers.IO) {
            turn.withLock {
                val numbers = if (sharing.usage == true) queue.events() else emptyList()
                val broken = if (crashesToo) crashes.waiting() else emptyList()
                val events = numbers + broken.map { it.asEvent(JsonObject(emptyMap())) }
                if (events.isEmpty()) return@withLock true
                val whole = events.takeLast(MOST_AT_ONCE).map { ReportEvent(it.event, JsonObject(it.properties + common()), it.at, it.uuid) }
                val reply = try {
                    http.send(Request.Builder().url("${place.host}/batch/").post(body(whole).toRequestBody(JSON)).build(), limit = 64 * 1024)
                } catch (_: SyncException) {
                    return@withLock false
                }
                // Refused for what it is: sending the same again would be refused again.
                if (!reply.ok && reply.code !in setOf(400, 401, 413)) return@withLock false
                queue.delete()
                crashes.forget(broken)
                lookAtCrashes()
                if (reply.ok) remember(whole)
                reply.ok
            }
        }
    }

    private fun remember(events: List<ReportEvent>) {
        val all = (past.events() + events).takeLast(MOST_KEPT)
        past.writeText(all.joinToString("\n", postfix = "\n") { json.encodeToString(ReportEvent.serializer(), it) })
        shown.value = all.asReversed().map { it.asSent() }
    }

    private fun common(): Map<String, JsonPrimitive> = mapOf(
        "app_version" to JsonPrimitive(build.version),
        "app_code" to JsonPrimitive(build.code),
        "app_source" to JsonPrimitive(build.source.name),
        "system" to JsonPrimitive(facts.system),
        "system_version" to JsonPrimitive(facts.systemVersion),
        "device_model" to JsonPrimitive(facts.model),
        "device_memory_gb" to JsonPrimitive(facts.memoryGb),
        "country" to JsonPrimitive(facts.country),
        "language" to JsonPrimitive(facts.language),
        "\$process_person_profile" to JsonPrimitive(false),
        "\$geoip_disable" to JsonPrimitive(true),
        "\$lib" to JsonPrimitive("sheaf"),
    )

    private fun body(events: List<ReportEvent>): String {
        val copy = JsonPrimitive(copyName())
        return buildJsonObject {
            put("api_key", place.key)
            put("sent_at", Instant.ofEpochMilli(now()).toString())
            putJsonArray("batch") {
                events.forEach {
                    addJsonObject {
                        put("event", it.event)
                        put("uuid", it.uuid)
                        put("timestamp", Instant.ofEpochMilli(it.at).toString())
                        put("properties", JsonObject(it.properties + ("distinct_id" to copy)))
                    }
                }
            }
        }.toString()
    }

    /** The number this copy made up for itself. */
    private fun copyName(): String = runCatching { name.readText() }.getOrNull()?.takeIf { it.isNotEmpty() }
        ?: UUID.randomUUID().toString().also {
            folder.mkdirs()
            name.writeText(it)
        }

    private fun File.events(): List<ReportEvent> =
        if (!exists()) emptyList() else readLines().mapNotNull { runCatching { json.decodeFromString(ReportEvent.serializer(), it) }.getOrNull() }

    private companion object {
        const val MOST_WAITING = 300
        const val MOST_AT_ONCE = 300
        const val MOST_KEPT = 100
        val JSON = "application/json".toMediaType()
    }
}
