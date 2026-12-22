// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What it takes for a note's reminder to ring on this device. Setting one is only a change to the note
 * (`NoteDetails.remindAt`); the platform follows the notes and rings by itself.
 */
interface Reminders {
    /** Whether this device can remind at all. */
    val available: Boolean

    /** Whether a reminder would be seen now. Read it when it matters: the person can change it in the system any time. */
    val allowed: Boolean

    /**
     * Asks for the permission, where there is one to ask for; true when reminders will be seen. At once when they already
     * are. Call it when a reminder is set, and keep the reminder whatever the answer: another device may ring it.
     */
    suspend fun allow(): Boolean

    /** The system's own page for this app's notifications, for when [allow] has nothing left to ask. */
    fun openSettings()
}

/** A device that can't remind. */
object NoReminders : Reminders {
    override val available = false
    override val allowed = false

    override suspend fun allow() = false

    override fun openSettings() = Unit
}

val LocalReminders = staticCompositionLocalOf<Reminders> { NoReminders }
