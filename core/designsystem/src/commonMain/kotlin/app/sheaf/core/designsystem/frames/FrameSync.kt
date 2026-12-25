// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

/** Mutual exclusion helper so background FrameMetrics collection can safely update [FrameWatch]. */
internal expect inline fun <T> frameSync(lock: Any, block: () -> T): T
