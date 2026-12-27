// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind

/** The number before a line of a numbered list. A tap offers to change it, to count on from the list above, or to start again at 1. */
@Composable
internal fun NumberMarker(id: BlockId, number: Int, controller: EditorController, readOnly: Boolean, style: TextStyle) {
    val shown = @Composable { modifier: Modifier -> Text("$number.", style = style, maxLines = 1, modifier = modifier.widthIn(min = 28.dp).padding(end = 4.dp)) }
    if (readOnly) return shown(Modifier)
    val strings = SheafTheme.strings
    var open by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    EditorBackHandler(enabled = open) { open = false }
    MenuBox({ open = it }) {
        shown(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .keepsTextFocus()
                .clickable(role = Role.Button, onClickLabel = strings.changeNumber) { open = !open }
                .semantics { contentDescription = strings.lineNumber(number) },
        )
        // Without focus, so the caret and the keyboard stay.
        SheafMenu(expanded = open, onDismissRequest = { open = false }, properties = PopupProperties(focusable = false)) {
            val on = remember(number) { numberAbove(controller.content.value.blocks, id) }
            SheafMenuItem(
                text = { Text(strings.changeNumber) },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    open = false
                    asking = true
                },
            )
            if (on != null && on != number) {
                SheafMenuItem(
                    text = { Text(strings.countOn(on)) },
                    leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, contentDescription = null) },
                    onClick = {
                        open = false
                        controller.setNumber(id, on)
                    },
                )
            }
            if (number != 1) {
                SheafMenuItem(
                    text = { Text(strings.startAtOne) },
                    leadingIcon = { Icon(Icons.Rounded.LooksOne, contentDescription = null) },
                    onClick = {
                        open = false
                        controller.setNumber(id, 1)
                    },
                )
            }
        }
    }
    if (asking) {
        NumberDialog(number, onDismiss = { asking = false }) {
            asking = false
            controller.setNumber(id, it)
        }
    }
}

/** Asks for a number, in the digits of any of the keyboards here. */
@Composable
private fun NumberDialog(number: Int, onDismiss: () -> Unit, onChoose: (Int) -> Unit) {
    val strings = SheafTheme.strings
    var typed by remember { mutableStateOf(TextFieldValue(number.toString(), TextRange(0, number.toString().length))) }
    val chosen = typed.text.takeIf { it.isNotEmpty() }?.fold(0L) { n, c -> n * 10 + (digit(c) ?: 0) }?.takeIf { it <= BlockKind.Numbered.MAX }?.toInt()
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requester.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.changeNumber) },
        text = {
            OutlinedTextField(
                typed,
                onValueChange = { value -> if (value.text.all { digit(it) != null } && value.text.length <= 9) typed = value },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { chosen?.let(onChoose) }),
                modifier = Modifier.focusRequester(requester),
            )
        },
        confirmButton = { TextButton(onClick = { chosen?.let(onChoose) }, enabled = chosen != null) { Text(strings.done) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    )
}
