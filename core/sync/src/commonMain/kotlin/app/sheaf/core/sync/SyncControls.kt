// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.model.SyncProvider
import kotlinx.coroutines.flow.StateFlow

/** What went wrong, in kinds a person can do something about. */
enum class SyncProblem {
    /** No connection, or the server didn't answer. */
    Offline,

    /** The server refused the name or password. */
    WrongPassword,

    /** The sign-in ended or was taken back, or this device never had it (a new phone set up from the old one). */
    SignInNeeded,

    /** Signed in, but not allowed to write there. */
    NoPermission,
    StorageFull,

    /** The server answered with a failure of its own. */
    ServerTrouble,

    /** Something answers at the address, but it isn't a WebDAV folder. */
    NotWebDav,

    /** An address that can't be read at all. */
    BadAddress,

    /** Plain http outside the home network, where anyone on the way could read the password. */
    NotSecure,

    /** The server's certificate isn't one this device trusts. */
    BadCertificate,

    /** The server sends to another address, where the password must not follow. */
    MovedElsewhere,

    /** The server asks for a way to sign in that Sheaf doesn't have. */
    SignInUnsupported,

    /** The chosen folder is gone or can't be reached, such as a drive that isn't plugged in. */
    FolderMissing,

    /** The place is encrypted, and this device doesn't have the password yet, or it became another. */
    KeyNeeded,

    /** The password doesn't open what is there. */
    WrongKey,

    /** This device couldn't store or read its own data. */
    ThisDevice,
    ;

    /** Whether trying again later can help without the person doing anything. */
    val passes: Boolean
        get() = this == Offline || this == ServerTrouble || this == StorageFull || this == FolderMissing || this == ThisDevice
}

/** What a running sync is doing. */
enum class SyncStage { Looking, Receiving, Sending }

/** [done] of [total] files of the present stage; both 0 while it isn't known yet. */
data class SyncProgress(val stage: SyncStage, val done: Int = 0, val total: Int = 0)

/**
 * Files a sync left alone: [unreadable] ones are damaged or too big, [newer] ones come from a newer Sheaf, and
 * [refused] ones are bigger than the server takes.
 */
data class SkippedFiles(val unreadable: Int = 0, val newer: Int = 0, val refused: Int = 0)

sealed interface SyncState {
    /** Not set up. */
    data object Off : SyncState

    /** Set up and resting. [last] is when a sync last finished, null before the first. */
    data class Idle(val last: Long?, val skipped: SkippedFiles = SkippedFiles()) : SyncState

    data class Running(val progress: SyncProgress) : SyncState

    data class Failed(val problem: SyncProblem, val last: Long?) : SyncState
}

/** How setting up a place ended. */
sealed interface ConnectResult {
    data object Connected : ConnectResult

    /** The person backed out of the folder picker or the sign-in page. */
    data object Cancelled : ConnectResult

    /** [host] names the other server for [SyncProblem.MovedElsewhere]. */
    data class Failed(val problem: SyncProblem, val host: String? = null) : ConnectResult
}

/** Sync as the screens see it. What is chosen (the place, automatic, Wi-Fi only) is in the app's settings. */
interface SyncControls {
    val state: StateFlow<SyncState>

    /** Whether this build can sign in to Google Drive (docs/google-drive.md). */
    val driveAvailable: Boolean

    /** Whether this device can tell a metered connection, so "only on Wi-Fi" means something. */
    val knowsMetered: Boolean

    /** Tries [address] with this sign-in, and uses it from now on if it works. The first sync starts at once. */
    suspend fun connectWebDav(address: String, user: String, password: String): ConnectResult

    /** Asks for a folder and uses it. */
    suspend fun connectFolder(): ConnectResult

    /** Signs in to Google in the browser. */
    suspend fun connectDrive(): ConnectResult

    /**
     * Encrypts the place with [password], so that only devices that know it can read what is there; what is there already
     * is replaced. On a place that is encrypted, a device that can't read it yet joins with its password, and one that can
     * gives it another.
     */
    suspend fun protect(password: String): ConnectResult

    /** A password nobody guesses, that can be copied from paper. */
    fun suggestPassword(): String

    /** Gives up on a sign-in or a picker that is waiting for the person; its call returns [ConnectResult.Cancelled]. */
    fun cancelConnecting()

    fun syncNow()

    /** Stops a running sync. What it did so far stays, and the next one goes on from there. */
    fun stop()

    /** Forgets the place and its password. Notes stay here, and there. */
    suspend fun disconnect()

    /** What to call the folder in settings, which on Android is an address nobody can read. */
    fun folderName(folder: String): String
}

/** Whether [this] is set up at all. */
val SyncProvider.on: Boolean get() = this != SyncProvider.None
