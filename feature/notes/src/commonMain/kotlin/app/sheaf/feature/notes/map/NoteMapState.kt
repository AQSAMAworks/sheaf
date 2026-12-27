// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.MutatorMutex
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.RelatedNotes
import app.sheaf.feature.notes.NoteCard
import app.sheaf.feature.notes.settlingWhile
import kotlin.math.abs
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the colours of the map say. */
internal enum class MapLens { Folder, Recent, Todos }

/** One of the notes around the chosen one: its [sheet], and why it is there, a link or a suggestion. */
@Immutable
internal class Neighbour(val sheet: Int, val thread: MapThread?, val hint: MapHint?)

/**
 * The map of the notes as someone uses it: where they look from, the note they chose and which of its neighbours is on show,
 * and what else is open over it. The shell holds it, so the map is found as it was left, whatever was opened from it.
 */
@Stable
class NoteMapState internal constructor(
    startAt: MapCamera? = null,
    startChosen: NoteId? = null,
    startLens: MapLens = MapLens.Folder,
    startOffers: Boolean = true,
) {
    constructor() : this(startAt = null)

    /** What lies on it; empty until the notes were first laid out, see [loaded]. */
    internal var map by mutableStateOf(NoteMap.Empty)
    internal var loaded by mutableStateOf(false)

    /** The part of the window it is seen through. */
    internal var window by mutableStateOf(MapWindow(0f, 0f))

    /** The room the cards of a chosen note take over the bottom, in dp. */
    internal var cardRoom by mutableStateOf(0f)

    /** All of the map, which is where it opens. */
    internal val home: MapCamera by derivedStateOf { map.bounds()?.takeIf { window.width > 0f }?.let { window.fit(it, most = 0.62f) } ?: MapCamera() }
    private var place by mutableStateOf(startAt)

    /** Where it is looked at from now. Read while drawing, or through a derived state. */
    internal val camera: MapCamera get() = place ?: home
    internal val atHome: Boolean by derivedStateOf { place.let { it == null || it.isAt(home) } }

    /** A finger or a movement is changing [camera]; what is worked out for a map lying still waits. */
    internal var moving by mutableStateOf(false)
        private set

    /** Whether it moves by itself towards something chosen. */
    internal var flying by mutableStateOf(false)
        private set
    private val flights = MutatorMutex()

    /** 0 the list, 1 the map: how far the one has turned into the other. Read only while drawing. */
    internal val door = Animatable(0f)

    /** The rows and cards of the list on their way to their sheets, or back from them, by the sheet. */
    internal var rows by mutableStateOf<Map<Int, NoteCard>>(emptyMap())

    /** The map is on its way over the list or away from it, so it is there though it isn't open. */
    internal var ajar by mutableStateOf(false)

    /** Whether any of the map is to be seen, from the first of its opening to the last of its closing. */
    internal val inSight: Boolean by derivedStateOf { ajar || door.value > 0f }

    /** How far two fingers have brought it from the list, or null when none do. */
    internal var pinched by mutableStateOf<Float?>(null)

    /** Where the list and the map are both at home, to tell one's places in the other's. */
    internal var origin: LayoutCoordinates? = null

    /** The note whose links are lit. */
    var chosen by mutableStateOf(startChosen)
        private set

    /** Which card is in front: 0 the chosen note's own, then its neighbours'. */
    internal var card by mutableIntStateOf(0)

    /** When a note was last chosen, by the clock of the touches: its card comes up under the finger, and that isn't a tap on it. */
    internal var chosenAt = 0L

    /** The note about to be entered by zooming in on it, once the fingers let go. */
    internal var entering by mutableStateOf<NoteId?>(null)

    /** Only a picture of the map: nothing on it is a node of its own. */
    internal var still = false

    /** A note opened from here without being chosen: its sheet is where its page comes from and goes back to. */
    internal var opened by mutableStateOf<NoteId?>(null)

    /** The one under the mouse. */
    internal var hovered by mutableStateOf<NoteId?>(null)

    var choosing by mutableStateOf(false)
        internal set
    internal var searching by mutableStateOf(false)
    internal var query by mutableStateOf("")

    /** The notes [query] found; null while nothing is searched for. */
    internal var hits by mutableStateOf<Set<NoteId>?>(null)
    internal var lens by mutableStateOf(startLens)
    internal var offers by mutableStateOf(startOffers)

    /** The moment the map is shown at; null for now. */
    internal var until by mutableStateOf<Long?>(null)

    internal val chosenSheet: Int? by derivedStateOf { map.find(chosen)?.takeIf(::there) }

    /** The notes around the chosen one: what it is linked with, those with the most links first, then what may belong with it. */
    internal val near: List<Neighbour> by derivedStateOf { chosenSheet?.let(::around).orEmpty() }

    internal fun around(sheet: Int): List<Neighbour> {
        fun MapThread.other() = if (a == sheet) b else a
        fun MapHint.other() = if (a == sheet) b else a
        val linked = map.threads(sheet).filter { there(it.other()) }.sortedByDescending { map.sheets[it.other()].links }.map { Neighbour(it.other(), it, null) }
        if (!offers) return linked
        return linked + map.hints(sheet).filter { there(it.other()) }.sortedByDescending { it.related.score }.map { Neighbour(it.other(), null, it) }
    }

    /** The neighbour whose card is in front. */
    internal val pointed: Neighbour? get() = near.getOrNull(card - 1)

    /** Whether [sheet]'s note was there already at the moment shown. */
    internal fun there(sheet: Int): Boolean = until.let { it == null || map.sheets[sheet].note.createdAt <= it }

    /** The sheets drawn by a node of their own, because a note's page may come out of them. */
    internal val nodes: List<Int> by derivedStateOf { if (still) emptyList() else listOfNotNull(chosenSheet, map.find(opened)?.takeIf(::there)).distinct() }

    /** Where a row of the list is on the map's own ground, in pixels; null once it is gone from the screen. */
    internal fun boundsOf(row: NoteCard): Rect? {
        val at = row.place?.takeIf { it.isAttached } ?: return null
        val ground = origin?.takeIf { it.isAttached } ?: return null
        return ground.localBoundingBoxOf(at, clipBounds = false).takeIf { it.width > 0f && it.height > 0f }
    }

    /** How brightly each sheet is lit, 0 to 1. */
    internal val light: FloatArray by derivedStateOf {
        val found = hits
        val centre = chosenSheet
        val around = near
        FloatArray(map.sheets.size) { i ->
            when {
                found != null -> if (map.sheets[i].note.id in found) 1f else 0.13f
                centre != null -> if (i == centre || around.any { it.sheet == i }) 1f else 0.22f
                lens == MapLens.Todos -> if (map.sheets[i].note.openTodos > 0) 1f else 0.25f
                else -> 1f
            }
        }
    }

    /** Something is chosen or searched for, so the rest keeps quiet. */
    internal val quiet: Boolean get() = hits != null || chosenSheet != null

    /** Something lies open over the map that Back closes first. */
    val busy: Boolean get() = choosing || searching

    fun closeTop() {
        if (choosing) choosing = false else leaveSearch()
    }

    /** Opens the search of the map, with the words it was last given while the map stays open. */
    fun search() {
        choosing = false
        forget()
        // It stays where it is while the keyboard takes its room.
        place = camera
        searchedFrom = camera
        searching = true
    }

    internal fun endSearch() {
        searching = false
        hits = null
    }

    /** Where the search began, to go back to once it is closed with nothing chosen. */
    private var searchedFrom: MapCamera? = null

    /** Somewhere to fly to as soon as the map can. */
    internal var wanted by mutableStateOf<MapCamera?>(null)

    /** Closes the search and goes back to where it began. */
    internal fun leaveSearch() {
        endSearch()
        wanted = searchedFrom
    }

    fun options() {
        endSearch()
        forget()
        choosing = !choosing
    }

    /** Chooses [id], whose links light up; its card comes to the front. */
    fun choose(id: NoteId?) {
        if (id != null) {
            choosing = false
            endSearch()
        }
        if (id != chosen) card = 0
        chosen = id
        opened = null
        entering = null
    }

    internal fun forget() = choose(null)

    /** Lays [next] out in place of what was there. */
    internal fun take(next: NoteMap) {
        map = next
        loaded = true
    }

    // The camera

    internal val least: Float get() = home.scale * 0.6f
    internal val most: Float get() = maxOf(window.pageScale * 1.02f, home.scale)

    /** The window less what the cards cover, when they are up. */
    internal val clear: MapWindow get() = if (cardRoom > 0f && chosenSheet != null) window.copy(bottom = window.bottom + cardRoom) else window

    /** Stops whatever movement is on: the map is in someone's hand. */
    internal suspend fun <R> hold(hand: suspend () -> R): R = flights.mutate(MutatePriority.UserInput) {
        moving = true
        try {
            hand()
        } finally {
            moving = false
        }
    }

    internal fun moveTo(camera: MapCamera) {
        place = camera
    }

    internal suspend fun fly(to: MapCamera, millis: Int = FLIGHT_MS) = flights.mutate {
        val from = camera
        if (from == to) return@mutate
        moving = true
        flying = true
        try {
            animate(0f, 1f, animationSpec = tween(millis, easing = FastOutSlowInEasing)) { at, _ -> place = MapCamera.between(from, to, at) }
            place = to
        } finally {
            moving = false
            flying = false
        }
    }

    internal suspend fun flyHome(millis: Int = FLIGHT_MS) {
        fly(home, millis)
        place = null
    }

    /** After a push of the finger: on in the direction it went, [velocity] in dp a second, and to rest. */
    internal suspend fun glide(x: Float, y: Float) = flights.mutate {
        val from = camera
        moving = true
        try {
            animate(0f, 1f, animationSpec = tween(GLIDE_MS, easing = { 1f - (1f - it) * (1f - it) * (1f - it) })) { at, _ ->
                place = held(from.copy(x = from.x - x * GLIDE_FAR * at / from.scale, y = from.y - y * GLIDE_FAR * at / from.scale))
            }
        } finally {
            moving = false
        }
    }

    /** [camera] with something of the map still in sight, so nobody ends up looking at nothing. */
    internal fun held(camera: MapCamera): MapCamera {
        val all = map.bounds() ?: return camera
        val x = window.clearWidth * 0.35f / camera.scale
        val y = window.clearHeight * 0.35f / camera.scale
        return camera.copy(x = camera.x.coerceIn(minOf(all.left + x, all.right - x), maxOf(all.left + x, all.right - x)), y = camera.y.coerceIn(minOf(all.top + y, all.bottom - y), maxOf(all.top + y, all.bottom - y)))
    }

    /** The camera for the chosen note and the ones around it. */
    internal fun aroundChosen(): MapCamera? {
        val centre = chosenSheet ?: return null
        val sheets = map.sheets
        return clear.focus(sheets[centre], near.map { sheets[it.sheet] }, camera, least = maxOf(0.42f, home.scale), most = camera.scale.coerceIn(0.95f, 1.2f))
    }

    /** The camera for the chosen note and the neighbour on show, or for all of them when the note's own card is. */
    internal fun forCard(): MapCamera? {
        val centre = chosenSheet ?: return null
        val other = pointed ?: return aroundChosen()
        return clear.pair(map.sheets[centre], map.sheets[other.sheet], least = home.scale)
    }

    /** Which island someone is looking at; null when it is the whole map, or the sea between them. */
    internal val island: Int? by derivedStateOf {
        chosenSheet?.let { return@derivedStateOf map.sheets[it].island.takeIf { map.islands.size > 1 } }
        val at = camera
        if (map.islands.size < 2 || at.scale <= home.scale * 1.5f) return@derivedStateOf null
        val room = clear
        val x = at.x + (room.left - room.right) / 2 / at.scale
        val y = at.y + (room.top - room.bottom) / 2 / at.scale
        map.islands.indices.minByOrNull { map.islands[it].outside(x, y) }?.takeIf { map.islands[it].outside(x, y) < 90f }
    }

    /** The sheet at a spot of the window, or one so close to it that it was meant. */
    internal fun sheetAt(x: Float, y: Float): Int? {
        val at = camera
        var best: Int? = null
        var least = NEAR_MISS
        val lit = light
        for (i in map.sheets.indices) {
            if (!there(i)) continue
            val sheet = map.sheets[i]
            val dx = (abs(window.across(at, sheet.x) - x) - SHEET_WIDTH * at.scale / 2).coerceAtLeast(0f)
            val dy = (abs(window.down(at, sheet.y) - y) - SHEET_HEIGHT * at.scale / 2).coerceAtLeast(0f)
            // Between two, the lit one.
            val far = hypot(dx, dy) - if (lit.getOrElse(i) { 1f } > 0.5f) 4f else 0f
            if (far < least) {
                least = far
                best = i
            }
        }
        return best
    }

    internal fun islandAt(x: Float, y: Float): Int? {
        val at = camera
        val mx = (x - window.width / 2) / at.scale + at.x
        val my = (y - window.height / 2) / at.scale + at.y
        return map.islands.indexOfFirst { it.holds(mx, my) }.takeIf { it >= 0 }
    }

    /** The sheet nearest to the middle of what can be seen. */
    internal fun middleSheet(): Int? {
        val at = camera
        return map.sheets.indices.filter(::there).minByOrNull { hypot(map.sheets[it].x - at.x, map.sheets[it].y - at.y) }
    }

    /**
     * Puts the map in the state it opens in, for someone who comes from [view], or from the note [from]: on the whole of it,
     * or on the folder they were in, or on that note with its neighbours lit.
     */
    fun arrive(view: NoteView = NoteView.All, from: NoteId? = null) {
        choosing = false
        endSearch()
        query = ""
        until = null
        choose(from)
        place = null
        val key = (view as? NoteView.InFolder)?.let { "folder:${it.id.value}" }
        awaited = from
        place = if (from != null) {
            null
        } else {
            map.islands.firstOrNull { it.kind.key == key }?.takeIf { map.islands.size > 1 }?.let { window.fit(map.bounds(it.sheets)!!, most = 0.8f) }
        }
    }

    /** A note asked for before it was laid out, as one just made is; gone to as soon as it is there. */
    internal var awaited by mutableStateOf<NoteId?>(null)

    /** Chooses [id] and goes to it, wherever the map was. */
    fun bring(id: NoteId) {
        if (chosen != id) choose(id)
        awaited = id
    }

    /** A note made from the map: it comes back to a sheet of its own. */
    fun expect(id: NoteId) {
        choose(null)
        opened = id
        awaited = id
    }

    /** The folder whose island is looked at, for a note made there. */
    val folderInSight: FolderId? get() = island?.let { map.islands[it].kind as? IslandKind.InFolder }?.folder?.id

    /** Whether [id] has anything around it to show. */
    fun hasAround(id: NoteId): Boolean = map.find(id)?.let { around(it).isNotEmpty() } == true

    /** Stands open with no list to come from, as beside a rail. */
    suspend fun standOpen() = door.snapTo(1f)

    /** Where [sheet] is in the window, in dp. */
    internal fun placeOf(sheet: MapSheet, camera: MapCamera = this.camera): Rect {
        val width = SHEET_WIDTH * camera.scale
        val height = SHEET_HEIGHT * camera.scale
        val left = window.across(camera, sheet.x) - width / 2
        val top = window.down(camera, sheet.y) - height / 2
        return Rect(left, top, left + width, top + height)
    }

    companion object {
        internal const val FLIGHT_MS = 480
        private const val GLIDE_MS = 700
        private const val GLIDE_FAR = 0.26f

        /** How far beside a sheet a finger may land, in dp. */
        private const val NEAR_MISS = 16f

        val Saver: Saver<NoteMapState, Any> = listSaver(
            save = { state ->
                val at = state.place
                listOf(at?.x, at?.y, at?.scale, state.chosen?.value, state.lens.name, state.offers)
            },
            restore = { kept ->
                val scale = kept[2] as Float?
                NoteMapState(
                    startAt = scale?.let { MapCamera(kept[0] as Float, kept[1] as Float, it) },
                    startChosen = (kept[3] as String?)?.let(::NoteId),
                    startLens = MapLens.valueOf(kept[4] as String),
                    startOffers = kept[5] as Boolean,
                )
            },
        )
    }
}

