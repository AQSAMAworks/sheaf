// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/** The ids that a backup's folders and notes have here, for those deleted for good, which can't have their own back. */
data class RestorePlan(val folders: Map<FolderId, FolderId> = emptyMap(), val notes: Map<NoteId, NoteId> = emptyMap())

/** What restoring one note did: it wasn't here, it was in the trash, it had something to gain, or it was all here. */
enum class Restored { Added, OutOfTrash, Merged, Same }
