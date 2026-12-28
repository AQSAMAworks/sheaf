// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.noteWash
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import okio.Path.Companion.toPath

/** A note in the small, as a finger carries it: its name, the start of its text, and its picture if it has one. */
@Immutable
class MiniNote internal constructor(internal val name: String, internal val words: String, internal val ground: Color, internal val picture: Painter?)

/** What the small notes are drawn with. */
@Immutable
internal data class StackLook(
    val card: Color,
    val ink: Color,
    val quiet: Color,
    val outline: Color,
    val badge: Color,
    val onBadge: Color,
    val name: TextStyle,
    val words: TextStyle,
    val count: TextStyle,
)

@Composable
internal fun rememberStackLook(): StackLook {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val card = SheafTheme.extras.listContainer
    val page = LocalLayoutDirection.current
    return remember(colors, type, card, page) {
        StackLook(
            card = card,
            ink = colors.onSurface,
            quiet = colors.onSurfaceVariant,
            outline = colors.outlineVariant,
            badge = colors.primary,
            onBadge = colors.onPrimary,
            name = type.titleSmall.ownWay(page),
            words = type.labelSmall.ownWay(page),
            count = type.labelLarge,
        )
    }
}

/** The notes of [list] that may be picked up next, in the small; their pictures are read before a drag needs them. */
@Composable
internal fun rememberMiniNotes(notes: NoteRepository, list: List<NoteSummary>): Map<NoteId, MiniNote> {
    val strings = SheafTheme.strings
    val context = LocalPlatformContext.current
    val px = with(LocalDensity.current) { MiniSize.width.roundToPx() }
    val minis = LinkedHashMap<NoteId, MiniNote>()
    list.take(MOST_READY).forEach { note ->
        key(note.id) {
            val hash = note.thumbnail
            val path by produceState<String?>(null, hash) { value = hash?.let { runCatching { notes.attachmentPath(it) }.getOrNull() } }
            val painter = path?.let { at -> rememberAsyncImagePainter(remember(at, px) { ImageRequest.Builder(context).data(at.toPath()).size(px).drawnAnywhere().build() }) }
            val ground = noteWash(washColor(note))
            val name = noteName(note, strings)
            val words = if (note.details.locked) "" else rowPreview(note.underHeadline, note.tags)
            minis[note.id] = remember(name, words, ground, painter) { MiniNote(name, words, ground, painter) }
        }
    }
    return minis
}

/** How many picked notes have their pictures ready to be carried. */
private const val MOST_READY = 8

/** How a card lies in the stack: how far from the middle in dp, and how far turned. The first is on top. */
private val Lie = listOf(Offset(0f, 0f) to 0f, Offset(9f, 3f) to 6f, Offset(-10f, 1f) to -7f, Offset(4f, -7f) to 12f)

/** How many cards of a stack show; the badge counts them all. */
internal val STACK_CARDS = Lie.size

/** A small note's size, and how far over the finger the middle of a stack is, so the hand doesn't hide it. */
internal val MiniSize = androidx.compose.ui.unit.DpSize(136.dp, 96.dp)
internal val StackLift = 58.dp

/** The box a platform's drag needs to draw a stack in, with the finger at its middle. */
internal val StackBox = androidx.compose.ui.unit.DpSize(232.dp, 264.dp)

/**
 * The notes in a hand: [notes] with the held one first, [count] of them all told, with the finger at [at]. [from] is where
 * each lay on the page and [gathered] how far they have come from there, 0 to 1.
 */
