// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.keepsPinch
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which picture is open in the viewer, whether its caption is being written, and whether it is one of the cover's. */
internal class Viewing(val block: BlockId, val captioning: Boolean = false, val cover: Boolean = false)

/** What the viewer can do with the picture it shows. What is null isn't offered: a note in the trash is only read. */
internal class ViewerActions(
    val caption: ((Block, String) -> Unit)?,
    val delete: ((Block) -> Unit)?,
    val save: ((Block) -> Unit)?,
    val share: ((Block) -> Unit)?,
)

/**
 * The note's [pictures] one at a time over a dark backdrop, from the one named by [start]: swiped or stepped through,
 * pinched or double-tapped closer, and thrown up or down to go back. A tap clears everything off the picture. With
 * [captioning] its caption is being written as it opens.
 */
@Composable
internal fun PictureViewer(
    pictures: List<Block>,
    start: BlockId,
    attachmentPath: suspend (String) -> String?,
    actions: ViewerActions,
    captioning: Boolean = false,
    messages: SnackbarHostState,
    onDismiss: () -> Unit,
) {
    if (pictures.isEmpty()) return
    val strings = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pictures.indexOfFirst { it.id == start }.coerceAtLeast(0)) { pictures.size }
    var bare by remember { mutableStateOf(false) }
    // How far the picture has been pulled away, 0 to 1: the backdrop goes with it.
    val gone = remember { mutableFloatStateOf(0f) }
    val keys = remember { FocusRequester() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val hovering = remember { mutableStateOf(false) }
    fun turn(by: Int) {
        val to = pager.currentPage + by
        if (to in pictures.indices) scope.launch { pager.animateScrollToPage(to) }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LaunchedEffect(Unit) { if (!captioning) keys.requestFocus() }
        // A picture viewer keeps its backdrop dark in either theme, as photos read best on black.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 1f - gone.floatValue * .7f))
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionRight -> turn(if (rtl) -1 else 1)
                        Key.DirectionLeft -> turn(if (rtl) 1 else -1)
                        Key.Escape -> onDismiss()
                        else -> return@onKeyEvent false
                    }
                    true
                }
                .focusRequester(keys)
                .focusable()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.any { it.type == PointerType.Mouse }) hovering.value = event.type != PointerEventType.Exit
                        }
                    }
                },
        ) {
            HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 16.dp, key = { pictures[it].id.value }) { page ->
                val block = pictures[page]
                ViewedPicture(
                    block = block,
                    shown = pager.settledPage == page,
                    attachmentPath = attachmentPath,
                    gone = gone,
                    onTap = { bare = !bare },
                    onDismiss = onDismiss,
                )
            }
            val now = pictures.getOrNull(pager.currentPage) ?: return@Box
            val shown = !bare && gone.floatValue < .05f
            AnimatedVisibility(shown, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
                TopActions(now, pager.currentPage, pictures.size, actions, onDismiss)
            }
            AnimatedVisibility(shown, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                Words(now, attachmentPath, actions.caption, captioning && now.id == start)
            }
            // A mouse has no swipe.
            // The note's own messages are behind this window.
            SnackbarHost(messages, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 72.dp))
            if (shown && hovering.value) {
                if (pager.currentPage > 0) SideStep(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, strings.previousPicture, Modifier.align(Alignment.CenterStart)) { turn(-1) }
                if (pager.currentPage < pictures.lastIndex) SideStep(Icons.AutoMirrored.Rounded.KeyboardArrowRight, strings.nextPicture, Modifier.align(Alignment.CenterEnd)) { turn(1) }
            }
        }
    }
}

@Composable
private fun SideStep(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = modifier.padding(12.dp).size(48.dp),
        colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = .45f), contentColor = Color.White),
    ) { Icon(icon, contentDescription = label) }
}

/** What stands over a picture keeps to a shade of its own, so white reads on a white photo too. */
private fun shade(top: Boolean) = Brush.verticalGradient(listOf(Color.Black.copy(alpha = .6f), Color.Transparent).let { if (top) it else it.reversed() })

@Composable
private fun TopActions(block: Block, at: Int, count: Int, actions: ViewerActions, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val onImage = IconButtonDefaults.iconButtonColors(contentColor = Color.White)
    Row(
        Modifier.fillMaxWidth().background(shade(top = true)).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onDismiss, colors = onImage) { Icon(Icons.Rounded.Close, contentDescription = strings.close) }
        if (count > 1) Text(strings.pictureNumber(at + 1, count), color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp))
        Spacer(Modifier.weight(1f))
        actions.share?.let { share -> IconButton(onClick = { share(block) }, colors = onImage) { Icon(Icons.Rounded.Share, contentDescription = strings.sharePicture) } }
        actions.save?.let { save -> IconButton(onClick = { save(block) }, colors = onImage) { Icon(Icons.Rounded.SaveAlt, contentDescription = strings.savePicture) } }
        actions.delete?.let { delete -> IconButton(onClick = { delete(block) }, colors = onImage) { Icon(Icons.Rounded.Delete, contentDescription = strings.deletePicture) } }
    }
}

