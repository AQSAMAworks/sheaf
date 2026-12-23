// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** A length of time as a recorder shows it: "0:07", "12:40", "1:02:09". */
fun clock(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0) + 500) / 1000
    fun two(n: Long) = n.toString().padStart(2, '0')
    val hours = seconds / 3600
    val rest = "${if (hours > 0) two(seconds / 60 % 60) else seconds / 60 % 60}:${two(seconds % 60)}"
    return if (hours > 0) "$hours:$rest" else rest
}
