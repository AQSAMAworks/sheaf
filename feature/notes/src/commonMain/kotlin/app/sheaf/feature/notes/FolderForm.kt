// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.FolderColor
import app.sheaf.core.designsystem.FolderIcons
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.folderIcon
import app.sheaf.core.designsystem.folderTones
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.bounceOn
import app.sheaf.core.designsystem.motion.squish
import androidx.compose.material3.ExperimentalMaterial3Api

/** A folder as it is being made or renamed. */
@Immutable
internal data class FolderDraft(val name: String = "", val color: String? = null, val icon: String? = null)

/** A sheet of its own for [FolderForm]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolderFormSheet(title: String, confirmLabel: String, draft: FolderDraft, onConfirm: (FolderDraft) -> Unit, onDismiss: () -> Unit) {
    SheafSheet(onDismissRequest = onDismiss) { FolderForm(title, confirmLabel, draft, onConfirm) }
}

/**
 * A folder's name, colour and icon, under a picture of the folder that takes on each as it is chosen. The button stays off
 * until there is a name; the keyboard is up from the start, for that is all that has to be given. With [onBack], it came
 * from another page of the same sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderForm(title: String, confirmLabel: String, draft: FolderDraft, onConfirm: (FolderDraft) -> Unit, onBack: (() -> Unit)? = null) {
    val strings = SheafTheme.strings
    val scheme = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(TextFieldValue(draft.name, TextRange(draft.name.length))) }
    var color by remember { mutableStateOf(draft.color) }
    var icon by remember { mutableStateOf(draft.icon) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val confirm = {
        val named = name.text.trim()
        if (named.isNotEmpty()) onConfirm(FolderDraft(named, color, icon))
    }
    val tones = FolderColor.of(color)?.let { scheme.folderTones(it) }

    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 8.dp else 24.dp, end = 24.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back) }
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = if (onBack != null) 4.dp else 0.dp).semantics { heading() })
        }
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            val ground by animateColorAsState(tones?.container ?: scheme.surfaceContainerHighest, label = "folder ground")
            val ink by animateColorAsState(tones?.accent ?: scheme.onSurfaceVariant, label = "folder ink")
            Box(
                Modifier.padding(vertical = 12.dp).bounceOn(color to icon).size(92.dp).background(ground, RoundedCornerShape(30.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(folderIcon(icon, filled = true), contentDescription = null, tint = ink, modifier = Modifier.size(44.dp))
            }
            TextField(
                value = name,
                onValueChange = { name = it.copy(text = it.text.take(MAX_FOLDER_NAME)) },
                singleLine = true,
                placeholder = { Text(strings.name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
                shape = MaterialTheme.shapes.extraLarge,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainerHighest,
                    unfocusedContainerColor = scheme.surfaceContainerHighest,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Swatch(null, strings.plainFolder, chosen = color == null) { color = null }
                FolderColor.entries.forEach { option -> Swatch(option, strings.folderColorName(option.key), chosen = color == option.key) { color = option.key } }
            }
            Spacer(Modifier.height(12.dp))
            val tint = tones?.accent ?: scheme.onSurfaceVariant
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconChoice(Icons.Outlined.Folder, strings.plainFolder, chosen = icon == null, tint = tint) { icon = null }
                FolderIcons.forEach { (key, vector) -> IconChoice(vector, strings.folderIconName(key), chosen = icon == key, tint = tint) { icon = key } }
            }
            Spacer(Modifier.height(4.dp))
        }
        Button(
            onClick = confirm,
            enabled = name.text.isNotBlank(),
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp).squish(enabled = name.text.isNotBlank()).fillMaxWidth().heightIn(min = 56.dp),
        ) { Text(confirmLabel, style = MaterialTheme.typography.titleMedium) }
    }
}

private const val MAX_FOLDER_NAME = 100
