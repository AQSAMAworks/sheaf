// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.slideInVertically
import app.sheaf.core.designsystem.motion.slideOutVertically
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.NoteId
import app.sheaf.feature.notes.DockMargin
import app.sheaf.feature.notes.EmptyState
import app.sheaf.feature.notes.Gutter
import app.sheaf.feature.notes.LocalNoteCards
import app.sheaf.feature.notes.RoundButton
import app.sheaf.feature.notes.monthTitle
import app.sheaf.feature.notes.noteContainer
import app.sheaf.feature.notes.noteName
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** What is asked of the shell from the map. */
class MapAsks(
    val onOpen: (NoteId) -> Unit,
    /** Links the first note to the second, called by its name. */
    val onLink: (from: NoteId, to: NoteId, name: String) -> Unit,
    val onClose: () -> Unit,
)

/**
 * The map of the notes over all of this: every note a sheet, each folder an island of its colour, and what links them. One
 * finger moves it and two zoom it; a tap lights a note up with the ones around it and shows it as a card, and a tap on the
 * card opens it, as does zooming in on a note until it fills the page.
 *
 * [top] and [bottom] are what lies over it, a phone's status bar and dock. [enters] says that a note opens over the map,
 * so zooming in may lead to it; beside a pane of its own, [side], a note is open already and the map keeps clear of it.
 */
@Composable
fun NoteMapPane(
    state: NoteMapState,
    open: Boolean,
    asks: MapAsks,
    modifier: Modifier = Modifier,
    top: Dp = 80.dp,
    bottom: Dp = 16.dp,
    enters: Boolean = false,
    side: Dp = 0.dp,
    /** Whether a note is open beside the map; then a tap opens the next one there. */
    beside: Boolean = false,
) {
    val density = LocalDensity.current
    val look = rememberMapLook(state.map)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val cards = LocalNoteCards.current
    val strings = SheafTheme.strings
    val scene = rememberGlassScene()
    val edges = remember { mutableListOf<EdgeName>() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    MapRoom(state, size, top, bottom, side)
    // A note opening beside the map leaves less of it, and what is chosen should be in that part.
    var kept by remember { mutableStateOf(side) }
    LaunchedEffect(side) {
        if (kept == side) return@LaunchedEffect
        kept = side
        withFrameNanos { }
        state.aroundChosen()?.let { state.fly(it) }
    }
    val cardRoom = mapCardHeight() + 12.dp
    SideEffect { state.cardRoom = if (beside) 0f else cardRoom.value }
    val latest by rememberUpdatedState(asks)
    val isBeside by rememberUpdatedState(beside)

    // A note's page grows out of its sheet, so the sheet has to be there as a node before the page is asked for.
    val openSheet: (Int) -> Unit = { sheet ->
        val id = state.map.sheets[sheet].note.id
        state.opened = id
        scope.launch {
            withFrameNanos { }
            withFrameNanos { }
            latest.onOpen(id)
        }
    }
    val choose: (Int) -> Unit = { sheet ->
        val id = state.map.sheets[sheet].note.id
        state.chosenAt = nowMs()
        state.choose(id)
        scope.launch { state.aroundChosen()?.let { state.fly(it) } }
        if (isBeside) latest.onOpen(id)
    }
    val touch = remember(state, enters) {
        MapTouch(state, scope, edges, enters, onChoose = { choose(it) }, onOpen = { openSheet(it) }, onThreshold = { haptics.threshold() })
    }

    // Under a page, the map gets ready for the way back: the note that was zoomed in on stands there as a sheet again.
    LaunchedEffect(cards, state) {
        snapshotFlow { cards?.covered == true }.collect { covered ->
            val opened = state.opened
            if (!covered || opened == null) return@collect
            if (state.camera.scale > MOST_AFTER) state.map.find(opened)?.let { state.map.sheets[it] }?.let { state.moveTo(state.window.at(it.x, it.y, MOST_AFTER)) }
            // One of the notes around the chosen one goes back among them, with its card in front as it was.
            if (state.chosen != opened && state.near.none { state.map.sheets[it.sheet].note.id == opened }) {
                state.choose(opened)
                state.opened = opened
            }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.awaited?.let(state.map::find).takeIf { state.window.width > 0f } }.collect { sheet ->
            val id = state.awaited
            if (sheet == null || id == null) return@collect
            if (state.chosen != id) {
                state.choose(id)
                state.opened = id
            }
            state.awaited = null
            val to = state.aroundChosen() ?: return@collect
            // Out of sight it is simply there; in sight it is gone to.
            if (cards?.covered == true || state.door.value < 1f) state.moveTo(to) else scope.launch { state.fly(to) }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.wanted }.collect { to ->
            state.wanted = null
            if (to != null) scope.launch { if (to.isAt(state.home)) state.flyHome() else state.fly(to) }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.hits }.collectLatest { hits ->
            if (hits == null) return@collectLatest
            val sheets = state.map.sheets.indices.filter { state.map.sheets[it].note.id in hits }
            // The keyboard comes up meanwhile, and what was found should be over it.
            delay(120)
            state.map.bounds(sheets)?.let { state.fly(state.window.fit(it, most = 0.9f, least = state.home.scale), 420) }
        }
    }
    val focus = remember { FocusRequester() }
    // The map has the keys, but for the search's field and a note beside it.
    LaunchedEffect(open, state.searching) { if (open && !state.searching && !beside) runCatching { focus.requestFocus() } }

    Box(modifier.fillMaxSize().onSizeChanged { size = it }.testTag("note-map")) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (glassChosen) Modifier.glassScene(scene) else Modifier)
                .noteMap(state, look, measurer, edges)
                .then(if (open) Modifier.focusRequester(focus).onKeyEvent(touch::key).focusable().mapTouch(touch) else Modifier),
        ) {
            state.nodes.forEach { sheet -> state.map.sheets.getOrNull(sheet)?.let { key(it.note.id.value) { SheetNode(state, look, measurer, sheet) } } }
        }
        if (open) {
            MapMarks(state, look, onChoose = choose, onOpen = openSheet, onGo = touch::go)
            if (state.loaded && state.map.sheets.isEmpty()) {
                EmptyState(Icons.Outlined.Hub, strings.emptyMap, strings.emptyMapHint, Modifier.align(Alignment.Center))
            }
        }
        CompositionLocalProvider(LocalGlassScene provides scene) {
            // They come with the map and go with it, so they aren't left over the list.
            Box(Modifier.matchParentSize().graphicsLayer { alpha = step(0.45f, 1f, state.door.value) }.then(if (open) Modifier else Modifier.clearAndSetSemantics { })) {
                if (open || state.inSight) Controls(state, look, scope, latest, choose, openSheet, bottom, side, peek = if (enters) 22.dp else 0.dp)
            }
        }
    }
}

