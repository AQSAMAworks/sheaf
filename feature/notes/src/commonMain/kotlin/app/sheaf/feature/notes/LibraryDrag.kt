// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import coil3.request.ImageRequest
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.rememberTextMeasurer
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.step
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.model.NoteSummary
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropSourceModifierNode
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.text.TextMeasurer
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.compose.ui.node.requireDensity

/** Notes picked up to drag: their ids, the held one first, what that one is called, and what all of them are ([titles]). */
@Immutable
data class NoteDragPayload(val ids: List<NoteId>, val title: String, val titles: List<String> = listOf(title)) {
    /** What stands for the notes outside the app when there was no time to read them. */
    internal val named: String get() = titles.joinToString("\n")
}

/** Where dragged notes can land. */
sealed interface DropKey {
    data class Folder(val id: FolderId) : DropKey

    /** Pins them. */
    data object Pinned : DropKey

    /** Takes them out of every folder. */
    data object Unfiled : DropKey

    /** Moves them to the trash, with Undo. */
    data object Trash : DropKey

    /** The start edge of a phone's list: opens the drawer, so the folders are in reach. */
    data object DrawerEdge : DropKey

    /** The rest of the page beside the drawer: shuts it again. */
    data object Page : DropKey

    /** The rail's Folders & tags: opens the drawer over the rail. */
    data object RailFolders : DropKey
}

/**
 * The library's drag and drop, shared by the list and the drawer or rail: what is being dragged, the target it
 * is over (which lights up), and what a drop does ([onDrop], set by the shell). The platform carries the drag
 * itself, so notes can also leave the app as Markdown text; this only knows the part inside it.
 */
@Stable
class LibraryDragState {
    /** Notes dragged from the list right now; null when nothing (or something from another app) is dragged. */
    var payload by mutableStateOf<NoteDragPayload?>(null)

    /** The target the dragged notes are over. */
    var hovered by mutableStateOf<DropKey?>(null)

    /** A note is being carried about in its list, and could be taken out of it. */
    var lifted by mutableStateOf(false)

    /** How near a carried note is to the edge the folders are behind, 0 to 1, and how far down the window its finger is. */
    var nearing by mutableFloatStateOf(0f)
    var fingerY by mutableFloatStateOf(Float.NaN)

    /** Where the notes are in the window once the platform carries them, as long as it is over one of the app's targets. */
    var finger by mutableStateOf<Offset?>(null)

    /** How the notes that may be dragged look in the small, from the list they are in. */
    internal var minis by mutableStateOf<Map<NoteId, MiniNote>>(emptyMap())

    /** Files or text from another app are over the list. */
    var externalOver by mutableStateOf(false)

    /**
     * Where to draw the dragged notes, for the capture harness only: on a device the platform draws them under the
     * finger or pointer, outside the app's own drawing.
     */
    var previewAt by mutableStateOf<Offset?>(null)

    /** What a drop on a target does. */
    var onDrop: (NoteDragPayload, DropKey) -> Unit = { _, _ -> }

    /** Haptics for the drop, from the shell's composition. */
    var haptics: HapticFeedback? = null

    fun end() {
        lifted = false
        nearing = 0f
        fingerY = Float.NaN
        finger = null
        payload = null
        hovered = null
        externalOver = false
    }
}

/** The library's drag state, provided by the shell; without it nothing drags. */
val LocalLibraryDrag = compositionLocalOf<LibraryDragState?> { null }

/**
 * Makes this a place notes can be dropped on: it lights up while they are over it ([LibraryDragState.hovered]
 * equals [key]) and hands them to [LibraryDragState.onDrop]. [onHover] runs as they arrive (to open the drawer).
 * Only notes dragged from the library count; text from other apps passes by. It must be on the page before a drag begins and
 * stay there: the platform tells a drag only to the targets it found at its start.
 */
