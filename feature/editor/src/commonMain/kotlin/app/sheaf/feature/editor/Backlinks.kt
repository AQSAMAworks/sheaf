// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Backlink
import app.sheaf.core.model.NoteId
import app.sheaf.core.designsystem.motion.squish

/** "Linked from", at the end of a note other notes link to: a quiet card for each, with the sentence around its link. */
internal fun LazyListScope.linkedFrom(notes: List<Backlink>, strings: SheafStrings, sides: PaddingValues, onOpen: (NoteId) -> Unit) {
    if (notes.isEmpty()) return
    item(key = "linkedFrom", contentType = "linkedFrom") {
        Text(
            strings.linkedFrom,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(sides).padding(top = 12.dp, bottom = 8.dp).semantics { heading() },
        )
    }
    items(notes, key = { "linkedFrom:${it.id.value}" }, contentType = { "backlink" }) { from ->
        val colors = MaterialTheme.colorScheme
        val type = MaterialTheme.typography
        Surface(
            onClick = { onOpen(from.id) },
            color = SheafTheme.extras.paperCard,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.padding(sides).padding(bottom = 8.dp).squish().fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                val title = from.title.ifBlank { strings.untitled }
                Text(
                    title,
                    style = type.titleSmall.withDirectionOf(title),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                val sentence = remember(from, colors) {
                    buildAnnotatedString {
                        append(from.snippet)
                        val end = (from.link.last + 1).coerceAtMost(from.snippet.length)
                        if (from.link.first < end) addStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.Medium), from.link.first, end)
                    }
                }
                Text(
                    sentence,
                    style = type.bodyMedium.withDirectionOf(from.snippet),
                    color = colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp).fillMaxWidth(),
                )
            }
        }
    }
}
