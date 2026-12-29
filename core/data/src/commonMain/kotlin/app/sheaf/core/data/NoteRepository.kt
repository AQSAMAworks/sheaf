// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.model.FileNaming
import app.sheaf.core.engine.EngineException
import app.sheaf.core.engine.NoteDocument
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.model.LibraryState
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.Backlink
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.Caret
import app.sheaf.core.model.Feature
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.MapPlaces
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.NoteOrder
import app.sheaf.core.model.NotePair
import app.sheaf.core.model.Linked
import app.sheaf.core.model.PlacedLink
import app.sheaf.core.model.RelatedNotes
import app.sheaf.core.model.Restored
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.SearchHit
import app.sheaf.core.model.Tag
import app.sheaf.core.model.TodoItem
import app.sheaf.core.model.LearnStep
import app.sheaf.core.model.Usage
import app.sheaf.core.model.tickedPlace
import app.sheaf.core.model.TextStyle
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The app's way into its notes. Lists and searches are flows that refresh after every write, and an open note
 * is a [NoteSession] that saves itself shortly after each edit.
 *
 * Every flow queries on [io], skips results equal to the last one, and drops results a slow collector has
 * not taken yet in favour of the newest. The library-wide flows ([notes], [trash], [folders], [tags],
 * [counts]) are shared: however many screens collect one, it runs one query per change, and it stops five
 * seconds after the last collector leaves.
 *
 * @param scope outlives the screens; pending saves and shared queries run in it.
 * @param io where disk work runs (Dispatchers.IO in the app).
 * @param now the time in milliseconds since the Unix epoch, for the trash's retention.
 * @param lingerDelay how long a note stays open after its last handle lets go.
 * @param edits where screens edit notes (Dispatchers.Main in the app). What another device wrote goes into an open note
 * there too, so it never lands between a field's text being compared and changed.
 */
