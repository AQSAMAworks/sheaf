// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme

@Composable
internal fun PickerRow(icon: ImageVector, label: String, depth: Int, chosen: Boolean, accent: Boolean = false, folder: app.sheaf.core.model.Folder? = null, onClick: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            if (folder != null) {
                FolderGlyph(folder, selected = chosen, plain = if (chosen) colors.primary else colors.onSurfaceVariant)
            } else {
                Icon(icon, contentDescription = null, tint = if (accent || chosen) colors.primary else colors.onSurfaceVariant)
            }
        },
        trailingContent = if (chosen) {
            { Icon(Icons.Rounded.Check, contentDescription = strings.current, tint = colors.primary) }
        } else {
            null
        },
        colors = ListItemDefaults.colors(
            containerColor = if (chosen) colors.secondaryContainer else colors.surfaceContainerLow,
            headlineColor = if (accent) colors.primary else colors.onSurface,
        ),
        modifier = Modifier
            .padding(start = (depth * 20).dp)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick),
    )
}

/** A box to paste Markdown into, for platforms without a file picker. The note it makes opens straight away. */
@Composable
fun ImportMarkdownDialog(onImport: (String) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.importMarkdown) },
        text = {
            Column {
                Text(strings.importMarkdownHint)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(strings.pasteHere) },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onImport(text) }, enabled = text.isNotBlank()) { Text(strings.importAction) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    )
}

/** Confirms deleting something for good. */
@Composable
internal fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.keep) } },
    )
}