@Composable
private fun BoxScope.Controls(
    state: NoteMapState,
    look: MapLook,
    scope: kotlinx.coroutines.CoroutineScope,
    asks: MapAsks,
    onChoose: (Int) -> Unit,
    onOpen: (Int) -> Unit,
    bottom: Dp,
    side: Dp,
    peek: Dp,
) {
    val strings = SheafTheme.strings
    MapTopBar(state, look, onClose = asks.onClose, onHome = { state.forget(); scope.launch { state.flyHome() } }, Modifier.align(Alignment.TopCenter).padding(end = side))
    val lead = Modifier.align(if (side > 0.dp) Alignment.BottomStart else Alignment.BottomCenter).padding(bottom = bottom)
    // Kept while they go, when nothing is chosen any more.
    var centre by remember { mutableStateOf(state.chosen) }
    state.chosen?.let { centre = it }
    AnimatedVisibility(
        state.chosenSheet != null && !state.busy && side == 0.dp,
        enter = fadeIn() + slideInVertically { it / 3 },
        exit = fadeOut() + slideOutVertically { it / 3 },
        modifier = lead,
    ) {
        AnimatedContent(centre, transitionSpec = { fadeIn() togetherWith fadeOut() }, modifier = Modifier.widthIn(max = 480.dp)) { id ->
            MapCards(
                state,
                look,
                id,
                onOpen = onOpen,
                onLink = { other ->
                    val from = state.map.find(id)?.let { state.map.sheets[it].note } ?: return@MapCards
                    val to = state.map.sheets.getOrNull(other.sheet)?.note ?: return@MapCards
                    asks.onLink(from.id, to.id, noteName(to, strings))
                },
                side = peek,
            )
        }
    }
    AnimatedVisibility(
        state.choosing,
        enter = fadeIn() + scaleIn(initialScale = 0.94f) + slideInVertically { it / 6 },
        exit = fadeOut() + scaleOut(targetScale = 0.96f) + slideOutVertically { it / 6 },
        modifier = lead,
    ) { MapOptions(state, tallest = 420.dp, Modifier.padding(horizontal = Gutter).widthIn(max = 420.dp).fillMaxWidth()) }
    MapSearch(state, onChoose)
}

/** Says how large the map's window is, and how much of it lies under other things, the keyboard included once it is up. */
@Composable
private fun MapRoom(state: NoteMapState, size: IntSize, top: Dp, bottom: Dp, side: Dp) {
    val density = LocalDensity.current
    val rtl = SheafTheme.strings.rightToLeft
    val window = remember(size, top, bottom, side, rtl, density) {
        with(density) { MapWindow(size.width.toDp().value, size.height.toDp().value, top.value, bottom.value, left = if (rtl) side.value else 0f, right = if (rtl) 0f else side.value) }
    }
    val ime = WindowInsets.ime
    LaunchedEffect(window, state.searching) {
        state.window = window
        if (state.searching) snapshotFlow { ime.getBottom(density) }.collectLatest { tall ->
            delay(80)
            state.window = window.copy(bottom = maxOf(window.bottom, with(density) { tall.toDp().value } + SEARCH_ROOM))
        }
    }
}

