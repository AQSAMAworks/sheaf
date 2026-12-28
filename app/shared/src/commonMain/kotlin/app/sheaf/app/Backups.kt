// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.designsystem.NoticeKind
import app.sheaf.core.designsystem.say
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sheaf.core.data.Backup
import app.sheaf.core.data.BackupException
import app.sheaf.core.data.BackupFiles
import app.sheaf.core.data.BackupProblem
import app.sheaf.core.data.BackupRequest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.data.exportFileNames
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Feature
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.feature.notes.BackUpSheet
import app.sheaf.feature.notes.RestoreSheet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Making backups and taking them back: which sheet is up, and the work behind it. [Sheets] draws it.
 *
 * It outlives the screen that shows it, so a phone that turns, or an app that locks, in the middle of a long backup
 * comes back to the same sheet, further along.
 */
@Stable
internal class Backups(private val notes: NoteRepository, private val settings: SettingsRepository) : ViewModel() {
    private class Choice(val folder: FolderId?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var choosing by mutableStateOf<Choice?>(null)
    private var opened by mutableStateOf<Backup?>(null)
    private var progress by mutableStateOf<Float?>(null)
    private var said by mutableStateOf<((SheafStrings) -> String)?>(null)
    private var failed = false
    private var work: Job? = null

    /** Asks what to back up, starting at [folder], or at everything. */
    fun backUp(folder: FolderId? = null) {
        choosing = Choice(folder)
    }

    private fun save(files: BackupFiles, folder: Folder?, lock: DeviceLock, strings: SheafStrings) = run {
        val locked = notes.contentsOf(BackupRequest(folder?.id, locked = true, strings.untitled)).notes.any { it.details.locked }
        if (locked && lock.available && !lock.unlock(strings.unlockToExport)) return@run
        try {
            val now = Clock.System.now().toEpochMilliseconds()
            val written = files.save(notes, backupName(folder?.name, now), BackupRequest(folder?.id, lock.available, strings.untitled)) { progress = it } ?: return@run
            if (folder == null) settings.update { it.copy(lastBackup = now) }
            notes.did(Feature.Backup)
            failed = false
            said = { it.backedUp(written.notes) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            said = { it.backupFailed }
        }
        choosing = null
    }

    /** Asks for a backup, or with [fromKeep] for what Google Takeout made, and says what is in it before anything is taken back. */
    fun restore(files: BackupFiles, fromKeep: Boolean = false) = run {
        try {
            opened = files.open(notes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
            said = { if ((e as? BackupException)?.problem == BackupProblem.Newer) it.newerBackup else if (fromKeep) it.notFromKeep else it.notABackup }
        }
    }

    private fun take(backup: Backup) = run {
        progress = 0f
        try {
            val outcome = backup.restore { progress = it }
            notes.did(if (backup.summary.fromKeep) Feature.ImportKeep else Feature.RestoreBackup)
            failed = false
            said = { it.restored(outcome.back, outcome.merged, outcome.failed) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            said = { it.notABackup }
        }
        letGo()
    }

    /** One thing at a time: a second tap while one is under way starts nothing. */
    private fun run(block: suspend () -> Unit) {
        if (work?.isActive == true) return
        work = scope.launch {
            try {
                block()
            } finally {
                progress = null
            }
        }
    }

    /** Closes the sheet; work under way stops first. */
    private fun dismiss() {
        val running = work
        running?.cancel()
        choosing = null
        // What reads the file has to be done with it before it goes.
        val left = opened ?: return
        opened = null
        scope.launch {
            running?.join()
            left.close()
        }
    }

    private fun letGo() {
        opened?.close()
        opened = null
    }

    public override fun onCleared() {
        scope.cancel()
        letGo()
    }

    @Composable
    fun Sheets(files: BackupFiles, folders: List<Folder>, snackbar: SnackbarHostState) {
        val strings = SheafTheme.strings
        val lock = LocalDeviceLock.current
        choosing?.let { choice ->
            BackUpSheet(
                folders = folders,
                start = choice.folder,
                canUnlock = lock.available,
                contents = { folder -> runCatching { notes.contentsOf(BackupRequest(folder, locked = true, strings.untitled)) }.getOrNull() },
                progress = progress,
                onSave = { id -> save(files, folders.firstOrNull { it.id == id }, lock, strings) },
                onDismiss = ::dismiss,
            )
        }
        opened?.let { backup -> RestoreSheet(backup.summary, progress, onRestore = { take(backup) }, onDismiss = ::dismiss) }
        val shown = rememberCoroutineScope()
        LaunchedEffect(said) {
            val words = said ?: return@LaunchedEffect
            said = null
            shown.launch {
                snackbar.say(words(strings), if (failed) NoticeKind.Problem else NoticeKind.Done)
            }
        }
    }
}

@Composable
internal fun rememberBackups(notes: NoteRepository, settings: SettingsRepository): Backups {
    val owner = LocalViewModelStoreOwner.current
    if (owner != null) return viewModel(viewModelStoreOwner = owner) { Backups(notes, settings) }
    val backups = remember(notes, settings) { Backups(notes, settings) }
    DisposableEffect(backups) { onDispose(backups::onCleared) }
    return backups
}

/** A backup's file name: "Sheaf 2026-12-23.zip", with the folder's name when it is of one. */
internal fun backupName(folder: String?, now: Long, zone: TimeZone = TimeZone.currentSystemDefault()): String {
    val day = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
    val name = listOfNotNull("Sheaf", folder?.let { exportFileNames(listOf(it), "").single().removeSuffix(".md") }?.ifEmpty { null }, day).joinToString(" ")
    return "$name.zip"
}
