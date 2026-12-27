// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

/** How the app opened, in milliseconds since its process began: when the notes were read, and when the first screen was up. */
data class OpeningTimes(val notes: Long, val screen: Long)

/** What the app takes up on this device, in bytes: the notes' own files, pictures and recordings, what can be made again, and memory. */
data class AppSpace(val notes: Long, val media: Long, val cache: Long, val memory: Long, val memoryMost: Long)

/** What a platform can say of the app itself, for the Developer page. A part it can't say is null. */
class AppFigures(
    /** Null until the first screen has been up, and when the process was already running before the app was opened. */
    val opening: () -> OpeningTimes? = { null },
    val space: (suspend () -> AppSpace)? = null,
    /** Deletes what can be made again, and returns how many bytes that freed. */
    val clearCache: (suspend () -> Long)? = null,
)