/** A sheet of the map as a node of its own: a note's page grows out of it, and shrinks back into it. */
@Composable
private fun BoxScope.SheetNode(state: NoteMapState, look: MapLook, measurer: TextMeasurer, i: Int) {
    val sheet = state.map.sheets[i]
    Box(
        Modifier
            .align(AbsoluteAlignment.TopLeft)
            .size(SHEET_WIDTH.dp, SHEET_HEIGHT.dp)
            .graphicsLayer {
                val at = state.camera
                translationX = (state.window.across(at, sheet.x) - SHEET_WIDTH / 2).dp.toPx()
                translationY = (state.window.down(at, sheet.y) - SHEET_HEIGHT / 2).dp.toPx()
                scaleX = at.scale
                scaleY = at.scale
                rotationZ = sheetTilt(sheet, at.scale)
            }
            .noteContainer(sheet.note.id, paperColor(look, sheet, i, state), 11.dp, onMap = true)
            .mapSheet(state, look, measurer, i),
    )
}

/**
 * The map for a screen reader, and for tests: a place for each sheet and island in sight, once the map lies still. They take
 * no touches; those are the map's own.
 */
@Composable
private fun BoxScope.MapMarks(state: NoteMapState, look: MapLook, onChoose: (Int) -> Unit, onOpen: (Int) -> Unit, onGo: (Int) -> Unit) {
    val strings = SheafTheme.strings
    var marks by remember { mutableStateOf<Marks?>(null) }
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.map, state.camera, state.window) to (state.moving to state.until) }.collectLatest { (at, how) ->
            if (how.first) return@collectLatest
            delay(MARKS_AFTER_MS)
            marks = marksOf(state)
        }
    }
    val shown = marks?.takeIf { it.map === state.map } ?: return
    val map = shown.map
    Box(Modifier.matchParentSize()) {
        shown.islands.forEach { (i, at) ->
            val island = map.islands[i]
            key(island.kind.key) {
                Box(
                    Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(at.left.dp, at.top.dp).size(at.width.dp, at.height.dp).testTag("map-island:${island.kind.key}").semantics {
                        contentDescription = strings.islandWithNotes(look.islandNames.getOrElse(i) { "" }, island.sheets.count(state::there))
                        heading()
                        onClick { onGo(i); true }
                    },
                )
            }
        }
        shown.sheets.forEach { (i, at) ->
            val sheet = map.sheets[i]
            key(sheet.note.id.value) {
                Box(
                    Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(at.left.dp, at.top.dp).size(at.width.dp, at.height.dp).testTag("map-sheet:${sheet.note.id.value}").semantics {
                        contentDescription = listOf(look.names.getOrElse(i) { "" }, look.islandNames.getOrElse(sheet.island) { "" }, if (sheet.links > 0) strings.neighbours(map.threads(i).size) else strings.noNeighbours).joinToString(if (strings.rightToLeft) "، " else ", ")
                        role = Role.Button
                        selected = state.chosen == sheet.note.id
                        onClick(strings.chooseOnMap) { onChoose(i); true }
                        customActions = listOf(CustomAccessibilityAction(strings.openNote) { onOpen(i); true })
                    },
                )
            }
        }
    }
}

private class Marks(val map: NoteMap, val islands: List<Pair<Int, androidx.compose.ui.geometry.Rect>>, val sheets: List<Pair<Int, androidx.compose.ui.geometry.Rect>>)

private fun marksOf(state: NoteMapState): Marks {
    val map = state.map
    val window = state.window
    val at = state.camera
    val seen = androidx.compose.ui.geometry.Rect(0f, 0f, window.width, window.height)
    val islands = map.islands.indices.mapNotNull { i ->
        val island = map.islands[i]
        if (island.sheets.none(state::there)) return@mapNotNull null
        val place = androidx.compose.ui.geometry.Rect(window.across(at, island.left), window.down(at, island.top) - 24f, window.across(at, island.right), window.down(at, island.top))
        (i to place).takeIf { place.overlaps(seen) }
    }
    val sheets = map.landmarks.asSequence().filter(state::there).map { it to state.placeOf(map.sheets[it], at) }.filter { seen.contains(it.second.center) }.take(MARKS_MOST).toList()
    // Island by island, as they are read.
    return Marks(map, islands, sheets.sortedBy { map.sheets[it.first].island })
}