/** The caption, written where it is read, and under it the picture's size. */
@Composable
private fun Words(block: Block, attachmentPath: suspend (String) -> String?, onCaption: ((Block, String) -> Unit)?, writing: Boolean) {
    val strings = SheafTheme.strings
    val hash = (block.kind as BlockKind.Image).attachment
    val facts by produceState<String?>(null, hash) {
        value = attachmentPath(hash)?.let { path -> withContext(Dispatchers.Default) { pictureSize(path)?.let { strings.pictureFacts(it.width, it.height, fileBytes(path)) } } }
    }
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var words by remember(block.id) { mutableStateOf(block.text) }
    LaunchedEffect(block.id, writing) { if (writing) requester.requestFocus() }
    Column(
        Modifier.fillMaxWidth().background(shade(top = false)).windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime)).padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val style = MaterialTheme.typography.bodyLarge.let { it.copy(color = Color.White, textAlign = TextAlign.Center, textDirection = directionOf(words) ?: it.textDirection) }
        if (onCaption != null) {
            BasicTextField(
                value = words,
                onValueChange = {
                    words = it.replace('\n', ' ')
                    onCaption(block, words)
                },
                textStyle = style,
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                maxLines = 4,
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 40.dp).focusRequester(requester).semantics { contentDescription = strings.addCaption },
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.Center) {
                        if (words.isEmpty()) Text(strings.addCaption, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = .7f))
                        field()
                    }
                },
            )
        } else if (words.isNotBlank()) {
            Text(words, style = style, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        facts?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .75f)) }
    }
}

/** One picture of the viewer, fitted to the window until it is brought closer. */
@Composable
private fun ViewedPicture(
    block: Block,
    shown: Boolean,
    attachmentPath: suspend (String) -> String?,
    gone: MutableFloatState,
    onTap: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = SheafTheme.strings
    val hash = (block.kind as BlockKind.Image).attachment
    val path by produceState<String?>(null, hash) { value = attachmentPath(hash).orEmpty() }
    val scope = rememberCoroutineScope()
    val closer = remember(block.id) { Closer(scope) }
    LaunchedEffect(shown) { if (!shown) closer.reset() }
    val pulled = remember { Animatable(0f) }
    LaunchedEffect(pulled, shown) {
        if (!shown) return@LaunchedEffect
        snapshotFlow { pulled.value to closer.window.height }.collect { (y, height) -> gone.floatValue = if (height == 0) 0f else (abs(y) / (height * .5f)).coerceIn(0f, 1f) }
    }
    val back = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { closer.window = it }
            .pointerInput(block.id) { detectTapGestures(onDoubleTap = { closer.toggle(it) }, onTap = { onTap() }) }
            .pointerInput(block.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        closer.zoomBy(if (change.scrollDelta.y < 0) 1.18f else 1 / 1.18f, change.position)
                        change.consume()
                    }
                }
            }
            .keepsPinch()
            .pointerInput(block.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    closer.catch()
                    val speed = VelocityTracker()
                    var pulling = false
                    var moved = Offset.Zero
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (event.changes.any { it.isConsumed } && !pulling) continue
                        val pan = event.calculatePan()
                        pressed.first().let { speed.addPosition(it.uptimeMillis, it.position) }
                        moved += pan
                        if (pressed.size > 1 || closer.scale > 1.01f) {
                            // At its side, a picture brought closer lets the pager have the finger.
                            if (pressed.size == 1 && closer.atSide(pan.x) && abs(pan.x) > abs(pan.y)) continue
                            closer.move(event.calculateCentroid(useCurrent = false), pan, event.calculateZoom())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (pulling || (abs(moved.y) > viewConfiguration.touchSlop && abs(moved.y) > abs(moved.x) * 1.4f)) {
                            pulling = true
                            scope.launch { pulled.snapTo(pulled.value + pan.y) }
                            event.changes.forEach { it.consume() }
                        }
                    }
                    val thrown = speed.calculateVelocity()
                    when {
                        pulling -> if (abs(pulled.value) > size.height * .18f || abs(thrown.y) > 1400f) onDismiss() else scope.launch { pulled.animateTo(0f, back) }
                        closer.scale > 1.01f -> closer.glide(Offset(thrown.x, thrown.y))
                        else -> closer.settle()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val file = path
        if (file != null && file.isEmpty()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = Color.White.copy(alpha = .8f))
                Text(strings.pictureMissing, color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.bodyMedium)
            }
        } else if (file != null) {
            val place = Modifier.fillMaxSize().graphicsLayer {
                val shrink = 1f - gone.floatValue * .25f
                scaleX = closer.scale * shrink
                scaleY = closer.scale * shrink
                translationX = closer.offset.x
                translationY = closer.offset.y + pulled.value
            }
            // It is read at the window's size, which is all there is to see until it comes closer. Then a finer one, as large
            // as every phone can draw, takes its place where it stands.
            var near by remember(file) { mutableStateOf(false) }
            LaunchedEffect(file, shown) {
                near = false
                if (shown) snapshotFlow { closer.scale > 1.3f }.first { it }.let { near = true }
            }
            AsyncImage(
                model = file,
                contentDescription = block.text.ifBlank { strings.picture },
                contentScale = ContentScale.Fit,
                onSuccess = { state -> closer.picture = state.painter.intrinsicSize.takeIf { it.isSpecified } ?: Size.Zero },
                modifier = place,
            )
            if (near) {
                val context = LocalPlatformContext.current
                AsyncImage(
                    model = remember(file) { ImageRequest.Builder(context).data(file).size(FinestSide).memoryCachePolicy(CachePolicy.DISABLED).build() },
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Medium,
                    modifier = place,
                )
            }
        }
    }
}

