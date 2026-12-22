// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.SheafTheme
import kotlinx.coroutines.launch

/**
 * When the app has to be unlocked: once as its process starts, and again after [grace] or longer out of sight. One for
 * the whole process, so an activity made again (rotation, a new language) asks nothing. The setting itself is passed
 * in, because it can change at any time.
 *
 * A minute's grace covers answering a message or copying a code from another app, and is over before a phone left on a
 * table is likely to be picked up by someone else. When the screen goes off the device's own lock has it anyway.
 *
 * @param now milliseconds on a clock that keeps going while the device sleeps and that nobody can set.
 */
class AppLock(private val now: () -> Long, private val grace: Long = GRACE_MS) {
    /** Whether the person has passed since the app was last out of sight for too long. */
    var passed by mutableStateOf(false)
        private set

    /** Goes up when the unlock should be asked for without waiting for a tap. */
    internal var asks by mutableIntStateOf(0)
        private set

    private var inSight = 0
    private var leftAt: Long? = null

    fun pass() {
        passed = true
    }

    /**
     * A window of the app came into sight. [on] is the setting, and [asking] whether the system's unlock is already up:
     * where that is a screen of its own, the app comes back from it too. True when this locked the app, so what the
     * window last showed must be covered before it is drawn.
     */
    fun appeared(on: Boolean, asking: Boolean): Boolean {
        inSight++
        val left = leftAt
        leftAt = null
        if (!on) return false
        val expired = passed && left != null && now() - left >= grace
        if (expired) passed = false
        if (!passed && !asking) asks++
        return expired
    }

    /** A window of the app went out of sight; the last one starts the clock. */
    fun disappeared() {
        inSight = (inSight - 1).coerceAtLeast(0)
        if (inSight == 0) leftAt = now()
    }

    companion object {
        const val GRACE_MS = 60_000L
    }
}

/**
 * Shows [content], or while [lock] is closed only a page that asks for the unlock. The content isn't composed behind
 * it, so nothing of it can be seen, read aloud or typed into, and what waits for it (a shared text, a shortcut) goes on
 * waiting; its state is kept for when it comes back.
 *
 * A device whose screen lock was taken away has nothing to ask for, and the notes are only hidden, not encrypted: the
 * app opens rather than keep its owner out for good.
 */
@Composable
internal fun AppLockGate(lock: AppLock?, on: Boolean, content: @Composable () -> Unit) {
    val state = rememberSaveableStateHolder()
    val closed = lock != null && on && !lock.passed && LocalDeviceLock.current.available
    if (closed) {
        LockedPage(lock)
    } else {
        // Using the app without the lock counts as having passed, so turning it on doesn't close it at once.
        if (lock != null && !on) SideEffect { lock.pass() }
        state.SaveableStateProvider("app", content)
    }
}

@Composable
private fun LockedPage(lock: AppLock) {
    val strings = SheafTheme.strings
    val device = LocalDeviceLock.current
    val scope = rememberCoroutineScope()
    suspend fun ask() {
        if (device.unlock(strings.unlockReason)) lock.pass()
    }
    LaunchedEffect(lock.asks) { ask() }
    Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Surface(
                Modifier.size(88.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(36.dp)) }
            }
            Text(
                strings.appLocked,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Button(onClick = { scope.launch { ask() } }) { Text(strings.unlockApp) }
        }
    }
}
