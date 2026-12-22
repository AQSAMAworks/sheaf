// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

/** A folder on a WebDAV server. [base] is the folder the person chose, with a slash at its end. */
internal class WebDavStorage(
    private val http: OkHttpClient,
    private val base: HttpUrl,
    private val user: String,
    private val password: String,
) : RemoteStorage {
    private val signIn = Credentials.basic(user, password, Charsets.UTF_8)

    /** Where the last request ended up, after the server's own redirects. */
    @Volatile private var landed = base
    private val home = base.newBuilder().addPathSegment(REMOTE_FOLDER).addPathSegment(REMOTE_VERSION).build().asFolder()

    /**
     * Whether an upload goes to a file beside the real one first and is then moved over it. Nextcloud and ownCloud do
     * that themselves; for a server that can't move, a reader may see half a file, which it notices and reads again.
     */
    @Volatile private var moves = "remote.php" !in base.pathSegments

    override suspend fun list(): List<RemoteFile> {
        val notes = children("notes/")
        val files = children("files/")
        val top = children("")
        // Nothing there yet is fine, as long as the folder around it is there.
        if (top == null && folder(base) == null) throw SyncException(SyncProblem.FolderMissing)
        return notes.orEmpty() + files.orEmpty() + top.orEmpty()
    }

    /** The files in [folder] ("notes/", or "" for the top), or null when it isn't there. */
    private suspend fun children(folder: String): List<RemoteFile>? =
        propfind(home.child(folder), depth = 1)?.filterNot { it.folder }?.mapNotNull { entry ->
            // Only the name counts: servers behind a proxy give addresses of their own.
            val name = home.resolve(entry.href)?.pathSegments?.lastOrNull { it.isNotEmpty() } ?: return@mapNotNull null
            RemoteFile(folder + name, entry.tag, entry.length)
        }

    override suspend fun get(file: RemoteFile, limit: Int): ByteArray? {
        val reply = send(home.child(file.path), limit) { get() }
        return when {
            reply.code == 404 || reply.code == 410 -> null
            else -> reply.orThrow().body
        }
    }

    override suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String): String {
        val body = bytes.toRequestBody(Binary)
        if (moves) {
            upload(part, body)
            val moved = send(home.child(part)) {
                header("Destination", home.child(path).toString()).header("Overwrite", "T").method("MOVE", null)
            }
            if (moved.ok) return tagOf(path)
            if (moved.code == 401 || moved.code == 507) moved.orThrow()
            moves = false
            send(home.child(part)) { delete() }
        }
        return upload(path, body).header("ETag").orEmpty().ifEmpty { tagOf(path) }
    }

    /** The tag of the file at [path], just written. */
    private suspend fun tagOf(path: String): String = propfind(home.child(path), depth = 0)?.firstOrNull { !it.folder }?.tag.orEmpty()

    private suspend fun upload(path: String, body: RequestBody): Reply {
        var reply = send(home.child(path)) { put(body) }
        // The folder isn't there yet: 409 says so by the standard, 404 and 403 in practice.
        if (reply.code == 409 || reply.code == 404 || (reply.code == 403 && propfind(home, 0) == null)) {
            makeFolders()
            reply = send(home.child(path)) { put(body) }
        }
        if (reply.code == 413) throw TooLargeThere()
        return reply.orThrow()
    }

    override suspend fun delete(file: RemoteFile) {
        val reply = send(home.child(file.path)) { delete() }
        if (reply.code != 404 && reply.code != 410) reply.orThrow()
    }

    private suspend fun makeFolders() {
        val top = base.newBuilder().addPathSegment(REMOTE_FOLDER).build().asFolder()
        for (folder in listOf(top, home, home.child("notes/"), home.child("files/"))) {
            val reply = send(folder) { method("MKCOL", null) }
            // 405 is the standard's word for "already there"; some servers say 409 or redirect instead.
            if (!reply.ok && reply.code != 405 && propfind(folder, 0) == null) {
                reply.orThrow()
                throw SyncException(SyncProblem.NoPermission)
            }
        }
    }

    /**
     * Makes sure this really is a folder this sign-in can write to, by writing a small file and removing it. Returns
     * the address to use from now on: the folder around "Sheaf" when the person named that one itself.
     */
    suspend fun check(device: String): HttpUrl {
        folder(base) ?: throw SyncException(SyncProblem.NotWebDav)
        // Straight to where the server sends, so the password doesn't go to a plain http address first every time.
        val settled = landed.asFolder()
        if (settled != base) return WebDavStorage(http, settled, user, password).check(device)
        if (base.pathSegments.dropLast(1).lastOrNull() == REMOTE_FOLDER && propfind(base.child("$REMOTE_VERSION/"), 0) != null) {
            return checkNotNull(base.resolve("../")).asFolder()
        }
        val probe = "check_$device.part"
        upload(probe, "Sheaf".encodeToByteArray().toRequestBody(Binary))
        delete(RemoteFile(probe, "", null))
        return base
    }

    /** The folder at [url], or null when nothing is there or it isn't a WebDAV folder. */
    private suspend fun folder(url: HttpUrl): DavEntry? = propfind(url, 0)?.firstOrNull { it.folder }

    /** What the server says of [url] and, at [depth] 1, of what is in it. Null when it isn't there. */
    private suspend fun propfind(url: HttpUrl, depth: Int): List<DavEntry>? {
        val reply = send(url, MAX_LISTING) { header("Depth", depth.toString()).method("PROPFIND", Wanted.toRequestBody(Xml)) }
        return when (reply.code) {
            404, 410 -> null
            207 -> parseMultistatus(reply.text)
            // A web page, or a server without WebDAV: 200 for anything, 405 or 501 for a method it doesn't have.
            in 200..299, 400, 405, 415, 501 -> throw SyncException(SyncProblem.NotWebDav)
            else -> {
                reply.orThrow()
                null
            }
        }
    }

    /**
     * Sends one request with the sign-in. A redirect is followed only within the same server, never from https to
     * http: anywhere else the password would go to someone the person didn't name.
     */
    private suspend fun send(url: HttpUrl, limit: Int = 1024 * 1024, build: Request.Builder.() -> Request.Builder): Reply {
        var at = url
        repeat(MAX_REDIRECTS) {
            val request = Request.Builder().url(at).header("User-Agent", "Sheaf").header("Authorization", signIn).run(build).build()
            val reply = http.send(request, limit)
            if (reply.code !in Redirects) return reply.also { landed = at }
            val next = reply.header("Location")?.let(at::resolve) ?: throw SyncException(SyncProblem.ServerTrouble)
            val sameServer = next.host == at.host && (next.port == at.port || (!at.isHttps && next.isHttps)) && (next.isHttps || !at.isHttps)
            if (!sameServer) throw SyncException(SyncProblem.MovedElsewhere, host = next.host)
            at = next
        }
        throw SyncException(SyncProblem.ServerTrouble)
    }

    private companion object {
        const val MAX_LISTING = 32 * 1024 * 1024
        const val MAX_REDIRECTS = 4
        val Redirects = setOf(301, 302, 303, 307, 308)
        val Binary = "application/octet-stream".toMediaType()
        val Xml = "application/xml; charset=utf-8".toMediaType()
        const val Wanted = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getetag/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
    }
}

