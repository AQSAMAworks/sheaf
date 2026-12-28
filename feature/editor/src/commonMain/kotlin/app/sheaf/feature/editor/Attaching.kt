// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme

/** Something brought into the note, by the platform or, as a [Drawing], by hand, as the toolbar, the format panel and the "/" menu offer it. */
internal enum class Attachable(val icon: ImageVector) {
    Pictures(Icons.Rounded.AddPhotoAlternate),
    Photo(Icons.Rounded.PhotoCamera),
    Recording(Icons.Rounded.Mic),
    Place(Icons.Rounded.Place),
    Drawing(Icons.Rounded.Draw),
    ;

    fun label(strings: SheafStrings): String = when (this) {
        Pictures -> strings.choosePictures
        Photo -> strings.takePicture
        Recording -> strings.recordVoice
        Place -> strings.addPlace
        Drawing -> strings.insertDrawing
    }
}

/** What can be attached here, and what does it. Given by the screen; a note only being read has none. */
internal class Attaching(private val ways: Map<Attachable, () -> Unit> = emptyMap()) {
    val offered: List<Attachable> = Attachable.entries.filter { it in ways }

    fun start(what: Attachable) {
        ways[what]?.invoke()
    }
}

internal val LocalAttaching = staticCompositionLocalOf { Attaching() }

/**
 * The paperclip: its menu lists what can be attached, over the text and without its focus, so the keyboard stays. With
 * only one thing to attach the button is that. [button] draws it, given its icon and name.
 */
@Composable
internal fun AttachButton(button: @Composable (icon: ImageVector, label: String, onClick: () -> Unit) -> Unit) {
    val attaching = LocalAttaching.current
    val strings = SheafTheme.strings
    val only = attaching.offered.singleOrNull()
    if (attaching.offered.isEmpty()) return
    if (only != null) return button(only.icon, only.label(strings)) { attaching.start(only) }
    var open by remember { mutableStateOf(false) }
    MenuBox({ open = it }, label = strings.attach) {
        button(Icons.Rounded.AttachFile, strings.attach) { open = !open }
        EditorBackHandler(enabled = open) { open = false }
        SheafMenu(expanded = open, onDismissRequest = { open = false }, properties = PopupProperties(focusable = false)) {
            for (what in attaching.offered) {
                SheafMenuItem(
                    text = { Text(what.label(strings)) },
                    leadingIcon = { Icon(what.icon, contentDescription = null) },
                    onClick = {
                        open = false
                        attaching.start(what)
                    },
                )
            }
        }
    }
}
