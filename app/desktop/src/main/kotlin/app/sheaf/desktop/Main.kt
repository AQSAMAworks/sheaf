// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.sheaf.app.SheafApp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.noteEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

fun main() {
    val notes = NoteRepository(
        store = noteEngine().openStore(dataDirectory().resolve("notes").path),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        io = Dispatchers.IO,
    )
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Sheaf",
            state = rememberWindowState(width = 1100.dp, height = 760.dp),
        ) {
            SheafApp(notes)
        }
    }
}

/** Where each desktop keeps an app's own data. */
private fun dataDirectory(): File {
    val home = File(System.getProperty("user.home"))
    val os = System.getProperty("os.name").lowercase()
    return when {
        "mac" in os -> home.resolve("Library/Application Support/Sheaf")
        "win" in os -> File(System.getenv("APPDATA") ?: home.resolve("AppData/Roaming").path).resolve("Sheaf")
        else -> File(System.getenv("XDG_DATA_HOME") ?: home.resolve(".local/share").path).resolve("sheaf")
    }
}
