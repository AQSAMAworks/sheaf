// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Sync on Android. Its own files are where neither a backup nor a move to a new phone looks for them.
 *
 * @param googleClient the id Google gave this app, which goes by its application id and key; empty where there is none.
 */
class AndroidSyncPlatform(private val context: Context, googleClient: String = "") : SyncPlatform() {
    override val directory = File(context.noBackupFilesDir, "sync")
    override val secrets: SecretStore = KeystoreSecrets(File(directory, "secrets"))
    override val driveClient = googleClient.takeIf { it.isNotEmpty() }?.let { DriveClient(it) }
    override val browser: SignInBrowser = RedirectBrowser(context)

    /** Shows the system's folder picker. The activity on screen sets it, since only an activity can. */
    @Volatile var folderPicker: (suspend () -> Uri?)? = null

    override val knowsMetered: Boolean get() = true

    override fun mayUseNetwork(unmeteredOnly: Boolean): Boolean {
        val network = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val now = network.getNetworkCapabilities(network.activeNetwork) ?: return false
        return now.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (!unmeteredOnly || now.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
    }

    override suspend fun pickFolder(): String? {
        val folder = folderPicker?.invoke() ?: return null
        // Kept over restarts, until the person chooses another place.
        try {
            context.contentResolver.takePersistableUriPermission(folder, READ_WRITE)
        } catch (e: SecurityException) {
            throw SyncException(SyncProblem.NoPermission)
        }
        return folder.toString()
    }

    override fun releaseFolder(folder: String) {
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), READ_WRITE) }
    }

    override fun openFolder(folder: String): RemoteStorage = TreeStorage(context.contentResolver, Uri.parse(folder))

    /** "primary:Documents/Notes" inside the address, as the path the person saw in the picker. */
    override fun folderName(folder: String): String =
        Uri.parse(folder).lastPathSegment?.substringAfter(':')?.ifEmpty { null } ?: Uri.parse(folder).lastPathSegment.orEmpty().substringBefore(':')

    private companion object {
        const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

/**
 * Passwords and tokens in a file encrypted with a key that never leaves the phone's Keystore. If the key is gone (the
 * file was copied elsewhere, or the system lost it), there are simply no secrets, and the person signs in again.
 */
internal class KeystoreSecrets(private val file: File) : SecretStore {
    private val format = MapSerializer(String.serializer(), String.serializer())

    @Synchronized
    override fun get(name: String): String? = read()[name]

    @Synchronized
    override fun set(name: String, value: String?) {
        val before = read()
        val next = if (value == null) before - name else before + (name to value)
        if (next == before) return
        if (next.isEmpty()) {
            file.delete()
            return
        }
        file.parentFile?.mkdirs()
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key() ?: makeKey()) }
        val sealed = cipher.doFinal(Json.encodeToString(format, next).encodeToByteArray())
        val temp = File(file.path + ".tmp")
        temp.writeBytes(byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + sealed)
        if (!temp.renameTo(file)) throw java.io.IOException("the secrets weren't kept")
    }

    private fun read(): Map<String, String> = runCatching {
        val bytes = file.readBytes()
        val start = 1 + bytes[0]
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 1, start - 1)) }
        Json.decodeFromString(format, cipher.doFinal(bytes, start, bytes.size - start).decodeToString())
    }.getOrDefault(emptyMap())

    private fun key(): SecretKey? = KeyStore.getInstance(STORE).apply { load(null) }.getKey(KEY, null) as? SecretKey

    private fun makeKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
        init(
            KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val KEY = "sheaf.sync"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}

/**
 * Signs in through the browser, which comes back to an address with the app's own id as its scheme. The activity that
 * takes that address hands it to [arrived].
 */
class RedirectBrowser internal constructor(private val context: Context) : SignInBrowser {
    override suspend fun open(page: (redirect: String) -> String): SignInBrowser.Returned? {
        val redirect = "${context.packageName}:/oauth2redirect"
        val answer = CompletableDeferred<String>()
        waiting?.cancel()
        waiting = answer
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page(redirect))).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            throw SyncException(SyncProblem.SignInUnsupported)
        }
        return try {
            SignInBrowser.Returned(redirect, answer.await())
        } finally {
            if (waiting === answer) waiting = null
        }
    }

    companion object {
        @Volatile private var waiting: CompletableDeferred<String>? = null

        /** The browser came back with [address]. Ignored when nobody is signing in. */
        fun arrived(address: String) {
            waiting?.complete(address)
        }
    }
}
