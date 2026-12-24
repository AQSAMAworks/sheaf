// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.sheaf.core.model.Block

/**
 * The name of a recording or a place, written where it is read. [placeholder] is what it goes by until then, and what
 * says the field is there.
 */
@Composable
internal fun NameField(block: Block, controller: EditorController, placeholder: String, style: TextStyle, readOnly: Boolean, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    // The field keeps its own copy so the keyboard's state survives; the note is told of every change.
    var value by remember(block.id) { mutableStateOf(block.text) }
    if (value != block.text && controller.block(block.id)?.text != value) value = block.text
    val inked = style.copy(color = colors.onSurface, textDirection = directionOf(value) ?: style.textDirection)
    BasicTextField(
        value = value,
        onValueChange = {
            value = it.replace('\n', ' ')
            controller.rename(block.id, value)
        },
        readOnly = readOnly,
        singleLine = true,
        textStyle = inked,
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = modifier,
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = style, color = colors.onSurfaceVariant, maxLines = 1)
                field()
            }
        },
    )
}
