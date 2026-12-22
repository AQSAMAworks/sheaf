// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.Composable

@Composable
internal actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
internal actual fun PredictiveBackHandler(enabled: Boolean, onProgress: (Float) -> Unit, onBack: () -> Unit) {
    androidx.activity.compose.PredictiveBackHandler(enabled = enabled) { events ->
        // A gesture taken back cancels the collection, and the page returns to its place.
        try {
            events.collect { onProgress(it.progress) }
            onBack()
        } finally {
            onProgress(0f)
        }
    }
}
