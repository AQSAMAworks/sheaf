// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.sync.Reply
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.SecureRandom

/** What the server is told and tells: `backend/convex/http.ts` has the other side. */
@Serializable
private class SendRequest(val id: String, val key: String, val kind: String, val text: String, val about: String? = null, val picture: String? = null, val app: Map<String, String>)

@Serializable
private class AddRequest(val id: String, val key: String, val reply: String, val text: String)

@Serializable
private class Known(val id: String, val key: String)

@Serializable
private class LookRequest(val threads: List<Known>)

@Serializable
private class PictureAnswer(val picture: String)

@Serializable
private class LookAnswer(val threads: List<ToldThread>)

@Serializable
private class ToldThread(val id: String, val status: String, val replies: List<ToldReply> = emptyList())

@Serializable
private class ToldReply(val id: String, val text: String, val at: Long, val mine: Boolean = false)

/** How threads and the draft are kept on the device. */
@Serializable
private data class KeptThread(
    val id: String,
    /** Whoever has this may read the thread: there is no account. */
    val key: String,
    val kind: String,
    val text: String,
    val at: Long,
    val about: String? = null,
    val status: String = FeedbackStatus.Waiting.name,
    val picture: String? = null,
    val replies: List<KeptReply> = emptyList(),
    val unread: Boolean = false,
)

@Serializable
private data class KeptReply(val id: String, val text: String, val at: Long, val mine: Boolean)

@Serializable
private data class KeptDraft(val text: String, val kind: String, val picture: String? = null, val about: String? = null)

@Serializable
private data class Kept(val threads: List<KeptThread> = emptyList(), val draft: KeptDraft? = null)

/**
 * Feedback in a folder of its own, and the server it goes to. There is no account: each thread has a key, made here, that
 * only this copy and (as a hash) the server know. What the server says is text to show and nothing more.
 */
