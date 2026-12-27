// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

internal actual inline fun <T> frameSync(lock: Any, block: () -> T): T = synchronized(lock, block)