/** This folder's child at [path], which may hold a slash. */
private fun HttpUrl.child(path: String): HttpUrl = if (path.isEmpty()) this else newBuilder().addPathSegments(path).build()

/** This reply if it is a success, else what its status means. */
private fun Reply.orThrow(): Reply {
    if (ok) return this
    throw SyncException(
        when (code) {
            401 -> if (signInKinds.isNotEmpty() && "basic" !in signInKinds) SyncProblem.SignInUnsupported else SyncProblem.WrongPassword
            403 -> SyncProblem.NoPermission
            507 -> SyncProblem.StorageFull
            405, 501 -> SyncProblem.NotWebDav
            else -> SyncProblem.ServerTrouble
        },
    )
}

/** One `response` of a multistatus: a file or a folder. */
internal class DavEntry(val href: String, val folder: Boolean, val etag: String, val length: Long?, val modified: String) {
    /** Changes with the content: the server's own tag, or the length and time for one without. */
    val tag: String get() = etag.ifEmpty { if (modified.isEmpty()) "" else "${length ?: ""}-$modified" }
}

/**
 * Reads a PROPFIND's answer. A document that declares types or entities is refused before it is parsed: no WebDAV
 * server sends one, and it is the way an answer could make the parser read other files or grow without end.
 */
internal fun parseMultistatus(text: String): List<DavEntry> {
    if (text.contains("<!DOCTYPE", ignoreCase = true) || text.contains("<!ENTITY", ignoreCase = true)) throw SyncException(SyncProblem.NotWebDav)
    val handler = MultistatusHandler()
    try {
        SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().parse(InputSource(StringReader(text.removePrefix("\uFEFF"))), handler)
    } catch (e: SAXException) {
        throw SyncException(SyncProblem.NotWebDav)
    }
    if (!handler.multistatus) throw SyncException(SyncProblem.NotWebDav)
    return handler.entries
}

