// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import app.sheaf.core.designsystem.motion.LocalPageMoment
import app.sheaf.core.designsystem.motion.PageMoment
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.slideInHorizontally
import app.sheaf.core.designsystem.motion.slideOutHorizontally
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.model.NoteId
import app.sheaf.feature.notes.LocalNoteCards
import app.sheaf.feature.notes.NoteCard
import app.sheaf.feature.notes.NoteCards
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A phone's screens: the list, and at most one page over it. A note grows out of its row or card and shrinks back into
 * it; settings and folders slide in from the side.
 *
 * What makes the movement smooth on any phone is that a frame of it has nothing to work out. The page is composed, laid
 * out and drawn once before it starts to move ([PageMoment.ready]). From then on the list, the page and the card are
 * three pictures the GPU already has, and a frame only places them: nothing is composed, measured or placed, and the
 * modifiers that ask where they are aren't told anything moved. The list stays composed under the page, undrawn, so
 * coming back to it builds nothing.
 */
@Stable
internal class PhoneStage(start: DetailKey?) {
    internal enum class Phase { Still, Waiting, Moving }

    /** The page there is, also while it leaves; null when there is only the list. */
    var shown by mutableStateOf(start)
        private set

    /** Counts the pages that came over the list, so that one never turns into the next while it leaves. */
    var visit by mutableIntStateOf(0)
        private set

    var phase by mutableStateOf(Phase.Still)
        private set

    /** The page is on its way out, and touches go to the list already. */
    var leaving by mutableStateOf(false)
        private set

    var moment by mutableStateOf(PageMoment(arrived = start != null))
        private set

    /** 0 the list, 1 the page. Read only while drawing. */
    val progress = Animatable(if (start == null) 0f else 1f, visibilityThreshold = SETTLED)

    val cards = NoteCards().apply { covered = start != null }

    /** The row or card the page comes from or goes back into; null when it isn't on screen. */
    var origin: NoteCard? = null
        private set
    internal var place: LayoutCoordinates? = null

    /** Brings [target] over the list, or with null goes back to it, from wherever a movement before it was cut short. */
    suspend fun go(target: DetailKey?) {
        when {
            target == null -> leave()
            shown == null || (leaving && shown?.key != target.key) -> enter(target)
            else -> {
                shown = target
                if (leaving || progress.value != 1f) arrive()
            }
        }
    }

    private suspend fun enter(target: DetailKey) {
        drop()
        leaving = false
        moment = PageMoment()
        cards.held = true
        phase = Phase.Waiting
        visit++
        shown = target
        progress.snapTo(0f)
        find(target)
        if (target is DetailKey.Note) withTimeoutOrNull(READY_WITHIN_MS) { moment.awaitReady() } else withFrameNanos { }
        // One more, in which the page is drawn for the first time, out of sight.
        withFrameNanos { }
        origin?.lifted = true
        arrive()
    }

    private suspend fun arrive() {
        leaving = false
        moment.leaving = false
        phase = Phase.Moving
        val note = shown is DetailKey.Note
        progress.animateTo(1f, if (note) spring(dampingRatio = 0.86f, stiffness = 330f, visibilityThreshold = SETTLED) else slide()) {
            if (value > 0.92f && !moment.arrived) moment.arrived = true
        }
        moment.arrived = true
        rest()
    }

    private suspend fun leave() {
        val from = shown ?: return
        leaving = true
        moment.leaving = true
        moment.arrived = false
        cards.covered = false
        cards.held = false
        phase = Phase.Moving
        if (origin == null) {
            // The list hears what changed under the page, and lays it out, before anything moves.
            withFrameNanos { }
            find(from)
            withFrameNanos { }
            origin?.lifted = true
        }
        progress.animateTo(0f, if (from is DetailKey.Note) spring(dampingRatio = 0.9f, stiffness = 360f, visibilityThreshold = SETTLED) else slide())
        shown = null
        leaving = false
        phase = Phase.Still
        drop()
    }

    /** A Back gesture in a note, 0 to 1, or two fingers pinching it: the page shrinks towards its card under them. [go] takes it from there. */
    suspend fun drag(back: Float, reach: Float = NOTE_BACK_REACH) {
        val from = shown as? DetailKey.Note ?: return
        if (phase != Phase.Moving) {
            cards.covered = false
            find(from)
            phase = Phase.Moving
            origin?.lifted = true
        }
        progress.snapTo(1f - back * reach)
    }

