// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import kotlinx.coroutines.delay
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlin.random.Random

/**
 * The hidden folder Google Drive gives each app (`appDataFolder`). It has no folders inside, so a file's name there is
 * its whole path. Names needn't be unique in a Drive: an upload that was repeated because its answer got lost
 * leaves two, of which the newer counts.
 */
internal class DriveStorage(
    private val http: OkHttpClient,
    private val auth: DriveAuth,
    private val refreshToken: String,
    private val hosts: DriveHosts = DriveHosts(),
    /** How long to wait, in milliseconds, the first time Drive says it was asked too much. */
    private val patience: Long = 1_000,
) : RemoteStorage {
    // A note is small and Drive takes a while over each, so what a first sync waits for is mostly the answers.
    override val atOnce get() = 8

    /** Older copies of a path, by path, to go when it does. */
    @Volatile private var copies: Map<String, List<String>> = emptyMap()

    override suspend fun list(): List<RemoteFile> {
        val found = ArrayList<Entry>()
        var page: String? = null
        do {
            val url = files().newBuilder()
                .addQueryParameter("spaces", "appDataFolder")
                .addQueryParameter("pageSize", "1000")
                .addQueryParameter("fields", "nextPageToken,files(id,name,md5Checksum,size,modifiedTime)")
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val answer = read(Listing.serializer(), send(MAX_PAGE) { url(url) }.orThrow())
            found += answer.files.filter { it.name.startsWith(PREFIX) }
            // The same page again would go round for ever.
            page = answer.next?.takeIf { it != page && found.size < MAX_FILES }
        } while (page != null)
        // Times in one form sort as text.
        val byPath = found.sortedByDescending { it.modified }.groupBy { it.name.removePrefix(PREFIX) }
        copies = byPath.mapValues { (_, all) -> all.map { it.id } }
        return byPath.map { (path, all) -> all.first().let { RemoteFile(path, it.md5, it.size?.toLongOrNull(), it.id) } }
    }

    override suspend fun get(file: RemoteFile, limit: Int): ByteArray? {
        val reply = send(limit) { url(files(file.handle).newBuilder().addQueryParameter("alt", "media").build()) }
        return if (reply.code == 404) null else reply.orThrow().body
    }

    override suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String): String {
        // Drive shows a file only once all of it has arrived, so nothing is written under [part].
        existing?.let { write(it.handle, null, bytes) }?.let { return it }
        return write(null, PREFIX + path, bytes) ?: throw SyncException(SyncProblem.ServerTrouble)
    }

    /**
     * Uploads a small file in one request, and a big one in a session: first what it is, then the bytes, to an address
     * Drive gives. Returns the file's tag; null when [id] has gone.
     */
    private suspend fun write(id: String?, name: String?, bytes: ByteArray): String? {
        val about = buildJsonObject {
            if (name != null) {
                put("name", name)
                put("parents", buildJsonArray { add(JsonPrimitive("appDataFolder")) })
            }
        }
        val url = hosts.api.newBuilder().addPathSegments("upload/drive/v3/files").apply { if (id != null) addPathSegment(id) }
            .addQueryParameter("uploadType", if (bytes.size <= MAX_WHOLE) "multipart" else "resumable").addQueryParameter("fields", "id,md5Checksum").build()
        val method = if (id == null) "POST" else "PATCH"
        val head = about.toString().toRequestBody(JsonType)
        if (bytes.size <= MAX_WHOLE) {
            val whole = MultipartBody.Builder().setType(Related).addPart(head).addPart(bytes.toRequestBody(Binary)).build()
            val reply = send { url(url).method(method, whole) }
            return if (id != null && reply.code == 404) null else read(Entry.serializer(), reply.orThrow()).md5
        }
        val session = send { url(url).method(method, head) }
        if (id != null && session.code == 404) return null
        val target = session.orThrow().header("Location")?.let(url::resolve)
        // The notes go only where the question went.
        if (target == null || target.host != url.host || target.isHttps != url.isHttps) throw SyncException(SyncProblem.ServerTrouble)
        return read(Entry.serializer(), send { url(target).put(bytes.toRequestBody(Binary)) }.orThrow()).md5
    }

    override suspend fun delete(file: RemoteFile) {
        for (id in copies[file.path] ?: listOf(file.handle)) {
            val reply = send { url(files(id)).delete() }
            if (reply.code != 404) reply.orThrow()
        }
    }

    /** Whose Drive this is, to show in settings; null when Google doesn't say. */
    suspend fun account(): String? {
        val url = hosts.api.newBuilder().addPathSegments("drive/v3/about").addQueryParameter("fields", "user(emailAddress)").build()
        return read(About.serializer(), send { url(url) }.orThrow()).user?.email
    }

    private fun files(id: String? = null): HttpUrl =
        hosts.api.newBuilder().addPathSegments("drive/v3/files").apply { if (id != null) addPathSegment(id) }.build()

    /** Sends, and when Drive says it was asked too much, again after a while, each time a longer one. */
    private suspend fun send(limit: Int = 1024 * 1024, build: Request.Builder.() -> Request.Builder): Reply {
        var wait = patience
        repeat(MAX_WAITS) {
            val reply = sendOnce(limit, build)
            if (!reply.asksToWait()) return reply
            // Not all at the same moment again.
            delay(wait + Random.nextLong(wait / 2 + 1))
            wait *= 2
        }
        return sendOnce(limit, build)
    }

    private fun Reply.asksToWait() = code == 429 || code == 503 || (code == 403 && reasons().any { it in TooFast })

    /** Sends with a token, and once more with a new one if it had run out. */
    private suspend fun sendOnce(limit: Int, build: Request.Builder.() -> Request.Builder): Reply {
        val token = auth.token(refreshToken)
        val reply = http.send(Request.Builder().header("Authorization", "Bearer $token").run(build).build(), limit)
        if (reply.code != 401) return reply
        val fresh = auth.token(refreshToken, stale = token)
        return http.send(Request.Builder().header("Authorization", "Bearer $fresh").run(build).build(), limit)
    }

    /** Drive says why in words: a full Drive and too many requests are both 403. */
    private fun Reply.reasons(): List<String> =
        runCatching { json.decodeFromString(Failure.serializer(), text).error.errors.map { it.reason } }.getOrDefault(emptyList())

    private fun Reply.orThrow(): Reply {
        if (ok) return this
        val reasons = reasons()
        throw SyncException(
            when {
                code == 401 -> SyncProblem.SignInNeeded
                "storageQuotaExceeded" in reasons || code == 507 -> SyncProblem.StorageFull
                code == 403 && reasons.none { "Limit" in it } -> SyncProblem.NoPermission
                else -> SyncProblem.ServerTrouble
            },
        )
    }

    private fun <T> read(kind: KSerializer<T>, reply: Reply): T = try {
        json.decodeFromString(kind, reply.text)
    } catch (e: SerializationException) {
        throw SyncException(SyncProblem.ServerTrouble)
    }

    @Serializable
    private class Listing(@SerialName("nextPageToken") val next: String? = null, val files: List<Entry> = emptyList())

    @Serializable
    private class Entry(
        val id: String,
        val name: String = "",
        @SerialName("md5Checksum") val md5: String = "",
        val size: String? = null,
        @SerialName("modifiedTime") val modified: String = "",
    )

    @Serializable
    private class About(val user: User? = null)

    @Serializable
    private class User(@SerialName("emailAddress") val email: String? = null)

    @Serializable
    private class Failure(val error: Details)

    @Serializable
    private class Details(val errors: List<Reason> = emptyList())

    @Serializable
    private class Reason(val reason: String = "")

    private companion object {
        const val PREFIX = "$REMOTE_FOLDER/$REMOTE_VERSION/"
        const val MAX_PAGE = 8 * 1024 * 1024
        const val MAX_FILES = 200_000

        /** The most Google wants in one request. */
        const val MAX_WHOLE = 5 * 1024 * 1024
        const val MAX_WAITS = 3
        val TooFast = setOf("rateLimitExceeded", "userRateLimitExceeded")
        val json = Json { ignoreUnknownKeys = true }
        val JsonType = "application/json; charset=utf-8".toMediaType()
        val Binary = "application/octet-stream".toMediaType()
        val Related = "multipart/related".toMediaType()
    }
}