class FeedbackKeeper internal constructor(
    private val folder: File,
    address: String,
    private val about: () -> List<Pair<String, String>>,
    private val now: () -> Long,
    client: () -> OkHttpClient,
) : Feedback {
    constructor(folder: File, address: String, about: () -> List<Pair<String, String>>) : this(folder, address, about, System::currentTimeMillis, ::syncHttpClient)

    private val http by lazy(client)
    private val server = address.toHttpUrlOrNull()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val turn = Mutex()

    /** One request at a time, apart from [turn]: writing on goes on while something is being sent. */
    private val line = Mutex()
    private val file = File(folder, "feedback.json")
    private var kept = Kept()
    private var read = false

    private val shownThreads = MutableStateFlow<List<FeedbackThread>>(emptyList())
    private val shownDraft = MutableStateFlow<FeedbackDraft?>(null)
    override val threads: StateFlow<List<FeedbackThread>> = shownThreads.asStateFlow()
    override val draft: StateFlow<FeedbackDraft?> = shownDraft.asStateFlow()
    override val alongside: List<Pair<String, String>> get() = about()

    suspend fun open() {
        change { it }
    }

    private suspend fun change(how: (Kept) -> Kept): Kept = withContext(Dispatchers.IO) {
        turn.withLock {
            if (!read) {
                kept = runCatching { json.decodeFromString(Kept.serializer(), file.readText()) }.getOrDefault(Kept())
                read = true
            }
            val next = how(kept)
            if (next != kept) {
                folder.mkdirs()
                val half = File(folder, "feedback.half")
                half.writeText(json.encodeToString(Kept.serializer(), next))
                half.renameTo(file)
                kept = next
                val used = next.threads.mapNotNullTo(HashSet()) { it.picture } + listOfNotNull(next.draft?.picture)
                folder.listFiles { f -> f.name.endsWith(PICTURE) }.orEmpty().filter { it.name !in used }.forEach(File::delete)
            }
            shownThreads.value = next.threads.sortedByDescending { t -> t.replies.lastOrNull()?.at ?: t.at }.map { it.shown() }
            shownDraft.value = next.draft?.let { FeedbackDraft(it.text, it.kind.kind(), it.picture?.let(::path), it.about) }
            next
        }
    }

    private fun path(name: String) = File(folder, name).path

    private fun KeptThread.shown() = FeedbackThread(
        id, kind.kind(), text, at, status.status() ?: FeedbackStatus.Sent, picture?.let(::path),
        replies.map { FeedbackReply(it.id, it.text, it.at, it.mine) }, unread, about,
    )

    override suspend fun begin(picture: ByteArray?, about: String?, kind: FeedbackKind?) {
        val before = change { it }.draft
        val name = if (picture != null && before?.picture == null) keepPicture(picture) else before?.picture
        change { k ->
            val old = k.draft ?: KeptDraft("", (kind ?: FeedbackKind.Problem).name)
            // What it was asked about last is what it is about, unless something was written already.
            val fresh = old.text.isBlank()
            k.copy(draft = old.copy(kind = if (fresh && kind != null) kind.name else old.kind, about = if (fresh) about else old.about, picture = name))
        }
    }

    override suspend fun write(change: (FeedbackDraft) -> FeedbackDraft) {
        change { k ->
            val old = k.draft ?: return@change k
            val next = change(FeedbackDraft(old.text, old.kind.kind(), old.picture, old.about))
            k.copy(draft = old.copy(text = next.text.take(MOST_TEXT), kind = next.kind.name, about = next.about))
        }
    }

    override suspend fun picture(picture: ByteArray?) {
        val name = picture?.let { keepPicture(it) }
        change { k -> k.copy(draft = k.draft?.copy(picture = name)) }
    }

    private suspend fun keepPicture(bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        if (bytes.size > MOST_PICTURE) return@withContext null
        folder.mkdirs()
        val name = random(8) + PICTURE
        File(folder, name).writeBytes(bytes)
        name
    }

    override suspend fun throwAway() {
        change { it.copy(draft = null) }
    }

    override suspend fun send(): Boolean {
        var made: KeptThread? = null
        change { k ->
            // Thanks need no words.
            val draft = k.draft?.takeIf { it.text.isNotBlank() || it.picture != null || it.kind == FeedbackKind.Thanks.name } ?: return@change k
            val thread = KeptThread(random(16), random(32), draft.kind, draft.text.trim(), now(), draft.about, picture = draft.picture)
            made = thread
            k.copy(threads = k.threads + thread, draft = null)
        }
        return line.withLock { made?.let { deliver(it) } ?: true }
    }

    /** One that fails stays waiting. Sent twice, it is still one thread: the server knows it by its id. */
    private suspend fun deliver(thread: KeptThread): Boolean {
        val bytes = thread.picture?.let { withContext(Dispatchers.IO) { runCatching { File(folder, it).readBytes() }.getOrNull() } }
        val picture = bytes?.let { b ->
            val reply = ask("picture", b.toRequestBody("image/jpeg".toMediaType()), mapOf("X-Sheaf-Thread" to thread.id, "X-Sheaf-Key" to thread.key)) ?: return false
            when {
                reply.ok -> answer(PictureAnswer.serializer(), reply)?.picture
                // The words matter more than a picture it won't take.
                reply.code in 400..499 && reply.code != 429 -> null
                else -> return false
            }
        }
        val body = SendRequest(thread.id, thread.key, thread.kind, thread.text, thread.about, picture, about().toMap())
        val reply = ask("send", json.encodeToString(SendRequest.serializer(), body).toRequestBody(JSON)) ?: return false
        if (!reply.ok) return false
        change { k -> k.copy(threads = k.threads.map { if (it.id == thread.id && it.status == FeedbackStatus.Waiting.name) it.copy(status = FeedbackStatus.Sent.name) else it }) }
        return true
    }

    override suspend fun answer(id: String, text: String): Boolean = line.withLock {
        val thread = change { it }.threads.firstOrNull { it.id == id } ?: return@withLock false
        val said = KeptReply(random(16), text.trim().take(MOST_TEXT), now(), mine = true)
        if (said.text.isEmpty()) return@withLock false
        if (thread.status == FeedbackStatus.Waiting.name && !deliver(thread)) return@withLock false
        val reply = ask("add", json.encodeToString(AddRequest.serializer(), AddRequest(id, thread.key, said.id, said.text)).toRequestBody(JSON))
        if (reply?.ok != true) return@withLock false
        change { k -> k.copy(threads = k.threads.map { if (it.id == id) it.copy(replies = it.replies + said) else it }) }
        true
    }

    override suspend fun look() = line.withLock {
        val now = change { it }.threads
        now.filter { it.status == FeedbackStatus.Waiting.name }.forEach { if (!deliver(it)) return@withLock }
        val open = change { it }.threads.filter { it.status != FeedbackStatus.Waiting.name }.takeLast(MOST_ASKED)
        if (open.isEmpty()) return@withLock
        val reply = ask("look", json.encodeToString(LookRequest.serializer(), LookRequest(open.map { Known(it.id, it.key) })).toRequestBody(JSON)) ?: return@withLock
        val told = if (reply.ok) answer(LookAnswer.serializer(), reply)?.threads.orEmpty().associateBy { it.id } else return@withLock
        change { k ->
            k.copy(
                threads = k.threads.map { thread ->
                    val news = told[thread.id] ?: return@map thread
                    val here = thread.replies.mapTo(HashSet()) { it.id }
                    val new = news.replies.filter { it.id !in here }.map { KeptReply(it.id, it.text.take(MOST_TEXT), it.at, it.mine) }
                    thread.copy(
                        status = news.status.status()?.name ?: thread.status,
                        replies = (thread.replies + new).sortedBy { it.at },
                        unread = thread.unread || new.any { !it.mine },
                    )
                },
            )
        }
        Unit
    }

    /** Whether there is anything to ask the server about, so that a copy that never wrote never calls. */
    val waiting: Boolean get() = threads.value.isNotEmpty()

    override suspend fun seen(id: String) {
        change { k -> k.copy(threads = k.threads.map { if (it.id == id) it.copy(unread = false) else it }) }
    }

    override suspend fun delete(id: String): Boolean = line.withLock {
        val thread = change { it }.threads.firstOrNull { it.id == id } ?: return@withLock true
        // One that is waiting may have arrived without the answer coming back.
        val reply = ask("delete", json.encodeToString(Known.serializer(), Known(id, thread.key)).toRequestBody(JSON))
        if (reply?.ok != true && reply?.code != 404) return@withLock false
        change { k -> k.copy(threads = k.threads.filter { it.id != id }) }
        true
    }

    private suspend fun ask(what: String, body: okhttp3.RequestBody, headers: Map<String, String> = emptyMap()): Reply? {
        val url = server?.newBuilder()?.addPathSegments("v1/$what")?.build() ?: return null
        val request = Request.Builder().url(url).post(body).apply { headers.forEach { (name, value) -> header(name, value) } }.build()
        return try {
            http.send(request, limit = 1024 * 1024)
        } catch (_: SyncException) {
            null
        }
    }

    private fun <T> answer(form: kotlinx.serialization.KSerializer<T>, reply: Reply): T? = runCatching { json.decodeFromString(form, reply.text) }.getOrNull()

    private companion object {
        const val PICTURE = ".jpg"
        const val MOST_TEXT = 5_000
        const val MOST_PICTURE = 1_500_000
        const val MOST_ASKED = 50
        val JSON = "application/json".toMediaType()
        val chance = SecureRandom()

        fun random(bytes: Int): String = ByteArray(bytes).also(chance::nextBytes).joinToString("") { "%02x".format(it) }
        fun String.kind() = FeedbackKind.entries.firstOrNull { it.name == this } ?: FeedbackKind.Problem
        fun String.status() = FeedbackStatus.entries.firstOrNull { it.name == this }
    }
}
