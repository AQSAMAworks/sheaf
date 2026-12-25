// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

/**
 * Cold-start timing breakdown recorded as the app opens, displayed in Developer settings and diagnostics reports.
 * All values are in milliseconds (-1 when not recorded on this platform).
 */
object StartupMetrics {
    @Volatile var processStartNanos: Long = 0L
    @Volatile var storeOpenMs: Long = -1L
    @Volatile var settingsLoadMs: Long = -1L
    @Volatile var preloadMs: Long = -1L
    @Volatile var firstFrameMs: Long = -1L
    @Volatile var totalReadyMs: Long = -1L

    fun snapshot(): StartupSnapshot = StartupSnapshot(
        storeOpenMs = storeOpenMs,
        settingsLoadMs = settingsLoadMs,
        preloadMs = preloadMs,
        firstFrameMs = firstFrameMs,
        totalReadyMs = totalReadyMs,
    )
}

data class StartupSnapshot(
    val storeOpenMs: Long = -1L,
    val settingsLoadMs: Long = -1L,
    val preloadMs: Long = -1L,
    val firstFrameMs: Long = -1L,
    val totalReadyMs: Long = -1L,
) {
    val available: Boolean get() = totalReadyMs >= 0L || firstFrameMs >= 0L || storeOpenMs >= 0L
}

/** Snapshot of on-device storage and memory for Developer diagnostics. */
data class StorageSnapshot(
    val dbBytes: Long = 0L,
    val attachmentsBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val heapUsedBytes: Long = 0L,
    val heapMaxBytes: Long = 0L,
)
