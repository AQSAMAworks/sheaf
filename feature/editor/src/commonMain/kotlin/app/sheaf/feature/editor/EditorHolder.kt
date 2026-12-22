// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.EngineException
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * One note's editor, kept as long as its screen's entry: across rotation, a theme or language change and a
 * move between panes the note stays open and on screen, and it is let go (saved, closed, discarded when a new
 * note was left empty) only when the entry goes.
 *
 * Opening and letting go both run on the main thread, so a holder cleared while its note is still opening lets
 * the note go as soon as it arrives.
 */
internal class EditorHolder(notes: NoteRepository, id: NoteId, newNote: NewNoteStyle?) : ViewModel() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cleared = false

    private val _controller = MutableStateFlow<EditorController?>(null)

    /** The editor, once the note is open. */
    val controller: StateFlow<EditorController?> = _controller.asStateFlow()

    private val _missing = MutableStateFlow(false)

    /** The note could not be opened: it was deleted meanwhile. */
    val missing: StateFlow<Boolean> = _missing.asStateFlow()

    private val _trashed = MutableStateFlow(false)

    /** The note was moved to the trash from this editor, which has let it go. */
    val trashed: StateFlow<Boolean> = _trashed.asStateFlow()

    private val _summary = MutableStateFlow<NoteSummary?>(null)

    /**
     * The note's summary (whether it is in the trash, its tags, when it was edited), null until it has loaded. Kept
     * here rather than in the screen, so a screen made again (rotation) has it at once.
     */
    val summary: StateFlow<NoteSummary?> = _summary.asStateFlow()

    private val _vanished = MutableStateFlow(false)

    /** The note's summary was there and then wasn't: it was deleted for good while open (from the list). */
    val vanished: StateFlow<Boolean> = _vanished.asStateFlow()

    /** A locked note has been opened with the device's unlock, until the app is left for a while (see [away]). */
    var unlocked by mutableStateOf(false)

    private var left: TimeMark? = null

    /** The app went out of sight. */
    fun away() {
        left = TimeSource.Monotonic.markNow()
    }

    /** The app is back: a locked note closes again unless it was only gone a moment, as while a picture is picked. */
    fun back() {
        if (left?.let { it.elapsedNow() > LOCK_AGAIN_AFTER } == true) unlocked = false
        left = null
    }

    init {
        scope.launch {
            notes.summary(id).collect { summary ->
                if (summary == null && _summary.value != null) _vanished.value = true
                _summary.value = summary
            }
        }
        scope.launch {
            val session = try {
                notes.open(id)
            } catch (e: EngineException) {
                _missing.value = true
                return@launch
            }
            // Only read until the note's state says it is outside the trash; the screen then makes it editable, so an
            // empty note opened from the trash is never written to.
            val readOnly = _summary.value?.trashed != false
            if (cleared) session.release(discardIfEmpty = true) else _controller.value = EditorController(session, newNote, readOnly)
        }
    }

    /**
     * Runs [work] for as long as the editor lives rather than its screen, for waits that can span the screen being
     * made again (a picker open while the activity is recreated). Cancelled when the note is let go.
     */
    fun launch(work: suspend CoroutineScope.() -> Unit): Job = scope.launch(block = work)

    /** Saves, closes and moves the note to the trash. */
    fun trash() {
        _controller.value?.trash()
        _trashed.value = true
    }

    /** Lets go of the note. Safe to call more than once. */
    fun close() {
        if (cleared) return
        cleared = true
        scope.cancel()
        _controller.value?.release()
    }

    override fun onCleared() = close()
}

/** How long the app may be out of sight before a locked note asks again. */
private val LOCK_AGAIN_AFTER = 60.seconds

/**
 * The [EditorHolder] for [id]: from the screen's ViewModel store when it has one (the app gives each detail entry
 * its own), so it outlives rotation; otherwise kept in the composition and let go when it leaves.
 */
@Composable
internal fun rememberEditorHolder(notes: NoteRepository, id: NoteId, newNote: NewNoteStyle?): EditorHolder {
    val owner = LocalViewModelStoreOwner.current
    if (owner != null) {
        return viewModel(viewModelStoreOwner = owner, key = "note-editor:${id.value}") { EditorHolder(notes, id, newNote) }
    }
    val holder = remember(notes, id) { EditorHolder(notes, id, newNote) }
    DisposableEffect(holder) { onDispose { holder.close() } }
    return holder
}
