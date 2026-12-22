// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The device's own unlock: fingerprint, face or the screen's PIN. It guards the screen, not the storage: a locked note
 * is hidden, not encrypted.
 */
interface DeviceLock {
    /** Whether the device has an unlock to ask for. Read it when it matters: the person can set one at any time. */
    val available: Boolean

    /** Asks for it, saying [reason]; true when the person passed. */
    suspend fun unlock(reason: String): Boolean
}

/** No unlock to ask for: nothing can be locked here, and what another device locked stays closed. */
object NoDeviceLock : DeviceLock {
    override val available = false

    override suspend fun unlock(reason: String) = false
}

val LocalDeviceLock = staticCompositionLocalOf<DeviceLock> { NoDeviceLock }
