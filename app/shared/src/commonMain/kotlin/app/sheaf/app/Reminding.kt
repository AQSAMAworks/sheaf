// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What this device knows of a note's reminder: the time it was set for, and whether it has been shown. */
data class ReminderRecord(val at: Long, val shown: Boolean)

/** What to do about the notes' reminders now. */
internal data class ReminderPlan(
    /** Due notes to show, the earliest first. */
    val show: List<NoteId>,
    /** Notes whose reminder was shown and no longer stands (taken off, moved, or the note is gone). */
    val withdraw: List<NoteId>,
    /** When to look again, or null when nothing is coming. */
    val next: Long?,
    val records: Map<NoteId, ReminderRecord>,
)

/** A reminder first heard of this long after its time, from another device, is old news and stays silent. */
private const val STALE_MS = 24 * 60 * 60 * 1000L

/**
 * Compares the reminders the notes have now ([wanted]: every note outside the trash with a time) with what this device
 * remembers of them.
 *
 * - One whose time has come shows once, however late: the device may have been off.
 * - One never seen here before that is already a day old stays silent, or a first sync would ring every reminder of the
 *   last years. So does a day-old one that waited for notifications to be allowed ([canShow]).
 * - A record of one that was shown outlives its note for a day, so a note put back from the trash doesn't ring again.
 */
internal fun planReminders(wanted: Map<NoteId, Long>, records: Map<NoteId, ReminderRecord>, now: Long, canShow: Boolean): ReminderPlan {
    val show = ArrayList<NoteId>()
    val next = HashMap<NoteId, ReminderRecord>()
    for ((id, at) in wanted) {
        val known = records[id]?.takeIf { it.at == at }
        next[id] = when {
            known?.shown == true -> known
            at > now -> ReminderRecord(at, shown = false)
            canShow && (known != null || now - at < STALE_MS) -> ReminderRecord(at, shown = true).also { show += id }
            else -> ReminderRecord(at, shown = now - at >= STALE_MS)
        }
    }
    val withdraw = records.filter { (id, record) -> record.shown && wanted[id] != record.at }.keys.toList()
    for ((id, record) in records) {
        if (id !in wanted && record.shown && now - record.at < STALE_MS) next[id] = record
    }
    return ReminderPlan(
        show = show.sortedBy { wanted.getValue(it) },
        withdraw = withdraw,
        next = wanted.values.filter { it > now }.minOrNull(),
        records = next,
    )
}

/** One record a line: the time, whether it was shown, the note's id. */
fun encodeReminders(records: Map<NoteId, ReminderRecord>): String =
    records.entries.joinToString("\n") { (id, r) -> "${r.at} ${if (r.shown) 1 else 0} ${id.value}" }

/** Reads [encodeReminders]' output, leaving out what can't be read. */
fun decodeReminders(text: String): Map<NoteId, ReminderRecord> = text.lineSequence().mapNotNull { line ->
    val parts = line.split(' ', limit = 3)
    val at = parts[0].toLongOrNull()
    if (parts.size < 3 || at == null || parts[2].isBlank()) null else NoteId(parts[2]) to ReminderRecord(at, parts[1] == "1")
}.toMap()

/** The platform's half of reminding. */
interface ReminderBell {
    /** Whether a notification would be seen now. */
    val canShow: Boolean

    /** Tells the person of [note]; showing the same one again replaces the first. */
    fun show(note: NoteSummary)

    fun withdraw(id: NoteId)

    /** Looks again ([Reminding.check]) at [at], or at no set time when null. Replaces what was set before. */
    fun wakeAt(at: Long?)

    fun load(): String

    fun save(records: String)
}

/** Keeps the device's reminders in step with the notes: set, moved, taken off, trashed, deleted, or changed by a sync. */
class Reminding(
    private val notes: NoteRepository,
    private val bell: ReminderBell,
    private val now: () -> Long,
    private val onFailure: (Throwable) -> Unit,
) {
    private val checking = Mutex()

    /** Shows what is due and sets the next wake. Safe to call at any time and from anywhere, however often. */
    suspend fun check() = checking.withLock {
        val live = notes.notes.first().filter { it.details.remindAt != null }.associateBy { it.id }
        val before = decodeReminders(bell.load())
        val plan = planReminders(live.mapValues { it.value.details.remindAt!! }, before, now(), bell.canShow)
        plan.withdraw.forEach(bell::withdraw)
        plan.show.forEach { bell.show(live.getValue(it)) }
        if (plan.records != before) bell.save(encodeReminders(plan.records))
        bell.wakeAt(plan.next)
    }

    /** [check] now and a moment after every change to the notes, for as long as the caller's scope lasts. */
    @OptIn(FlowPreview::class)
    suspend fun follow() {
        checkOrReport()
        notes.changes.debounce(SETTLE_MS).collect { checkOrReport() }
    }

    /** One look that fails (a busy disk) must not end the following. */
    private suspend fun checkOrReport() {
        try {
            check()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(e)
        }
    }

    private companion object {
        /** Typing saves several times a second; one look after it settles is enough. */
        const val SETTLE_MS = 1_000L
    }
}
