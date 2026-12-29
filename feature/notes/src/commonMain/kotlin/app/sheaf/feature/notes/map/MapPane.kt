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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.LocalGlassScene
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.confirm
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.glassScene
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.scaleIn
import app.sheaf.core.designsystem.motion.scaleOut
import app.sheaf.core.designsystem.motion.slideInVertically
import app.sheaf.core.designsystem.motion.slideOutVertically
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.rememberGlassScene
import app.sheaf.core.designsystem.threshold
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NotePair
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
    val actions: MapActions,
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
    /** Whether the map has a button for its search, where there is none in a dock under it. */
    searches: Boolean = !enters,
) {
    val density = LocalDensity.current
    val look = rememberMapLook(state.map)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val cards = LocalNoteCards.current
    val strings = SheafTheme.strings
    val scene = rememberGlassScene()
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
    val openSheet: (NoteId) -> Unit = { id ->
        state.opened = id
        scope.launch {
            withFrameNanos { }
            withFrameNanos { }
            latest.onOpen(id)
        }
    }
    val choose: (NoteId) -> Unit = { id ->
        val waits = state.joining
        state.tip = false
        state.chosenAt = nowMs()
        state.choose(waits ?: id)
        if (waits != null && waits != id) {
            haptics.confirm()
            state.linking = id
            if (state.near.none { it.thread != null && state.map.sheets[it.sheet].note.id == id }) latest.actions.link(waits, id)
        }
        scope.launch { state.aroundChosen()?.let { state.fly(it) } }
        if (isBeside && waits == null) latest.onOpen(id)
    }
    val touch = remember(state, enters) {
        MapTouch(state, scope, enters, onChoose = { choose(it) }, onOpen = { openSheet(it) }, onMove = { note, folder -> latest.actions.move(note, folder) }, haptics)
    }
    // A sheet that was put down waits where it was let go until the map has it on its island, and goes to its place from there.
    LaunchedEffect(state) {
        snapshotFlow { state.carried?.takeIf { it.landing } to state.map }.collectLatest { (put, map) ->
            if (put == null) return@collectLatest
            val sheet = map.find(put.note)?.let { map.sheets[it] }
            if (put.over != null && sheet != null && map.islands[sheet.island].kind.key == put.from) delay(LANDING_MS)
            state.putDown(put)
        }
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
            // The keyboard comes up meanwhile, and what was found should be over it.
            delay(120)
            val map = state.map
            map.bounds(map.sheets.indices.filter { map.sheets[it].note.id in hits })?.let { state.fly(state.window.fit(it, most = 0.9f, least = state.home.scale).legible(), 420) }
        }
    }
    // What was said of a note is over once something else is looked for.
    LaunchedEffect(state) { snapshotFlow { state.searching || state.choosing }.collect { if (it) latest.actions.hush() } }
    // Which folder to move a note to, for whoever doesn't carry its sheet there.
    var moving by remember { mutableStateOf<NoteId?>(null) }
    moving?.let { note -> asks.actions.Folders(note, state.map.find(note)?.let { state.map.sheets[it].note.folder }, onDone = { moving = null }) }
    val focus = remember { FocusRequester() }
    // The map has the keys, but for the search's field and a note beside it or over it.
    val covered = cards?.covered == true
    LaunchedEffect(open, state.searching, state.joining != null, beside, covered) { if (open && !state.searching && !beside && !covered) runCatching { focus.requestFocus() } }

    Box(modifier.fillMaxSize().onSizeChanged { size = it }.testTag("note-map")) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (glassChosen) Modifier.glassScene(scene) else Modifier)
                .noteMap(state, look, measurer)
                .then(if (open) Modifier.focusRequester(focus).onKeyEvent(touch::key).focusable().mapTouch(touch) else Modifier),
        ) {
            state.nodes.forEach { sheet -> state.map.sheets.getOrNull(sheet)?.let { key(it.note.id.value) { SheetNode(state, look, measurer, sheet) } } }
        }
        if (open) {
            MapMarks(state, look, onChoose = choose, onOpen = openSheet, onGo = { key -> state.map.run { islands + parts }.firstOrNull { it.kind.key == key }?.let(touch::go) }, onMoveTo = { moving = it })
            if (state.loaded && state.map.sheets.isEmpty()) {
                EmptyState(Icons.Outlined.Hub, strings.emptyMap, strings.emptyMapHint, Modifier.align(Alignment.Center))
            }
        }
        CompositionLocalProvider(LocalGlassScene provides scene) {
            // They come with the map and go with it, so they aren't left over the list.
            Box(Modifier.matchParentSize().graphicsLayer { alpha = step(0.3f, 0.8f, state.door.value) }.then(if (open) Modifier else Modifier.clearAndSetSemantics { })) {
                if (open || state.inSight) Controls(state, look, scope, latest, choose, openSheet, { moving = it }, bottom, side, peek = if (enters) 22.dp else 0.dp, searches = searches)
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
    onChoose: (NoteId) -> Unit,
    onOpen: (NoteId) -> Unit,
    onMoveTo: (NoteId) -> Unit,
    bottom: Dp,
    side: Dp,
    peek: Dp,
    searches: Boolean,
) {
    val strings = SheafTheme.strings
    MapTopBar(state, look, searches = searches, onClose = asks.onClose, onHome = { if (state.joining == null) state.forget(); scope.launch { state.flyHome() } }, Modifier.align(Alignment.TopCenter).padding(end = side))
    val lead = Modifier.align(if (side > 0.dp) Alignment.BottomStart else Alignment.BottomCenter).padding(bottom = bottom)
    // Kept while they go, when nothing is chosen any more.
    var centre by remember { mutableStateOf(state.chosen) }
    var offering by remember { mutableStateOf(false) }
    state.chosen?.let {
        centre = it
        offering = state.round.isNotEmpty()
    }
    AnimatedVisibility(
        state.chosenSheet != null && !state.busy && side == 0.dp,
        enter = fadeIn() + slideInVertically { it / 3 },
        exit = fadeOut() + slideOutVertically { it / 3 },
        modifier = lead,
    ) {
        // Null while the suggestions are gone through, whose cards are not one note's.
        AnimatedContent(centre.takeIf { !offering }, transitionSpec = { fadeIn() togetherWith fadeOut() }, modifier = Modifier.widthIn(max = 480.dp)) { id ->
            if (id == null) OfferCards(state, look, onOpen, asks.actions, side = peek)
            else MapCards(
                state,
                look,
                id,
                onOpen = onOpen,
                actions = asks.actions,
                side = peek,
                onMoveTo = onMoveTo,
            )
        }
    }
    AnimatedVisibility(
        state.choosing,
        enter = fadeIn() + scaleIn(initialScale = 0.94f) + slideInVertically { it / 6 },
        exit = fadeOut() + scaleOut(targetScale = 0.96f) + slideOutVertically { it / 6 },
        modifier = lead,
    ) { MapOptions(state, tallest = 480.dp, Modifier.padding(horizontal = Gutter).widthIn(max = 420.dp).fillMaxWidth()) }
    AnimatedVisibility(
        state.joining != null && !state.searching,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = lead.padding(horizontal = Gutter),
    ) { Joining(state, look) }
    val untouched = state.atHome && state.chosenSheet == null && !state.busy && state.carried == null && state.hits == null && side == 0.dp
    // The first time, how to use it, and afterwards what it noticed: no more than a line, and only when there is something.
    AnimatedVisibility(
        state.tip && untouched && state.map.sheets.isNotEmpty(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = lead.padding(horizontal = Gutter),
    ) { Tip { state.tip = false } }
    val offered = state.offered.size
    var many by remember { mutableIntStateOf(offered) }
    if (offered > 0) many = offered
    val room = 48.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val under by animateFloatAsState(if (side != 0.dp) 0f else if (state.tip) TIP_ROOM * LocalDensity.current.fontScale else if (offered > 0) room.value + 8f else 0f)
    val speaking = asks.actions.speaking
    SideEffect {
        state.offerRoom = under
        state.saidRoom = if (speaking) SAID_ROOM else 0f
    }
    AnimatedVisibility(
        offered > 0 && !state.tip && untouched,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = lead.padding(horizontal = Gutter),
    ) {
        GlassSurface(CircleShape, SheafTheme.extras.searchBar, Modifier.squish(), elevation = 3.dp) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        state.goRound(state.offered.map { it.related }, 0)
                        scope.launch { state.forCard()?.let { state.fly(it) } }
                    }
                    .height(room)
                    .padding(horizontal = 18.dp)
                    .testTag("map-offers"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.AddLink, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(strings.linksOffered(many), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    MapSearch(state, look, onChoose)
}

/** That the next note touched is the one to link with, and the way out of that. */
@Composable
private fun Joining(state: NoteMapState, look: MapLook) {
    val strings = SheafTheme.strings
    var last by remember { mutableStateOf(state.joining) }
    state.joining?.let { last = it }
    val name = last?.let(state.map::find)?.let { look.names.getOrNull(it) }.orEmpty()
    Hint(Icons.Rounded.AddLink, strings.tapToLink(name), strings.cancel, Modifier.testTag("map-joining")) { state.choose(state.joining) }
}

@Composable
private fun Tip(onSeen: () -> Unit) {
    val strings = SheafTheme.strings
    Hint(Icons.Rounded.TouchApp, strings.mapTip, strings.close, Modifier.testTag("map-tip"), onSeen)
}

/** A line over the bottom of the map that says what a finger does now, with a way to be rid of it. */
@Composable
private fun Hint(icon: ImageVector, says: String, end: String, modifier: Modifier, onEnd: () -> Unit) {
    GlassSurface(RoundedCornerShape(24.dp), SheafTheme.extras.searchBar, modifier.widthIn(max = 480.dp), elevation = 3.dp) {
        Row(Modifier.padding(start = 18.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(says, style = MaterialTheme.typography.labelLarge, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite })
            IconButton(onClick = onEnd) { Icon(Icons.Rounded.Close, contentDescription = end) }
        }
    }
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
        state.nameRoom = 14f * density.fontScale
        if (state.searching) snapshotFlow { ime.getBottom(density) }.collectLatest { tall ->
            delay(80)
            state.window = window.copy(bottom = maxOf(window.bottom, with(density) { tall.toDp().value } + SEARCH_ROOM + if (state.joining == null) 0f else TIP_ROOM))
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
            // It takes no room of its own, and is laid out anew as the map moves: a frame of that composes nothing.
            .layout { measurable, _ ->
                val at = state.nodePaper(sheet.note.id)
                val paper = measurable.measure(Constraints.fixed(at.width.dp.roundToPx().coerceAtLeast(1), at.height.dp.roundToPx().coerceAtLeast(1)))
                layout(0, 0) {
                    paper.placeWithLayer(0, 0) {
                        translationX = at.left.dp.toPx()
                        translationY = at.top.dp.toPx()
                    }
                }
            }
            .noteContainer(sheet.note.id, paperColor(look, i), 11.dp, onMap = true)
            .mapSheet(state, look, measurer, i),
    )
}

/**
 * The map for a screen reader, and for tests: a place for each sheet and island in sight, once the map lies still. They take
 * no touches; those are the map's own.
 */
@Composable
private fun BoxScope.MapMarks(state: NoteMapState, look: MapLook, onChoose: (NoteId) -> Unit, onOpen: (NoteId) -> Unit, onGo: (ground: String) -> Unit, onMoveTo: (NoteId) -> Unit) {
    val strings = SheafTheme.strings
    val density = LocalDensity.current.density
    var marks by remember { mutableStateOf<Marks?>(null) }
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.map, state.camera, state.window) to listOf(state.moving, state.until, state.chosen, state.hits, state.lens) }.collectLatest { (at, how) ->
            if (how[0] == true) return@collectLatest
            delay(MARKS_AFTER_MS)
            marks = marksOf(state, density)
        }
    }
    val shown = marks?.takeIf { it.map === state.map } ?: return
    val map = shown.map
    Box(Modifier.matchParentSize()) {
        shown.grounds.forEach { ground ->
            val (island, name, at) = ground
            // Counted on the map they are of: what is read out may be asked for once the next one is there.
            val until = state.until
            val held = island.sheets.count { until == null || map.sheets[it].note.createdAt <= until }
            key(island.kind.key) {
                Box(
                    Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(at.left.dp, at.top.dp).size(at.width.dp, at.height.dp).testTag((if (island.within == null) "map-island:" else "map-hood:") + island.kind.key).semantics {
                        contentDescription = strings.islandWithNotes(name(look), held)
                        heading()
                        traversalIndex = ground.turn
                        onClick { onGo(island.kind.key); true }
                    },
                )
            }
        }
        shown.sheets.forEach { (i, at) ->
            val sheet = map.sheets[i]
            key(sheet.note.id.value) {
                Box(
                    Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(at.left.dp, at.top.dp).size(at.width.dp, at.height.dp).testTag("map-sheet:${sheet.note.id.value}").semantics {
                        contentDescription = listOf(look.names.getOrElse(i) { "" }, look.partNames.getOrElse(sheet.part) { "" }, strings.around(map.threads(i).size, map.hints(i).size.takeIf { state.offers } ?: 0)).joinToString(if (strings.rightToLeft) "، " else ", ")
                        role = Role.Button
                        selected = state.chosen == sheet.note.id
                        onClick(strings.chooseOnMap) { onChoose(sheet.note.id); true }
                        customActions = listOfNotNull(
                            CustomAccessibilityAction(strings.openNote) { onOpen(sheet.note.id); true },
                            CustomAccessibilityAction(strings.linkTo) { state.join(sheet.note.id); true }.takeIf { state.joins(sheet) },
                            CustomAccessibilityAction(strings.moveToFolder) { onMoveTo(sheet.note.id); true },
                        )
                        // Part by part, whatever lies above what.
                        traversalIndex = sheet.part + 1f
                    },
                )
            }
        }
    }
}

/** An island or a neighbourhood at [place]. [turn] is when it is read: before its sheets, and a land before its neighbourhoods. */
private data class GroundMark(val island: MapIsland, val name: (MapLook) -> String, val place: androidx.compose.ui.geometry.Rect, val turn: Float)

private class Marks(val map: NoteMap, val grounds: List<GroundMark>, val sheets: List<Pair<Int, androidx.compose.ui.geometry.Rect>>)

private fun marksOf(state: NoteMapState, density: Float): Marks {
    val map = state.map
    val window = state.window
    val at = state.camera
    val seen = androidx.compose.ui.geometry.Rect(0f, 0f, window.width, window.height)
    fun mark(island: MapIsland, turn: Float, name: (MapLook) -> String): GroundMark? {
        if (island.sheets.none(state::there)) return null
        val place = androidx.compose.ui.geometry.Rect(window.across(at, island.left), window.down(at, island.top) - 24f, window.across(at, island.right), window.down(at, island.top))
        return GroundMark(island, name, place, turn).takeIf { place.overlaps(seen) }
    }
    // Lands stand before the first of their parts, and the parts go by the order of the islands.
    val grounds = map.islands.mapIndexedNotNull { i, island -> mark(island, map.parts.indices.first { map.islandOf(it) == i } + 0.4f) { it.islandNames.getOrElse(i) { "" } } } +
        map.parts.indices.filter(map::isNamedHood).mapNotNull { i -> mark(map.parts[i], i + 0.7f) { it.partNames.getOrElse(i) { "" } } }
    // Those with their names on lie over the others, and what they cover can't be touched.
    val papers = state.papers.mapNotNull { paper -> map.find(paper.note)?.let { it to paper.at } }.associate { (i, at) -> i to androidx.compose.ui.geometry.Rect(at.left / density, at.top / density, at.right / density, at.bottom / density) }
    val sheets = map.landmarks.asSequence().filter(state::there).mapNotNull { i ->
        val place = papers[i] ?: state.placeOf(map.sheets[i], at)
        (i to place).takeIf { seen.contains(place.center) && (i in papers || papers.values.none { it.contains(place.center) }) }
    }.take(MARKS_MOST).toList()
    // Part by part, as they are read.
    return Marks(map, grounds, sheets.sortedBy { map.sheets[it.first].part })
}

/** The way back at the start, where someone is on the map beside it, and at the end the whole map and what it shows. */
@Composable
private fun MapTopBar(state: NoteMapState, look: MapLook, searches: Boolean, onClose: () -> Unit, onHome: () -> Unit, modifier: Modifier) {
    val strings = SheafTheme.strings
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // One step at a time, as the Back gesture does: first what lies over the map, then the map.
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, if (state.holdsCard) strings.closeCard else if (state.busy) strings.close else strings.closeMap, { if (!state.stepBack()) onClose() }, Modifier.testTag("map-close"))
        val island = state.island
        val hood = state.hood
        val hand = state.carried
        val called = if (hood != null) look.partNames.getOrElse(hood) { "" } else if (island == null) strings.allNotes else look.islandNames.getOrElse(island) { "" }
        val dot = if (hood != null) look.parts.getOrNull(hood)?.dot else island?.let { look.islands.getOrNull(it)?.dot }
        val name = if (hand == null || hand.landing) called else if (island == null) strings.dropSomewhere else strings.dropOn(called)
        val count = (if (hood != null) state.map.parts[hood].sheets else if (island != null) state.map.islands[island].sheets else state.map.sheets.indices).count(state::there)
        val until = state.until
        if (until != null && !state.choosing) Box(Modifier.weight(1f)) {
            // A map of the past says so for as long as it is one, and one tap brings it back to now.
            LensPill(Icons.Rounded.History, monthTitle(monthOf(until), strings), count, strings.backToNow, Modifier.testTag("map-past")) { state.until = null }
        } else if (state.lens != MapLens.Folder && !state.choosing && !state.quiet && hand == null) Box(Modifier.weight(1f)) {
            // And so does one that lights up only some of the notes.
            LensPill(state.lens.icon, state.lens.title(strings), state.standOut, strings.wholeMap, Modifier.testTag("map-lens")) { state.lens = MapLens.Folder }
        } else BoxWithConstraints(Modifier.weight(1f)) {
            // In a narrow window the name is worth more than the number.
            val narrow = maxWidth / LocalDensity.current.fontScale < 160.dp
            GlassSurface(CircleShape, SheafTheme.extras.searchBar, depth = GlassDepth.Button) {
                AnimatedContent(Triple(name, dot, count), contentKey = { it.first }, transitionSpec = { fadeIn() togetherWith fadeOut() }) { (name, dot, count) ->
                    Row(
                        Modifier.height(48.dp).padding(horizontal = if (narrow) 14.dp else 18.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (dot != null) Box(Modifier.size(12.dp).background(dot, RoundedCornerShape(3.dp)))
                        Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (!narrow && (hand == null || hand.landing)) Text(count.toString(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        AnimatedVisibility(!state.atHome || state.chosenSheet != null && state.joining == null, enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut() + scaleOut(targetScale = 0.8f)) {
            RoundButton(Icons.Rounded.CropFree, strings.wholeMap, onHome, Modifier.testTag("map-home"))
        }
        if (searches) RoundButton(Icons.Rounded.Search, strings.searchNoteMap, state::search, Modifier.testTag("map-find"))
        Box {
            RoundButton(if (state.choosing) Icons.Rounded.Close else Icons.Rounded.Tune, if (state.choosing) strings.close else strings.mapOptions, state::options, Modifier.testTag("map-options"))
        }
    }
}

@Composable
private fun LensPill(icon: ImageVector, says: String, count: Int, back: String, modifier: Modifier, onNow: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .squish()
            .height(48.dp)
            .clip(CircleShape)
            .background(scheme.tertiaryContainer)
            .clickable(onClickLabel = back, role = Role.Button) {
                haptics.tick()
                onNow()
            }
            .padding(start = 14.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
        Text(says, style = MaterialTheme.typography.titleSmall, color = scheme.onTertiaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Text(count.toString(), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Normal), color = scheme.onTertiaryContainer, maxLines = 1)
        Icon(Icons.Rounded.Close, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
    }
}

/** The search of the map, where the dock was: what is found stays lit, and the first of it opens with the keyboard's key. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.MapSearch(state: NoteMapState, look: MapLook, onChoose: (NoteId) -> Unit) {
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
        Column(Modifier.navigationBarsPadding().padding(start = Gutter, end = Gutter, bottom = DockMargin).widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The next touch still writes a link, so it is still said.
            if (state.joining != null) Joining(state, look)
            GlassSurface(
                CircleShape,
                SheafTheme.extras.searchBar,
                Modifier.fillMaxWidth(),
                elevation = 6.dp,
            ) {
                SearchBarDefaults.InputField(
                    query = state.query,
                    onQueryChange = { state.query = it },
                    onSearch = {
                        focusManager.clearFocus()
                        val hits = state.hits.orEmpty()
                        hits.singleOrNull()?.takeIf { state.map.find(it) != null }?.let(onChoose)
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
}

/** How large, at the most, a note that was zoomed in on is when its page closes: still a sheet among others. */
private const val MOST_AFTER = 1.2f
private const val MARKS_AFTER_MS = 320L
private const val MARKS_MOST = 60

/** How tall a snackbar is over the cards, in dp, with two lines in it. */
private const val SAID_ROOM = 84f

/** The room the first words about the map take over the bottom of it, in dp. */
private const val TIP_ROOM = 72f

/** A sheet that was put down is given up on after this, should its note not have moved. */
private const val LANDING_MS = 1_500L

/** The room of the search field over the keyboard, in dp. */
private const val SEARCH_ROOM = 76f