internal fun DrawScope.drawNoteStack(
    measurer: TextMeasurer,
    look: StackLook,
    notes: List<MiniNote>,
    count: Int,
    at: Offset,
    gathered: Float = 1f,
    from: List<Rect?> = emptyList(),
    alpha: Float = 1f,
    /** The held note too, or only those on their way to it. */
    held: Boolean = true,
) {
    if (alpha <= 0f) return
    val mini = Size(MiniSize.width.toPx(), MiniSize.height.toPx())
    val lift = StackLift.toPx()
    // Kept on the page, as far as there is room.
    val middle = Offset(
        at.x.coerceIn(minOf(mini.width / 2, size.width / 2), maxOf(size.width - mini.width / 2, size.width / 2)),
        (at.y - lift).coerceAtLeast(mini.height * .6f),
    )
    for (i in notes.indices.reversed()) {
        if (i == 0 && !held) continue
        val start = from.getOrNull(i)
        // Those further away set off at once with the others and come in after them.
        val p = if (start == null) gathered else gathered.coerceIn(0f, 1.1f)
        // A note that was off the page comes out from under the others.
        if (start == null && i > 0 && gathered < .5f) continue
        val (off, turn) = Lie[i % Lie.size]
        val place = middle + Offset(off.x.dp.toPx(), off.y.dp.toPx())
        val centre = if (start == null) place else lerp(start.center, place, p)
        val grown = if (start == null) 1f else (start.width.coerceAtMost(size.width * .7f) / mini.width).let { it + (1f - it) * p }
        withTransform({
            translate(centre.x - mini.width / 2, centre.y - mini.height / 2)
            rotate(turn * p, Offset(mini.width / 2, mini.height / 2))
            scale(grown, grown, Offset(mini.width / 2, mini.height / 2))
        }) { drawMiniNote(measurer, look, notes[i], mini, alpha) }
    }
    if (count > 1 && held) {
        val text = measurer.measure(count.toString(), look.count, maxLines = 1)
        val tall = 28.dp.toPx()
        val wide = maxOf(tall, text.size.width + 16.dp.toPx())
        val end = if (layoutDirection == LayoutDirection.Rtl) -1 else 1
        val pop = ((gathered - .35f) / .65f).coerceIn(0f, 1.2f)
        val corner = middle + Offset(end * mini.width / 2, -mini.height / 2)
        scale(pop, pop, corner) {
            val left = corner - Offset(wide / 2, tall / 2)
            val ring = 2.dp.toPx()
            drawRoundRect(look.card, left - Offset(ring, ring), Size(wide + ring * 2, tall + ring * 2), CornerRadius(tall), alpha = alpha)
            drawRoundRect(look.badge, left, Size(wide, tall), CornerRadius(tall / 2), alpha = alpha)
            drawText(text, color = look.onBadge, topLeft = left + Offset((wide - text.size.width) / 2, (tall - text.size.height) / 2), alpha = alpha)
        }
    }
}

private fun lerp(a: Offset, b: Offset, t: Float) = a + (b - a) * t

/** One small note, in the box [size] from the origin on. */
private fun DrawScope.drawMiniNote(measurer: TextMeasurer, look: StackLook, note: MiniNote, size: Size, alpha: Float) {
    val round = CornerRadius(16.dp.toPx())
    val card = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), round)) }
    // Two soft shadows, one close and one wide, so the card lies off the page in light and in dark.
    for ((down, spread, dark) in listOf(Triple(1f, 1f, .10f), Triple(3f, 2.5f, .07f), Triple(6f, 5f, .05f))) {
        drawRoundRect(Color.Black, Offset(-spread.dp.toPx(), (down - spread).dp.toPx()), Size(size.width + 2 * spread.dp.toPx(), size.height + 2 * spread.dp.toPx()), CornerRadius(round.x + spread.dp.toPx()), alpha = dark * alpha)
    }
    drawPath(card, note.ground, alpha = alpha)
    val pad = 12.dp.toPx()
    val room = Constraints(maxWidth = (size.width - pad * 2).toInt().coerceAtLeast(1))
    val rtl = layoutDirection == LayoutDirection.Rtl
    fun start(width: Int) = if (rtl) size.width - pad - width else pad
    val picture = note.picture?.takeIf { it.intrinsicSize.isSpecified && it.intrinsicSize.width > 0f && it.intrinsicSize.height > 0f }
    if (picture != null) {
        val whole = picture.intrinsicSize
        val by = maxOf(size.width / whole.width, size.height / whole.height)
        val drawn = Size(whole.width * by, whole.height * by)
        clipPath(card) {
            translate((size.width - drawn.width) / 2, (size.height - drawn.height) / 2) { with(picture) { draw(drawn, alpha) } }
            drawRect(Brush.verticalGradient(.35f to Color.Transparent, 1f to Color.Black.copy(alpha = .72f), endY = size.height), size = size, alpha = alpha)
        }
        val name = measurer.measure(note.name, look.name, maxLines = 2, overflow = TextOverflow.Ellipsis, constraints = room, layoutDirection = layoutDirection)
        drawText(name, color = Color.White, topLeft = Offset(start(name.size.width), size.height - pad - name.size.height), alpha = alpha)
    } else {
        val name = measurer.measure(note.name, look.name, maxLines = 2, overflow = TextOverflow.Ellipsis, constraints = room, layoutDirection = layoutDirection)
        drawText(name, color = look.ink, topLeft = Offset(start(name.size.width), pad), alpha = alpha)
        val top = pad + name.size.height + 4.dp.toPx()
        val left = size.height - pad * .7f - top
        if (note.words.isNotBlank() && left > 0f) {
            val lines = (left / (look.words.lineHeight.takeIf { it.isSp }?.toPx() ?: 16.dp.toPx())).toInt()
            if (lines > 0) {
                val words = measurer.measure(note.words, look.words, maxLines = lines, overflow = TextOverflow.Ellipsis, constraints = room, layoutDirection = layoutDirection)
                drawText(words, color = look.quiet, topLeft = Offset(start(words.size.width), top), alpha = alpha)
            }
        }
    }
    drawPath(card, look.outline, alpha = alpha, style = Stroke(1.dp.toPx()))
}

