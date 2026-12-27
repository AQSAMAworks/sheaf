// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.rememberTextMeasurer
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.step
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.model.NoteSummary
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.compose.ui.node.requireDensity

/** Notes picked up to drag: their ids, and the title the drag chip shows (with "+N" for the others). */
@Immutable
data class NoteDragPayload(val ids: List<NoteId>, val title: String)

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

    /** Files or text from another app are over the list. */
    var externalOver by mutableStateOf(false)

    /**
     * Where to draw the drag chip, for the capture harness only: on a device the platform draws the chip under the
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

/** The chip a dragged note shows: its title, and "+N" for the other notes picked with it. */
@Immutable
internal data class DragChipLook(
    val container: Color,
    val content: Color,
    val outline: Color,
    val badge: Color,
    val onBadge: Color,
    val title: TextStyle,
    val count: TextStyle,
)

/**
 * Draws the drag chip with its centre at [at], kept inside this scope's bounds: a rounded card with the note's title
 * on one line and, for several notes, a badge counting the rest. Used for the platform's drag shadow and for the
 * capture harness's stand-in, so both show the same chip.
 */
internal fun DrawScope.drawDragChip(measurer: TextMeasurer, look: DragChipLook, title: String, more: String?, at: Offset) {
    val pad = 16.dp.toPx()
    val height = 48.dp.toPx()
    val maxText = 220.dp.toPx()
    val text = measurer.measure(title, look.title, maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = maxText.toInt()))
    val badge = more?.let { measurer.measure(it, look.count, maxLines = 1) }
    val badgeSize = 28.dp.toPx()
    val badgeWidth = badge?.let { maxOf(badgeSize, it.size.width + 14.dp.toPx()) } ?: 0f
    val width = pad + text.size.width + (if (badge != null) 10.dp.toPx() + badgeWidth else 0f) + pad
    val left = (at.x - width / 2).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
    val top = (at.y - height / 2).coerceIn(0f, (size.height - height).coerceAtLeast(0f))
    val radius = CornerRadius(height / 2)
    // A soft shadow under the chip, so it reads as lifted off the list.
    drawRoundRect(Color.Black.copy(alpha = 0.18f), Offset(left, top + 3.dp.toPx()), Size(width, height), radius)
    drawRoundRect(look.container, Offset(left, top), Size(width, height), radius)
    drawRoundRect(look.outline, Offset(left, top), Size(width, height), radius, style = Stroke(1.5.dp.toPx()))
    drawText(text, color = look.content, topLeft = Offset(left + pad, top + (height - text.size.height) / 2))
    if (badge != null) {
        val bx = left + pad + text.size.width + 10.dp.toPx()
        val by = top + (height - badgeSize) / 2
        drawRoundRect(look.badge, Offset(bx, by), Size(badgeWidth, badgeSize), CornerRadius(badgeSize / 2))
        drawText(badge, color = look.onBadge, topLeft = Offset(bx + (badgeWidth - badge.size.width) / 2, by + (badgeSize - badge.size.height) / 2))
    }
}

/** What a note row needs to start a drag. */
internal class NoteDragCallbacks(
    /** The notes to drag, picked as the drag starts (the selection when the row is in it, else the row's note). */
    val payload: () -> NoteDragPayload?,
    /** Starts reading the notes' Markdown, so the text is ready by the time the finger moves. */
    val prepare: (List<NoteId>) -> Deferred<String>,
    /** The platform's data for [text]: plain text other apps can take, and an end callback. */
    val transfer: (text: String, label: String) -> DragAndDropTransferData,
    val drawChip: DrawScope.(NoteDragPayload, Offset) -> Unit,
    /** Runs just before the platform drag is asked for, so drop targets know what is coming. */
    val onStart: (NoteDragPayload) -> Unit,
    /** Runs when the platform turned the drag down after all. */
    val onCancel: () -> Unit,
    /** Whether a hold carries the note about in its list instead, which hands it over once it is taken out (see [NoteDragOut]). */
    val staysInList: () -> Boolean = { false },
)

/** Starts the platform's drag of a note that was being carried about in its list, from the box around the list. */
internal class NoteDragOut {
    internal var node: NoteDragOutNode? = null

