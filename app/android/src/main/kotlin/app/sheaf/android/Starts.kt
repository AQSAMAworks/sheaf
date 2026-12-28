// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import java.io.File

/**
 * How many times in a row the app was started and didn't get through its first seconds. A small file, since the notes and
 * their settings may be just what breaks. From [ENOUGH] on, the rescue page comes up in the app's place.
 */
internal object Starts {
    private const val ENOUGH = 3

    /** The app has got through its start once it has been up this long, or was left. */
    const val SETTLED_MS = 10_000L

    private fun file(context: Context) = File(context.noBackupFilesDir, "starts")
    private fun trying(context: Context) = File(context.noBackupFilesDir, "rescuing")

    private fun count(context: Context) = runCatching { file(context).readText().trim().toInt() }.getOrDefault(0)

    fun broken(context: Context): Boolean = count(context) >= ENOUGH

    fun begin(context: Context) {
        runCatching { file(context).writeText("${count(context) + 1}") }
    }

    fun settled(context: Context) {
        file(context).delete()
        trying(context).delete()
    }

    /** Whether opening the notes for a rescue was tried before and never came back. Marks it as tried from now on. */
    fun rescueBroke(context: Context): Boolean = trying(context).exists().also { if (!it) runCatching { trying(context).createNewFile() } }

    fun rescueWorked(context: Context) {
        trying(context).delete()
    }
}
