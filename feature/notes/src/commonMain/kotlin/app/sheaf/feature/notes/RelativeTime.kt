// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

/** How long ago [then] was, said briefly: "Just now", "5 min", "3 h", "Yesterday", "4 days", "2 wk", "3 mo", "2 yr". */
internal fun relativeTime(then: Long, now: Long): String {
    val minutes = (now - then).coerceAtLeast(0) / 60_000
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min"
        hours < 24 -> "$hours h"
        days < 2 -> "Yesterday"
        days < 7 -> "$days days"
        days < 30 -> "${days / 7} wk"
        days < 365 -> "${days / 30} mo"
        else -> "${days / 365} yr"
    }
}
