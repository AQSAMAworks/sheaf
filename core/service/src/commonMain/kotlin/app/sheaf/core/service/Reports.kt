// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import kotlinx.coroutines.flow.StateFlow

/** One thing that was sent, as someone can read it in Settings: what it is called, when it was, and all it says. */
data class SentReport(val name: String, val at: Long, val says: List<Pair<String, String>>)

/** What a person sees of the reports this copy sends. */
interface SharedReports {
    /** What was sent lately, the newest first. */
    val sent: StateFlow<List<SentReport>>

    /** Whether this build has anywhere to send to. Without it nothing asks. */
    val offered: Boolean
}
