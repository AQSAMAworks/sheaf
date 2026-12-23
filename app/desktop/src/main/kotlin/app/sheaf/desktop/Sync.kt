// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.FrameWindowScope
import app.sheaf.app.appStrings
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.sync.DesktopSyncPlatform
import app.sheaf.core.sync.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.EventQueue
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.util.Locale
import javax.swing.JFileChooser

/** How long quitting may go on for a last sync. */
internal const val QUIT_SYNC_MS = 5_000L

/** How long a recording still going may take to be put into its note as the app quits. */
internal const val KEEP_RECORDING_MS = 5_000L

/** Sync's files lie in `sync` beside the notes in [data]. */
internal fun syncPlatform(data: File, settings: SettingsRepository): DesktopSyncPlatform {
    fun strings() = appStrings(settings.settings.value.language, Locale.getDefault().toLanguageTag())
    return DesktopSyncPlatform(
        directory = data.resolve("sync"),
        pickFolder = {
            withContext(Dispatchers.IO) {
                var folder: String? = null
                EventQueue.invokeAndWait {
                    val chooser = JFileChooser().apply {
                        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                        dialogTitle = strings().syncChooseFolder
                    }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) folder = chooser.selectedFile?.path
                }
                folder
            }
        },
        signedInMessage = { strings().syncSignedIn },
    )
}

/** Coming to the window looks for other devices' changes; leaving it sends this one's. */
@Composable
internal fun FrameWindowScope.SyncWithFocus(sync: SyncManager, scope: CoroutineScope) {
    DisposableEffect(sync, window) {
        val watcher = object : WindowAdapter() {
            override fun windowActivated(e: WindowEvent?) = sync.onForeground()

            override fun windowDeactivated(e: WindowEvent?) {
                sync.onLeavingForeground()
                scope.launch { if (sync.onBackground()) sync.runInBackground() }
            }
        }
        window.addWindowListener(watcher)
        // The window may be in front already by the time the notes have opened.
        if (window.isActive) sync.onForeground()
        onDispose { window.removeWindowListener(watcher) }
    }
}
