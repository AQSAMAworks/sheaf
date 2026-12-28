// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import app.sheaf.core.data.FileName
import app.sheaf.core.designsystem.SheafTheme

/** A [file] made, waiting for its name; [name] is the one it would have. */
internal class NamingFile(val file: ExportedFile, val name: FileName)

/** Asks what a file is called, all of the name it would have chosen, so writing replaces it. */
@Composable
internal fun FileNameDialog(asked: NamingFile, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    var name by remember(asked) { mutableStateOf(TextFieldValue(asked.name.name, TextRange(0, asked.name.name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val save = { name.text.trim().let { if (it.isNotEmpty()) onSave(it) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.fileName) },
        text = { FileNameField(name, asked.file.extension, Modifier.focusRequester(focus), save) { name = it } },
        confirmButton = { TextButton(onClick = save, enabled = name.text.isNotBlank()) { Text(strings.saveNote) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    )
}

@Composable
internal fun FileNameField(name: TextFieldValue, extension: String, modifier: Modifier = Modifier, onDone: () -> Unit, label: String? = null, onChange: (TextFieldValue) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = { onChange(it.copy(text = it.text.replace('\n', ' '))) },
        label = label?.let { { Text(it) } },
        suffix = { Text("$LRI.$extension$PDI", color = MaterialTheme.colorScheme.onSurfaceVariant) },
        singleLine = true,
        visualTransformation = DayAsWritten,
        shape = MaterialTheme.shapes.large,
        textStyle = MaterialTheme.typography.bodyLarge.let { it.copy(textDirection = directionOf(name.text) ?: it.textDirection) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier,
    )
}

/** The day and numbers at the end of a file's name, its ending included. */
private val Tail = Regex("\\d[\\d\\-. ]*(\\.\\w+)?$")

/** Where the day and numbers of [name] begin when it is Arabic, whose letters would turn them round; -1 when nothing would. */
private fun tailOf(name: String): Int = if (directionOf(name) == TextDirection.Rtl) Tail.find(name)?.range?.first ?: -1 else -1

/** [name] to be read: after an Arabic title the day still reads year, month, day, with the number and the ending after it. */
internal fun fileNameRead(name: String): String = when (val tail = tailOf(name)) {
    -1 -> name
    else -> name.take(tail) + LRI + name.drop(tail) + PDI
}

/** The same in a field, where the name itself holds no such marks. */
private val DayAsWritten = VisualTransformation { text ->
    val tail = tailOf(text.text)
    if (tail < 0) return@VisualTransformation TransformedText(text, OffsetMapping.Identity)
    TransformedText(
        AnnotatedString(fileNameRead(text.text)),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset <= tail) offset else offset + 1

            override fun transformedToOriginal(offset: Int) = (if (offset <= tail) offset else offset - 1).coerceAtMost(text.length)
        },
    )
}

private const val LRI = '\u2066'
private const val PDI = '\u2069'