class NoteRepository(
    private val store: NoteStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val saveDelay: Duration = 400.milliseconds,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    /** How long a note stays open after its last handle lets go, in case a screen opens it again. */
    private val lingerDelay: Duration = 1.seconds,
    private val edits: CoroutineContext = EmptyCoroutineContext,
    /** Hears what is done to notes, whichever screen did it. */
    private val usage: Usage = Usage.None,
) : Usage {
    /** The note that shows the app, and the to-dos in it that aren't ticked yet, by what ticks them; null until it is asked for. */
    private var learning: Pair<NoteId, Map<LearnStep, BlockId>>? = null

    /** Hears what was done, here or on a screen: it is counted, and ticks its line in the note that shows the app. */
    override fun did(feature: Feature) {
        usage.did(feature)
        val step = LearnStep.entries.firstOrNull { it.by == feature } ?: return
        scope.launch(io) {
            val (note, steps) = learning ?: readLearning().also { learning = it }
            val block = steps[step] ?: return@launch
            if (store.note(note)?.trashed == false) tick(note, block, done = true)
            learning = (note to steps - step).also { (_, left) -> store.setSetting(LEARN_NOTE, encodeLearning(note, left)) }
        }
    }

    private fun readLearning(): Pair<NoteId, Map<LearnStep, BlockId>> {
        val parts = store.setting(LEARN_NOTE)?.split(' ').orEmpty()
        val steps = parts.drop(1).mapNotNull { part ->
            LearnStep.entries.firstOrNull { it.name == part.substringBefore('=') }?.let { it to BlockId(part.substringAfter('=')) }
        }.toMap()
        return NoteId(parts.firstOrNull().orEmpty()) to steps
    }

    private fun encodeLearning(note: NoteId, steps: Map<LearnStep, BlockId>) =
        (listOf(note.value) + steps.map { (step, block) -> "${step.name}=${block.value}" }).joinToString(" ")

    /** Makes the note that shows the app: [steps], in the order of [LearnStep], are to-dos that tick themselves as they are done. */
    suspend fun createLearnNote(title: String, intro: String, steps: List<String>, end: String): NoteId {
        val markdown = "# $title\n\n$intro\n\n" + steps.joinToString("\n") { "- [ ] $it" } + "\n\n$end\n"
        val id = importMarkdown(markdown)
        val blocks = todos(id).map { it.block }
        withContext(io) {
            learning = (id to LearnStep.entries.zip(blocks).toMap()).also { (note, all) -> store.setSetting(LEARN_NOTE, encodeLearning(note, all)) }
        }
        return id
    }

    /** Goes up after every write, so the flows know to query again. */
    private val revision = MutableStateFlow(0L)

    /**
     * Goes up with [revision], but not for a save that only changed what a note says: which folders, tags and counts there
     * are is asked again when one of them can have changed, and not at every pause in someone's writing.
     */
    private val organized = MutableStateFlow(0L)

    /** Every note outside the trash, most recently changed first. */
    val notes: Flow<List<NoteSummary>> = shared { seeing(NoteView.All, NoteSort.Edited) { store.listNotes(trashed = false) } }

    /** The trash, most recently trashed first. */
    val trash: Flow<List<NoteSummary>> = shared(organized) { store.listNotes(trashed = true) }

    /** Every folder, in its placed order among the folders beside it, with note counts. */
    val folders: Flow<List<Folder>> = shared(organized) { store.listFolders().also { lastFolders = it } }

    /** Hashtags in use, most used first. */
    val tags: Flow<List<Tag>> = shared(organized) { store.listTags() }

    /** How many notes each smart view holds. */
    val counts: Flow<LibraryCounts> = shared(organized) { store.libraryCounts() }

    /**
     * One note's summary (times, words, folder, tags, whether it is in the trash), fresh after every save; null
     * once the note is deleted. For a screen that shows one note, so it doesn't list them all to read one.
     */
    fun summary(id: NoteId): Flow<NoteSummary?> = live { store.note(id) }

    /** The notes one library view shows, in [sort] order, kept fresh as notes change. */
    fun view(view: NoteView, sort: NoteSort = NoteSort.Edited): Flow<List<NoteSummary>> {
        val own = sort == NoteSort.Manual && view != NoteView.Trash && view != NoteView.Calendar
        return when {
            own -> live { seeing(view, sort) { order().sort(store.listView(view, NoteSort.Edited)) } }
            // The list everything else on the screen collects as well: one query serves them all.
            isEveryNote(view, sort) -> notes
            else -> live { seeing(view, sort) { store.listView(view, sort) } }
        }
    }

    private fun isEveryNote(view: NoteView, sort: NoteSort) = sort == NoteSort.Edited && (view == NoteView.All || view == NoteView.Calendar)

    /**
     * A list as it was read at [revision]: the notes [view] shows in [sort] order. It is [exact] when the store would answer
     * the same, and otherwise close enough to show until it has.
     */
    private class Seen(val view: NoteView, val sort: NoteSort, val revision: Long, val notes: List<NoteSummary>, val exact: Boolean = true)

    /** The last lists read, newest first. One is only good for the revision it was read at. */
    private val seen = MutableStateFlow<List<Seen>>(emptyList())

    /** Runs [query] and keeps what it gives for [lastSeen]. A list that is known already isn't read again. */
    private inline fun seeing(view: NoteView, sort: NoteSort, query: () -> List<NoteSummary>): List<NoteSummary> {
        // Taken first: if something changes while the query runs, what it read counts as old.
        val at = revision.value
        seen.value.firstOrNull { it.exact && it.revision == at && it.view == view && it.sort == sort }?.let { return it.notes }
        return query().also { notes ->
            seen.update { was -> (listOf(Seen(view, sort, at, notes)) + was.filterNot { it.view == view && it.sort == sort }).take(LISTS_SEEN) }
        }
    }

    /**
     * What [view] last gave for this view in this order, for a screen to draw in its first frame; [view] brings it up
     * to date a moment later. Null when it isn't among the last lists read, or when something other than writing in a
     * note has happened since: what a note says here is never older than its last save, so one locked meanwhile shows
     * nothing of what it said.
     */
    fun lastSeen(view: NoteView, sort: NoteSort = NoteSort.Edited): List<NoteSummary>? {
        val shown = if (isEveryNote(view, sort)) NoteView.All else view
        return seen.value.firstOrNull { it.view == shown && it.sort == sort && it.revision == revision.value }?.notes
    }

    /** Note [id] as a list last showed it, if nothing has changed since: a note opened from there needn't wait for it. */
    fun seenSummary(id: NoteId): NoteSummary? =
        seen.value.firstNotNullOfOrNull { list -> list.notes.takeIf { list.revision == revision.value }?.firstOrNull { it.id == id } }

    /** What [folders] last gave, for a screen to draw in its first frame. */
    @Volatile
    var lastFolders: List<Folder> = emptyList()
        private set

    /** Reads what the first screen shows before there is a screen, so that it starts with its notes in place. */
    suspend fun preload(sort: NoteSort) {
        view(NoteView.All, sort).first()
        folders.first()
    }

    /** The name a file of [title] gets now. It is only counted once the file is there: [countFile]. */
    suspend fun nameFile(naming: FileNaming, title: String): FileName = withContext(io) { fileNameOf(naming, title, now(), FileNumbers.decode(store.setting(FILE_NUMBERS))) }

    suspend fun countFile(name: FileName) {
        val counts = name.counts ?: return
        withContext(io) { counting.withLock { store.setSetting(FILE_NUMBERS, FileNumbers.decode(store.setting(FILE_NUMBERS)).counted(counts).encode()) } }
    }

    private val counting = Mutex()

    /** Someone's own order of their notes, read when it is first asked for. */
    @Volatile
    private var ownOrder: NoteOrder? = null
    private val arranging = Mutex()

    private fun order(): NoteOrder = ownOrder ?: NoteOrder.decode(store.setting(NOTE_ORDER)).also { ownOrder = it }

    /**
     * Puts [note] right after [after] in this device's own order or, where that is null, right before [before]. The note
     * itself isn't touched: it isn't edited, and nothing is synced.
     */
    suspend fun arrange(note: NoteId, after: NoteId?, before: NoteId?) {
        reorder { order, live, resting -> order.place(note, after, before, live, resting) }
    }

    /**
     * Makes [listed], the notes of one list as it stands on screen, this device's own order of them, whatever order it
     * was in until now. Returns the order as it was, for [putOrderBack].
     */
    suspend fun arrangeAs(listed: List<NoteId>): NoteOrder = reorder { order, live, resting -> order.follow(listed, live, resting) }.also { did(Feature.Arrange) }

    /** Undoes [arrangeAs]. */
    suspend fun putOrderBack(was: NoteOrder) {
        reorder { _, _, _ -> was }
    }

    private suspend fun reorder(next: (order: NoteOrder, live: List<NoteSummary>, resting: Set<NoteId>) -> NoteOrder): NoteOrder =
        withContext(NonCancellable + io) {
            arranging.withLock {
                val was = order()
                val resting = store.listNotes(trashed = true).mapTo(HashSet()) { it.id }
                val order = next(was, store.listNotes(trashed = false), resting)
                store.setSetting(NOTE_ORDER, order.encode())
                ownOrder = order
                was
            }
        }.also { changed() }

    /** Results for [query], kept fresh as notes change. Empty for a blank query. */
    fun search(query: String, limit: Int = 50): Flow<List<SearchHit>> =
        if (query.isBlank()) live { emptyList() } else live { store.search(query, limit) }

    /** The live notes that link to [id], each with the sentence around its link, kept fresh as notes change. */
    fun backlinks(id: NoteId): Flow<List<Backlink>> = live { store.backlinks(id) }

    /** Notes to offer as links in [from] while [query] is typed, closest titles first; the most recent when it is empty. */
    fun linkTargets(query: String, from: NoteId, limit: Int): Flow<List<NoteSummary>> = live { store.linkTargets(query, from, limit) }

    /** Every link between two live notes, for the map, kept fresh as notes change. */
    val links: Flow<List<NoteLink>> = shared { store.noteLinks() }

    /**
     * Notes that look related and aren't linked, the surest first, at most [perNote] of them for any one note. It reads the
     * whole library, so it is asked for when it is wanted and not kept fresh.
     */
    suspend fun related(perNote: Int): List<RelatedNotes> = withContext(io) { store.relatedNotes(perNote) }

    /** Pairs someone said have nothing to do with each other. Only this device knows, and it doesn't offer to link them again. */
    val apart: Flow<Set<NotePair>> = live { NotePair.decode(store.setting(MAP_APART)) }

    /** Says that [a] and [b] have nothing to do with each other, or with [apart] false takes that back. */
    suspend fun keepApart(a: NoteId, b: NoteId, apart: Boolean = true) {
        withContext(NonCancellable + io) {
            arranging.withLock {
                val pairs = NotePair.decode(store.setting(MAP_APART))
                val pair = NotePair.of(a, b)
                store.setSetting(MAP_APART, NotePair.encode(if (apart) (pairs + pair).toList().takeLast(APART_MOST) else pairs - pair))
            }
        }
        changed()
    }

    /**
     * Links [from] to [to], called [name], from outside the note, and saves at once; an open editor shows it too. The first
     * words that say the name take the link, or else a line at the note's end. Null when one of them has gone.
     */
    suspend fun linkNotes(from: NoteId, to: NoteId, name: String): Linked? {
        if (name.isBlank() || withContext(io) { listOf(from, to).any { id -> store.note(id)?.trashed != false } }) return null
        return Linked(fromOutside(from) { linkNote(to, name) })
    }

    /** Undoes [linkNotes]. False when something was written over the link since, or the note has gone; then it stays. */
    suspend fun unlinkNotes(from: NoteId, to: NoteId, placed: PlacedLink): Boolean {
        if (withContext(io) { store.note(from) } == null) return false
        return fromOutside(from) { unlinkNote(to, placed) }
    }

    /** Runs [change] in note [id] and saves it, whether or not an editor has it open. */
    private suspend fun <R> fromOutside(id: NoteId, change: NoteDocument.() -> R): R {
        val session = open(id)
        try {
            return session.edit(change).also { session.flush() }
        } finally {
            session.release()
        }
    }

    /** Where the notes lay on this device's map when it was last drawn. */
    suspend fun mapPlaces(): MapPlaces = withContext(io) { MapPlaces.decode(store.setting(MAP_PLACES)) }

    suspend fun keepMapPlaces(places: MapPlaces) = withContext(io) { store.setSetting(MAP_PLACES, places.encode()) }

    /** Whether the map of the notes was used on this device, so it needn't say how. */
    suspend fun knowsNoteMap(): Boolean = withContext(io) { store.setting(MAP_KNOWN) != null }

    suspend fun knowNoteMap() = withContext(io) { store.setSetting(MAP_KNOWN, "1") }

    /** A new, empty note. One that an import makes isn't [counted] as somebody's writing. */
    suspend fun createNote(counted: Boolean = true): NoteId =
        withContext(io) { store.createNote() }.also { id -> registry.withLock { createdHere += id }; changed(); if (counted) did(Feature.NewNote) }

    /** A new note made from Markdown, such as text shared into the app. */
    suspend fun importMarkdown(markdown: String): NoteId = withContext(io) { store.importMarkdown(markdown) }.also { changed() }

    /** A saved note as Markdown. An open editor has its own, which includes edits not saved yet. */
    suspend fun exportMarkdown(id: NoteId): String = withContext(io) { store.exportMarkdown(id) }

    /**
     * Opens a note for editing: a new handle on it when it is open already (or closing after its last handle let
     * go), otherwise loaded from the store. Close or release the handle when its screen goes away.
     */
    suspend fun open(id: NoteId): NoteSession {
        // Noted before anything waits, so a sweep that starts while this note is still opening leaves it alone.
        askedToOpen.update { it + id }
        val asked = TimeSource.Monotonic.markNow()
        // Once the note is held, the handle must reach the caller or be let go again, even if the caller left.
        // Work under the registry lock stays off the main thread, so a main thread blocked on [closeAll] (quitting
        // the desktop app) never waits for itself.
        val session = withContext(NonCancellable + io) {
            registry.withLock {
                val note = live[id] ?: withContext(io) { LiveNote(id, store.openNote(id)) }.also { live[id] = it }
                note.lingering?.cancel()
                note.lingering = null
                note.holders++
                NoteSession(note)
            }
        }
        try {
            currentCoroutineContext().ensureActive()
        } catch (e: CancellationException) {
            session.release()
            throw e
        }
        did(Feature.OpenNote)
        usage.opened(asked.elapsedNow().inWholeMilliseconds)
        return session
    }

    /**
     * The to-dos written in a note, in reading order, without the empty ones. An open note answers with what its
     * editor shows, saved or not. Empty when the note is gone.
     */
    suspend fun todos(id: NoteId): List<TodoItem> = withContext(io) {
        val open = registry.withLock { live[id]?.takeUnless { it.closed }?.content?.value?.blocks }
        val blocks = open ?: try {
            val document = store.openNote(id)
            try { document.blocks() } finally { document.close() }
        } catch (e: EngineException) {
            if (store.note(id) != null) throw e
            emptyList()
        }
        blocks.mapNotNull { block ->
            val kind = block.kind as? BlockKind.Todo ?: return@mapNotNull null
            if (block.text.isBlank()) null else TodoItem(block.id, block.text, kind.checked, block.depth, kind.doneAt)
        }
    }

    /**
     * Ticks or unticks one to-do from outside its note, and saves at once; an open editor shows it too. Nothing
     * happens when the to-do has gone or become something else meanwhile. With [toBottom] (the "checked items move to
     * the bottom" setting) it moves within its list just as it does when ticked in the editor.
     */
    suspend fun tick(id: NoteId, block: BlockId, done: Boolean, toBottom: Boolean = false) = tick(id, listOf(block), done, toBottom)

    /** [tick] for several to-dos of one note at once, as one undo step in its editor. Returns when it was through: an edit later than that is another. */
    suspend fun tick(id: NoteId, items: List<BlockId>, done: Boolean, toBottom: Boolean = false): Long {
        fun List<Block>.toChange(id: BlockId) = firstOrNull { it.id == id }?.takeIf { (it.kind as? BlockKind.Todo)?.checked == !done }
        val session = open(id)
        try {
            if (items.none { session.content.value.blocks.toChange(it) != null }) return now()
            // An undo step of its own: undoing it in the editor must not take typing with it.
            session.newUndoStep()
            session.edit {
                for (item in items) {
                    // Read again each time: the ones before it may have moved.
                    val blocks = blocks()
                    val now = blocks.toChange(item) ?: continue
                    val place = if (toBottom) blocks.tickedPlace(now, done) else null
                    tick(item, done, this@NoteRepository.now())
                    if (place != null) moveBlock(item, now.parent, place)
                }
            }
            session.newUndoStep()
            session.flush()
            return now()
        } finally {
            session.release()
        }
    }

    suspend fun trash(id: NoteId) {
        write { store.trashNote(id) }
        did(Feature.Trash)
    }

    /** Takes a note out of the trash; one an editor is still sending there ([NoteSession.release]) arrives first. */
    suspend fun restore(id: NoteId) {
        trashing.value[id]?.join()
        write { store.restoreNote(id) }
        did(Feature.Restore)
    }

    /** Deletes a note for good; an editor that has it open stops taking edits ([NoteSession.gone]). */
    suspend fun deleteForever(id: NoteId) {
        write { store.deleteNote(id) }
        markGone()
    }

    /** Pins or unpins a note; an open note changes in its editor too, so every screen shows the same pin. */
    suspend fun setPinned(id: NoteId, pinned: Boolean) {
        if (!editIfOpen(id) { setPinned(pinned) }) countedAlone(Feature.Pin.takeIf { pinned }) { store.setPinned(id, pinned) }
    }

    /** Moves a note into [folder] (null for none); an open note changes in its editor too. */
    suspend fun moveNote(id: NoteId, folder: FolderId?) {
        if (!editIfOpen(id) { setFolder(folder) }) countedAlone(Feature.MoveToFolder.takeIf { folder != null }) { store.moveNote(id, folder) }
    }

    /**
     * Changes a note's look, date, lock or reminder from what they are now; an open note changes in its editor too.
     * Nothing happens when the note has gone.
     */
    suspend fun changeDetails(id: NoteId, change: (NoteDetails) -> NoteDetails) {
        if (editIfOpen(id) { setDetails(change(details)) }) return
        val now = withContext(io) { store.note(id) } ?: return
        write { store.setDetails(id, change(now.details)) }
    }

    /** [write], and [feature] counted. An open note counts what was done to it when it closes ([countEdits]). */
    private suspend fun countedAlone(feature: Feature?, block: () -> Unit) {
        write(block)
        feature?.let(::did)
    }

    /** What was done to a note while it was open, by comparing what it became with what it was. */
    private fun countEdits(was: NoteContent, now: NoteContent) {
        if (was == now) return
        if (was.blocks.sumOf { it.text.length } != now.blocks.sumOf { it.text.length }) did(Feature.Typed)
        if (now.pinned && !was.pinned) did(Feature.Pin)
        if (now.folder != null && now.folder != was.folder) did(Feature.MoveToFolder)
        val before = was.details
        val after = now.details
        if (after.locked && !before.locked) did(Feature.LockNote)
        if (after.remindAt != null && after.remindAt != before.remindAt) did(Feature.Reminder)
        if (after.covers.size > before.covers.size) did(Feature.Cover)
        if (after.color != before.color || after.font != before.font || after.paper != before.paper || after.emoji != before.emoji) did(Feature.NoteLook)
        if (now.blocks.sumOf { it.ink.size } > was.blocks.sumOf { it.ink.size }) did(Feature.Ink)
        if (now.noteLinks() > was.noteLinks()) did(Feature.NoteLink)
        val had = was.blocks.groupingBy { it.kind.feature() }.eachCount()
        now.blocks.groupingBy { it.kind.feature() }.eachCount().forEach { (feature, count) ->
            if (feature != null && count > (had[feature] ?: 0)) did(feature)
        }
    }

    private fun NoteContent.noteLinks(): Int =
        blocks.sumOf { b -> b.spans.count { s -> s.styles.any { it is TextStyle.Link && it.url.startsWith("sheaf:") } } }

    private fun BlockKind.feature(): Feature? = when (this) {
        is BlockKind.Todo -> Feature.TickTodo.takeIf { checked }
        is BlockKind.Image -> Feature.Picture
        is BlockKind.Audio -> Feature.Recording
        is BlockKind.Place -> Feature.Place
        is BlockKind.Drawing -> Feature.Drawing
        is BlockKind.Table -> Feature.Table
        else -> null
    }

    /**
     * Applies [change] to [id] through its open editor and saves at once, so the editor shows it and its next
     * save doesn't carry a stale copy. Returns false when the note isn't open.
     */
    private suspend fun editIfOpen(id: NoteId, change: NoteDocument.() -> Unit): Boolean {
        // Under the registry, so the note can't close between the look and the edit.
        val note = registry.withLock { live[id]?.takeUnless { it.closed || it.gone.value }?.also { it.edit(change) } } ?: return false
        note.flush()
        return true
    }

    suspend fun createFolder(name: String, parent: FolderId? = null): FolderId =
        withContext(io) { store.createFolder(name, parent) }.also { changed(); did(Feature.NewFolder) }

    suspend fun renameFolder(id: FolderId, name: String) = write { store.renameFolder(id, name) }

    suspend fun moveFolder(id: FolderId, parent: FolderId?) = write { store.moveFolder(id, parent) }

    /**
     * Puts a folder inside [parent] (null for the top) at [index] among the folders there, counted without it: how a
     * folder dragged in the drawer lands. A folder can't go inside itself or one of its own folders.
     */
    suspend fun placeFolder(id: FolderId, parent: FolderId?, index: Int) = write { store.placeFolder(id, parent, index) }

    /** Gives a folder a colour and an icon from the app's set, by name; null puts back the plain one. */
    suspend fun setFolderLook(id: FolderId, color: String?, icon: String?) = write { store.setFolderLook(id, color, icon) }

    /** Moves each of [ids] into [folder] (null for none), as one drop or one pick does. */
    suspend fun moveNotes(ids: Collection<NoteId>, folder: FolderId?) {
        if (ids.size > 1) did(Feature.SelectMany)
        ids.forEach { moveNote(it, folder) }
    }

    /** Pins or unpins each of [ids]. */
    suspend fun setPinned(ids: Collection<NoteId>, pinned: Boolean) {
        if (ids.size > 1) did(Feature.SelectMany)
        ids.forEach { setPinned(it, pinned) }
    }

    /** The saved notes [ids] as one Markdown text, each after a blank line, for a note dragged out of the app. */
    suspend fun shareMarkdown(ids: List<NoteId>): String = withContext(io) { ids.joinToString("\n\n") { store.shareMarkdown(it) } }

    /** Deletes the folder; what it held moves up a level. */
    suspend fun deleteFolder(id: FolderId) = write { store.deleteFolder(id) }

    /** A copy of the note with the same title, blocks and folder, not pinned. Returns the copy's id. */
    suspend fun duplicate(id: NoteId): NoteId = withContext(io) { store.duplicateNote(id) }.also { changed(); did(Feature.Duplicate) }

    /** Deletes everything in the trash for good. */
    suspend fun emptyTrash() {
        withContext(io) { store.purgeTrash(Long.MAX_VALUE) }
        changed()
        markGone()
    }

    /**
     * Deletes for good the notes that have been in the trash for more than [days] days. Nothing happens for 0
     * (keep forever). Returns how many notes went.
     */
    suspend fun purgeTrash(days: Int): Int {
        if (days <= 0) return 0
        val cutoff = now() - days.days.inWholeMilliseconds
        val purged = withContext(io) { store.purgeTrash(cutoff) }
        if (purged > 0) {
            changed()
            markGone()
        }
        return purged
    }

    /**
     * Every note outside the trash as (title, Markdown), most recently changed first, to export them all. [locked]
     * notes are among them only for someone who has passed the device's unlock.
     */
    suspend fun exportAllMarkdown(locked: Boolean = true): List<Pair<String, String>> = withContext(io) {
        store.listNotes(trashed = false).filter { locked || !it.details.locked }.map { it.title to store.exportMarkdown(it.id) }
    }

    // --- Backups ----------------------------------------------------------------------------------------------

    /** What [request] comes to now. */
    suspend fun contentsOf(request: BackupRequest): BackupContents = withContext(io) {
        val all = store.libraryState().folders.filterNot { it.deleted }
        val within = request.folder?.let { top ->
            val inside = all.groupBy { it.parent }
            val found = LinkedHashSet<FolderId>()
            fun add(id: FolderId) {
                if (found.add(id)) inside[id].orEmpty().forEach { add(it.id) }
            }
            add(top)
            found
        }
        val (notes, locked) = store.listNotes(trashed = false)
            .filter { within == null || it.folder in within }
            .partition { request.locked || !it.details.locked }
        BackupContents(
            folders = if (within == null) all else all.filter { it.id in within },
            notes = notes,
            leftOut = locked.size,
            attachments = store.attachmentsOf(notes.map { it.id }),
            order = order().ids.let { ids ->
                val kept = notes.mapTo(HashSet()) { it.id }
                ids.filter { it in kept }
            },
        )
    }

    /**
     * Takes back what [source] holds. It only adds: what was written since stays, notes in the trash come out of it, and
     * those deleted for good come back too. A note that can't be read is counted, and the others still come.
     */
    suspend fun restore(source: BackupSource, progress: (Float) -> Unit = {}): RestoreOutcome {
        val plan = withContext(NonCancellable + io) { store.prepareRestore(source.folders, source.notes.map { it.id }) }
        var outcome = RestoreOutcome()
        try {
            source.notes.forEachIndexed { i, note ->
                currentCoroutineContext().ensureActive()
                val here = plan.notes[note.id] ?: note.id
                registry.withLock { live[here] }?.flush()
                withContext(NonCancellable) {
                    val (bytes, done) = withContext(io) {
                        try {
                            val bytes = source.document(note.id)
                            bytes to bytes?.let { store.restoreFromBackup(note.id, it, note.createdAt, note.updatedAt, plan) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null to null
                        }
                    }
                    if (bytes != null && done != Restored.Added && done != Restored.Same) registry.withLock { live[here] }?.receive(bytes)
                    outcome = when (done) {
                        Restored.Added, Restored.OutOfTrash -> outcome.copy(back = outcome.back + 1)
                        Restored.Merged -> outcome.copy(merged = outcome.merged + 1)
                        Restored.Same -> outcome.copy(same = outcome.same + 1)
                        null -> outcome.copy(failed = outcome.failed + 1)
                    }
                }
                progress((i + 1) / source.notes.size.toFloat())
            }
            withContext(io) { store.missingAttachments() }.forEach { hash ->
                currentCoroutineContext().ensureActive()
                val bytes = withContext(io) { runCatching { source.attachment(hash) }.getOrNull() }
                if (bytes != null) receiveAttachment(hash, bytes, mimeTypeOf(bytes))
            }
            // Someone's own order comes back where they have made no other since.
            withContext(NonCancellable + io) {
                arranging.withLock {
                    if (order().ids.isEmpty() && source.order.isNotEmpty()) {
                        val next = NoteOrder(source.order.map { plan.notes[it] ?: it })
                        store.setSetting(NOTE_ORDER, next.encode())
                        ownOrder = next
                    }
                }
            }
        } finally {
            changed()
        }
        return outcome
    }

    // --- Sync -------------------------------------------------------------------------------------------------

    /** Goes up after every write here or from a sync, for whatever watches for something to send. */
    val changes: StateFlow<Long> get() = revision.asStateFlow()

    /**
     * Runs [block] on the store for a sync or a backup, on [io]. It must not change notes itself: [receiveNote], [mergeLibrary]
     * and [receiveAttachment] do, so that open editors and lists follow.
     */
    suspend fun <T> syncing(block: (NoteStore) -> T): T = withContext(io) { block(store) }

    /** Merges a note another device wrote to [remote]; an open editor shows the change under its caret. */
    suspend fun receiveNote(remote: String, id: NoteId, bytes: ByteArray, createdAt: Long, updatedAt: Long): Boolean {
        // What is typed and not saved yet goes in first, so the merge is of everything there is.
        registry.withLock { live[id] }?.flush()
        // Once it is in the store, the open editor and the lists hear of it even if the sync is stopped just then.
        return withContext(NonCancellable) {
            val merged = withContext(io) { store.receiveNote(remote, id, bytes, createdAt, updatedAt) }
            if (merged) {
                // Not under the registry: closing every note holds it, and the main thread may be waiting for that.
                registry.withLock { live[id] }?.receive(bytes)
                changed()
            }
            merged
        }
    }

    /** Takes over newer folders, trash and deletions; an editor holding a note that was deleted is told. */
    suspend fun mergeLibrary(state: LibraryState): Boolean = withContext(NonCancellable) {
        val outcome = withContext(io) { store.mergeLibrary(state) }
        if (outcome.changed) changed()
        if (outcome.deletedNotes.isNotEmpty()) markGone()
        outcome.changed
    }

    /** Keeps an attachment that arrived, if its bytes are the ones [hash] names. False when they are not. */
    suspend fun receiveAttachment(hash: String, bytes: ByteArray, mimeType: String): Boolean {
        val kept = withContext(io) { store.putAttachment(bytes, mimeType) } == hash
        if (kept) attachmentsArrived.update { it + 1 }
        return kept
    }

    private val attachmentsArrived = MutableStateFlow(0)

    /** Goes up as attachments arrive, so a picture that was missing can be looked for again. */
    val arrivedAttachments: StateFlow<Int> = attachmentsArrived.asStateFlow()

    /** Stores picture bytes once and returns the hash an image block keeps. */
    suspend fun putAttachment(bytes: ByteArray, mimeType: String): String =
        withContext(io) { store.putAttachment(bytes, mimeType) }

    /**
     * Puts pictures, stored already, at the end of a note whose editor is no longer waiting for them: the system can end the
     * app behind the camera. When the note is gone too, they get one of their own.
     */
    suspend fun addPictures(id: NoteId, attachments: List<String>) {
        val session = try {
            open(id)
        } catch (_: EngineException) {
            open(createNote())
        }
        try {
            session.newUndoStep()
            session.edit { attachments.forEach { insertBlock(null, blocks().count { block -> block.parent == null }, BlockKind.Image(it), "") } }
        } finally {
            session.close()
        }
        changed()
    }

    suspend fun attachmentPath(hash: String): String? = withContext(io) { store.attachmentPath(hash) }

    /** Tells every open note that is no longer in the store that it is gone, so its editor stops taking edits. */
    private suspend fun markGone() {
        val open = registry.withLock { live.values.toList() }
        open.forEach { it.goneIfDeleted() }
    }

    private suspend fun write(block: () -> Unit) {
        withContext(io) { block() }
        changed()
    }

    private fun changed() {
        organized.update { it + 1 }
        revision.update { it + 1 }
    }

    /** A note as the store had it when [organized] was [at]. */
    private class Known(val note: NoteSummary?, val at: Long)

    private fun stored(id: NoteId): Known {
        // Taken first, as in [seeing].
        val at = organized.value
        return Known(store.note(id)?.takeUnless { it.trashed }, at)
    }

    /**
     * [changed], where all that changed is note [id], which was as [before] says. Returns what it is now. As long as it is in
     * the same place, with the same tags, nothing is asked of the store again but the lists it can have moved in. Runs on [io].
     */
    private fun noteChanged(id: NoteId, before: Known): Known {
        val after = stored(id)
        val now = after.note
        val stays = now != null && before.at == after.at && before.note?.isListedAs(now) == true
        seen.update { lists ->
            lists.mapNotNull { was ->
                val at = was.notes.indexOfFirst { it.id == id }
                // Good for the revision this change makes, and for no other: what else happened meanwhile isn't in it.
                fun next(notes: List<NoteSummary>, exact: Boolean) = Seen(was.view, was.sort, was.revision + 1, notes, was.exact && stays && exact)
                when {
                    at < 0 -> if (stays) next(was.notes, exact = true) else null
                    was.view == NoteView.Trash -> null
                    now == null -> next(was.notes.filterIndexed { i, _ -> i != at }, exact = false)
                    // The note written in last comes first in that order.
                    was.sort == NoteSort.Edited -> next(
                        ArrayList<NoteSummary>(was.notes.size).apply {
                            add(now)
                            was.notes.forEachIndexed { i, note -> if (i != at) add(note) }
                        },
                        // Unless one that came from a device whose clock runs ahead is before it.
                        exact = was.notes.getOrNull(if (at == 0) 1 else 0)?.let { it.updatedAt < now.updatedAt } != false,
                    )
                    else -> next(
                        was.notes.toMutableList().also { it[at] = now },
                        exact = was.sort == NoteSort.Created || was.sort == NoteSort.Title && was.notes[at].title == now.title,
                    )
                }
            }
        }
        if (stays) {
            revision.update { it + 1 }
            return after
        }
        changed()
        // Someone else's change since then isn't known here.
        return if (organized.value == after.at + 1) Known(now, after.at + 1) else after
    }

    /** Whether [now] is in every view and count this note is in, and in no other. A locked note doesn't say what it has. */
    private fun NoteSummary.isListedAs(now: NoteSummary): Boolean =
        !details.locked && !now.details.locked && folder == now.folder && pinned == now.pinned && tags == now.tags && trashed == now.trashed &&
            openTodos > 0 == now.openTodos > 0 && isMedia == now.isMedia

    private val NoteSummary.isMedia: Boolean get() = thumbnail != null || voiceMs > 0

    /** [query] after every change, off the main thread, without repeats; a slow collector gets the newest. */
    private fun <T> live(query: () -> T): Flow<T> =
        revision.map { query() }.flowOn(io).conflate().distinctUntilChanged()

    /**
     * [live], shared by every collector. A collector never sees a result older than its own start, so a read
     * right after a write reflects it. It runs again when [by] goes up. Failures reach the collectors, as with [live], and the sharing goes on.
     */
    private fun <T> shared(by: StateFlow<Long> = revision, query: () -> T): Flow<T> {
        val results = by
            .map { it to runCatching(query) }
            .flowOn(io)
            .conflate()
            .shareIn(scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)
        return flow {
            val since = by.value
            emitAll(results.dropWhile { (at, _) -> at < since })
        }.map { (_, result) -> result.getOrThrow() }.distinctUntilChanged()
    }

    /** What an open note shows. */
    data class NoteContent(
        val title: String,
        val blocks: List<Block>,
        val pinned: Boolean = false,
        val folder: FolderId? = null,
        /** Whether [NoteSession.undo] has something to revert. */
        val canUndo: Boolean = false,
        /** Whether [NoteSession.redo] has something to apply again. */
        val canRedo: Boolean = false,
        val details: NoteDetails = NoteDetails(),
    ) {
        /** No title and no text; a lone divider, picture or cover still counts as content. */
        fun isEmpty(): Boolean = title.isBlank() && details.covers.isEmpty() && blocks.all {
            if (it.ink.isNotEmpty()) return@all false
            // A drawing with nothing on it and a table of blank cells are as empty as a line with no words.
            when (val kind = it.kind) {
                is BlockKind.Drawing -> kind.strokes.isEmpty()
                is BlockKind.Table -> kind.isBlank
                else -> kind.hasText && it.text.isBlank()
            }
        }
    }

    /**
     * One open note, shared by every [NoteSession] handle on it. Edits apply at once (the engine works in memory);
     * saving happens on [io] a moment after the last edit. It stays open while any handle holds it, and a moment
     * longer ([lingerDelay]) after the last one lets go, so a screen made again for the same note (rotation, a
     * layout change, a quick reopen) finds it still open instead of racing its close.
     */
    internal inner class LiveNote(val id: NoteId, private val document: NoteDocument) {
        private val saving = Mutex()
        private var pendingSave: Job? = null

        /** The note as the lists have it. Set under [saving]. */
        private var known = stored(id)

        /** Closed for good: the document is gone, and edits are refused. */
        var closed = false
            private set

        private val _gone = MutableStateFlow(false)

        /**
         * The note was deleted while open (delete forever, emptying the trash); there is nothing left to save to, and
         * an editor showing it must stop taking edits, which would be lost. Set under [saving].
         */
        val gone: StateFlow<Boolean> = _gone.asStateFlow()

        /** Handles holding the note. Changed only under [registry]. */
        var holders = 0

        /** The close that waits out [lingerDelay] after the last handle let go. */
        var lingering: Job? = null

        /** A handle asked for the note to go if it is left empty (only a note made this run ever does). */
        var discardIfEmpty = false

        private val _content = MutableStateFlow(read())
        val content: StateFlow<NoteContent> = _content.asStateFlow()

        /** What it was before anyone here touched it. */
        private var began = _content.value

        fun <R> edit(change: NoteDocument.() -> R): R = apply(change) { read() }

        /** [edit] for a change to the text and styles of [block] alone: only that block is read back. */
        fun <R> editText(block: BlockId, change: NoteDocument.() -> R): R = apply(change) { before ->
            val fresh = document.block(block)
            val at = before.blocks.indexOfFirst { it.id == block }
            if (at < 0) {
                read()
            } else {
                before.copy(
                    blocks = before.blocks.toMutableList().also { it[at] = fresh },
                    canUndo = document.canUndo,
                    canRedo = document.canRedo,
                )
            }
        }

        /** Splits [block] at [offset], as Enter does: only the two lines it leaves are read back. */
        fun split(block: BlockId, offset: Int): Caret {
            var caret: Caret? = null
            return apply({ splitBlock(block, offset).also { caret = it } }) { before ->
                val below = checkNotNull(caret).block
                val at = before.blocks.indexOfFirst { it.id == block }
                // At a line's start the new line opens above and the caret stays, so its id isn't known here.
                if (at < 0 || below == block) return@apply read()
                val top = document.block(block)
                // The new line comes after everything nested in the one it was split from.
                var end = at + 1
                while (end < before.blocks.size && before.blocks[end].depth > top.depth) end++
                before.copy(
                    blocks = ArrayList<Block>(before.blocks.size + 1).apply {
                        addAll(before.blocks)
                        set(at, top)
                        add(end, document.block(below))
                    },
                    canUndo = document.canUndo,
                    canRedo = document.canRedo,
                )
            }
        }

        private inline fun <R> apply(change: NoteDocument.() -> R, reread: (NoteContent) -> NoteContent): R {
            check(!closed) { "the note is closed" }
            val result = document.change()
            _content.value = reread(_content.value)
            pendingSave?.cancel()
            pendingSave = scope.launch(io) {
                delay(saveDelay)
                flush()
            }
            return result
        }

        /** Takes in changes the store already has, which came from another device: nothing is left to save. */
        suspend fun receive(bytes: ByteArray) = withContext(edits) {
            // Asked for again and again rather than waited for: a lock handed over while the main thread waits for
            // [closeAll] would never be let go.
            while (!saving.tryLock()) delay(5)
            try {
                if (!closed && !_gone.value) {
                    document.import(bytes)
                    _content.value = read()
                    // What another device did isn't counted here.
                    began = _content.value
                }
            } finally {
                saving.unlock()
            }
        }

        fun newUndoStep() {
            check(!closed) { "the note is closed" }
            document.newUndoStep()
        }

        fun tickDates(block: BlockId): List<Long> {
            check(!closed) { "the note is closed" }
            return document.tickDates(block)
        }

        /** The note as text for another app. */
        fun markdown(): String {
            check(!closed) { "the note is closed" }
            return document.toSharedMarkdown()
        }

        /** Saves now. A note deleted meanwhile counts as closed: nothing is saved, and nothing fails. */
        suspend fun flush() = withContext(io) {
            saving.withLock {
                if (closed || _gone.value) return@withLock
                try {
                    store.saveNote(id, document).also { if (it) known = noteChanged(id, known) }
                } catch (e: EngineException) {
                    if (store.note(id) != null) throw e
                    _gone.value = true
                }
            }
        }

        /** Saves, then moves the note to the trash, unless it was deleted meanwhile. */
        suspend fun trash() {
            flush()
            withContext(io) {
                saving.withLock {
                    if (_gone.value || store.note(id) == null) return@withLock
                    store.trashNote(id)
                    known = noteChanged(id, known)
                }
            }
        }

        /**
         * Saves what is left and closes the document; a note made this run, left empty and asked to be discarded
         * ([discard]) is deleted, or goes to the trash if another device may have it by now. Runs under [registry], after the note has left [live].
         */
        suspend fun finish(discard: Boolean) {
            pendingSave?.cancel()
            flush()
            countEdits(began, _content.value)
            val empty = _content.value.isEmpty()
            val deleted = withContext(io) {
                saving.withLock {
                    closed = true
                    document.close()
                    val delete = discard && empty && !_gone.value && id in createdHere
                    if (delete) store.discardNote(id)
                    delete
                }
            }
            if (deleted) changed()
        }

        /** Marks the note [gone] if the store no longer has it. */
        suspend fun goneIfDeleted() {
            withContext(io) {
                saving.withLock { if (!closed && !_gone.value && store.note(id) == null) _gone.value = true }
            }
        }

        private fun read() = NoteContent(
            title = document.title,
            blocks = document.blocks(),
            pinned = document.pinned,
            folder = document.folder,
            canUndo = document.canUndo,
            canRedo = document.canRedo,
            details = document.details,
        )
    }

    /**
     * A hold on one open note. Every handle on the same note shares one document and one [content]: opening a
     * note that is already open (or still closing) gives another handle rather than a second copy. The note
     * closes once the last handle lets go with [close] or [release].
     */
    inner class NoteSession internal constructor(private val note: LiveNote) {
        val id: NoteId get() = note.id

        /** Still holding the note; touched only under [registry]. */
        private var held = true

        val content: StateFlow<NoteContent> get() = note.content

        /**
         * True once the note was deleted for good while open (from the list, or by emptying the trash). Edits made
         * after that would be lost, so an editor refuses them and says the note is gone.
         */
        val gone: StateFlow<Boolean> get() = note.gone

        /** Applies [change] to the note and schedules a save. Returns what [change] returns. */
        fun <R> edit(change: NoteDocument.() -> R): R = note.edit(change)

        /**
         * [edit] for a change that touches only the text or inline styles of [block] (typing): only that block is
         * read back from the engine, not the whole note. Anything else (kinds, splits, moves) goes through [edit].
         */
        fun <R> editText(block: BlockId, change: NoteDocument.() -> R): R = note.editText(block, change)

        /** Splits [block] at [offset], as Enter does, and returns where the caret goes. Reads back only the two lines. */
        fun split(block: BlockId, offset: Int): Caret = note.split(block, offset)

        /**
         * Reverts this session's latest undo step (typing undoes in word-sized chunks) and saves like any
         * edit. Changes that came from other devices stay. Returns false when there was nothing to undo.
         */
        fun undo(): Boolean = edit(NoteDocument::undo)

        /** Applies again what the last [undo] reverted. Returns false when there was nothing to redo. */
        fun redo(): Boolean = edit(NoteDocument::redo)

        /** Makes the next edit an undo step of its own, such as after Enter or a paste. */
        fun newUndoStep() = note.newUndoStep()

        /** Every date to-do [block] was ticked on, oldest first. */
        fun tickDates(block: BlockId): List<Long> = note.tickDates(block)

        /** The note as Markdown, for copying or sharing. */
        fun markdown(): String = note.markdown()

        /** Saves now instead of waiting. */
        suspend fun flush() = note.flush()

        /** Saves and lets go of the note; it closes at once when this was the last handle. Safe to call twice. */
        suspend fun close() {
            withContext(NonCancellable + io) {
                registry.withLock {
                    if (!held) return@withLock
                    held = false
                    note.holders--
                    if (note.holders == 0 && live[note.id] === note) {
                        live.remove(note.id)
                        note.finish(discard = false)
                    }
                }
            }
        }

        /**
         * Lets go of the note without waiting, for a screen that is going away; runs in the repository's scope.
         * The note saves at once and closes a moment after its last handle goes (see [NoteRepository.lingerDelay]).
         *
         * With [discardIfEmpty], a note made this run (by [createNote]) and still empty when it closes is deleted,
         * so opening + and backing out leaves nothing behind; a note that existed before is never deleted this way.
         * With [thenTrash], the note is saved and moved to the trash now (even when empty, so Undo can restore it).
         * Safe to call more than once; only the first call counts.
         */
        fun release(discardIfEmpty: Boolean = false, thenTrash: Boolean = false) {
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val first = registry.withLock { held.also { held = false } }
                    if (!first) return@launch
                    if (thenTrash) note.trash()
                    registry.withLock {
                        if (discardIfEmpty) note.discardIfEmpty = true
                        note.holders--
                        if (note.holders == 0 && live[note.id] === note) linger(note)
                    }
                } finally {
                    val self = currentCoroutineContext()[Job]
                    trashing.update { if (it[note.id] === self) it - note.id else it }
                }
            }
            // An Undo right after "Move to trash" waits for the trash to happen, so it can't be overtaken.
            if (thenTrash) trashing.update { it + (note.id to job) }
            job.start()
        }
    }

    /** Open notes are shared through here: one [LiveNote] per id. Guards [live] and every [LiveNote.holders]. */
    private val registry = Mutex()
    private val live = HashMap<NoteId, LiveNote>()

    /** Notes on their way to the trash from an editor that let them go, for [restore] to wait for. */
    private val trashing = MutableStateFlow<Map<NoteId, Job>>(emptyMap())

    /**
     * Notes a screen asked to open while this repository ran, noted before the open waits for anything: the
     * empty-note sweep leaves them alone, so a note reopened as the app comes back (after the system ended the
     * process) is never swept from under its editor, even when the sweep and the open race.
     */
    private val askedToOpen = MutableStateFlow<Set<NoteId>>(emptySet())

    /** Notes [createNote] made while this repository ran: the only ones an empty close may delete. */
    private val createdHere = HashSet<NoteId>()

    /** Saves at once, then closes [note] after [lingerDelay] unless a handle takes it again. Under [registry]. */
    private fun linger(note: LiveNote) {
        note.lingering?.cancel()
        note.lingering = scope.launch {
            note.flush()
            delay(lingerDelay)
            registry.withLock {
                if (note.holders == 0 && live[note.id] === note) {
                    live.remove(note.id)
                    note.finish(discard = note.discardIfEmpty)
                }
            }
        }
    }

    /**
     * Saves every open note now, without waiting, for an app going to the background. Edits stay open.
     */
    fun flushAll(): Job = scope.launch {
        val open = registry.withLock { live.values.toList() }
        open.forEach { runCatching { it.flush() } }
    }

    /**
     * Saves and closes every open note, for an app about to quit; a note made this run and left empty is deleted,
     * as leaving it would. Handles still held are closed too, and refuse edits afterwards. Safe to call again.
     */
    suspend fun closeAll() {
        withContext(NonCancellable + io) {
            registry.withLock {
                val open = live.values.toList()
                live.clear()
                open.forEach { note ->
                    note.lingering?.cancel()
                    runCatching { note.finish(discard = true) }
                }
            }
        }
    }

    /**
     * Deletes stored pictures that no note uses any more (notes in the trash still count; the store also keeps
     * any picture added in the last day). Does nothing while a note is open, since an open note may use a
     * picture it hasn't saved yet. Returns how many went.
     */
    suspend fun removeUnusedAttachments(): Int = withContext(io) {
        registry.withLock { if (live.isNotEmpty()) 0 else store.removeUnusedAttachments() }
    }

    /**
     * Deletes notes left with nothing in them (see [NoteStore.removeEmptyNotes]) that were made more than a minute
     * ago and that no screen has asked to open this run: the ones an editor never got to discard because the app
     * was stopped first. A note with any title, text, divider or picture and one in the trash always stay; a pin
     * alone doesn't keep a note. Returns how many went.
     */
    suspend fun removeEmptyNotes(): Int {
        val removed = withContext(io) {
            registry.withLock {
                store.removeEmptyNotes(now() - EmptyNoteAge.inWholeMilliseconds, keep = live.keys + askedToOpen.value)
            }
        }
        if (removed.isNotEmpty()) changed()
        return removed.size
    }

    /**
     * The housekeeping for app start: deletes notes kept in the trash longer than [trashDays] (none for 0, and
     * none for null: the settings couldn't be read, so how long to keep them isn't known; or notes are synced, and one
     * may have been taken out of the trash on another device: then the sync does it), notes left empty, then
     * pictures no note uses, and indexes what was written since the last search. Failures are left to the scope's
     * handler, so housekeeping never stops the app.
     *
     * Run it once the first screen has been shown, so a note the app reopens as it comes back has already asked
     * to open and the sweep leaves it alone.
     */
    suspend fun startupMaintenance(trashDays: Int?) {
        if (trashDays != null) purgeTrash(trashDays)
        removeEmptyNotes()
        removeUnusedAttachments()
        withContext(io) { store.catchUpSearch() }
    }

    /** Reads every note into the search index anew, for when it doesn't find what it should. Returns how many there are. */
    suspend fun rebuildSearch(): Int = withContext(io) { store.rebuildSearch() }.also { changed() }

    private companion object {
        /** Where this device's own order of its notes is kept, among its settings. */
        const val NOTE_ORDER = "note_order"
        const val FILE_NUMBERS = "fileNumbers"

        /** Where this device's map of the notes is kept, among its settings. */
        const val MAP_PLACES = "map_places"
        const val MAP_KNOWN = "map_known"
        private const val LEARN_NOTE = "learnNote"
        const val MAP_APART = "map_apart"

        /** The oldest go first when there are more; a pair is a few dozen letters. */
        const val APART_MOST = 2_000

        /** How many lists [lastSeen] keeps: the one a person is in and those they are likely to go back to. */
        const val LISTS_SEEN = 6

        /** How old an empty note must be before housekeeping removes it; a newer one may be about to be written in. */
        val EmptyNoteAge = 1.minutes
    }
}
