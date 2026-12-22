// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.sheaf.app.AppCommand
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * What other apps, shortcuts and reminders sent, until the app takes it. It may have to wait behind the app lock for a
 * while, so it is kept in the activity's ViewModel, where a rotation doesn't lose it.
 */
internal class Arrivals : ViewModel() {
    /** Text another app shared in, waiting to become a note. */
    var sharedText by mutableStateOf<String?>(null)
        private set

    private val commands = Channel<AppCommand>(Channel.BUFFERED)

    /** Launcher shortcuts and tapped reminders; buffered, so a cold start doesn't lose one. */
    val taken = commands.receiveAsFlow().onEach { waiting = false }

    /** Whether the last intent still waits. If the process ends first, the activity made again reads it once more. */
    var waiting = false
        private set

    /** Whether this has outlived an activity, and so has what arrived with it. */
    var kept = false

    fun send(command: AppCommand) {
        waiting = true
        commands.trySend(command)
    }

    fun share(text: String) {
        waiting = true
        sharedText = text
    }

    fun sharedTextTaken() {
        waiting = false
        sharedText = null
    }
}