/** The longest side a picture is read at to be looked at closely: the largest texture that phones of any age draw. */
private const val FinestSide = 4096

/** How close one picture is looked at: its [scale] over the fitted size, and how far it is moved from the middle. */
private class Closer(private val scope: CoroutineScope) {
    var window = IntSize.Zero
    var picture = Size.Zero
    var scale by mutableFloatStateOf(1f)
        private set
    private val place = Animatable(Offset.Zero, Offset.VectorConverter)
    val offset: Offset get() = place.value

    /** How far the picture can go at [scale] before the window shows past its edge. */
    private fun room(scale: Float): Offset {
        val view = window.toSize()
        val fit = if (picture.width > 0f && picture.height > 0f) minOf(view.width / picture.width, view.height / picture.height) else 0f
        val shown = if (fit > 0f) picture * fit else view
        return Offset(((shown.width * scale - view.width) / 2).coerceAtLeast(0f), ((shown.height * scale - view.height) / 2).coerceAtLeast(0f))
    }

    private fun kept(at: Offset, scale: Float): Offset = room(scale).let { Offset(at.x.coerceIn(-it.x, it.x), at.y.coerceIn(-it.y, it.y)) }

    /** Whether a push of [by] sideways would only pull the picture's edge into the window. */
    fun atSide(by: Float): Boolean = room(scale).x.let { room -> by > 0 && offset.x >= room - 1f || by < 0 && offset.x <= -room + 1f }

    /** Fingers around [centroid] moved the picture by [pan] and spread by [zoom]; what was under them stays there. */
    fun move(centroid: Offset, pan: Offset, zoom: Float) {
        val to = (scale * zoom).coerceIn(.8f, Most)
        val middle = Offset(window.width / 2f, window.height / 2f)
        val from = centroid.takeIf { it.isSpecified } ?: middle
        val at = (offset - (from - middle)) * (to / scale) + (from - middle) + pan
        scale = to
        scope.launch { place.snapTo(kept(at, to.coerceAtLeast(1f))) }
    }

    fun zoomBy(by: Float, at: Offset) {
        val before = scale
        move(at, Offset.Zero, by)
        if (scale < 1f && by < 1f) scale = 1f.coerceAtMost(before)
    }

    /** Close to what was tapped, or back to the whole picture. */
    fun toggle(at: Offset) {
        val close = scale < 1.2f
        val to = if (close) 2.5f else 1f
        val middle = Offset(window.width / 2f, window.height / 2f)
        val target = if (close) kept((at - middle) * (1f - to), to) else Offset.Zero
        glideTo(to, target)
    }

    private fun glideTo(to: Float, target: Offset) {
        val from = scale
        val start = offset
        scope.launch {
            val step = Animatable(0f)
            step.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) {
                scale = from + (to - from) * value
                scope.launch { place.snapTo(start + (target - start) * value) }
            }
        }
    }

    /** A finger is down: whatever was gliding stops under it. */
    fun catch() {
        scope.launch { place.stop() }
    }

    fun glide(speed: Offset) {
        val room = room(scale)
        place.updateBounds(Offset(-room.x, -room.y), room)
        scope.launch {
            try {
                place.animateDecay(speed, exponentialDecay(frictionMultiplier = 2f))
            } finally {
                // Also when it is caught: closer by then, it has further to go.
                place.updateBounds(null, null)
            }
        }
    }

    /** Pinched smaller than the window, it springs back to fit. */
    fun settle() {
        if (scale != 1f || offset != Offset.Zero) glideTo(1f, Offset.Zero)
    }

    fun reset() {
        scale = 1f
        scope.launch { place.snapTo(Offset.Zero) }
    }

    private companion object {
        /** Past this a photo is only squares. */
        const val Most = 6f
    }
}
