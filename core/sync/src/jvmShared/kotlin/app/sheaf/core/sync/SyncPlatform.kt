// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import java.io.File
import java.io.IOException
import java.security.SecureRandom

/** Keeps the passwords and tokens sync needs. They never go into settings, logs or an exception's words. */
interface SecretStore {
    /** Null when there is none, or it can't be read any more. */
    fun get(name: String): String?

    /** Keeps [value] under [name], or forgets it for null. */
    fun set(name: String, value: String?)
}

/** What sync needs from the device it runs on. */
abstract class SyncPlatform {
    abstract val secrets: SecretStore

    /** A folder for sync's own small files, which must never be carried to another device. */
    abstract val directory: File

    /** Null when this build can't sign in to Google Drive. */
    internal abstract val driveClient: DriveClient?
    abstract val browser: SignInBrowser

    /** Whether this device can tell a metered connection. */
    open val knowsMetered: Boolean get() = false

    /** Whether a sync nobody asked for may use the network now. */
    open fun mayUseNetwork(unmeteredOnly: Boolean): Boolean = true

    /** Asks the person for a folder; null when they back out. What it returns is kept in settings. */
    abstract suspend fun pickFolder(): String?

    /** Lets go of a folder [pickFolder] gave. */
    open fun releaseFolder(folder: String) = Unit

    internal abstract fun openFolder(folder: String): RemoteStorage

    abstract fun folderName(folder: String): String

    /**
     * This device's name on the remote: random, so it says nothing about the device, and kept out of whatever moves
     * notes to a new one, so two devices never share it.
     */
    internal fun deviceId(): String {
        val file = directory.resolve(DEVICE_FILE)
        runCatching { file.readText().trim() }.getOrNull()?.takeIf { Regex("[0-9a-f]{16}").matches(it) }?.let { return it }
        return newDeviceId()
    }

    /**
     * A new name, for a new place. What this device wrote there under an old one is then read like anyone else's,
     * which brings the notes back after the app's data was lost.
     */
    internal fun newDeviceId(): String {
        val id = ByteArray(8).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        directory.mkdirs()
        val temp = directory.resolve("$DEVICE_FILE.tmp")
        temp.writeText(id)
        if (!temp.renameTo(directory.resolve(DEVICE_FILE))) {
            directory.resolve(DEVICE_FILE).writeText(id)
            temp.delete()
        }
        if (directory.resolve(DEVICE_FILE).readText() != id) throw IOException("the device id wasn't kept")
        return id
    }

    private companion object {
        const val DEVICE_FILE = "device"
    }
}
