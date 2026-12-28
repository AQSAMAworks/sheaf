// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import java.io.File
import java.io.OutputStream
import java.security.SecureRandom
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Where a device keeps the backups that Sheaf makes by itself. A null folder is the device's own place for them. */
interface BackupShelf {
    /** A new file called [name], or that name with a number, holding what [write] gives it. Throws, and leaves nothing behind, when it can't. */
    suspend fun put(folder: String?, name: String, write: suspend (OutputStream) -> Unit)

    /** The names of the files there that this app made and may remove. */
    suspend fun names(folder: String?): List<String>

    suspend fun remove(folder: String?, name: String)

    /** This device's mark on its files, so two that share a folder never take each other's for their own. See [backupMark]. */
    suspend fun mark(): String
}

/**
 * The mark kept in [directory], made the first time it is asked for: random, so it says nothing about the device. The
 * directory is one that doesn't move to a new device with the notes.
 */
fun backupMark(directory: File): String {
    val file = directory.resolve("backup-mark")
    runCatching { file.readText().trim() }.getOrNull()?.takeIf(Mark::matches)?.let { return it }
    val mark = ByteArray(2).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    directory.mkdirs()
    file.writeText(mark)
    return mark
}

private val Mark = Regex("[0-9a-f]{4}")

/** Makes backups by the plan in the settings, and clears away the oldest of its own. */
class AutoBackups(
    private val notes: NoteRepository,
    private val settings: SettingsRepository,
    private val shelf: BackupShelf,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> TimeZone = TimeZone.Companion::currentSystemDefault,
    /** Hears why one couldn't be made. */
    private val onFailure: (Exception) -> Unit = {},
    /** What a note without a title is called in the readable copy. */
    private val untitled: () -> String,
) {
    private val making = Mutex()

    /** Whether a backup is being made right now. */
    val busy: Boolean get() = making.isLocked

    /** When to call [make] next; null when nothing is waiting for a backup. */
    suspend fun nextAt(): Long? {
        // Settings that couldn't be read are a guess, and nobody has asked this guess for anything.
        if (!settings.loaded) return null
        val chosen = settings.settings.value
        if (!chosen.backups.on) return null
        val last = chosen.lastBackup
        val changed = notes.syncing { store -> store.listNotes(trashed = false).count { !it.details.locked && (last == null || it.changedSince(last)) } }
        return chosen.backups.nextAt(last, changed, now(), zone())
    }

    /**
     * Makes a backup if it is time for one, or whatever the time when it is [asked] for. Locked notes stay out: nobody is
     * here to unlock them.
     */
    suspend fun make(asked: Boolean = false) = making.withLock {
        val started = now()
        if (!asked && (nextAt() ?: return@withLock) > started) return@withLock
        val folder = settings.settings.value.backups.folder
        try {
            shelf.put(folder, autoBackupName(started, zone(), shelf.mark())) { out -> notes.writeBackup(out, BackupRequest(folder = null, locked = false, untitled()), started) }
            settings.update { it.copy(lastBackup = started, backups = it.backups.copy(failed = false)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(e)
            // Said in the settings, and tried again next time.
            settings.update { it.copy(backups = it.backups.copy(failed = true)) }
            return@withLock
        }
        try {
            for (old in outgrown(shelf.names(folder), settings.settings.value.backups.keep, shelf.mark())) shelf.remove(folder, old)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // One backup too many does no harm.
        }
    }

    /** Looks every few minutes for as long as it runs, where the app has no system to wake it. */
    suspend fun follow() {
        while (true) {
            make()
            delay(LOOK_AGAIN_MS)
        }
    }

    private companion object {
        const val LOOK_AGAIN_MS = 5 * 60_000L
    }
}

/** "Sheaf auto 2026-12-23 0300 a3f9.zip": it sorts by its age, and is told apart from a backup someone made and named, and from another device's. */
internal fun autoBackupName(at: Long, zone: TimeZone, mark: String): String {
    val time = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
    return "Sheaf auto ${time.date} ${"%02d%02d".format(java.util.Locale.ROOT, time.hour, time.minute)} $mark.zip"
}

/**
 * Which of [names] make room when [keep] stay (0 for all): the oldest of the automatic backups with this device's
 * [mark], and never another file.
 */
internal fun outgrown(names: List<String>, keep: Int, mark: String): List<String> {
    val own = Regex("""Sheaf auto \d{4}-\d{2}-\d{2} \d{4} $mark(?: \(\d+\))?\.zip""")
    return if (keep <= 0) emptyList() else names.filter(own::matches).sortedDescending().drop(keep)
}
