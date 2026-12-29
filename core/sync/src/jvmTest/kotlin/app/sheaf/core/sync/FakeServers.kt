// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.Collections
import java.util.TreeMap
import java.util.concurrent.Executors

/** A server on this machine that keeps what it was asked. */
internal abstract class LocalServer(host: String = "127.0.0.1") : AutoCloseable {
    class Seen(val method: String, val path: String, val authorization: String?)

    init {
        // Without it Java's own server holds each answer back for 40 ms.
        System.setProperty("sun.net.httpserver.nodelay", "true")
    }

    private val pool = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
    private val server = HttpServer.create(InetSocketAddress(host, 0), 0).apply {
        executor = pool
        createContext("/") { exchange -> exchange.use(::take) }
    }
    val seen: MutableList<Seen> = Collections.synchronizedList(ArrayList())
    val port get() = server.address.port
    val address = "http://$host:$port"

    /** Answers instead of the server when it returns true. */
    @Volatile var before: (HttpExchange) -> Boolean = { false }

    init {
        server.start()
    }

    private fun take(exchange: HttpExchange) {
        seen += Seen(exchange.requestMethod, exchange.requestURI.toString(), exchange.requestHeaders.getFirst("Authorization"))
        val body = exchange.requestBody.readBytes()
        if (!before(exchange)) answer(exchange, body)
    }

    abstract fun answer(exchange: HttpExchange, body: ByteArray)

    override fun close() {
        server.stop(0)
        pool.shutdownNow()
    }
}

internal fun HttpExchange.reply(code: Int, body: ByteArray = ByteArray(0), vararg headers: Pair<String, String>) {
    headers.forEach { (name, value) -> responseHeaders.add(name, value) }
    val empty = body.isEmpty() || requestMethod == "HEAD"
    sendResponseHeaders(code, if (empty) -1 else body.size.toLong())
    if (!empty) responseBody.write(body)
}

/** Enough of WebDAV for a folder of files under [root], for one user. */
internal class WebDavServer(private val root: String = "/dav/", private val user: String = "sara", private val password: String = "pass word é", private val canMove: Boolean = true) : LocalServer() {
    /** Folders end with a slash and hold null. Paths are decoded. */
    val files: MutableMap<String, Pair<ByteArray?, String>> = Collections.synchronizedMap(TreeMap<String, Pair<ByteArray?, String>>().also { it[root] = null to "" })
    private var version = 0

    /** The biggest upload it takes. */
    @Volatile var takes = Int.MAX_VALUE
    private val expected = "Basic " + Base64.getEncoder().encodeToString("$user:$password".encodeToByteArray())

    @Synchronized
    override fun answer(exchange: HttpExchange, body: ByteArray) {
        val path = exchange.requestURI.path
        if (!path.startsWith(root)) return exchange.reply(if (exchange.requestMethod == "GET") 200 else 405, "<html>".encodeToByteArray())
        if (exchange.requestHeaders.getFirst("Authorization") != expected) return exchange.reply(401, headers = arrayOf("WWW-Authenticate" to "Basic realm=\"x\""))
        val parent = path.removeSuffix("/").substringBeforeLast('/') + "/"
        when (exchange.requestMethod) {
            "PROPFIND" -> {
                val self = files[path] ?: return exchange.reply(404)
                val shown = listOf(path to self) + if (exchange.requestHeaders.getFirst("Depth") == "1") {
                    files.filter { (name, _) -> name != path && name.startsWith(path) && '/' !in name.removePrefix(path).removeSuffix("/") }.toList()
                } else {
                    emptyList()
                }
                exchange.reply(207, multistatus(shown).encodeToByteArray(), "Content-Type" to "application/xml")
            }
            "MKCOL" -> when {
                "$path/".replace("//", "/") in files -> exchange.reply(405)
                parent !in files -> exchange.reply(409)
                else -> exchange.reply(201).also { files["$path/".replace("//", "/")] = null to "" }
            }
            "PUT" -> if (body.size > takes) exchange.reply(413) else if (parent !in files) exchange.reply(409) else exchange.reply(201).also { files[path] = body to "\"${++version}\"" }
            "GET" -> files[path]?.first?.let { exchange.reply(200, it) } ?: exchange.reply(404)
            "DELETE" -> if (files.remove(path) != null) exchange.reply(204) else exchange.reply(404)
            "MOVE" -> {
                if (!canMove) return exchange.reply(501)
                val to = java.net.URI(exchange.requestHeaders.getFirst("Destination")).path
                val moved = files.remove(path) ?: return exchange.reply(404)
                files[to] = moved
                exchange.reply(204)
            }
            else -> exchange.reply(405)
        }
    }

    private fun multistatus(entries: List<Pair<String, Pair<ByteArray?, String>>>) = buildString {
        append("<?xml version=\"1.0\"?>\n<D:multistatus xmlns:D=\"DAV:\">")
        for ((path, file) in entries) {
            append("<D:response><D:href>${path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }}</D:href><D:propstat><D:prop>")
            val bytes = file.first
            if (bytes == null) append("<D:resourcetype><D:collection/></D:resourcetype>") else append("<D:resourcetype/><D:getcontentlength>${bytes.size}</D:getcontentlength><D:getetag>${file.second.replace("\"", "&quot;")}</D:getetag>")
            append("</D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>")
        }
        append("</D:multistatus>")
    }

    fun transfers() = seen.filter { it.method in setOf("GET", "PUT", "MOVE", "DELETE") }
}

