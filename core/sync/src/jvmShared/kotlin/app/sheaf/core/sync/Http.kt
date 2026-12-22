// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownServiceException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.coroutines.resumeWithException

/**
 * The one way out to the network. Redirects are never followed by themselves (whoever asks decides, so a password
 * can't travel), and plain http reaches only this device and private addresses.
 */
internal fun syncHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .followRedirects(false)
    .followSslRedirects(false)
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .writeTimeout(60, TimeUnit.SECONDS)
    .addNetworkInterceptor(PrivateCleartextOnly)
    .build()

/** Stops an unencrypted request once it is connected and before anything is sent, if it left the private network. */
private object PrivateCleartextOnly : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.isHttps) {
            val address = chain.connection()?.route()?.socketAddress?.address
            if (!isHomeHost(request.url.host) || address == null || !address.isPrivate()) throw UnknownServiceException("plain http outside the private network")
        }
        return chain.proceed(request)
    }
}

/**
 * Whether plain http to [host] is allowed: this device, an address in a private range, or a name only a home network
 * gives (`nas`, `nas.local`, `nas.lan`). The address behind a name is checked again when connected.
 */
internal fun isHomeHost(host: String): Boolean {
    val name = host.removePrefix("[").removeSuffix("]").removeSuffix(".").lowercase()
    if (name.isEmpty()) return false
    // Only text that already is an address, so nothing is looked up here.
    if (':' in name || (name.all { it.isDigit() || it == '.' } && name.count { it == '.' } == 3)) {
        return runCatching { InetAddress.getByName(name).isPrivate() }.getOrDefault(false)
    }
    return '.' !in name || HomeNames.any(name::endsWith)
}

private val HomeNames = listOf(".local", ".lan", ".localhost", ".home.arpa", ".internal")

private fun InetAddress.isPrivate(): Boolean = when (this) {
    is Inet4Address -> isLoopbackAddress || isSiteLocalAddress || isLinkLocalAddress
    // fc00::/7 has no name of its own in Java.
    is Inet6Address -> isLoopbackAddress || isLinkLocalAddress || (address[0].toInt() and 0xFE) == 0xFC
    else -> false
}

/** What the server said, read whole. Header names are matched without case. */
internal class Reply(val code: Int, val body: ByteArray, private val response: Response) {
    fun header(name: String): String? = response.header(name)

    val text: String get() = body.decodeToString()
    val ok: Boolean get() = code in 200..299
    val signInKinds: List<String> get() = response.headers("WWW-Authenticate").map { it.trimStart().substringBefore(' ').lowercase() }
}

/**
 * Sends [request] and reads the answer, at most [limit] bytes of it ([TooLarge] beyond). Cancelling the coroutine
 * ends the call. A connection that fails is a [SyncException], without the address in its words.
 */
internal suspend fun OkHttpClient.send(request: Request, limit: Int = 4 * 1024 * 1024): Reply = suspendCancellableCoroutine { waiting ->
    val call = newCall(request)
    waiting.invokeOnCancellation { call.cancel() }
    call.enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (waiting.isActive) waiting.resumeWithException(SyncException(problemOf(e), cause = e.withoutMessage()))
            }

            override fun onResponse(call: Call, response: Response) {
                val reply = runCatching {
                    response.use { Reply(it.code, it.body.byteStream().readUpTo(limit), it) }
                }
                if (!waiting.isActive) return
                reply.fold(
                    onSuccess = { waiting.resumeWith(Result.success(it)) },
                    onFailure = { e -> waiting.resumeWithException(if (e is IOException) SyncException(problemOf(e), cause = e.withoutMessage()) else e) },
                )
            }
        },
    )
}

private fun problemOf(e: IOException): SyncProblem = when (e) {
    is UnknownServiceException -> SyncProblem.NotSecure
    is SSLPeerUnverifiedException -> SyncProblem.BadCertificate
    is SSLException -> if (generateSequence<Throwable>(e) { it.cause }.any { it is java.security.cert.CertificateException }) SyncProblem.BadCertificate else SyncProblem.Offline
    else -> SyncProblem.Offline
}

/** The failure's kind and place, without its words: those name the server. */
private fun IOException.withoutMessage(): Throwable = IOException(this::class.java.simpleName).also { it.stackTrace = stackTrace }