@Composable
fun Modifier.noteDropTarget(key: DropKey, onHover: () -> Unit = {}): Modifier {
    val drag = LocalLibraryDrag.current ?: return this
    val hover by rememberUpdatedState(onHover)
    val target = remember(drag, key) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                drag.hovered = key
                drag.finger = event.placeInRoot()
                drag.haptics?.step()
                hover()
            }

            // Something may have moved under the finger, or away from it, since it came.
            override fun onMoved(event: DragAndDropEvent) {
                if (drag.hovered != key) drag.hovered = key
                drag.finger = event.placeInRoot()
            }

            override fun onExited(event: DragAndDropEvent) {
                if (drag.hovered == key) drag.hovered = null
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                val payload = drag.payload ?: return false
                if (key == DropKey.DrawerEdge || key == DropKey.Page || key == DropKey.RailFolders) return false
                drag.haptics?.confirm()
                drag.onDrop(payload, key)
                drag.end()
                return true
            }

            override fun onEnded(event: DragAndDropEvent) {
                if (drag.hovered == key) drag.hovered = null
            }
        }
    }
    return dragAndDropTarget(shouldStartDragAndDrop = { drag.payload != null }, target = target)
}

/** Whether the drag is over [key], for the target's highlight. */
@Composable
fun isDropHovered(key: DropKey): Boolean = LocalLibraryDrag.current?.hovered == key

/** What a note row needs to start a drag. */
internal class NoteDragCallbacks(
    /** The notes to drag, picked as the drag starts (the selection when the row is in it, else the row's note). */
    val payload: () -> NoteDragPayload?,
    /** Starts reading the notes' Markdown, so the text is ready by the time the finger moves. */
    val prepare: (List<NoteId>) -> Deferred<String>,
    /** The platform's data for [text]: plain text other apps can take, and an end callback. */
    val transfer: (text: String, label: String) -> DragAndDropTransferData,
    val draw: DrawScope.(NoteDragPayload, Offset) -> Unit,
    /** Runs just before the platform drag is asked for, so drop targets know what is coming. */
    val onStart: (NoteDragPayload) -> Unit,
    /** Runs when the platform turned the drag down after all. */
    val onCancel: () -> Unit,
    /** Whether a hold carries the note about in its list instead, which hands it over once it is taken out (see [NoteDragOut]). */
    val staysInList: () -> Boolean = { false },
    /** How many times a note has been picked by a hold on it (see [NotePress]). */
    val holds: () -> Int = { 0 },
)

/** Starts the platform's drag of a note that was being carried about in its list, from the box around the list. */
internal class NoteDragOut {
    internal var node: NoteDragOutNode? = null

    private var reading: Pair<List<NoteId>, Deferred<String>>? = null

    /** The notes of [callbacks] are held and may be on their way out: reads their text, so that it is there by then. */
    fun prepare(callbacks: NoteDragCallbacks) {
        reading?.second?.cancel()
        reading = callbacks.payload()?.let { it.ids to callbacks.prepare(it.ids) }
    }

    /** Goes on with the drag at [at], with the notes and what draws them from [callbacks]. */
    fun start(callbacks: NoteDragCallbacks, at: Offset) {
        val node = node ?: return
        val payload = callbacks.payload() ?: return
        val text = reading?.takeIf { it.first.toSet() == payload.ids.toSet() }?.second
        reading = null
        // The platform's drag starts now, so what isn't read by now goes by its name outside the app.
        node.start(callbacks, payload, text.ready() ?: payload.named, at)
    }
}

/** What was read by now, or null. */
private fun Deferred<String>?.ready(): String? = this?.takeIf { it.isCompleted && !it.isCancelled }?.let { runCatching { it.getCompleted() }.getOrNull() }

internal fun Modifier.noteDragOut(out: NoteDragOut): Modifier = this then NoteDragOutElement(out)

private data class NoteDragOutElement(val out: NoteDragOut) : ModifierNodeElement<NoteDragOutNode>() {
    override fun create() = NoteDragOutNode(out)

    override fun update(node: NoteDragOutNode) {
        if (node.out?.node === node) node.out?.node = null
        node.out = out
        out.node = node
    }
}

/** The platform's drag, started when it is told to. */
internal class NoteDragOutNode(var out: NoteDragOut? = null) : DelegatingNode() {
    private var pending: Triple<NoteDragCallbacks, NoteDragPayload, String>? = null

    private val source = delegate(
        DragAndDropSourceModifierNode { offset ->
            val (callbacks, payload, text) = pending ?: return@DragAndDropSourceModifierNode
            pending = null
            // The finger or pointer is at the middle of the box, and the notes hang over it.
            val box = with(requireDensity()) { Size(StackBox.width.toPx(), StackBox.height.toPx()) }
            val centre = Offset(box.width / 2, box.height / 2)
            val started = startDragAndDropTransfer(callbacks.transfer(text, payload.title), box) { callbacks.draw(this, payload, centre) }
            if (!started) {
                LastHold.refused()
                callbacks.onCancel()
            }
        },
    )

