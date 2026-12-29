// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.engine.noteEngine
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/*
 * End-to-end encrypted sync. The remote keeps the same files as ever, each sealed with a key only the person's devices
 * have, and one file more, the lock: that key, itself sealed with one made from the person's password. So a new device
 * needs the password once, a password can be changed without sealing everything again, and nobody can open the files
 * with what is on the server.
 *
 * What the server still sees: how many notes, pictures and devices there are, how big each file is and when it changed.
 * It doesn't see a word, a title, a folder's name, nor which picture a picture is.
 */

private val chance = SecureRandom()

private fun random(bytes: Int) = ByteArray(bytes).also(chance::nextBytes)

private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

private fun String.unhex(): ByteArray? =
    if (length % 2 == 0 && all { it in '0'..'9' || it in 'a'..'f' }) chunked(2).map { it.toInt(16).toByte() }.toByteArray() else null

/** The key everything on one remote is sealed with. [id] says which key it is and gives nothing away. */
internal class SyncKey(val id: String, private val bytes: ByteArray) {
    /** For the device's own store of secrets, and nowhere else. */
    val secret: String get() = "$id:${bytes.hex()}"

    private val key = SecretKeySpec(bytes, "AES")

    /** [plain] sealed as the file at [path]: put anywhere else, it doesn't open. */
    fun seal(plain: ByteArray, path: String): ByteArray {
        val nonce = random(NONCE)
        val head = Magic + FORMAT
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG * 8, nonce))
            updateAAD(head + path.encodeToByteArray())
        }
        return head + nonce + cipher.doFinal(plain)
    }

    fun open(sealed: ByteArray, path: String): ByteArray {
        if (sealed.size < SEAL_BYTES || !sealed.copyOf(Magic.size).contentEquals(Magic)) throw Damaged()
        if (sealed[Magic.size] > FORMAT) throw NewerFormat()
        val start = Magic.size + 1
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG * 8, sealed, start, NONCE))
                updateAAD(sealed, 0, start)
                updateAAD(path.encodeToByteArray())
                doFinal(sealed, start + NONCE, sealed.size - start - NONCE)
            }
        } catch (e: GeneralSecurityException) {
            throw Damaged(e)
        }
    }

    /**
     * A picture is called by the hash of what is in it, which would tell whoever has the same picture that it is here.
     * The hash is random enough by itself that sealing it always alike gives nothing away.
     */
    fun hide(hash: String): String = turn(Cipher.ENCRYPT_MODE, hash)

    fun show(hidden: String): String = turn(Cipher.DECRYPT_MODE, hidden)

    private fun turn(mode: Int, hash: String): String = Cipher.getInstance("AES/CBC/NoPadding").run {
        init(mode, names, IvParameterSpec(ByteArray(16)))
        doFinal(hash.unhex()).hex()
    }

    /** One key for one use: the names' own comes out of this one. */
    private val names by lazy {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(bytes, "HmacSHA256")) }
        SecretKeySpec(mac.doFinal("names of files".encodeToByteArray()), "AES")
    }

    /** This key, sealed with the one [password] gives. */
    fun lock(password: String, memory: Int = 64 * 1024, rounds: Int = 3): Lock {
        val salt = random(16)
        val sealed = SyncKey(id, stretch(password, salt, memory, rounds) ?: error("costs")).seal(bytes, LOCK_FILE)
        return Lock(id = id, memory = memory, rounds = rounds, salt = salt.hex(), key = sealed.hex())
    }

    companion object {
        private val Magic = "SHEAFSEAL\u0000".encodeToByteArray()
        private const val FORMAT: Byte = 1
        private const val NONCE = 12
        private const val TAG = 16

        /** How much longer a sealed file is. */
        val SEAL_BYTES = Magic.size + 1 + NONCE + TAG

        fun new() = SyncKey(random(8).hex(), random(32))

        fun of(secret: String): SyncKey? = secret.substringAfter(':').unhex()?.takeIf { it.size == 32 }?.let { SyncKey(secret.substringBefore(':'), it) }

        /** The same words give the same key however a keyboard writes them. */
        private fun stretch(password: String, salt: ByteArray, memory: Int, rounds: Int): ByteArray? =
            noteEngine().passwordKey(Normalizer.normalize(password.trim(), Normalizer.Form.NFKC), salt, memory, rounds)

        /** The key in [lock], or null when [password] doesn't open it. */
        fun of(lock: Lock, password: String): SyncKey? {
            val salt = lock.salt.unhex() ?: return null
            val sealed = lock.key.unhex() ?: return null
            val from = stretch(password, salt, lock.memory, lock.rounds) ?: return null
            return try {
                SyncKey(lock.id, SyncKey(lock.id, from).open(sealed, LOCK_FILE)).takeIf { it.bytes.size == 32 }
            } catch (_: Damaged) {
                null
            } catch (_: NewerFormat) {
                null
            }
        }
    }
}

