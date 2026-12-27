// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.data.MapSource
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.keepsPinch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where the web's maps end, near the poles. */
private const val LastLatitude = 85.0511

/** [longitude] and [latitude] on the square the web's maps draw the world on, 0 to 1 from its west and from its north. */
internal fun worldX(longitude: Int): Double = (longitude / 1e6 + 180) / 360

internal fun worldY(latitude: Int): Double {
    val s = sin((latitude / 1e6).coerceIn(-LastLatitude, LastLatitude) * PI / 180)
    return .5 - ln((1 + s) / (1 - s)) / (4 * PI)
}

internal fun pointAt(x: Double, y: Double) = GeoPoint(
    latitude = ((90 - 360 * atan(exp((y - .5) * 2 * PI)) / PI) * 1e6).roundToInt(),
    longitude = ((x - floor(x)) * 360e6 - 180e6).roundToInt(),
)

/** What part of the map is looked at: the point in the middle, and how near. */
@Stable
internal class MapCamera(at: GeoPoint, zoom: Float) {
    var x by mutableDoubleStateOf(worldX(at.longitude))
        private set
    var y by mutableDoubleStateOf(worldY(at.latitude))
        private set
    var zoom by mutableFloatStateOf(zoom.coerceIn(Farthest, Nearest))
        private set

    /** Whether a finger has it, or it still glides from one. */
    var held by mutableStateOf(false)

    private var goal by mutableStateOf<Pair<GeoPoint, Float>?>(null)
    private var flight: Job? = null

    /** Whether it moves just now, by a finger or by itself. */
    val moving: Boolean get() = held || goal != null

    val at: GeoPoint get() = pointAt(x, y)

    /** Where it will be once it gets there: what is chosen while it flies is where it flies to. */
    val headed: GeoPoint get() = goal?.first ?: at
    val headedZoom: Float get() = goal?.second ?: zoom

    /** A hand has it now: a flight ends where it is. */
    fun take() {
        flight?.cancel()
        flight = null
        goal = null
    }

    /** How wide the whole world is, with squares [side] wide. */
    fun world(side: Float): Double = side * 2.0.pow(zoom.toDouble())

    /** The map went [by] pixels under the finger. */
    fun pan(by: Offset, side: Float) {
        val world = world(side)
        x = (x - by.x / world).let { it - floor(it) }
        y = (y - by.y / world).coerceIn(0.0, 1.0)
    }

    /** Comes [by] times nearer, keeping what is [from] the middle where it is. */
    fun zoomBy(by: Float, from: Offset, side: Float) {
        val before = world(side)
        zoom = (zoom + log2(by)).coerceIn(Farthest, Nearest)
        val after = world(side)
        x = (x + from.x / before - from.x / after).let { it - floor(it) }
        y = (y + from.y / before - from.y / after).coerceIn(0.0, 1.0)
    }

    /** Goes to [to]: up, over and down again when it is far, so one sees where that is. A later flight takes over from it. */
    suspend fun flyTo(to: GeoPoint, near: Float, side: Float, window: IntSize) = coroutineScope {
        take()
        val mine = coroutineContext.job
        flight = mine
        val (x0, y0, z0) = Triple(x, y, zoom)
        // The short way round the world.
        val dx = (worldX(to.longitude) - x0).let { it - floor(it + .5) }
        val dy = worldY(to.latitude) - y0
        val end = near.coerceIn(Farthest, Nearest)
        val screens = hypot(dx, dy) * side * 2.0.pow(minOf(z0, end).toDouble()) / maxOf(window.width, 1)
        val rise = if (screens > 1.5) log2(screens).toFloat().coerceAtMost(minOf(z0, end) - Farthest) else 0f
        goal = to to end
        try {
            Animatable(0f).animateTo(1f, tween(if (screens < .2) 260 else 700, easing = FastOutSlowInEasing)) {
                x = (x0 + dx * value).let { it - floor(it) }
                y = y0 + dy * value
                zoom = (z0 + (end - z0) * value - rise * sin(PI * value).toFloat()).coerceIn(Farthest, Nearest)
            }
        } finally {
            if (flight === mine) {
                flight = null
                goal = null
            }
        }
    }

    companion object {
        const val Farthest = 2f
        const val Nearest = 19f
    }
}

/** One square of the map. */
internal data class TileId(val zoom: Int, val x: Int, val y: Int)

/** The squares of the map that have come, and those being asked for. */
@Stable
internal class MapTiles(private val source: MapSource, private val scope: CoroutineScope) {
    private val kept = mutableStateMapOf<TileId, ImageBitmap>()
    private val asked = HashMap<TileId, Job>()
    private val refused = HashMap<TileId, TimeMark>()
    private val turns = Semaphore(6)