    override fun onAttach() {
        out?.node = this
    }

    override fun onDetach() {
        if (out?.node === this) out?.node = null
    }

    fun start(callbacks: NoteDragCallbacks, payload: NoteDragPayload, text: String, at: Offset) {
        pending = Triple(callbacks, payload, text)
        // Targets accept only while a payload is set, and they are asked as the drag starts: set it first.
        callbacks.onStart(payload)
        source.requestDragAndDropTransfer(at)
    }
}

/**
 * Lets a note row be dragged: on a touch screen by a long press and then a move (a long press let go where it is
 * still picks the note, as before), with a mouse by pressing and moving. The drag is the platform's, so the row can
 * be dropped on a folder in the drawer or rail, or outside the app as Markdown.
 */
internal fun Modifier.noteDragSource(enabled: Boolean, callbacks: NoteDragCallbacks): Modifier =
    if (!enabled) this else this then NoteDragElement(callbacks)

private class NoteDragElement(val callbacks: NoteDragCallbacks) : ModifierNodeElement<NoteDragNode>() {
    override fun create() = NoteDragNode(callbacks)

    override fun update(node: NoteDragNode) {
        node.callbacks = callbacks
    }

    override fun equals(other: Any?) = other is NoteDragElement && other.callbacks === callbacks

    override fun hashCode() = callbacks.hashCode()
}

@OptIn(ExperimentalCoroutinesApi::class)
private class NoteDragNode(var callbacks: NoteDragCallbacks) : DelegatingNode() {
    private val drag = delegate(NoteDragOutNode())

    init {
        delegate(SuspendingPointerInputModifierNode { detect() })
    }

    private suspend fun PointerInputScope.detect() {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var prepared: Deferred<String>? = null
            val start: Offset? = if (down.type == PointerType.Mouse) {
                // Start reading at the press, so the text is there by the time the pointer has moved.
                prepared = callbacks.payload()?.let { callbacks.prepare(it.ids) }
                awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }?.position
            } else {
                // Whoever carries it about in the list follows this press, and says how it went.
                if (callbacks.staysInList()) return@awaitEachGesture
                val press = NotePress(down, callbacks.holds)
                if (!with(press) { isHeld { it.x in 0f..size.width.toFloat() && it.y in 0f..size.height.toFloat() } }) return@awaitEachGesture
                // Read the note while the finger rests, so the drag can carry its text.
                prepared = callbacks.payload()?.let { callbacks.prepare(it.ids) }
                var at: Offset? = null
                while (true) {
                    // A finger that lifts is used up by the row it held, and a touch the system takes away is so from the start.
                    val taken = awaitPointerEvent(PointerEventPass.Initial).changes.none { it.id == down.id && (it.pressed || !it.isConsumed) }
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) {
                        press.end(if (change == null || taken) HoldEnd.Stopped else HoldEnd.LetGo, density)
                        break
                    }
                    // Held still, the list mustn't scroll from under the finger either.
                    change.consume()
                    if ((change.position - press.at).getDistance() > viewConfiguration.touchSlop) {
                        at = change.position
                        press.end(HoldEnd.TakenOut, density)
                        break
                    }
                }
                at
            }
            if (start == null) {
                prepared?.cancel()
                return@awaitEachGesture
            }
            val payload = callbacks.payload() ?: return@awaitEachGesture
            // The platform's drag has to start while the gesture is live, so it takes the text if it is read by now,
            // and the titles otherwise.
            val text = prepared.ready() ?: payload.named
            drag.start(callbacks, payload, text, start)
        }
    }
}

/** Starts reading Markdown for [ids] in [scope]. */
internal fun CoroutineScope.prepareMarkdown(ids: List<NoteId>, read: suspend (List<NoteId>) -> String): Deferred<String> = async { read(ids) }

/** Reads what another app dropped: text as it is, and Markdown or text files by their content. */
interface DropReader {
    /** Whether the drag carries something that can become notes. */
    fun accepts(event: DragAndDropEvent): Boolean