    private fun rest() {
        phase = Phase.Still
        cards.covered = true
        drop()
    }

    /** The card [page] comes from, if one is in sight: it keeps a picture of itself from here on. */
    private fun find(page: DetailKey) {
        val id = (page as? DetailKey.Note)?.id ?: return
        val stage = place?.takeIf { it.isAttached } ?: return
        origin = cards.find(NoteId(id)) { at ->
            val seen = stage.localBoundingBoxOf(at, clipBounds = true)
            seen.height > SEEN_LEAST && seen.width > SEEN_LEAST
        }?.also { it.pictured = true }
    }

    private fun drop() {
        origin?.settle()
        origin = null
    }

    /** Where the card is on the stage, wherever the list has taken it. */
    fun originBounds(): Rect? {
        val at = origin?.place?.takeIf { it.isAttached } ?: return null
        val stage = place?.takeIf { it.isAttached } ?: return null
        return stage.localBoundingBoxOf(at, clipBounds = false).takeIf { it.width > 0f && it.height > 0f }
    }

    private fun slide() = tween<Float>(SLIDE_MS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))

    private companion object {
        /** Well under a pixel of the largest phone, so nothing jumps as the pictures make way for the real thing. */
        const val SETTLED = 0.0004f

        /** A note that is slow to open doesn't hold the movement for longer than this. */
        const val READY_WITHIN_MS = 260L
        const val SLIDE_MS = 380

        /** Pixels of a card that have to be in sight for a page to go back to it. */
        const val SEEN_LEAST = 24f
    }
}

/** How far a whole Back gesture winds the way into a note back; the rest runs once the finger lets go. */
private const val NOTE_BACK_REACH = 0.3f

/** A whole pinch takes the page nearly down to its sheet on the map. */
internal const val NOTE_PINCH_REACH = 0.85f

@Composable
internal fun PhoneScreens(stage: PhoneStage, list: @Composable () -> Unit, page: @Composable (DetailKey) -> Unit) {
    val listPicture = rememberGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
    val pagePicture = rememberGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val edge = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (dark) 0.55f else 0.35f)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shown = stage.shown
    val focus = LocalFocusManager.current
    LaunchedEffect(stage.leaving) { if (stage.leaving) focus.clearFocus() }
    // From a tap until the way back begins, the list is out of a screen reader's and the keyboard's way.
    val behind = shown != null && !stage.leaving
    Box(Modifier.fillMaxSize().onPlaced { stage.place = it }) {
        CompositionLocalProvider(LocalNoteCards provides stage.cards) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (behind) Modifier.clearAndSetSemantics { } else Modifier)
                    .focusProperties { onEnter = { if (stage.shown != null && !stage.leaving) cancelFocusChange() } }
                    .focusGroup()
                    .graphicsLayer()
                    .drawWithContent {
                        when {
                            stage.phase == PhoneStage.Phase.Moving -> listPicture.record { this@drawWithContent.drawContent() }
                            stage.cards.covered -> Unit
                            else -> drawContent()
                        }
                    },
            ) { list() }
        }
        if (shown != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    // Under the list while it leaves, so that touches find the list. It is drawn by the stage meanwhile.
                    .zIndex(if (stage.leaving) -1f else 1f)
                    .then(if (stage.leaving) Modifier.clearAndSetSemantics { } else Modifier)
                    // The keyboard goes as the page does; the page needn't be laid out again for each step of that.
                    .then(if (stage.leaving) Modifier.consumeWindowInsets(WindowInsets.ime) else Modifier)
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                    .graphicsLayer()
                    .drawWithContent {
                        if (stage.phase == PhoneStage.Phase.Still) drawContent() else pagePicture.record { this@drawWithContent.drawContent() }
                    },
            ) {
                key(stage.visit) {
                    CompositionLocalProvider(LocalPageMoment provides stage.moment) {
                        // From one page to another: by a link in a note, or a reminder.
                        AnimatedContent(
                            targetState = shown,
                            contentKey = { it.key },
                            transitionSpec = {
                                val edge = if (rtl) -1 else 1
                                val spec = tween<IntOffset>(300)
                                (slideInHorizontally(spec) { edge * it / 5 } + fadeIn(tween(220, delayMillis = 60))) togetherWith
                                    (slideOutHorizontally(spec) { -edge * it / 8 } + fadeOut(tween(140)))
                            },
                        ) { page(it) }
                    }
                }
            }
        }
        if (stage.phase != PhoneStage.Phase.Still) {
            val outline = remember { Path() }
            Spacer(
                Modifier.fillMaxSize().zIndex(2f).graphicsLayer().drawWithContent {
                    if (stage.phase == PhoneStage.Phase.Waiting) {
                        // As good as invisible, but drawn: the GPU has the page's picture, letters and all, before it moves.
                        pagePicture.alpha = 1f / 255
                        drawLayer(pagePicture)
                        return@drawWithContent
                    }
                    val at = stage.progress.value
                    if (stage.shown is DetailKey.Note) {
                        behind(listPicture, at, dark)
                        val from = stage.originBounds()
                        if (from != null) grow(stage.origin!!, from, at, pagePicture, outline, edge) else rise(at, pagePicture, outline)
                    } else {
                        slide(at, listPicture, pagePicture, dark, if (rtl) -1 else 1)
                    }
                },
            )
        }
    }
}