private class MultistatusHandler : DefaultHandler() {
    val entries = ArrayList<DavEntry>()
    var multistatus = false
    private val text = StringBuilder()
    private var href = ""
    private var folder = false
    private val values = HashMap<String, String>()

    override fun startElement(uri: String, name: String, qualified: String, attributes: Attributes) {
        text.clear()
        if (uri != DAV) return
        when (name) {
            "multistatus" -> multistatus = true
            "response" -> {
                href = ""
                folder = false
                values.clear()
            }
            "collection" -> folder = true
        }
    }

    override fun characters(chars: CharArray, start: Int, length: Int) {
        text.append(chars, start, length)
    }

    override fun endElement(uri: String, name: String, qualified: String) {
        if (uri != DAV) return
        val value = text.toString().trim()
        when (name) {
            // Properties can name addresses too; the response's own comes first.
            "href" -> if (href.isEmpty()) href = value
            // A server lists what it doesn't have as well, empty.
            "getetag", "getcontentlength", "getlastmodified" -> if (value.isNotEmpty()) values[name] = value
            "response" -> if (href.isNotEmpty()) {
                entries += DavEntry(href, folder, values["getetag"].orEmpty(), values["getcontentlength"]?.toLongOrNull(), values["getlastmodified"].orEmpty())
            }
        }
        text.clear()
    }

    override fun resolveEntity(publicId: String?, systemId: String?): InputSource = InputSource(StringReader(""))

    private companion object {
        const val DAV = "DAV:"
    }
}

/**
 * Finds the WebDAV folder [address] means and proves this sign-in can write there. The failure told is the one that
 * says most: a refused password over an address that merely wasn't a folder.
 */
internal suspend fun findWebDav(http: OkHttpClient, address: String, user: String, password: String, device: String): HttpUrl {
    var worst: SyncException? = null
    var silent: String? = null
    for (candidate in webDavCandidates(address, user)) {
        if (candidate.scheme == silent) continue
        try {
            return WebDavStorage(http, candidate, user, password).check(device)
        } catch (e: SyncException) {
            if (worst == null || e.problem.rank < worst.problem.rank) worst = e
            when (e.problem) {
                // Asking again with the same wrong password only gets the person locked out.
                SyncProblem.WrongPassword -> if ("remote.php" in candidate.pathSegments) break
                // Never on to plain http because the certificate looked wrong.
                SyncProblem.BadCertificate -> break
                // Nobody there at all: its other paths won't answer either.
                SyncProblem.Offline -> silent = candidate.scheme
                else -> Unit
            }
        }
    }
    throw worst ?: SyncException(SyncProblem.BadAddress)
}

private val SyncProblem.rank: Int get() = Telling.indexOf(this).let { if (it < 0) Telling.size else it }

/** The more telling problems, the most telling first; the rest rank below them all. */
private val Telling = listOf(
    SyncProblem.StorageFull,
    SyncProblem.NoPermission,
    SyncProblem.WrongPassword,
    SyncProblem.SignInUnsupported,
    SyncProblem.BadCertificate,
    SyncProblem.MovedElsewhere,
    SyncProblem.ServerTrouble,
    SyncProblem.NotWebDav,
    SyncProblem.NotSecure,
    SyncProblem.Offline,
)
