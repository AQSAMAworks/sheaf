// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.FolderId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Folder writes that answer in [snackbar], like the notes' own: a folder moved to a new place offers Undo, back to
 * where it was, and a move or a new look the store refuses says so rather than failing without a word. They run in
 * [scope], which should outlive the screen they start from, so Undo stays in reach as it closes.
 */
internal class FolderWrites(
    private val notes: NoteRepository,
    private val snackbar: SnackbarHostState,
    private val strings: SheafStrings,
    private val scope: CoroutineScope,
) {
    /**
     * Puts folder [id] at [at]. With [undo] (a drag, or Move into), a move that changes anything offers to put it
     * back; a step up or down is its own undo, so it only reports a failure.
     */
    fun place(id: FolderId, at: FolderPlace, undo: Boolean = true) = scope.launch {
        val folders = notes.folders.first()
        if (!folderMoves(folders, id, at)) return@launch
        val from = folderPlaceOf(folders, id) ?: return@launch
        if (!attempt { notes.placeFolder(id, at.parent, at.index) }) {
            snackbar.showSnackbar(strings.folderMoveFailed, duration = SnackbarDuration.Short)
            return@launch
        }
        if (!undo) return@launch
        val name = folders.first { it.id == id }.name
        val result = snackbar.showSnackbar(strings.folderMoved(name), actionLabel = strings.undoAction, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed && !attempt { notes.placeFolder(id, from.parent, from.index) }) {
            snackbar.showSnackbar(strings.folderMoveFailed, duration = SnackbarDuration.Short)
        }
    }

    /** Gives folder [id] a colour and an icon (null for none). */
    fun look(id: FolderId, color: String?, icon: String?) = scope.launch {
        if (!attempt { notes.setFolderLook(id, color, icon) }) snackbar.showSnackbar(strings.folderLookFailed, duration = SnackbarDuration.Short)
    }

    /** Runs [write]; false if the store refused it. A cancelled scope still cancels. */
    private suspend fun attempt(write: suspend () -> Unit): Boolean = try {
        write()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}

@Composable
internal fun rememberFolderWrites(notes: NoteRepository, snackbar: SnackbarHostState, scope: CoroutineScope): FolderWrites {
    val strings = SheafTheme.strings
    return remember(notes, snackbar, strings, scope) { FolderWrites(notes, snackbar, strings, scope) }
}
