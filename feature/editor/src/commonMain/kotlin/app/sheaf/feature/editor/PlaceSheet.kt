// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.sheaf.core.data.FoundPlace
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.data.MapSource
import app.sheaf.core.data.WhereAmI
import app.sheaf.core.data.Whereabouts
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The map, to add a place or, given [placed], to look around one and move it. The pin stands still in the middle and the
 * map goes under it, so a finger never covers what it points at. [onUse] keeps the place under the pin; it may take a
 * moment, while the button says so.
 */
@OptIn(FlowPreview::class)
@Composable
internal fun PlaceSheet(maps: MapSource, whereAmI: WhereAmI?, placed: Block?, onUse: suspend (ChosenPlace) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val kind = placed?.kind as? BlockKind.Place
    val camera = remember { MapCamera(kind?.at ?: LastLook.at ?: GeoPoint(25_000_000, 20_000_000), kind?.zoom?.toFloat() ?: if (LastLook.at != null) LastLook.zoom else MapCamera.Farthest) }
    val tiles = remember { MapTiles(maps, scope) }
    val side = tileSide(LocalDensity.current)
    var window by remember { mutableStateOf(IntSize.Zero) }

    // What stands under the pin, once the map knows; [chosen] says the person picked it by name, so it isn't asked again.
    var under by remember { mutableStateOf(kind?.let { FoundPlace(placed.text, it.address, it.at, it.zoom) }) }
    var moved by remember { mutableStateOf(placed == null) }
    var untouched by remember { mutableStateOf(true) }
    var asking by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var finding by remember { mutableStateOf<Job?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun go(to: FoundPlace) {
        under = to
        moved = true
        notice = null
        scope.launch { camera.flyTo(to.at, to.zoom.toFloat(), side, window) }
    }
    fun find(byHand: Boolean) {
        if (whereAmI == null || finding?.isActive == true) return
        notice = null
        finding = scope.launch {
            when (val found = whereAmI.find()) {
                is Whereabouts.Here -> if (byHand || untouched) {
                    under = null
                    moved = true
                    camera.flyTo(found.at, maxOf(camera.zoom, 16f), side, window)
                }
                Whereabouts.Denied -> notice = strings.locationDenied
                Whereabouts.Unknown -> if (byHand) notice = strings.locationUnknown
            }
        }
    }
    // A new place is most often the one the person is at.
    LaunchedEffect(Unit) { if (placed == null) find(byHand = false) }
    LaunchedEffect(Unit) {
        snapshotFlow { Triple(camera.moving, camera.at, camera.zoom) }.collectLatest { (moving, at, zoom) ->
            if (moving) return@collectLatest
            if (under?.at?.near(at) == true) return@collectLatest
            under = null
            if (zoom < 9f) return@collectLatest
            // Once it has rested: the names are given by people who ask not to be asked at every step.
            delay(650)
            asking = true
            try {
                under = maps.nameOf(at, zoom.roundToInt(), strings.language) ?: return@collectLatest
            } finally {
                asking = false
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val wide = maxWidth >= 700.dp && maxHeight >= 560.dp
            if (wide) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
            Box(if (wide) Modifier.padding(24.dp).widthIn(max = 960.dp).heightIn(max = 720.dp).fillMaxSize().clip(MaterialTheme.shapes.extraLarge) else Modifier.fillMaxSize()) {
                val scene = rememberGlassScene()
                val glass = glassChosen
                MapView(
                    camera, tiles, darkAround,
                    onMoved = {
                        untouched = false
                        moved = true
                        focus.clearFocus()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (glass) Modifier.glassScene(scene) else Modifier)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .onSizeChanged { window = it }
                        .semantics {
                            contentDescription = strings.place
                            customActions = listOf(
                                CustomAccessibilityAction(strings.zoomIn) { camera.zoomBy(2f, Offset.Zero, side); true },
                                CustomAccessibilityAction(strings.zoomOut) { camera.zoomBy(.5f, Offset.Zero, side); true },
                            )
                        },
                )
                Pin(lifted = camera.moving, Modifier.fillMaxSize())
                CompositionLocalProvider(LocalGlassScene provides scene.takeIf { glass }) {
                    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp)) {
                        PlaceSearch(maps, around = { camera.at.takeIf { camera.zoom > 5f } }, onFound = ::go, onDismiss = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally).weight(1f, fill = true))
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                            MapCredit()
                            Box(Modifier.weight(1f))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (wide) {
                                    RoundButton(Icons.Rounded.Add, strings.zoomIn) { scope.launch { camera.flyTo(camera.at, camera.zoom + 1, side, window) } }
                                    RoundButton(Icons.Rounded.Remove, strings.zoomOut) { scope.launch { camera.flyTo(camera.at, camera.zoom - 1, side, window) } }
                                }
                                if (whereAmI != null) {
                                    RoundButton(Icons.Rounded.MyLocation, strings.whereIAm, busy = finding?.isActive == true) {
                                        haptics.tick()
                                        find(byHand = true)
                                    }
                                }
                            }
                        }
                        UnderThePin(
                            under = under,
                            at = camera.at,
                            asking = asking || finding?.isActive == true && untouched,
                            asked = if (finding?.isActive == true && untouched) strings.findingYou else null,
                            notice = notice ?: if (tiles.offline) strings.placesOffline + ". " + strings.placeKeptAnyway else null,
                            placed = placed,
                            moved = moved,
                            saving = saving,
                            onUse = {
                                if (saving) return@UnderThePin
                                saving = true
                                haptics.confirm()
                                LastLook.at = camera.at
                                LastLook.zoom = camera.zoom
                                scope.launch {
                                    onUse(ChosenPlace(camera.at, camera.zoom.roundToInt(), under))
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
            }
        }
    }
}

/** Within a few steps: a flight ends a rounding away from where it was sent. */
private fun GeoPoint.near(other: GeoPoint) = kotlin.math.abs(latitude - other.latitude) < 40 && kotlin.math.abs(longitude - other.longitude) < 40

/** Lifts off the map while it moves and comes down where it stops. Its point is the middle, whatever its height. */
@Composable
private fun Pin(lifted: Boolean, modifier: Modifier) {
    val rise by animateFloatAsState(if (lifted) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec())
    val color = MaterialTheme.colorScheme.primary
    val hole = MaterialTheme.colorScheme.onPrimary
    Canvas(modifier) {
        val point = Offset(size.width / 2, size.height / 2)
        // Where it will land.
        if (rise > .02f) drawCircle(Color.Black.copy(alpha = .35f * rise), 2.5.dp.toPx(), point)
        drawPin(point - Offset(0f, 12.dp.toPx() * rise), 34.dp.toPx(), color, hole)
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, busy: Boolean = false, onClick: () -> Unit) {
    Labelled(label) {
        GlassSurface(
            shape = MaterialTheme.shapes.extraLarge as CornerBasedShape,
            solid = MaterialTheme.colorScheme.surfaceContainerHigh,
            depth = GlassDepth.Button,
            modifier = Modifier.size(48.dp).semantics { contentDescription = label },
            onClick = onClick,
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp) else Icon(icon, contentDescription = null)
        }
    }
}

/** The place under the pin, and the button that keeps it. */
@Composable
private fun UnderThePin(
    under: FoundPlace?,
    at: GeoPoint,
    asking: Boolean,
    asked: String?,
    notice: String?,
    placed: Block?,
    moved: Boolean,
    saving: Boolean,
    onUse: () -> Unit,
    modifier: Modifier,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val links = LocalUriHandler.current
    GlassSurface(shape = MaterialTheme.shapes.extraLarge as CornerBasedShape, solid = colors.surfaceContainerHigh, depth = GlassDepth.Card, modifier = modifier.widthIn(max = 480.dp).fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val name = under?.name?.ifBlank { null } ?: asked ?: strings.place
                Text(name, style = MaterialTheme.typography.titleMedium.let { it.copy(textDirection = directionOf(name) ?: it.textDirection) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val where = under?.address?.ifBlank { null } ?: coordinates(at.latitude, at.longitude)
                Text(
                    where,
                    style = MaterialTheme.typography.bodyMedium.let { it.copy(textDirection = directionOf(where) ?: it.textDirection) },
                    color = colors.onSurfaceVariant.copy(alpha = if (asking) .6f else 1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (notice != null) Text(notice, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val kind = placed?.kind as? BlockKind.Place
                if (kind != null) OutlinedButton(onClick = { links.openMaps(kind, placed.text) }, modifier = Modifier.weight(1f)) { Text(strings.openInMaps, maxLines = 1) }
                Button(onClick = onUse, enabled = moved && !saving, modifier = Modifier.weight(1f)) {
                    if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp) else Text(if (placed == null) strings.usePlace else strings.movePlace, maxLines = 1)
                }
            }
        }
    }
}

/** Looks a place up by name: on the keyboard's search key, never at each letter, as the people who run the search ask. */
@Composable
private fun PlaceSearch(maps: MapSource, around: () -> GeoPoint?, onFound: (FoundPlace) -> Unit, onDismiss: () -> Unit, modifier: Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<FoundPlace>?>(null) }
    var failed by remember { mutableStateOf(false) }
    fun clear() {
        searching?.cancel()
        busy = false
        found = null
        failed = false
    }
    fun search() {
        if (words.isBlank()) return
        clear()
        busy = true
        searching = scope.launch {
            val places = maps.search(words, around(), strings.language)
            busy = false
            found = places
            failed = places == null
        }
    }
    val open = found != null || failed
    EditorBackHandler(enabled = open) { clear() }
    Column(modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassSurface(shape = MaterialTheme.shapes.extraLarge as CornerBasedShape, solid = colors.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.AutoMirrored.Rounded.ArrowBack, strings.close, onClick = onDismiss)
                BasicTextField(
                    value = words,
                    onValueChange = {
                        words = it
                        if (open) clear()
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.let { it.copy(color = colors.onSurface, textDirection = directionOf(words) ?: it.textDirection) },
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = strings.searchPlaces },
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (words.isEmpty()) Text(strings.searchPlaces, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, maxLines = 1)
                            field()
                        }
                    },
                )
                when {
                    busy -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp) }
                    open -> ToolButton(Icons.Rounded.Close, strings.clear) {
                        words = ""
                        clear()
                    }
                    else -> ToolButton(Icons.Rounded.Search, strings.searchPlaces, enabled = words.isNotBlank()) { search() }
                }
            }
        }
        AnimatedVisibility(open || (focused && words.isEmpty()), enter = fadeIn(), exit = fadeOut()) {
            GlassSurface(shape = MaterialTheme.shapes.large as CornerBasedShape, solid = colors.surfaceContainerHigh, depth = GlassDepth.Card, modifier = Modifier.fillMaxWidth()) {
                val places = found
                if (places.isNullOrEmpty()) {
                    // Before anything is looked for, it says who is asked; that is the moment one wonders.
                    Text(
                        if (failed) strings.placesOffline else if (places != null) strings.noPlaceFound else strings.placePrivacy,
                        style = if (open) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                        for (place in places) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) {
                                        focus.clearFocus()
                                        clear()
                                        onFound(place)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Icon(Icons.Outlined.Place, contentDescription = null, tint = colors.onSurfaceVariant)
                                Column(Modifier.weight(1f)) {
                                    Text(place.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (place.address.isNotBlank()) Text(place.address, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