/** How much of the way from [start] to [end] this is, 0 to 1. */
private fun Float.within(start: Float, end: Float): Float = ((this - start) / (end - start)).coerceIn(0f, 1f)

/** The list steps back a little and darkens as the page rises from it. */
private fun DrawScope.behind(list: GraphicsLayer, at: Float, dark: Boolean) {
    val away = at.coerceIn(0f, 1f)
    if (away == 1f) return
    scale(1f - LIST_STEPS_BACK * away) { drawLayer(list) }
    drawRect(Color.Black, alpha = (if (dark) 0.6f else 0.32f) * away)
}

/**
 * The page as it grows out of [card], at [from]: one sheet with the card's top edge, in the card's colour. The card's words
 * are gone before the page's own come, so there is never one text over another.
 */
private fun DrawScope.grow(card: NoteCard, from: Rect, at: Float, page: GraphicsLayer, outline: Path, edge: Color) {
    val sheet = lerp(from, size.toRect(), at)
    // Rounder on the way, then the screen's own corners.
    val corner = lerp(lerp(card.corner.toPx(), 28.dp.toPx(), at.within(0f, 0.3f)), 0f, at.within(0.88f, 1f))
    outline.rewind()
    outline.addRoundRect(RoundRect(sheet, CornerRadius(corner)))
    clipPath(outline) {
        drawRect(card.color, sheet.topLeft, sheet.size, alpha = at.within(0f, 0.05f))
        val words = 1f - at.within(0.02f, 0.2f)
        card.picture?.takeIf { words > 0f && it.size.width > 0 }?.let { picture ->
            picture.alpha = words
            withTransform({
                translate(sheet.left, sheet.top)
                scale(sheet.width / picture.size.width, sheet.width / picture.size.width, Offset.Zero)
            }) { drawLayer(picture) }
        }
        page.alpha = at.within(0.2f, 0.52f)
        if (page.alpha > 0f) {
            withTransform({
                translate(sheet.left, sheet.top)
                scale(sheet.width / size.width, sheet.width / size.width, Offset.Zero)
            }) { drawLayer(page) }
        }
    }
    // Where the page and the list are both black, a line is all that tells them apart.
    drawPath(outline, edge, alpha = 1f - at.within(0.85f, 1f), style = Stroke(1.dp.toPx()))
}

/** A page with no card in sight, as a new note's: a whole sheet that comes up from under the thumb, and goes back there. */
private fun DrawScope.rise(at: Float, page: GraphicsLayer, outline: Path) {
    page.alpha = 1f
    translate(top = size.height * (1f - at).coerceAtLeast(0f)) {
        outline.rewind()
        outline.addRoundRect(RoundRect(size.toRect(), CornerRadius(28.dp.toPx() * at.within(1f, 0.85f))))
        clipPath(outline) { drawLayer(page) }
    }
}

/** Settings and folders come in from the end's side over the list, which gives way a little. */
private fun DrawScope.slide(at: Float, list: GraphicsLayer, page: GraphicsLayer, dark: Boolean, edge: Int) {
    translate(left = -edge * size.width * 0.24f * at) { drawLayer(list) }
    drawRect(Color.Black, alpha = (if (dark) 0.5f else 0.24f) * at)
    page.alpha = 1f
    translate(left = edge * size.width * (1f - at)) { drawLayer(page) }
}

private const val LIST_STEPS_BACK = 0.05f