/** The way back at the start, where someone is on the map beside it, and at the end the whole map and what it shows. */
@Composable
private fun MapTopBar(state: NoteMapState, look: MapLook, onClose: () -> Unit, onHome: () -> Unit, modifier: Modifier) {
    val strings = SheafTheme.strings
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, strings.closeMap, onClose, Modifier.testTag("map-close"))
        val island = state.island
        val name = if (island == null) strings.allNotes else look.islandNames.getOrElse(island) { "" }
        val count = if (island == null) state.map.sheets.indices.count(state::there) else state.map.islands[island].sheets.count(state::there)
        val until = state.until
        if (until != null && !state.choosing) Box(Modifier.weight(1f)) {
            // A map of the past says so for as long as it is one, and one tap brings it back to now.
            PastPill(monthTitle(monthOf(until), strings), count) { state.until = null }
        } else BoxWithConstraints(Modifier.weight(1f)) {
            // In a narrow window the name is worth more than the number.
            val narrow = maxWidth < 160.dp
            GlassSurface(CircleShape, SheafTheme.extras.searchBar, depth = GlassDepth.Button) {
                AnimatedContent(Triple(name, island?.let { look.islands.getOrNull(it)?.dot }, count), contentKey = { it.first }, transitionSpec = { fadeIn() togetherWith fadeOut() }) { (name, dot, count) ->
                    Row(
                        Modifier.height(48.dp).padding(horizontal = if (narrow) 14.dp else 18.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (dot != null) Box(Modifier.size(12.dp).background(dot, RoundedCornerShape(3.dp)))
                        Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (!narrow) Text(count.toString(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        AnimatedVisibility(!state.atHome, enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut() + scaleOut(targetScale = 0.8f)) {
            RoundButton(Icons.Rounded.CropFree, strings.wholeMap, onHome, Modifier.testTag("map-home"))
        }
        Box {
            RoundButton(if (state.choosing) Icons.Rounded.Close else Icons.Rounded.Tune, if (state.choosing) strings.close else strings.mapOptions, state::options, Modifier.testTag("map-options"))
            // Its colours say something else than usual.
            if (state.lens != MapLens.Folder && !state.choosing) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(10.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

@Composable
private fun PastPill(month: String, count: Int, onNow: () -> Unit) {
    val strings = SheafTheme.strings
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(scheme.tertiaryContainer)
            .clickable(onClickLabel = strings.backToNow, role = Role.Button) {
                haptics.tick()
                onNow()
            }
            .testTag("map-past")
            .padding(start = 14.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.History, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
        Text(month, style = MaterialTheme.typography.titleSmall, color = scheme.onTertiaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(count.toString(), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Normal), color = scheme.onTertiaryContainer, maxLines = 1)
        Icon(Icons.Rounded.Close, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
    }
}

/** The search of the map, where the dock was: what is found stays lit, and the first of it opens with the keyboard's key. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.MapSearch(state: NoteMapState, onChoose: (Int) -> Unit) {
    val strings = SheafTheme.strings
    AnimatedVisibility(
        state.searching,
        enter = fadeIn() + slideInVertically { it / 3 },
        exit = fadeOut() + slideOutVertically { it / 3 },
        modifier = Modifier.align(Alignment.BottomCenter).imePadding(),
    ) {
        val focus = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        val found = state.hits?.let { hits -> state.map.sheets.count { it.note.id in hits } }
        GlassSurface(
            CircleShape,
            SheafTheme.extras.searchBar,
            Modifier.navigationBarsPadding().padding(start = Gutter, end = Gutter, bottom = DockMargin).widthIn(max = 480.dp).fillMaxWidth(),
            elevation = 6.dp,
        ) {
            SearchBarDefaults.InputField(
                query = state.query,
                onQueryChange = { state.query = it },
                onSearch = {
                    focusManager.clearFocus()
                    val hits = state.hits.orEmpty()
                    if (hits.size == 1) state.map.find(hits.first())?.let(onChoose)
                },
                expanded = true,
                onExpandedChange = { if (!it) state.leaveSearch() },
                placeholder = { Text(strings.searchNoteMap, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { IconButton(onClick = state::leaveSearch) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.closeSearch) } },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (found != null) {
                            Text(
                                if (found == 0) strings.nothingLit else strings.noteCount(found),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        if (state.query.isNotEmpty()) IconButton(onClick = { state.query = "" }) { Icon(Icons.Rounded.Close, contentDescription = strings.clear) } else Spacer(Modifier.size(12.dp))
                    }
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("map-search"),
            )
        }
    }
}

/** How large, at the most, a note that was zoomed in on is when its page closes: still a sheet among others. */
private const val MOST_AFTER = 1.2f
private const val MARKS_AFTER_MS = 160L
private const val MARKS_MOST = 60

/** The room of the search field over the keyboard, in dp. */
private const val SEARCH_ROOM = 76f
