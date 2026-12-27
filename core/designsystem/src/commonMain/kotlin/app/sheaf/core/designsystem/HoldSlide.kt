// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.motion.animateFloatAsState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One thing a held finger can choose by sliding over it and letting go. [opens] is told to open what lies behind it (a menu)
 * when the finger rests on it, and to shut it when the finger goes elsewhere.
 */
@Stable
class SlideSpot internal constructor(internal val inMenu: Boolean) {
    internal var label: String? = null
    internal var enabled = true
    internal var run: () -> Unit = {}
    internal var opens: ((Boolean) -> Unit)? = null
    internal var at: LayoutCoordinates? = null
}

/**
 * Hold, slide, let go: a finger that is held on a group of buttons, or on a button with a menu, goes on to choose without being
 * lifted. What is under it lights up with a tick, a button with a menu opens it when the finger rests there, and letting go
 * chooses. Letting go anywhere else chooses nothing. A tap stays a tap.
 *
 * [holdSlides] goes on what is held, [slideSpot] on each choice in it. A [SheafMenu] and its [SheafMenuItem]s take part by
 * themselves.
 */
@Stable
class HoldSlide {
    private val spots = ArrayList<SlideSpot>()

    /** The finger is choosing. */
    var active by mutableStateOf(false)
        private set

    /** What would be chosen if the finger let go now. */
    var over by mutableStateOf<SlideSpot?>(null)
        private set

    /** The spot whose menu the finger opened. */
    private var opened: SlideSpot? = null
    internal var menu: LayoutCoordinates? = null

    /** Where the finger is on the screen, and where it was when something opened under it: until it moves, it chooses nothing there. */
    internal var finger by mutableStateOf(Offset.Zero)
        private set
    private var settled: Offset? = null

    internal fun add(spot: SlideSpot) {
        spots += spot
    }

    internal fun remove(spot: SlideSpot) {
        spots -= spot
        if (over === spot) over = null
    }

    /** The one at [point]: a menu hides what it lies over. */
    internal fun spotAt(point: Offset): SlideSpot? = if (onMenu(point)) spots.lastOrNull { it.inMenu && it.holds(point) } else spots.lastOrNull { !it.inMenu && it.holds(point) }

    private fun onMenu(point: Offset) = menu.holds(point)

    internal fun begin(at: Offset) {
        active = true
        finger = at
        over = spotAt(at)?.takeIf { it.enabled }
    }

    /** The finger is at [at] now. True when it came upon another choice. */
    internal fun move(at: Offset, slop: Float): Boolean {
        finger = at
        settled?.let { if ((at - it).getDistance() < slop) return false }
        settled = null
        val now = spotAt(at)?.takeIf { it.enabled }
        if (now === over) return false
        over = now
        if (now != null && !now.inMenu && now !== opened) shut()
        return now != null
    }

    /** The menu went by under the finger, which is on another line of it now. */
    internal fun scrolled() {
        over = spotAt(finger)?.takeIf { it.enabled }
    }

    /** Whether resting where the finger is would open something. */
    internal val canOpen: Boolean get() = over?.let { it.opens != null && it !== opened } == true

    internal fun rest() {
        val spot = over ?: return
        val opens = spot.opens ?: return
        opened = spot
        settled = finger
        opens(true)
    }

    /** The finger was lifted. True when that chose something. */
    internal fun release(): Boolean {
        val chosen = over
        val behind = opened
        val still = settled != null
        reset()
        return when {
            // Held and let go on the button itself: its menu stays, for a tap.
            behind != null && (still || chosen === behind) -> false
            chosen != null -> {
                chosen.run()
                behind?.opens?.invoke(false)
                true
            }
            else -> {
                if (!onMenu(finger)) behind?.opens?.invoke(false)
                false
            }
        }
    }

    internal fun cancel() {
        if (active) reset()
    }

    private fun shut() {
        opened?.opens?.invoke(false)
        opened = null
    }

    private fun reset() {
        active = false
        over = null
        opened = null
        settled = null
    }
}

private fun SlideSpot.holds(point: Offset) = at.holds(point)

private fun LayoutCoordinates?.holds(point: Offset): Boolean {
    val here = this?.takeIf { it.isAttached } ?: return false
    val at = here.screenToLocal(point)
    return at.x >= 0 && at.y >= 0 && at.x < here.size.width && at.y < here.size.height
}

/** The [HoldSlide] that the choices here belong to. */
val LocalHoldSlide = staticCompositionLocalOf<HoldSlide?> { null }

