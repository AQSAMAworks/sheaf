// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Stable
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.RelatedNotes
import app.sheaf.feature.notes.noteName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What someone changes in their notes from the map itself: each says what it did, and can be undone. */
@Stable
class MapActions(private val notes: NoteRepository, private val snackbar: SnackbarHostState, private val strings: SheafStrings, private val scope: CoroutineScope) {
    /** Whether something is being said over the bottom of the map. */
    internal val speaking: Boolean get() = snackbar.currentSnackbarData != null

    /** Links the two notes of [pair], in the one that speaks of the other. */
    fun link(pair: RelatedNotes): Job = scope.launch {
        val from = notes.summary(pair.from).first()
        val to = notes.summary(pair.to).first()
        // By the title alone: the emoji a note goes by in a list is nowhere in a sentence about it.
        val placed = if (from == null || to == null) null else notes.linkNotes(pair.from, pair.to, to.headline.ifBlank { noteName(to, strings) })
        if (placed == null) return@launch say(strings.couldNotLink)
        if (undone(strings.linkedIn(noteName(from!!, strings), placed.added)) && !notes.unlinkNotes(pair.from, pair.to, placed)) say(strings.linkStays)
    }

    /** Never offers to link the two of [pair] again. */
    fun keepApart(pair: RelatedNotes): Job = scope.launch {
        notes.keepApart(pair.from, pair.to)
        if (undone(strings.keptApart)) notes.keepApart(pair.from, pair.to, apart = false)
    }

    /** Moves [note] into [folder], or out of all of them. */
    fun move(note: NoteId, folder: FolderId?): Job = scope.launch {
        val was = notes.summary(note).first() ?: return@launch
        notes.moveNote(note, folder)
        val name = if (folder == null) strings.noFolder else notes.folders.first().firstOrNull { it.id == folder }?.name ?: strings.folder
        if (undone(strings.movedToFolder(name))) notes.moveNote(note, was.folder)
    }

    private suspend fun undone(done: String): Boolean {
        // What was said of the last one makes room, or a quick hand would read of it long after.
        snackbar.currentSnackbarData?.dismiss()
        return snackbar.showSnackbar(done, actionLabel = strings.undoAction, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed
    }

    private suspend fun say(what: String) {
        snackbar.showSnackbar(what, duration = SnackbarDuration.Short)
    }
}
