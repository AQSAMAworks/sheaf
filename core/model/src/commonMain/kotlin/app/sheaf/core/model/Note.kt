// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.jvm.JvmInline

/** A note's id, the same on every device. */
@JvmInline
value class NoteId(val value: String)

/** A note as the library lists it. Times are milliseconds since the Unix epoch. */
data class NoteSummary(
    val id: NoteId,
    val title: String,
    val preview: String,
    val createdAt: Long,
    val updatedAt: Long,
    val trashed: Boolean,
)

/** One search result. Highlights are UTF-16 ranges (end exclusive) in [title] and [snippet]. */
data class SearchHit(
    val id: NoteId,
    val title: String,
    val titleHighlights: List<IntRange>,
    val snippet: String,
    val snippetHighlights: List<IntRange>,
    val updatedAt: Long,
)
