// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Collections

/** A server on this machine that keeps what it was told. */
internal class LocalServer(private val answer: (path: String, body: ByteArray, headers: Map<String, String>) -> Answer) : AutoCloseable {
    class Answer(val code: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap()) {
        constructor(code: Int, body: String) : this(code, body.encodeToByteArray())
    }

    class Asked(val path: String, val body: ByteArray) {
        val text: String get() = body.decodeToString()
    }

    val asked: MutableList<Asked> = Collections.synchronizedList(ArrayList())

    /** Whether it can be reached. */
    @Volatile var up = true

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            exchange.use {
                val body = it.requestBody.readBytes()
                val path = it.requestURI.toString()
                if (!up) {
                    it.sendResponseHeaders(503, -1)
                    return@use
                }
                asked += Asked(path, body)
                val said = answer(path, body, it.requestHeaders.entries.associate { (k, v) -> k.lowercase() to v.first() })
                said.headers.forEach { (k, v) -> it.responseHeaders.add(k, v) }
                it.sendResponseHeaders(said.code, if (said.body.isEmpty()) -1 else said.body.size.toLong())
                if (said.body.isNotEmpty()) it.responseBody.write(said.body)
            }
        }
        start()
    }
    val address = "http://127.0.0.1:${server.address.port}"

    override fun close() = server.stop(0)
}