/** Whether what is composed here lies in a menu. */
private val LocalSlideMenu = staticCompositionLocalOf { false }

/** Whether what is composed here lies in a spot already, which stands for it. */
private val LocalSlideTaken = staticCompositionLocalOf { false }

/**
 * Lets a finger held here slide on to one of [slide]'s choices. With [bySliding], for a row that doesn't scroll, a finger that
 * sets off along it at once does so too, as on the dock. A mouse points already, so it only clicks.
 */
@Composable
fun Modifier.holdSlides(slide: HoldSlide, bySliding: Boolean = false): Modifier {
    val touch by rememberUpdatedState(LocalHapticFeedback.current)
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onGloballyPositioned { here[0] = it }.pointerInput(slide, bySliding) {
        fun onScreen(at: Offset) = here[0]?.takeIf { it.isAttached }?.localToScreen(at) ?: at
        val slop = viewConfiguration.touchSlop
        val hold = viewConfiguration.longPressTimeoutMillis
        awaitEachGesture {
            // Read before the buttons do, so that one gesture can cross them all; until it begins, they keep it.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type == PointerType.Mouse || slide.spotAt(onScreen(down.position))?.enabled != true) return@awaitEachGesture
            var held = false
            val setOff = try {
                withTimeout(hold) { awaitSettingOff(down, slop) } ?: return@awaitEachGesture
            } catch (_: PointerEventTimeoutCancellationException) {
                held = true
                currentEvent.changes.firstOrNull { it.id == down.id } ?: down
            }
            if (!held && !bySliding) return@awaitEachGesture
            var now = if (held) down.uptimeMillis + hold else setOff.uptimeMillis
            slide.begin(onScreen(setOff.position))
            if (held) {
                touch.hold()
                if (slide.canOpen) slide.rest()
            } else {
                setOff.consume()
                touch.tick()
            }
            var since = now
            try {
                while (true) {
                    val event = if (slide.canOpen) {
                        try {
                            withTimeout((hold - (now - since)).coerceAtLeast(1)) { awaitPointerEvent(PointerEventPass.Initial) }
                        } catch (_: PointerEventTimeoutCancellationException) {
                            slide.rest()
                            touch.hold()
                            continue
                        }
                    } else {
                        awaitPointerEvent(PointerEventPass.Initial)
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    now = change.uptimeMillis
                    event.changes.forEach { it.consume() }
                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                        if (slide.release()) touch.confirm()
                        break
                    }
                    val before = slide.over
                    if (slide.move(onScreen(change.position), slop)) touch.tick()
                    if (slide.over !== before) since = now
                }
            } finally {
                slide.cancel()
            }
        }
    }
}

/** Waits for the finger to leave the place it came [down] on, sideways; null when it lifts first or goes up or down. */
private suspend fun AwaitPointerEventScope.awaitSettingOff(down: PointerInputChange, slop: Float): PointerInputChange? {
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return null
        if (!change.pressed) return null
        val gone = change.position - down.position
        if (gone.getDistance() > slop) return change.takeIf { abs(gone.x) > abs(gone.y) * 1.5f }
    }
}

/**
 * A choice of the [LocalHoldSlide] around it, if there is one: [onChoose] when the finger lets go on it, [opens] as in
 * [SlideSpot]. Under the finger it grows a little; [label] is what [SlideLabel] says then.
 */
@Composable
fun Modifier.slideSpot(label: String? = null, enabled: Boolean = true, opens: ((Boolean) -> Unit)? = null, grows: Boolean = true, onChoose: () -> Unit): Modifier {
    val slide = LocalHoldSlide.current ?: return this
    val inMenu = LocalSlideMenu.current
    if (!inMenu && LocalSlideTaken.current) return this
    val spot = remember(slide) { SlideSpot(inMenu) }
    spot.label = label
    spot.enabled = enabled
    spot.run = onChoose
    spot.opens = opens
    DisposableEffect(spot) {
        slide.add(spot)
        onDispose { slide.remove(spot) }
    }
    val lit = slide.over === spot
    val light by animateFloatAsState(if (lit) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "slide")
    val wash = MaterialTheme.colorScheme.primary
    return onGloballyPositioned { spot.at = it }
        .then(
            if (grows) {
                Modifier.graphicsLayer {
                    scaleX = 1f + .16f * light
                    scaleY = 1f + .16f * light
                }
            } else {
                Modifier
            },
        )
        .drawBehind {
            val seen = light.coerceIn(0f, 1f)
            if (seen == 0f) return@drawBehind
            // A menu's row lights up inside the menu's edges, a button all of itself.
            val inset = if (inMenu) 6.dp.toPx() else 0f
            drawRoundRect(
                wash,
                Offset(inset, 0f),
                size.copy(width = size.width - 2 * inset),
                CornerRadius(if (inMenu) 12.dp.toPx() else size.minDimension / 2),
                alpha = .2f * seen,
            )
        }
}

