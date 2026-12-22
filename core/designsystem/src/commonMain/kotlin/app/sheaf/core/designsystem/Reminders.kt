// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf

/** What rings when a note's reminder comes due. */
interface Reminders {
    /** Whether this device can remind at all. */
    val available: Boolean

    /** Asks for what a reminder needs to show, if it hasn't been given; true when it may show. */
    suspend fun allow(): Boolean
}

val LocalReminders = staticCompositionLocalOf<Reminders?> { null }