    /** Nothing has come, and something was asked for. */
    var offline by mutableStateOf(false)
        private set

    operator fun get(id: TileId): ImageBitmap? = kept[id]

    /** [wanted] are the squares in sight, the most important first: others still waiting are let go. */
    fun want(wanted: List<TileId>) {
        val set = wanted.toHashSet()
        asked.entries.removeAll { (id, job) -> (id !in set).also { if (it) job.cancel() } }
        if (kept.size > Most) kept.keys.filter { it !in set && it.zoom > 3 }.take(kept.size - Most / 2).forEach { kept.remove(it) }
        for (id in wanted) {
            if (id in kept || id in asked || refused[id]?.let { it.elapsedNow() < 10.seconds } == true) continue
            asked[id] = scope.launch {
                val picture = turns.withPermit { source.tile(id.zoom, id.x, id.y) }?.let { withContext(Dispatchers.Default) { decodePicture(it) } }
                if (picture != null) kept[id] = picture else refused[id] = TimeSource.Monotonic.markNow()
                offline = kept.isEmpty()
                asked.remove(id)
            }
        }
    }

    private companion object {
        /** About three phone screens of them. */
        const val Most = 140
    }
}

/**
 * The map under [camera], moved, pinched, double-tapped and wheeled. [onMoved] hears that a hand moved it. [darkened] draws
 * it for a dark theme.
 */
@Composable
internal fun MapView(camera: MapCamera, tiles: MapTiles, darkened: Boolean, onMoved: () -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val side = tileSide(density)
    val scope = rememberCoroutineScope()
    var window by remember { mutableStateOf(IntSize.Zero) }
    val filter = remember(darkened) { mapFilter(darkened) }
    LaunchedEffect(tiles, side) {
        snapshotFlow { squares(camera, side, window) }.collect { tiles.want(it) }
    }
    val glide = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    Canvas(
        modifier
            .clipToBounds()
            .onSizeChanged { window = it }
            .pointerInput(camera, side) {
                detectTapGestures(onDoubleTap = { at ->
                    onMoved()
                    val from = at - Offset(window.width / 2f, window.height / 2f)
                    scope.launch {
                        val step = Animatable(0f)
                        var done = 0f
                        step.animateTo(1f, tween(240)) {
                            camera.zoomBy(2f.pow(value - done), from, side)
                            done = value
                        }
                    }
                })
            }
            .pointerInput(camera, side) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        camera.take()
                        onMoved()
                        camera.zoomBy(2f.pow((-change.scrollDelta.y * .35f).coerceIn(-1f, 1f)), change.position - Offset(size.width / 2f, size.height / 2f), side)
                        change.consume()
                    }
                }
            }
            .keepsPinch()
            .pointerInput(camera, side) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    camera.take()
                    scope.launch { glide.stop() }
                    val speed = VelocityTracker()
                    var going = false
                    var way = Offset.Zero
                    var fingers = 1
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        fingers = maxOf(fingers, pressed.size)
                        val pan = event.calculatePan()
                        way += pan
                        pressed.first().let { speed.addPosition(it.uptimeMillis, it.position) }
                        if (!going && (way.getDistance() > viewConfiguration.touchSlop || pressed.size > 1)) {
                            going = true
                            camera.held = true
                            onMoved()
                        }
                        if (!going) continue
                        camera.pan(pan, side)
                        val zoom = event.calculateZoom()
                        val centroid = event.calculateCentroid()
                        if (zoom != 1f && centroid.isSpecified) camera.zoomBy(zoom, centroid - Offset(size.width / 2f, size.height / 2f), side)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                    if (!going) return@awaitEachGesture
                    val thrown = speed.calculateVelocity()
                    // Two fingers leave one after the other, which is no throw.
                    if (fingers > 1 || hypot(thrown.x, thrown.y) < 200f) {
                        camera.held = false
                        return@awaitEachGesture
                    }
                    scope.launch {
                        try {
                            glide.snapTo(Offset.Zero)
                            var last = Offset.Zero
                            glide.animateDecay(Offset(thrown.x, thrown.y), exponentialDecay(frictionMultiplier = 1.6f)) {
                                camera.pan(value - last, side)
                                last = value
                            }
                        } finally {
                            camera.held = false
                        }
                    }
                }
            },
    ) { drawMap(camera, tiles, side, filter) }
}

/** How wide a square is drawn: smaller than it was made for on a fine screen, so it is sharp there and still read. */
internal fun tileSide(density: Density): Float = with(density) { if (density.density >= 1.5f) 192.dp.toPx() else 256.dp.toPx() }