/** Enough of Google's sign-in and Drive for one account. */
internal class DriveServer : LocalServer() {
    class Stored(val name: String, var bytes: ByteArray, var at: Int)

    val files: MutableMap<String, Stored> = Collections.synchronizedMap(LinkedHashMap())
    private val sessions = HashMap<String, Pair<String?, String?>>()
    private var clock = 0
    var refresh = "refresh-1"
    var access = "access-1"

    /** The challenge the last sign-in page was opened with. */
    var challenge = ""
    var pageSize = 2
    val hosts = DriveHosts(url("/auth"), url("/token"), url("/"))

    private fun url(path: String) = okhttp3.HttpUrl.Builder().scheme("http").host("127.0.0.1").port(port).encodedPath(path).build()

    fun fields(text: String) = text.split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    @Synchronized
    override fun answer(exchange: HttpExchange, body: ByteArray) {
        val path = exchange.requestURI.path
        val query = fields(exchange.requestURI.rawQuery.orEmpty())
        if (path == "/token") return token(exchange, fields(body.decodeToString()))
        if (path.startsWith("/session/")) {
            val (id, name) = sessions.getValue(path.removePrefix("/session/"))
            val key = id ?: "f${files.size + 1}-${++clock}"
            if (id != null) files.getValue(id).run { bytes = body; at = ++clock } else files[key] = Stored(name!!, body, ++clock)
            return exchange.reply(200, "{\"id\":\"$key\",\"md5Checksum\":\"${md5(body)}\"}".encodeToByteArray())
        }
        if (exchange.requestHeaders.getFirst("Authorization") != "Bearer $access") return exchange.reply(401)
        val id = path.substringAfter("/drive/v3/files", "").removePrefix("/")
        when {
            path == "/drive/v3/about" -> exchange.reply(200, """{"user":{"emailAddress":"sara@example.com"}}""".encodeToByteArray())
            path.startsWith("/upload/") -> {
                if (id.isNotEmpty() && id !in files) return exchange.reply(404)
                if (query["uploadType"] == "multipart") return whole(exchange, id, body)
                val key = "s${sessions.size}"
                sessions[key] = id.ifEmpty { null } to Regex("\"name\":\"([^\"]*)\"").find(body.decodeToString())?.groupValues?.get(1)
                exchange.reply(200, headers = arrayOf("Location" to "$address/session/$key"))
            }
            exchange.requestMethod == "DELETE" -> exchange.reply(if (files.remove(id) != null) 204 else 404)
            id.isNotEmpty() -> files[id]?.let { exchange.reply(200, it.bytes) } ?: exchange.reply(404)
            else -> {
                check(query["spaces"] == "appDataFolder")
                val from = query["pageToken"]?.toInt() ?: 0
                val all = files.entries.toList()
                val page = all.drop(from).take(pageSize).joinToString(",") { (key, file) ->
                    """{"id":"$key","name":"${file.name}","md5Checksum":"${md5(file.bytes)}","size":"${file.bytes.size}","modifiedTime":"2026-01-01T00:00:${file.at.toString().padStart(6, '0')}Z"}"""
                }
                val next = if (from + pageSize < all.size) "\"nextPageToken\":\"${from + pageSize}\"," else ""
                exchange.reply(200, "{$next\"files\":[$page]}".encodeToByteArray())
            }
        }
    }

    /** What a file is and the file itself, in one request. */
    private fun whole(exchange: HttpExchange, id: String, body: ByteArray) {
        val type = exchange.requestHeaders.getFirst("Content-Type")
        check(type.startsWith("multipart/related"))
        // One letter for each byte, so what is found in the text is found in the bytes.
        val (about, file) = body.toString(Charsets.ISO_8859_1).split("--" + type.substringAfter("boundary=").trim('"')).drop(1).dropLast(1).map { it.substringAfter("\r\n\r\n").removeSuffix("\r\n") }
        val bytes = file.toByteArray(Charsets.ISO_8859_1)
        val key = id.ifEmpty { "f${files.size + 1}-${++clock}" }
        if (id.isNotEmpty()) files.getValue(id).let { it.bytes = bytes; it.at = ++clock } else files[key] = Stored(Regex("\"name\":\"([^\"]*)\"").find(about)!!.groupValues[1], bytes, ++clock)
        exchange.reply(200, "{\"id\":\"$key\",\"md5Checksum\":\"${md5(bytes)}\"}".encodeToByteArray())
    }

    private fun md5(bytes: ByteArray) = java.security.MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun token(exchange: HttpExchange, form: Map<String, String>) {
        val good = when (form["grant_type"]) {
            "refresh_token" -> form["refresh_token"] == refresh
            else -> {
                val hash = java.security.MessageDigest.getInstance("SHA-256").digest(form["code_verifier"].orEmpty().encodeToByteArray())
                form["code"] == "code-1" && Base64.getUrlEncoder().withoutPadding().encodeToString(hash) == challenge
            }
        }
        if (!good || refresh.isEmpty()) return exchange.reply(400, "{\"error\":\"invalid_grant\"}".encodeToByteArray())
        val more = if (form["grant_type"] == "refresh_token") "" else "\"refresh_token\":\"$refresh\","
        exchange.reply(200, """{"access_token":"$access",$more"expires_in":3600,"scope":"${DriveAuth.SCOPE}"}""".encodeToByteArray())
    }
}
