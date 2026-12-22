// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** What this build is to Google. A desktop client's "secret" ships in every copy and keeps nothing secret; PKCE does. */
internal data class DriveClient(val id: String, val secret: String = "")

/** Google's addresses, so tests can put a server of their own there. */
internal data class DriveHosts(
    val authorize: HttpUrl = "https://accounts.google.com/o/oauth2/v2/auth".toHttpUrl(),
    val token: HttpUrl = "https://oauth2.googleapis.com/token".toHttpUrl(),
    val api: HttpUrl = "https://www.googleapis.com/".toHttpUrl(),
)

/** Opens the browser and waits for it to come back to an address of this app. How is the platform's affair. */
interface SignInBrowser {
    /**
     * Shows the page [page] makes for the address it is to come back to, and returns the address it came back with.
     * Null when the person gave up.
     */
    suspend fun open(page: (redirect: String) -> String): Returned?

    /** [redirect] is the address asked for, [address] the one that came, with Google's answer in its query. */
    class Returned(val redirect: String, val address: String)
}

/** Signing in to Google Drive in the browser (OAuth 2 with PKCE), and the short-lived tokens that follow from it. */
internal class DriveAuth(
    private val http: OkHttpClient,
    private val client: DriveClient,
    private val hosts: DriveHosts = DriveHosts(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val asking = Mutex()
    private var access: String? = null

    /** Whose [access] is: a sync still ending for one account must not leave its token to the next. */
    private var owner: String? = null
    private var expires = 0L

    /** The refresh token to keep, or null when the person closed the page or said no. */
    suspend fun signIn(browser: SignInBrowser): String? {
        val verifier = randomText()
        val state = randomText()
        val returned = browser.open { redirect ->
            hosts.authorize.newBuilder()
                .addQueryParameter("client_id", client.id)
                .addQueryParameter("redirect_uri", redirect)
                .addQueryParameter("response_type", "code")
                .addQueryParameter("scope", SCOPE)
                .addQueryParameter("code_challenge", base64(MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray())))
                .addQueryParameter("code_challenge_method", "S256")
                .addQueryParameter("state", state)
                .addQueryParameter("access_type", "offline")
                // A second device or a second try must get a refresh token of its own as well.
                .addQueryParameter("prompt", "consent")
                .build().toString()
        } ?: return null
        // Any app or page can call this address: only the answer to this very question counts.
        val answer = queryOf(returned.address)
        if (!MessageDigest.isEqual(answer["state"].orEmpty().encodeToByteArray(), state.encodeToByteArray())) throw SyncException(SyncProblem.SignInNeeded)
        if (answer["error"] == "access_denied") return null
        val code = answer["code"] ?: throw SyncException(SyncProblem.SignInNeeded)
        val token = ask("grant_type" to "authorization_code", "code" to code, "code_verifier" to verifier, "redirect_uri" to returned.redirect)
        // The person can untick the box that lets Sheaf keep its files there.
        if (SCOPE !in token.scope.split(' ')) throw SyncException(SyncProblem.NoPermission)
        val refresh = token.refresh ?: throw SyncException(SyncProblem.SignInNeeded)
        asking.withLock { keep(token, refresh) }
        return refresh
    }

    /** A token for one request. [stale] is one Drive just refused. */
    suspend fun token(refresh: String, stale: String? = null): String = asking.withLock {
        access?.takeIf { owner == refresh && it != stale && now() < expires }
            ?: ask("grant_type" to "refresh_token", "refresh_token" to refresh).also { keep(it, refresh) }.access
    }

    private fun keep(token: Token, refresh: String) {
        access = token.access
        owner = refresh
        expires = now() + (token.seconds - 60).coerceAtLeast(0) * 1000
    }

    private suspend fun ask(vararg fields: Pair<String, String>): Token {
        val form = FormBody.Builder().add("client_id", client.id).apply {
            if (client.secret.isNotEmpty()) add("client_secret", client.secret)
            fields.forEach { (name, value) -> add(name, value) }
        }.build()
        val reply = http.send(Request.Builder().url(hosts.token).post(form).build())
        // 400 "invalid_grant": taken back in the Google account, unused for six months, or a password change.
        if (reply.code in 400..401) throw SyncException(SyncProblem.SignInNeeded)
        if (!reply.ok) throw SyncException(SyncProblem.ServerTrouble)
        return try {
            json.decodeFromString(Token.serializer(), reply.text)
        } catch (e: SerializationException) {
            // Without the cause: its words quote the answer, tokens and all.
            throw SyncException(SyncProblem.ServerTrouble)
        }
    }

    @Serializable
    private class Token(
        @SerialName("access_token") val access: String,
        @SerialName("refresh_token") val refresh: String? = null,
        @SerialName("expires_in") val seconds: Long = 0,
        val scope: String = "",
    )

    companion object {
        /** Only a hidden folder of Sheaf's own: it can't see anything else in the Drive. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private val json = Json { ignoreUnknownKeys = true }

        private fun randomText(): String = base64(ByteArray(32).also(SecureRandom()::nextBytes))

        private fun base64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        private fun queryOf(address: String): Map<String, String> {
            val query = runCatching { URI(address).rawQuery }.getOrNull() ?: return emptyMap()
            val url = "http://localhost/?$query".toHttpUrlOrNull() ?: return emptyMap()
            return url.queryParameterNames.associateWith { url.queryParameter(it).orEmpty() }
        }
    }
}