/** How far a spot is from an island, 0 on it. */
private fun MapIsland.outside(x: Float, y: Float): Float =
    if (holds(x, y)) 0f else hypot((x - middleX).let { abs(it) - (right - left) / 2 }.coerceAtLeast(1f), (y - middleY).let { abs(it) - (bottom - top) / 2 }.coerceAtLeast(1f))

@Composable
fun rememberNoteMapState(start: () -> NoteMapState = { NoteMapState() }): NoteMapState = rememberSaveable(saver = NoteMapState.Saver) { start() }

/**
 * Keeps [state]'s map as the notes are, worked out away from the screen's thread. It begins a moment after the app is there,
 * so that the map stands ready before it is asked for and the first screen waits for nothing; [wanted] asks for it at once.
 * [shape] is the width of the room it has over the height, which the islands of a first map are laid out for.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun NoteMapReader(notes: NoteRepository, state: NoteMapState, wanted: Boolean, shape: Float, covered: () -> Boolean = { false }) {
    val hurry = rememberUpdatedState(wanted || state.ajar)
    LaunchedEffect(notes, state) {
        if (!hurry.value) withTimeoutOrNull(WARM_AFTER_MS) { snapshotFlow { hurry.value }.first { it } }
        var places = notes.mapPlaces()
        val hints = channelFlow {
            // Suggestions read every note. A first map waits for them, to lay related notes together; one that is there
            // already asks each time it is opened, and shows those it has until then.
            send(if (places.notes.isEmpty()) notes.related(PER_NOTE) else emptyList())
            combine(notes.links, snapshotFlow { hurry.value }) { links, asked -> links.takeIf { asked } }.distinctUntilChanged().collectLatest { asked ->
                if (asked != null) {
                    delay(RELATED_AFTER_MS)
                    send(notes.related(PER_NOTE))
                }
            }
        }
        combine(notes.notes, notes.folders, notes.links, hints.distinctUntilChanged()) { all, folders, links, suggested -> Library(all, folders, links, suggested) }
            .distinctUntilChanged()
            .settlingWhile(covered)
            .conflate()
            .mapLatest { library -> withContext(Dispatchers.Default) { layOutMap(library.notes, library.folders, library.links, library.related, places, shape) } }
            .collect { next ->
                state.take(next)
                if (next.places != places && next.sheets.isNotEmpty()) {
                    places = next.places
                    notes.keepMapPlaces(places)
                }
            }
    }
    // What is searched for on the map is looked up in the whole of each note, as anywhere else.
    LaunchedEffect(notes, state) {
        snapshotFlow { state.query.trim().takeIf { state.searching }.orEmpty() }.transformLatest { words ->
            if (words.isEmpty()) return@transformLatest emit(null)
            delay(SEARCH_AFTER_MS)
            notes.search(words, limit = SEARCH_MOST).collect { found -> emit(found.mapTo(HashSet()) { it.id }) }
        }.collect { found -> state.hits = found.takeIf { state.searching } }
    }
}

private data class Library(
    val notes: List<NoteSummary>,
    val folders: List<Folder>,
    val links: List<NoteLink>,
    val related: List<RelatedNotes>,
)

internal fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

private const val WARM_AFTER_MS = 1_200L
private const val RELATED_AFTER_MS = 500L
private const val SEARCH_AFTER_MS = 120L
private const val SEARCH_MOST = 500
private const val PER_NOTE = 3
