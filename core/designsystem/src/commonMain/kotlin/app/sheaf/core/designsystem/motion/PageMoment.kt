// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.motion

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.first

/**
 * What a page and the shell that moves it tell each other, so that no frame of the movement has work to do: the page
 * says when what it shows is laid out ([ready]), and waits with the keyboard until it has [arrived].
 */
@Stable
class PageMoment(arrived: Boolean = false) {
    var isReady by mutableStateOf(arrived)
        private set

    /** The page is (as good as) in its place. */
    var arrived by mutableStateOf(arrived)

    /** The page is on its way out: what it holds is saved now, so the list it goes back to is already right. */
    var leaving by mutableStateOf(false)

    /** The page shows what it is for. Until it says so, the movement waits, for a moment at most. */
    fun ready() {
        isReady = true
    }

    suspend fun awaitReady() {
        snapshotFlow { isReady }.first { it }
    }

    suspend fun awaitArrival() {
        if (!arrived) snapshotFlow { arrived }.first { it }
    }
}

/** The moment of the page this is on. Where pages don't move, it has always arrived. */
val LocalPageMoment = staticCompositionLocalOf { PageMoment(arrived = true) }
