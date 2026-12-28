// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.service.CoveredPart
import coil3.compose.AsyncImage

/** The picture over the whole window; a finger draws black boxes over what nobody should see. */
@Composable
internal fun CoverPicture(path: String, onDone: (List<CoveredPart>) -> Unit) {
    val s = SheafTheme.strings
    val parts = remember { mutableStateListOf<CoveredPart>() }
    var from by remember { mutableStateOf<Offset?>(null) }
    var to by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = { onDone(emptyList()) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.coverPartsHint, style = MaterialTheme.typography.titleMedium)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        path,
                        contentDescription = s.feedbackPicture,
                        contentScale = ContentScale.Inside,
                        // The picture takes just its own room, so a share of this box is a share of it.
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = {
                                        from = it
                                        to = it
                                    },
                                    onDragEnd = {
                                        from?.let { box(it, to, Size(size.width.toFloat(), size.height.toFloat())) }?.let(parts::add)
                                        from = null
                                    },
                                    onDragCancel = { from = null },
                                ) { change, _ -> to = change.position }
                            }
                            .drawWithContent {
                                drawContent()
                                (parts + listOfNotNull(from?.let { box(it, to, size) })).forEach {
                                    drawRect(Color.Black, Offset(it.left * size.width, it.top * size.height), Size((it.right - it.left) * size.width, (it.bottom - it.top) * size.height))
                                }
                            },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(enabled = parts.isNotEmpty(), onClick = { parts.removeAt(parts.lastIndex) }) { Text(s.undoAction) }
                    TextButton(onClick = { onDone(emptyList()) }) { Text(s.cancel) }
                    Button(onClick = { onDone(parts.toList()) }) { Text(s.done) }
                }
            }
        }
    }
}

/** The box between two corners, in shares of [size]; null for one too small to have been meant. */
internal fun box(a: Offset, b: Offset, size: Size): CoveredPart? {
    if (size.width <= 0 || size.height <= 0) return null
    val part = CoveredPart(
        (minOf(a.x, b.x) / size.width).coerceIn(0f, 1f), (minOf(a.y, b.y) / size.height).coerceIn(0f, 1f),
        (maxOf(a.x, b.x) / size.width).coerceIn(0f, 1f), (maxOf(a.y, b.y) / size.height).coerceIn(0f, 1f),
    )
    return part.takeIf { it.right - it.left > 0.01f && it.bottom - it.top > 0.005f }
}
