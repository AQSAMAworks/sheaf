// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

/** How many bytes the file at [path] has; 0 when there is none. */
internal expect fun fileBytes(path: String): Long

/** The whole file at [path], or null when it can't be read. */
internal expect fun readFile(path: String): ByteArray?