/** Over a row of icons, the name of the one under the finger, following it. Goes inside the box the row is in, which it stands over. */
@Composable
fun SlideLabel(slide: HoldSlide) {
    if (!slide.active) return
    val spot = slide.over?.takeIf { !it.inMenu && it.label != null } ?: return
    var bar by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var width by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { bar = it })
    val along = bar?.takeIf { it.isAttached } ?: return
    val at = spot.at?.takeIf { it.isAttached } ?: return
    val x by animateFloatAsState(along.localPositionOf(at, Offset(at.size.width / 2f, 0f)).x, MaterialTheme.motionScheme.fastSpatialSpec(), label = "slide label")
    val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
    val above = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(anchorBounds.left, anchorBounds.top - popupContentSize.height - gap)
        }
    }
    Popup(above, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
        val scheme = MaterialTheme.colorScheme
        Box(Modifier.width(with(LocalDensity.current) { along.size.width.toDp() })) {
            Text(
                spot.label.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.inverseOnSurface,
                maxLines = 1,
                modifier = Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset { IntOffset((x - width / 2f).roundToInt().coerceIn(0, (along.size.width - width).coerceAtLeast(0)), 0) }
                    .onSizeChanged { width = it.width }
                    .background(scheme.inverseSurface, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
                    .testTag("slide:label"),
            )
        }
    }
}

/**
 * A button and the [SheafMenu] it opens. Held, the menu opens at once and the same finger slides on to a line of it. [onOpen]
 * opens and shuts the menu. Among the buttons of a [HoldSlide], where [label] is its name, the menu opens when the finger rests
 * on it.
 */
@Composable
fun MenuBox(onOpen: (Boolean) -> Unit, modifier: Modifier = Modifier, label: String? = null, enabled: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val around = LocalHoldSlide.current?.takeIf { !LocalSlideMenu.current }
    val slide = around ?: remember { HoldSlide() }
    CompositionLocalProvider(LocalHoldSlide provides slide, LocalSlideMenu provides false) {
        Box(modifier.then(if (around == null) Modifier.holdSlides(slide) else Modifier).slideSpot(label, enabled, onOpen, grows = around != null) { onOpen(true) }) {
            CompositionLocalProvider(LocalSlideTaken provides true) { content() }
        }
    }
}

/** What a [SheafMenu] needs of the finger that opened it: its place, its lines, and to scroll while the finger is at its top or foot. */
@Composable
internal fun SlideMenu(scroll: ScrollState, content: @Composable () -> Unit) {
    val slide = LocalHoldSlide.current
    if (slide != null) {
        DisposableEffect(slide) { onDispose { slide.menu = null } }
        val edge = with(LocalDensity.current) { 40.dp.toPx() }
        fun pull(): Float {
            val menu = slide.menu?.takeIf { slide.active && slide.over?.inMenu == true && it.isAttached } ?: return 0f
            val y = menu.screenToLocal(slide.finger).y
            val pull = if (y < edge) (y - edge) / edge else ((y - menu.size.height + edge) / edge).coerceAtLeast(0f)
            return if (if (pull < 0) scroll.canScrollBackward else scroll.canScrollForward) pull.coerceIn(-1f, 1f) else 0f
        }
        // Frames are asked for only while there is something to scroll to.
        val pulled by remember(slide, scroll, edge) { derivedStateOf { pull() != 0f } }
        if (pulled) {
            LaunchedEffect(slide) {
                var last = withFrameNanos { it }
                while (true) {
                    val seconds = withFrameNanos { now -> ((now - last) / 1e9f).also { last = now } }
                    scroll.dispatchRawDelta(pull() * edge * 12 * seconds)
                    slide.scrolled()
                }
            }
        }
    }
    CompositionLocalProvider(LocalSlideMenu provides true, content = content)
}

/** A line of a [SheafMenu]: Material's, which a finger that opened the menu by holding can also choose by letting go on it. */
@Composable
fun SheafMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
) = DropdownMenuItem(text, onClick, modifier.slideSpot(enabled = enabled, grows = false, onChoose = onClick), leadingIcon, trailingIcon, enabled)
