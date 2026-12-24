// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import java.io.File

internal actual fun fileBytes(path: String): Long = File(path).length()

internal actual fun readFile(path: String): ByteArray? = runCatching { File(path).readBytes() }.getOrNull()
