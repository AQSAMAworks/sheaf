// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import kotlin.concurrent.thread
import kotlin.coroutines.resume

/**
 * Sync on a computer. [directory] lies beside the notes' database. [pickFolder] asks for a folder, and
 * [signedInMessage] is what the browser shows once it has brought the sign-in back.
 */
class DesktopSyncPlatform(
    override val directory: File,
    private val pickFolder: suspend () -> String?,
    signedInMessage: () -> String,
) : SyncPlatform() {
    override val secrets: SecretStore = FileSecrets(directory.resolve("secrets.json"))
    override val driveClient = DriveClients.DESKTOP_ID.takeIf { it.isNotEmpty() }?.let { DriveClient(it, DriveClients.DESKTOP_SECRET) }
    override val browser: SignInBrowser = LoopbackBrowser(signedInMessage, ::browse)

    override suspend fun pickFolder(): String? = pickFolder.invoke()

    override fun openFolder(folder: String): RemoteStorage = FolderStorage(File(folder))

    override fun folderName(folder: String): String = folder
}

/**
 * Passwords and tokens in a file only this user can read: Linux, macOS and Windows have no one keychain a JVM can
 * reach. Whoever can read this user's files can read it, as they can the notes beside it.
 */
internal class FileSecrets(private val file: File) : SecretStore {
    private val format = MapSerializer(String.serializer(), String.serializer())

    @Synchronized
    override fun get(name: String): String? = read()[name]

    @Synchronized
    override fun set(name: String, value: String?) {
        val before = read()
        val next = if (value == null) before - name else before + (name to value)
        if (next == before) return
        if (next.isEmpty()) {
            Files.deleteIfExists(file.toPath())
            return
        }
        file.parentFile.mkdirs()
        val temp = File(file.path + ".tmp").toPath()
        Files.deleteIfExists(temp)
        // Closed to others from the start, not after the password is in it.
        if ("posix" in temp.fileSystem.supportedFileAttributeViews()) {
            Files.createFile(temp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
        } else {
            Files.createFile(temp)
        }
        Files.write(temp, Json.encodeToString(format, next).encodeToByteArray())
        Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun read(): Map<String, String> =
        runCatching { Json.decodeFromString(format, file.readText()) }.getOrDefault(emptyMap())
}

/** Signs in through the browser, which comes back to a port of this computer that only it can reach (RFC 8252). */
internal class LoopbackBrowser(private val done: () -> String, private val show: (String) -> Unit) : SignInBrowser {
    override suspend fun open(page: (redirect: String) -> String): SignInBrowser.Returned? = withContext(Dispatchers.IO) {
        ServerSocket(0, 5, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))).use { server ->
            val redirect = "http://127.0.0.1:${server.localPort}"
            show(page(redirect))
            val path = suspendCancellableCoroutine { waiting ->
                waiting.invokeOnCancellation { runCatching { server.close() } }
                thread(isDaemon = true, name = "sheaf-sign-in") {
                    val answer = runCatching { waitForAnswer(server) }.getOrNull()
                    if (waiting.isActive) waiting.resume(answer)
                }
            }
            ensureActive()
            path?.let { SignInBrowser.Returned(redirect, redirect + it) }
        }
    }

    /** The path of the first request that carries an answer. Browsers also ask for icons, and open spare connections. */
    private fun waitForAnswer(server: ServerSocket): String? {
        while (true) {
            server.accept().use { socket ->
                val path = try {
                    socket.soTimeout = 5_000
                    requestPath(socket)
                } catch (e: SocketTimeoutException) {
                    null
                } catch (e: IOException) {
                    null
                } ?: return@use
                val answers = path.startsWith("/?") && ("code=" in path || "error=" in path)
                runCatching { reply(socket, answers) }
                if (answers) return path
            }
        }
    }

    private fun requestPath(socket: Socket): String? {
        val line = StringBuilder()
        val input = socket.getInputStream().buffered()
        while (line.length < 8 * 1024) {
            val c = input.read()
            if (c < 0) return null
            if (c == '\n'.code) {
                val parts = line.trim().split(' ')
                return parts.getOrNull(1)?.takeIf { parts[0] == "GET" }
            }
            line.append(c.toChar())
        }
        return null
    }

    private fun reply(socket: Socket, answers: Boolean) {
        val text = if (answers) done().replace("&", "&amp;").replace("<", "&lt;") else ""
        val body = "<!doctype html><html dir=\"auto\"><meta charset=\"utf-8\"><title>Sheaf</title><body style=\"font:18px sans-serif;margin:20vh auto;max-width:28em;text-align:center\"><p dir=\"auto\">$text</p></body></html>".encodeToByteArray()
        socket.getOutputStream().run {
            write("HTTP/1.1 ${if (answers) "200 OK" else "404 Not Found"}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n".encodeToByteArray())
            write(body)
            flush()
        }
    }
}

/** Opens [address] in the browser, however this desktop does that. */
private fun browse(address: String) {
    val opened = runCatching {
        Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE) && run { Desktop.getDesktop().browse(URI(address)); true }
    }.getOrDefault(false)
    if (!opened) ProcessBuilder("xdg-open", address).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
}