internal const val LOCK_FILE = "lock.json"
private const val MAX_LOCK_BYTES = 4096

/** What is in the lock file. The password's key is made by Argon2id. */
@Serializable
internal class Lock(
    val format: Int = 1,
    val id: String,
    @SerialName("argon2idMemoryKib") val memory: Int,
    @SerialName("argon2idRounds") val rounds: Int,
    val salt: String,
    val key: String,
) {
    val text: String get() = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun of(text: String): Lock? = try {
            json.decodeFromString(serializer(), text).takeIf { it.format == 1 && Regex("[0-9a-f]{16}").matches(it.id) }
        } catch (_: SerializationException) {
            null
        }

        /** The lock [storage] has at [file]. One cut short, or that isn't one, is none. */
        suspend fun read(storage: RemoteStorage, file: RemoteFile): Lock? =
            try {
                storage.get(file, MAX_LOCK_BYTES)?.let { of(it.decodeToString()) }
            } catch (_: TooLarge) {
                null
            }
    }
}

/** A remote whose files anyone who has them can read. Once it is encrypted, this device waits to be told the password. */
internal class OpenStorage(private val inner: RemoteStorage) : RemoteStorage by inner {
    override suspend fun list(): List<RemoteFile> = inner.list().also { files ->
        if (files.any { it.path == LOCK_FILE }) throw SyncException(SyncProblem.KeyNeeded)
    }
}

/**
 * [inner] with every file sealed. To whoever uses this the files have the names and contents they always had.
 * [lock] is put back if somebody cleared the folder, and [onLock] hears of a password changed on another device.
 */
internal class SealedStorage(private val inner: RemoteStorage, private val key: SyncKey, private var lock: String, private val onLock: (String) -> Unit) : RemoteStorage {
    /** Files from before this place was encrypted, or from a device that hadn't heard yet, as last listed. */
    var open: List<RemoteFile> = emptyList()
        private set

    override val atOnce get() = inner.atOnce

    override suspend fun list(): List<RemoteFile> {
        val all = inner.list()
        check(all.firstOrNull { it.path == LOCK_FILE })
        open = all.filter { file -> RemoteName.parse(file.path).let { it != null && it !is RemoteName.Part } }
        return all.mapNotNull { file ->
            if (RemoteName.parse(file.path) is RemoteName.Part) return@mapNotNull file
            shown(file.path)?.let { file.copy(path = it, size = file.size?.let { size -> (size - SyncKey.SEAL_BYTES).coerceAtLeast(0) }) }
        }
    }

    private suspend fun check(file: RemoteFile?) {
        val there = file?.let { Lock.read(inner, it) }
        when {
            there == null -> inner.put(LOCK_FILE, lock.encodeToByteArray(), file, "$LOCK_FILE.part")
            there.id != key.id -> throw SyncException(SyncProblem.KeyNeeded)
            there.text != lock -> {
                lock = there.text
                onLock(lock)
            }
        }
    }

    override suspend fun get(file: RemoteFile, limit: Int): ByteArray? =
        inner.get(file.copy(path = hidden(file.path)), limit + SyncKey.SEAL_BYTES)?.let { key.open(it, file.path) }

    override suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String): String =
        inner.put(hidden(path), key.seal(bytes, path), existing?.copy(path = hidden(path)), hidden(part))

    // What was cut off while writing is listed by the name it has there.
    override suspend fun delete(file: RemoteFile) = inner.delete(if (file.path.endsWith(PART)) file else file.copy(path = hidden(file.path)))

    private fun hidden(path: String): String = when {
        path.startsWith(PICTURES) -> path.removePrefix(PICTURES).let { name ->
            // While it is being written, the device's name follows the hash.
            PICTURES + key.hide(name.take(HASH)) + name.drop(HASH).ifEmpty { SEALED }
        }
        path.endsWith(PART) -> path
        else -> path.substringBeforeLast('.') + SEALED
    }

    /** What a sealed file is to the engine, or null when it isn't one. */
    private fun shown(path: String): String? {
        if (!path.endsWith(SEALED)) return null
        val stem = path.removeSuffix(SEALED)
        val name = when {
            stem.startsWith(PICTURES) -> stem.removePrefix(PICTURES).takeIf { it.length == HASH && it.unhex() != null }?.let { PICTURES + key.show(it) }
            stem.startsWith("notes/") -> "$stem.sheaf"
            else -> "$stem.json"
        }
        return name?.takeIf { RemoteName.parse(it) != null }
    }

    private companion object {
        const val SEALED = ".sealed"
        const val PART = ".part"
        const val PICTURES = "files/"
        const val HASH = 64
    }
}
