// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.sheaf.app.SheafApp

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Sheaf",
        state = rememberWindowState(width = 1100.dp, height = 760.dp),
    ) {
        SheafApp()
    }
}