/** The squares in sight, from the middle out, at the zoom whose squares are nearest to the size they were made for. */
private fun squares(camera: MapCamera, side: Float, window: IntSize): List<TileId> {
    if (window.width == 0) return emptyList()
    val zoom = camera.zoom.roundToInt()
    val count = 1 shl zoom
    val drawn = camera.world(side) / count
    val (cx, cy) = camera.x * count to camera.y * count
    val reachX = window.width / 2 / drawn
    val reachY = window.height / 2 / drawn
    return buildList {
        for (y in floor(cy - reachY).toInt()..floor(cy + reachY).toInt()) {
            if (y !in 0 until count) continue
            for (x in floor(cx - reachX).toInt()..floor(cx + reachX).toInt()) add(TileId(zoom, x.mod(count), y) to hypot(x + .5 - cx, y + .5 - cy))
        }
    }.sortedBy { it.second }.map { it.first }.distinct()
}

private fun DrawScope.drawMap(camera: MapCamera, tiles: MapTiles, side: Float, filter: ColorFilter) {
    val zoom = camera.zoom.roundToInt()
    val count = 1 shl zoom
    val drawn = camera.world(side) / count
    val (cx, cy) = camera.x * count to camera.y * count
    fun left(x: Int) = (size.width / 2 + (x - cx) * drawn).roundToInt()
    fun top(y: Int) = (size.height / 2 + (y - cy) * drawn).roundToInt()
    for (y in floor(cy - size.height / 2 / drawn).toInt()..floor(cy + size.height / 2 / drawn).toInt()) {
        if (y !in 0 until count) continue
        for (x in floor(cx - size.width / 2 / drawn).toInt()..floor(cx + size.width / 2 / drawn).toInt()) {
            // From one square's edge to the next one's, so no seam shows between them.
            val to = IntOffset(left(x), top(y))
            val room = IntSize(left(x + 1) - to.x, top(y + 1) - to.y)
            // Until a square comes, the part of a farther one that covers it stands in.
            for (up in 0..minOf(5, zoom)) {
                val picture = tiles[TileId(zoom - up, x.mod(count) shr up, y shr up)] ?: continue
                val part = picture.width shr up
                if (part == 0) break
                val from = IntOffset((x.mod(count) and (1 shl up) - 1) * part, (y and (1 shl up) - 1) * part)
                drawImage(picture, from, IntSize(part, part), to, room, colorFilter = filter, filterQuality = if (abs(room.width - part) < 2) FilterQuality.None else FilterQuality.High)
                break
            }
        }
    }
}

/**
 * The map's colours brought to the page's: a little quieter by day, and by night turned over, so what is light on paper
 * is dark on the screen while a park stays green and water blue.
 */
internal fun mapFilter(darkened: Boolean): ColorFilter = ColorFilter.colorMatrix(
    if (darkened) {
        // Light and dark change places, then every hue goes back to where it was, with less between them.
        ColorMatrix(
            floatArrayOf(
                .46f, -1.14f, -.115f, 0f, 232f,
                -.34f, -.344f, -.115f, 0f, 234f,
                -.34f, -1.144f, .685f, 0f, 238f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    } else {
        ColorMatrix().apply { setToSaturation(.78f) }
    },
)

/** The size of the map picture a note keeps, in pixels. */
internal val KeptMap = IntSize(640, (640 * MapShape).roundToInt())

/** The map around [at] as a picture for the note, which then needs no connection to show it; null when it can't be had. */
internal suspend fun mapPicture(source: MapSource, at: GeoPoint, zoom: Int): ByteArray? = withTimeoutOrNull(12.seconds) {
    val count = 1 shl zoom
    val side = 256
    val left = worldX(at.longitude) * count * side - KeptMap.width / 2.0
    val top = worldY(at.latitude) * count * side - KeptMap.height / 2.0
    val columns = floor(left / side).toInt()..floor((left + KeptMap.width - 1) / side).toInt()
    val rows = floor(top / side).toInt()..floor((top + KeptMap.height - 1) / side).toInt()
    val pictures = coroutineScope {
        columns.flatMap { x ->
            rows.filter { it in 0 until count }.map { y ->
                async { source.tile(zoom, x.mod(count), y)?.let { bytes -> withContext(Dispatchers.Default) { decodePicture(bytes) } }?.let { Triple(x, y, it) } }
            }
        }.awaitAll()
    }
    // A map with a hole in it isn't kept: a whole one can still come later.
    if (pictures.any { it == null }) return@withTimeoutOrNull null
    withContext(Dispatchers.Default) {
        val map = ImageBitmap(KeptMap.width, KeptMap.height)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(map), Size(KeptMap.width.toFloat(), KeptMap.height.toFloat())) {
            for ((x, y, picture) in pictures.filterNotNull()) {
                drawImage(picture, dstOffset = IntOffset((x * side - left).roundToInt(), (y * side - top).roundToInt()), dstSize = IntSize(side, side))
            }
        }
        map.encodePng()
    }
}