    /** The texts dropped, read off the main thread; null when there is nothing to read. */
    fun read(event: DragAndDropEvent): (suspend () -> List<String>)?
}

@Composable
internal expect fun rememberDropReader(): DropReader

/** Where the platform says the finger is, in the window's own pixels; null when it doesn't. */
internal expect fun DragAndDropEvent.placeInRoot(): Offset?

/** The platform's drag data for a note's [text], labelled [label]. */
internal expect fun noteTransferData(text: String, label: String, onEnd: () -> Unit): DragAndDropTransferData

/** Asks for a picture that a canvas without the graphics chip can draw too, as the platform's own picture of a drag may be. */
internal expect fun ImageRequest.Builder.drawnAnywhere(): ImageRequest.Builder

/** Whether a file name looks like text a note can be made from. */
internal fun isNoteFile(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".md") || lower.endsWith(".markdown") || lower.endsWith(".txt") || lower.endsWith(".text")
}

/** The most text a dropped file brings in, so a huge file doesn't stall the import. */
internal const val MAX_DROPPED_CHARS = 1_000_000

/**
 * How the notes of a list start a drag: the note under the finger, or the whole selection when it is part of it, drawn as
 * a stack of small notes. [onGather] hears of several about to go. Null where the shell has no drag state (nothing drags then).
 */
@Composable
internal fun rememberNoteDrag(notes: NoteRepository, state: NotesPaneState, list: List<NoteSummary>, staysInList: (NoteId) -> Boolean, onGather: (List<NoteId>) -> Unit = {}): ((NoteSummary) -> NoteDragCallbacks)? {
    val drag = LocalLibraryDrag.current ?: return null
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val strings = SheafTheme.strings
    val look = rememberStackLook()
    val gather by rememberUpdatedState(onGather)
    val current by rememberUpdatedState(list)
    val stays by rememberUpdatedState(staysInList)
    return remember(drag, scope, measurer, strings, look, notes, state) {
        { note ->
            NoteDragCallbacks(
                payload = {
                    val picked = state.selection
                    val ids = if (note.id in picked) listOf(note.id) + current.filter { it.id in picked && it.id != note.id }.map { it.id } else listOf(note.id)
                    val known = current.associateBy { it.id }
                    NoteDragPayload(ids, noteName(note, strings), ids.mapNotNull { known[it] }.map { noteName(it, strings) })
                },
                prepare = { ids ->
                    // A locked note moves between folders like any other, but its words don't leave with it.
                    val open = ids.filterNot { id -> current.any { it.id == id && it.details.locked } }
                    scope.prepareMarkdown(ids) { if (open.isEmpty()) note.headline.ifBlank { strings.untitled } else notes.shareMarkdown(open) }
                },
                transfer = { text, label -> noteTransferData(text, label, onEnd = drag::end) },
                draw = { payload, at -> drawPayload(measurer, look, drag.minis, payload, at) },
                onStart = { payload ->
                    drag.payload = payload
                    drag.haptics?.threshold()
                    if (payload.ids.size > 1) gather(payload.ids)
                },
                onCancel = drag::end,
                staysInList = { stays(note.id) },
                holds = { state.holds },
            )
        }
    }
}

/**
 * The stack the capture harness draws where [LibraryDragState.previewAt] says, standing in for the platform's own
 * drag shadow (which a screenshot of the window can't show).
 */
@Composable
fun DragPreviewLayer(modifier: Modifier = Modifier) {
    val drag = LocalLibraryDrag.current ?: return
    val at = drag.previewAt ?: return
    val payload = drag.payload ?: return
    val measurer = rememberTextMeasurer()
    val look = rememberStackLook()
    Canvas(modifier.fillMaxSize()) { drawPayload(measurer, look, drag.minis, payload, at) }
}

/** The notes of [payload] as a stack; one whose look isn't known is only its title. */
private fun DrawScope.drawPayload(measurer: TextMeasurer, look: StackLook, minis: Map<NoteId, MiniNote>, payload: NoteDragPayload, at: Offset) {
    val held = minis[payload.ids.firstOrNull()] ?: MiniNote(payload.title, "", look.card, null)
    drawNoteStack(measurer, look, (listOf(held) + payload.ids.drop(1).mapNotNull(minis::get)).take(STACK_CARDS), payload.ids.size, at)
}
