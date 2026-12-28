// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.model.BlockId
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.EngineException
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * One note's editor, kept as long as its screen's entry: across rotation, a theme or language change and a
 * move between panes the note stays open and on screen, and it is let go (saved, closed, discarded when a new
 * note was left empty) only when the entry goes.
 *
 * Opening and letting go both run on the main thread, so a holder cleared while its note is still opening lets
 * the note go as soon as it arrives.
 */
internal class EditorHolder(private val notes: NoteRepository, id: NoteId, newNote: NewNoteStyle?) : ViewModel() {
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

    private val _summary = MutableStateFlow(notes.seenSummary(id))

    /**
     * The note's summary (whether it is in the trash, its tags, when it was edited): at once if a list has just shown
     * it, otherwise null until it has loaded. Kept
     * here rather than in the screen, so a screen made again (rotation) has it at once.
     */
    val summary: StateFlow<NoteSummary?> = _summary.asStateFlow()

    private val _vanished = MutableStateFlow(false)

    /** The note's summary was there and then wasn't: it was deleted for good while open (from the list). */
    val vanished: StateFlow<Boolean> = _vanished.asStateFlow()

    /** A locked note has been opened with the device's unlock, until the app is left for a while (see [away]). */
    var unlocked by mutableStateOf(false)

    // What is open over the note stays open while the screen is made again, as when the phone is turned to see a wide
    // picture whole.
    var viewing by mutableStateOf<Viewing?>(null)
    var placing by mutableStateOf<Placing?>(null)
    var editing by mutableStateOf<PictureEditing?>(null)

    /** A file that is made and waits for its name, the picture whose caption is written, and whether the tools are being chosen. */
    var naming by mutableStateOf<NamingFile?>(null)
    var captioning by mutableStateOf<BlockId?>(null)
    var customising by mutableStateOf(false)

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

    /** The microphone, while it records into this note. */
    var recorder by mutableStateOf<VoiceRecorder?>(null)
        private set

    /** What plays this note's recordings; it falls silent when the note is let go. */
    var player: SoundPlayer? = null

    // What was said is kept even when the note is left in the middle of it, so this isn't ended with the holder.
    private val keeping = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var kept: Job? = null

    /** Records into this note with [microphone]; [onRefused] hears why when it can't. */
    fun record(microphone: VoiceRecorder, onRefused: suspend (RecordingStart) -> Unit) {
        if (recorder != null) return
        scope.launch {
            player?.stop()
            val start = try {
                microphone.start()
            } catch (gone: CancellationException) {
                // The note was left while the person was being asked: nothing may go on listening for it.
                microphone.discard()
                throw gone
            }
            if (start != RecordingStart.Started) return@launch onRefused(start)
            recorder = microphone
            Recording += this@EditorHolder
            // Over when it was discarded; when it can't get longer, it is kept.
            val last = microphone.now.first { it == null || it.full }
            if (recorder !== microphone) return@launch
            if (last != null) return@launch run { keepRecording() }
            recorder = null
            Recording -= this@EditorHolder
        }
    }

    /** Ends the recording and puts it where the caret is. */
    fun keepRecording(): Job? {
        val microphone = recorder ?: return kept?.takeIf { it.isActive }
        recorder = null
        return keeping.launch {
            try {
                microphone.finish()?.let { store(it) }
            } finally {
                Recording -= this@EditorHolder
            }
        }.also { kept = it }
    }

    /** A recording there was no room for. It waits here to be tried again, and its file stays where it is. */
    var unstored by mutableStateOf<Recorded?>(null)
        private set

    fun storeAgain() {
        val made = unstored ?: return
        unstored = null
        kept = keeping.launch { store(made) }
    }

    private suspend fun store(made: Recorded) {
        val attachment = try {
            notes.putAttachment(made.bytes, made.mimeType)
        } catch (_: EngineException) {
            unstored = made
            return
        }
        _controller.value?.takeIf { it.isOpen }?.insertRecording(BlockKind.Audio(attachment, made.durationMs, made.levels))
        made.letGo()
    }

    /** [then], once a recording still going has been put into the note. */
    private fun afterRecording(then: () -> Unit) {
        val recording = keepRecording() ?: return then()
        keeping.launch {
            recording.join()
            then()
        }
    }

    /** Saves, closes and moves the note to the trash. */
    fun trash() {
        afterRecording {
            _controller.value?.trash()
            _trashed.value = true
        }
    }

    /** Lets go of the note. Safe to call more than once. */
    fun close() {
        if (cleared) return
        cleared = true
        scope.cancel()
        val open = _controller.value ?: return
        val playing = player?.now?.value?.key?.substringBefore('/')
        if (playing != null && open.content.value.blocks.any { it.id.value == playing }) player?.stop()
        afterRecording(open::release)
    }

    override fun onCleared() = close()
}

/** The notes being recorded into: one at most, as there is one microphone. */
private val Recording = mutableSetOf<EditorHolder>()

/** Puts a recording still going into its note, for an app about to close. Called on the main thread. */
suspend fun keepRecordings() = Recording.toList().forEach { it.keepRecording()?.join() }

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
