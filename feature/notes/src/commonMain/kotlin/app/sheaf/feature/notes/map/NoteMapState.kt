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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.util.lerp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.NotePair
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.RelatedNotes
import app.sheaf.feature.notes.NoteCard
import app.sheaf.feature.notes.settlingWhile
import kotlin.math.abs
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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

/** What stands out on the map: all of it, what was written in lately, what has something left to do, or what no link leads to. */
internal enum class MapLens { Folder, Recent, Todos, Alone }

/** The sheet of a [note] that shows its name, where it was drawn last, in pixels, and whether that is at the edge of the window because its place is out of sight. */
internal class NamedPaper(val note: NoteId, val at: Rect, val aside: Boolean)

/** What a sheet that is a node of its own is laid out by: the room its name wants, how far it takes it, and how far it lies from its place, in dp. */
@Immutable
internal data class HeldPaper(val tag: Size, val grown: Float, val off: Offset)

/** One of the notes around the chosen one: its [sheet], and why it is there, a link or a suggestion; or neither, for another of its island. */
@Immutable
internal class Neighbour(val sheet: Int, val thread: MapThread?, val hint: MapHint?)

/** A sheet in the hand, [at] in dp in the window, over the island by the key [over] where it may be put down. [landing] once it was. */
@Immutable
internal data class Carried(val note: NoteId, val from: String, val at: Offset, val over: String? = null, val landing: Boolean = false)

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

    /** The room something said takes over the cards; only a flight begun meanwhile keeps out of it, since it goes by itself. */
    internal var saidRoom = 0f

    /** The room the line about suggestions takes over the bottom of the whole map, in dp. */
    internal var offerRoom by mutableStateOf(0f)

    /** And what the names of the islands along the top need more than their share of the map, as they never get too small to read. */
    internal var nameRoom by mutableStateOf(0f)

    /** All of the map, which is where it opens. A few notes are read from there; many are only seen. */
    internal val home: MapCamera by derivedStateOf {
        map.bounds()?.takeIf { window.width > 0f }?.let { window.copy(top = window.top + nameRoom, bottom = window.bottom + offerRoom).fit(it, most = if (map.sheets.size > FEW) 0.62f else 1f).legible() } ?: MapCamera()
    }
    private var place by mutableStateOf(startAt)

    /** The island it was opened for, by its key, until someone looks elsewhere. */
    private var facing by mutableStateOf<String?>(null)
    private val opening: MapCamera by derivedStateOf {
        facing?.let { key -> map.islands.firstOrNull { it.kind.key == key } }
            ?.takeIf { map.islands.size > 1 && window.width > 0f }
            ?.let { map.bounds(it.sheets) }?.let { window.fit(it, most = 0.8f).legible() } ?: home
    }

    /** Where it is looked at from now. Read while drawing, or through a derived state. */
    internal val camera: MapCamera get() = place ?: opening
    internal val atHome: Boolean by derivedStateOf { camera.isAt(home) }

    /** Where a flight will land. */
    internal var aim by mutableStateOf<MapCamera?>(null)
        private set

    /** A finger or a movement is changing [camera]; what is worked out for a map lying still waits. */
    internal var moving by mutableStateOf(false)
        private set

    private val flights = MutatorMutex()

    /** 0 the list, 1 the map: how far the one has turned into the other. Read only while drawing. */
    internal val door = Animatable(0f)

    /** The rows and cards of the list on their way to their sheets, or back from them. */
    internal var rows by mutableStateOf<Map<NoteId, NoteCard>>(emptyMap())
    internal var lifting: Job? = null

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

    // What the last frame of the map had: which sheets were papers with their names on, how far, and how large those want to be.
    // Kept here for the finger that looks for them, and for a sheet that becomes a node of its own.
    internal val papers = ArrayList<NamedPaper>()
    internal val grown = HashMap<NoteId, Float>()
    internal val tags = HashMap<NoteId, Size>()

    /** How far a paper lies from its place, in dp. */
    internal val offs = HashMap<NoteId, Offset>()

    /** The same for the sheets that are nodes, which are laid out by it. */
    internal val held = mutableStateMapOf<NoteId, HeldPaper>()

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
        // Of two that are looked at together only what is between them counts.
        val only = round.getOrNull(turn)?.takeIf { map.sheets[sheet].note.id == it.to }?.let { map.find(it.from) }
        fun MapThread.other() = if (a == sheet) b else a
        fun MapHint.other() = if (a == sheet) b else a
        val linked = map.threads(sheet).filter { there(it.other()) && (only == null || it.other() == only) }.sortedByDescending { map.sheets[it.other()].links }.map { Neighbour(it.other(), it, null) }
        if (!offers) return linked
        return linked + map.hints(sheet).filter { there(it.other()) && (only == null || it.other() == only) }.sortedByDescending { it.related.score }.map { Neighbour(it.other(), null, it) }
    }

    /** The cards behind the chosen note's: what is [near] it, or for a note that is alone the others of its island or neighbourhood, the last written in first. */
    internal val deck: List<Neighbour> by derivedStateOf { chosenSheet?.let(::deckOf).orEmpty() }

    internal fun deckOf(sheet: Int): List<Neighbour> = around(sheet).ifEmpty {
        map.parts[map.sheets[sheet].part].sheets.filter { it != sheet && there(it) }.sortedByDescending { map.sheets[it].note.updatedAt }.take(MATES_MOST).map { Neighbour(it, null, null) }
    }

    /** The neighbour whose card is in front. */
    internal val pointed: Neighbour? get() = deck.getOrNull(card - 1)

    /** All that is suggested on the map, the surest first. */
    internal val offered: List<MapHint> by derivedStateOf {
        if (!offers || until != null) emptyList() else map.hints.sortedByDescending { it.related.score }
    }

    /** Where a pair of notes stands: linked by now, still suggested, or with nothing between them that shows. */
    internal fun between(pair: RelatedNotes): Pair<Int, Neighbour>? {
        val centre = map.find(pair.to) ?: return null
        val other = map.find(pair.from) ?: return null
        return centre to Neighbour(other, map.threads(centre).firstOrNull { it.a == other || it.b == other }, map.hints(centre).firstOrNull { it.a == other || it.b == other })
    }

    /** The suggestions gone through one after the other, as they were when that began; empty outside of it. */
    internal var round by mutableStateOf<List<RelatedNotes>>(emptyList())
        private set

    /** Which of [round] is looked at. */
    internal var turn by mutableIntStateOf(0)
        private set

    /** Looks at the [at]th of [pairs], or at the whole map again after the last. */
    internal fun goRound(pairs: List<RelatedNotes>, at: Int) {
        // The note that is spoken of in the middle, and the one that speaks of it on the card.
        val sheet = pairs.getOrNull(at)?.let { map.find(it.to) }
        if (sheet == null) return forget()
        choose(map.sheets[sheet].note.id)
        round = pairs
        turn = at
        card = 1
    }

    /** The note that waits for the one it is to be linked with: the next that is chosen. */
    internal var joining by mutableStateOf<NoteId?>(null)

    /** The note the chosen one is being linked with, whose card comes to the front once it is. */
    internal var linking by mutableStateOf<NoteId?>(null)

    /** Has the chosen note wait for the one to link it with, and shows where that may be. */
    internal fun join(id: NoteId) {
        choose(id)
        joining = id
        wanted = home
    }

    /** Whether a link may be written into [sheet]'s note from here: not into one that is locked, or in a picture of the past. */
    internal fun joins(sheet: MapSheet): Boolean = until == null && !sheet.note.details.locked

    /** Nobody has used the map yet, so it says how. */
    internal var tip by mutableStateOf(false)

    /** The note that was just put on another island, named there until something else is done. */
    internal var landed by mutableStateOf<NoteId?>(null)

    /** The sheet someone is moving from one island to another. */
    internal var carried by mutableStateOf<Carried?>(null)

    /** The island under the sheet in the hand, on the map as it is by now. */
    internal val landing: Int? by derivedStateOf { carried?.over?.let { key -> map.islands.indexOfFirst { it.kind.key == key }.takeIf { it >= 0 } } }

    /** Whether [sheet] may be put on [island]: into its folder, or out of the one it is in. */
    internal fun takes(island: Int, sheet: Int): Boolean {
        val own = map.islands[map.sheets[sheet].island].kind
        val kind = map.islands[island].kind
        return if (kind is IslandKind.InFolder) kind != own else own is IslandKind.InFolder
    }

    /** Lets go of a sheet where the hand has it: from there it goes to its own place, wherever that is by now. */
    internal fun putDown(was: Carried) {
        if (carried == was) carried = null
        val sheet = map.find(was.note)?.let(map.sheets::get) ?: return
        grown[was.note] = 1f
        offs[was.note] = was.at - placeOf(sheet).center
    }

    internal fun carries(sheet: Int): Boolean = until == null && !still && !searching && map.islands.indices.any { takes(it, sheet) }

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

    /** The moment a note must have been written in since to count as lately; with a map of the past, counted from there. */
    private val lately: Long get() = (until ?: nowMs()) - LATELY_MS

    /** Whether [sheet] is one of those [lens] is about. */
    internal fun shownBy(lens: MapLens, sheet: Int): Boolean = there(sheet) && when (lens) {
        MapLens.Folder -> true
        MapLens.Recent -> map.sheets[sheet].note.updatedAt >= lately
        MapLens.Todos -> map.sheets[sheet].note.openTodos > 0
        MapLens.Alone -> map.threads(sheet).none { there(if (it.a == sheet) it.b else it.a) }
    }

    /** How many notes the map lights up now, for what stands over it. */
    internal val standOut: Int by derivedStateOf { map.sheets.indices.count { shownBy(lens, it) } }

    /** How brightly each sheet is lit, 0 to 1. */
    internal val light: FloatArray by derivedStateOf {
        val found = hits
        val centre = chosenSheet
        val around = near
        val front = pointed?.sheet
        FloatArray(map.sheets.size) { i ->
            when {
                found != null -> if (map.sheets[i].note.id in found) 1f else DIM
                joining != null -> 1f
                centre != null -> if (i == centre || i == front || around.any { it.sheet == i }) 1f else DIM
                else -> if (shownBy(lens, i)) 1f else DIM
            }
        }
    }

    /** Something is chosen or searched for, so the rest keeps quiet. */
    internal val quiet: Boolean get() = hits != null || chosenSheet != null && joining == null

    /** Something lies open over the map that Back closes first. */
    val busy: Boolean get() = choosing || searching || joining != null

    /** A note is chosen, with its card over the map, which Back puts away before it closes the map. */
    val holdsCard: Boolean get() = chosenSheet != null && joining == null

    /** Puts away what lies nearest: search, options, or the card of a chosen note. False when only the map itself is left. */
    fun stepBack(): Boolean {
        if (busy) closeTop() else if (holdsCard) forget() else return false
        return true
    }

    fun closeTop() {
        if (choosing) choosing = false else if (searching) leaveSearch() else choose(joining)
    }

    /** Opens the search of the map, with the words it was last given while the map stays open. */
    fun search() {
        choosing = false
        // What waits to be linked can be looked for too.
        val waits = joining
        forget()
        joining = waits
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
        joining?.let { chosen = it }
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
        round = emptyList()
        joining = null
        linking = null
        landed = null
        opened = null
        entering = null
    }

    internal fun forget() = choose(null)

    /** Lays [next] out in place of what was there. */
    internal fun take(next: NoteMap) {
        map = next
        loaded = true
        // One that was thrown away meanwhile leaves nothing chosen behind.
        if (chosen != null && awaited != chosen && next.find(chosen) == null) choose(null)
        if (joining != null && next.find(joining)?.let { joins(next.sheets[it]) } != true) joining = null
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
        aim = to
        try {
            animate(0f, 1f, animationSpec = tween(millis, easing = FastOutSlowInEasing)) { at, _ -> place = MapCamera.between(from, to, at) }
            place = to
        } finally {
            moving = false
            aim = null
        }
    }

    internal suspend fun flyHome(millis: Int = FLIGHT_MS) {
        fly(home, millis)
        facing = null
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
        return clear.focus(sheets[centre], near.map { sheets[it.sheet] }, camera, least = maxOf(0.42f, home.scale), most = camera.scale.coerceIn(0.95f, 1.2f)).legible()
    }

    /** The camera for the chosen note and the neighbour on show, or for all of them when the note's own card is. */
    internal fun forCard(): MapCamera? {
        val centre = chosenSheet ?: return null
        val other = pointed ?: return aroundChosen()
        val clear = clear.copy(bottom = clear.bottom + saidRoom)
        return clear.pair(map.sheets[centre], map.sheets[other.sheet], least = home.scale).legible()
    }

    /** Which island someone is looking at, or that of the card in front; null when it is the whole map, or the sea between them. */
    internal val island: Int? by derivedStateOf {
        if (carried != null) return@derivedStateOf landing
        if (joining == null) (pointed?.sheet ?: chosenSheet)?.let { return@derivedStateOf map.sheets[it].island.takeIf { map.islands.size > 1 } }
        if (map.islands.size < 2) null else nearest(map.islands, 90f)
    }

    /** And which neighbourhood of [NoteMap.parts], in the land of the notes in no folder; null anywhere else. */
    internal val hood: Int? by derivedStateOf {
        if (carried != null) return@derivedStateOf null
        if (joining == null) (pointed?.sheet ?: chosenSheet)?.let { return@derivedStateOf map.sheets[it].part.takeIf(map::isNamedHood) }
        nearest(map.parts, 40f)?.takeIf { map.isNamedHood(it) && (map.islands.size == 1 || map.parts[it].within == island) }
    }

    /** The one of [lands] in the middle of the window, or no further from it than [most]; null while the whole map is looked at. */
    private fun nearest(lands: List<MapIsland>, most: Float): Int? {
        val at = camera
        if (at.scale <= home.scale * 1.5f) return null
        val room = clear
        val x = at.x + (room.left - room.right) / 2 / at.scale
        val y = at.y + (room.top - room.bottom) / 2 / at.scale
        return lands.indices.minByOrNull { lands[it].outside(x, y) }?.takeIf { lands[it].outside(x, y) < most }
    }

    /** The sheet at a spot of the window, or one so close to it that it was meant. */
    internal fun sheetAt(x: Float, y: Float, density: Float): Int? {
        // The papers with names lie over the others, the first of them on top.
        papers.firstOrNull { it.at.inflate(3 * density).contains(Offset(x * density, y * density)) }?.let { paper -> map.find(paper.note)?.let { return it } }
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

    internal fun islandAt(x: Float, y: Float): Int? = onMap(x, y).let { at -> map.islands.indexOfFirst { it.holds(at.x, at.y) }.takeIf { it >= 0 } }

    /** The ground at a spot of the window that a tap goes to: a neighbourhood, or the island beside and around them. */
    internal fun groundAt(x: Float, y: Float): MapIsland? {
        val at = onMap(x, y)
        return map.parts.indices.firstOrNull { map.isNamedHood(it) && map.parts[it].holds(at.x, at.y) }?.let(map.parts::get) ?: map.islands.firstOrNull { it.holds(at.x, at.y) }
    }

    private fun onMap(x: Float, y: Float): Offset = camera.let { at -> Offset((x - window.width / 2) / at.scale + at.x, (y - window.height / 2) / at.scale + at.y) }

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
        awaited = from
        facing = when {
            from != null -> null
            view is NoteView.InFolder -> "folder:${view.id.value}"
            view == NoteView.Unfiled -> IslandKind.Loose.key
            else -> null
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

    /**
     * Where the paper of a chosen sheet is, in dp: at its sheet's place, [much] of the way as large as its name needs by [tag].
     * It never leaves the clear part of the window: out of sight it waits at the edge, just large enough for its name.
     */
    internal fun heldPaper(sheet: MapSheet, tag: Size, much: Float, camera: MapCamera): Rect {
        val own = placeOf(sheet, camera)
        if (tag == Size.Zero) return own
        val room = clear
        val left = room.left + 8f
        val right = room.width - room.right - 8f
        val top = room.top + 4f
        val foot = room.height - room.bottom - 6f
        // While another is looked for to link it with, it stays on its island and out of the way.
        if (joining != null && (own.center.x !in left..right || own.center.y !in top..foot)) return own
        fun out(at: Float, from: Float, to: Float, half: Float) = 1f - minOf(at - from, to - at) / half
        val out = maxOf(out(own.center.x, left, right, own.width / 2), out(own.center.y, top, foot, own.height / 2)).coerceIn(0f, 1f)
        val wide = lerp(maxOf(own.width, lerp(own.width, tag.width, much)), tag.width, out)
        val tall = lerp(maxOf(own.height, lerp(own.height, tag.height, much)), tag.height, out)
        fun within(at: Float, from: Float, to: Float, half: Float) = if (to - from < half * 2) (from + to) / 2 else at.coerceIn(from + half, to - half)
        return Rect(Offset(within(own.center.x, left, right, wide / 2) - wide / 2, within(own.center.y, top, foot, tall / 2) - tall / 2), Size(wide, tall))
    }

    /** Where the sheet of [id] is, which is a node of its own, in dp. It is laid out before anyone hears that the note has gone. */
    internal fun nodePaper(id: NoteId): Rect {
        val i = map.find(id) ?: return Rect.Zero
        val sheet = map.sheets[i]
        // The first time it is laid out nothing was drawn of it as a node yet, and it stays as it was.
        val paper = held[id] ?: HeldPaper(tags[id] ?: Size.Zero, grown[id] ?: 0f, offs[id] ?: Offset.Zero)
        val much = paper.grown * (1f - reading(camera.scale))
        if (i == chosenSheet) return heldPaper(sheet, paper.tag, much, camera)
        val own = placeOf(sheet, camera)
        val wide = maxOf(own.width, lerp(own.width, paper.tag.width, much))
        val tall = maxOf(own.height, lerp(own.height, paper.tag.height, much))
        return Rect(own.center + paper.off - Offset(wide / 2, tall / 2), Size(wide, tall))
    }

    /** [camera], moved as little as it takes for the chosen note to stay in sight, so that zooming in goes to it and not past it. */
    internal fun keeping(camera: MapCamera): MapCamera {
        val sheet = chosenSheet?.let(map.sheets::get) ?: return camera
        val room = clear
        fun aside(at: Float, from: Float, to: Float, half: Float) = if (to - from < half * 2) at - (from + to) / 2 else at - at.coerceIn(from + half, to - half)
        val dx = aside(window.across(camera, sheet.x), room.left + 8f, room.width - room.right - 8f, SHEET_WIDTH * camera.scale / 2)
        val dy = aside(window.down(camera, sheet.y), room.top + 4f, room.height - room.bottom - 6f, SHEET_HEIGHT * camera.scale / 2)
        return camera.copy(x = camera.x + dx / camera.scale, y = camera.y + dy / camera.scale)
    }

    /** Whether the chosen note's own place is in the clear part of the window. */
    internal val chosenInSight: Boolean get() = chosenSheet?.let(map.sheets::get)?.let { sheet ->
        val room = clear
        room.across(camera, sheet.x) in room.left..room.width - room.right && room.down(camera, sheet.y) in room.top..room.height - room.bottom
    } == true

    companion object {
        internal const val FLIGHT_MS = 480

        /** With as many notes at the most, the whole map is near enough to read. */
        private const val FEW = 12

        /** So many cards of its island a note without links has behind it. */
        private const val MATES_MOST = 24

        /** What was written in within a week is lately. */
        private const val LATELY_MS = 7 * 86_400_000L

        /** How bright a sheet is while others are lit. */
        private const val DIM = 0.5f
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
                    startLens = MapLens.entries.firstOrNull { it.name == kept[4] } ?: MapLens.Folder,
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
        if (notes.knowsNoteMap()) return@LaunchedEffect
        state.tip = true
        snapshotFlow { state.tip }.first { !it }
        notes.knowNoteMap()
    }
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
        combine(notes.notes, notes.folders, notes.links, hints.distinctUntilChanged(), notes.apart) { all, folders, links, suggested, apart ->
            Library(all, folders, links, if (apart.isEmpty()) suggested else suggested.filter { NotePair.of(it.from, it.to) !in apart })
        }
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