/**
 * Several notes coming together under a finger, drawn over their list. While the app carries them itself the stack goes
 * with the finger ([carry]); when the platform does, which draws the stack where the finger is, only the others are seen on
 * their way there.
 */
@Stable
internal class Gathering {
    var notes by mutableStateOf<List<NoteId>>(emptyList())
        private set
    var from: List<Rect?> = emptyList()
        private set
    var at by mutableStateOf(Offset.Zero)
        private set

    /** Whether the platform draws the stack itself. */
    var handed by mutableStateOf(false)
        private set
    internal var come by mutableStateOf(Animatable(0f))
        private set

    /** Where the stack is let go into, once it is. */
    internal var into by mutableStateOf<Rect?>(null)
        private set

    fun begin(notes: List<NoteId>, from: List<Rect?>, at: Offset, handed: Boolean) {
        this.from = from
        this.at = at
        this.handed = handed
        into = null
        come = Animatable(0f)
        this.notes = notes
    }

    fun carry(to: Offset) {
        at = to
    }

    /** Lets go: the stack settles into [place] and is gone. */
    fun settle(place: Rect?) {
        if (place == null) end() else into = place
    }

    fun end() {
        notes = emptyList()
        into = null
    }
}

@Composable
internal fun GatheringLayer(gathering: Gathering, minis: Map<NoteId, MiniNote>, modifier: Modifier = Modifier) {
    val notes = gathering.notes
    if (notes.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val look = rememberStackLook()
    val gone = remember(notes) { Animatable(0f) }
    LaunchedEffect(notes) {
        gathering.come.animateTo(1f, spring(dampingRatio = .78f, stiffness = 260f))
        if (gathering.handed) gathering.end()
    }
    val into = gathering.into
    LaunchedEffect(into) {
        if (into == null) return@LaunchedEffect
        gone.animateTo(1f, spring(dampingRatio = 1f, stiffness = 700f))
        gathering.end()
    }
    // Let go, they are picked no more, and still have to be seen on their way down.
    val known = remember(notes) { HashMap<NoteId, MiniNote>() }
    known.putAll(minis)
    Canvas(modifier) {
        val shown = notes.mapNotNull { id -> known[id]?.let { id to it } }
        val from = shown.map { (id, _) -> gathering.from.getOrNull(notes.indexOf(id)) }
        val come = gathering.come.value
        val left = gone.value
        val at = into?.let { lerp(gathering.at, it.center + Offset(0f, StackLift.toPx()), left) } ?: gathering.at
        val fade = if (gathering.handed) 1f - ((come - .7f) / .3f).coerceIn(0f, 1f) else 1f - left
        val shrink = 1f - .35f * left
        scale(shrink, shrink, at - Offset(0f, StackLift.toPx())) {
            drawNoteStack(measurer, look, shown.map { it.second }.take(MOST_READY), notes.size, at, come, from, alpha = fade, held = !gathering.handed)
        }
    }
}