    /** Goes on with the drag at [at], with the notes and what draws them from [callbacks]. */
    fun start(callbacks: NoteDragCallbacks, at: Offset) {
        val node = node ?: return
        val payload = callbacks.payload() ?: return
        // The finger is on its way: there is no time to read the note's text, so its title stands for it outside the app.
        node.start(callbacks, payload, payload.title, at)
    }
}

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
            // The chip is drawn centred in a box the platform places under the finger or pointer.
            val box = with(requireDensity()) { Size(ChipBoxWidth.toPx(), ChipBoxHeight.toPx()) }
            val centre = Offset(box.width / 2, box.height / 2)
            val started = startDragAndDropTransfer(callbacks.transfer(text, payload.title), box) { callbacks.drawChip(this, payload, centre) }
            if (!started) callbacks.onCancel()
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
                val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                if (callbacks.staysInList()) return@awaitEachGesture
                // Read the note while the finger rests, so the drag can carry its text.
                prepared = callbacks.payload()?.let { callbacks.prepare(it.ids) }
                var at: Offset? = null
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == held.id } ?: break
                    if (!change.pressed) break
                    // Held still, the list mustn't scroll from under the finger either.
                    change.consume()
                    if ((change.position - held.position).getDistance() > viewConfiguration.touchSlop) {
                        at = change.position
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
            // and the title otherwise.
            val text = prepared?.takeIf { it.isCompleted && !it.isCancelled }?.let { runCatching { it.getCompleted() }.getOrNull() } ?: payload.title
            drag.start(callbacks, payload, text, start)
        }
    }
}

/** The box the platform's drag chip is drawn in: room for the widest chip, its shadow and its badge. */
private val ChipBoxWidth = 320.dp
private val ChipBoxHeight = 64.dp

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

/** Whether a file name looks like text a note can be made from. */
internal fun isNoteFile(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".md") || lower.endsWith(".markdown") || lower.endsWith(".txt") || lower.endsWith(".text")
}

/** The most text a dropped file brings in, so a huge file doesn't stall the import. */
internal const val MAX_DROPPED_CHARS = 1_000_000

/**
 * How the notes of a list start a drag: the note under the finger, or the whole selection when it is part of it,
 * with the chip in the scheme's colours. Null where the shell has no drag state (nothing drags then).
 */
@Composable
internal fun rememberNoteDrag(notes: NoteRepository, state: NotesPaneState, list: List<NoteSummary>, staysInList: (NoteId) -> Boolean): ((NoteSummary) -> NoteDragCallbacks)? {
    val drag = LocalLibraryDrag.current ?: return null
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val strings = SheafTheme.strings
    val look = rememberDragChipLook()
    val current by rememberUpdatedState(list)
    val stays by rememberUpdatedState(staysInList)
    return remember(drag, scope, measurer, strings, look, notes, state) {
        { note ->
            NoteDragCallbacks(
                payload = {
                    val picked = state.selection
                    val ids = if (note.id in picked) current.filter { it.id in picked }.map { it.id }.ifEmpty { listOf(note.id) } else listOf(note.id)
                    NoteDragPayload(ids, noteName(note, strings))
                },
                prepare = { ids ->
                    // A locked note moves between folders like any other, but its words don't leave with it.
                    val open = ids.filterNot { id -> current.any { it.id == id && it.details.locked } }
                    scope.prepareMarkdown(ids) { if (open.isEmpty()) note.headline.ifBlank { strings.untitled } else notes.exportMarkdown(open) }
                },
                transfer = { text, label -> noteTransferData(text, label, onEnd = drag::end) },
                drawChip = { payload, at -> drawDragChip(measurer, look, payload.title, dragMore(payload, strings), at) },
                onStart = { payload ->
                    drag.payload = payload
                    drag.haptics?.threshold()
                },
                onCancel = drag::end,
                staysInList = { stays(note.id) },
            )
        }
    }
}

/** "+N" for the notes dragged along with the first, or null for one. */
internal fun dragMore(payload: NoteDragPayload, strings: SheafStrings): String? =
    (payload.ids.size - 1).takeIf { it > 0 }?.let(strings::moreTags)

/** The drag chip's colours and type: a lifted surface with the primary colour's badge. */
@Composable
internal fun rememberDragChipLook(): DragChipLook {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    return remember(colors, type) {
        DragChipLook(
            container = colors.surfaceContainerHighest,
            content = colors.onSurface,
            outline = colors.primary,
            badge = colors.primary,
            onBadge = colors.onPrimary,
            title = type.titleSmall,
            count = type.labelMedium,
        )
    }
}

/**
 * The chip the capture harness draws where [LibraryDragState.previewAt] says, standing in for the platform's own
 * drag shadow (which a screenshot of the window can't show).
 */
@Composable
fun DragPreviewLayer(modifier: Modifier = Modifier) {
    val drag = LocalLibraryDrag.current ?: return
    val at = drag.previewAt ?: return
    val payload = drag.payload ?: return
    val measurer = rememberTextMeasurer()
    val look = rememberDragChipLook()
    val strings = SheafTheme.strings
    Canvas(modifier.fillMaxSize()) { drawDragChip(measurer, look, payload.title, dragMore(payload, strings), at) }
}
