// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.Elapsed
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.sync.SyncControls
import app.sheaf.core.sync.SyncProblem
import app.sheaf.core.sync.SyncProgress
import app.sheaf.core.sync.SyncStage
import app.sheaf.core.sync.SyncState
import kotlinx.coroutines.delay
import kotlin.time.Clock

/** What went wrong in a few words, and what to do about it. [host] is where the server tried to send Sheaf. */
internal class ProblemText(val title: String, val advice: String)

internal fun SheafStrings.explain(problem: SyncProblem, host: String? = null): ProblemText = when (problem) {
    SyncProblem.Offline -> ProblemText(syncOfflineTitle, syncOffline)
    SyncProblem.WrongPassword -> ProblemText(syncWrongPasswordTitle, syncWrongPassword)
    SyncProblem.SignInNeeded -> ProblemText(syncSignInNeededTitle, syncSignInNeeded)
    SyncProblem.NoPermission -> ProblemText(syncNoPermissionTitle, syncNoPermission)
    SyncProblem.StorageFull -> ProblemText(syncStorageFullTitle, syncStorageFull)
    SyncProblem.ServerTrouble -> ProblemText(syncServerTroubleTitle, syncServerTrouble)
    SyncProblem.NotWebDav -> ProblemText(syncNotWebDavTitle, syncNotWebDav)
    SyncProblem.BadAddress -> ProblemText(syncBadAddressTitle, syncBadAddress)
    SyncProblem.NotSecure -> ProblemText(syncNotSecureTitle, syncNotSecure)
    SyncProblem.BadCertificate -> ProblemText(syncBadCertificateTitle, syncBadCertificate)
    SyncProblem.MovedElsewhere -> ProblemText(syncMovedTitle, if (host != null) syncMoved(host) else syncNotWebDav)
    SyncProblem.SignInUnsupported -> ProblemText(syncSignInUnsupportedTitle, syncSignInUnsupported)
    SyncProblem.FolderMissing -> ProblemText(syncFolderMissingTitle, syncFolderMissing)
    SyncProblem.KeyNeeded -> ProblemText(syncKeyNeededTitle, syncKeyNeeded)
    SyncProblem.WrongKey -> ProblemText(syncWrongKeyTitle, syncWrongKey)
    SyncProblem.ThisDevice -> ProblemText(syncThisDeviceTitle, syncThisDevice)
}

internal fun SheafStrings.progress(progress: SyncProgress): String = when (progress.stage) {
    SyncStage.Looking -> syncLooking
    SyncStage.Receiving -> syncReceiving(progress.done, progress.total)
    SyncStage.Sending -> syncSending(progress.done, progress.total)
}

/** The state of sync in one short line, for the row that leads to its page. */
@Composable
fun syncSummary(controls: SyncControls): String {
    val state by controls.state.collectAsState()
    val strings = SheafTheme.strings
    return when (val now = state) {
        SyncState.Off -> strings.syncOff
        is SyncState.Idle -> now.last?.let { lastSynced(it) } ?: strings.syncNotYet
        is SyncState.Running -> strings.progress(now.progress)
        is SyncState.Failed -> strings.explain(now.problem).title
    }
}

/** Whether sync stands still until the person does something about it. */
@Composable
fun syncStuck(controls: SyncControls): Boolean = controls.state.collectAsState().value.let { it is SyncState.Failed && !it.problem.passes }

/** "Last synced 5 min ago", kept true while it is on screen. */
@Composable
internal fun lastSynced(at: Long): String {
    val now by produceState(Clock.System.now().toEpochMilliseconds(), at) {
        while (true) {
            value = Clock.System.now().toEpochMilliseconds()
            delay(30_000)
        }
    }
    return SheafTheme.strings.syncLast(Elapsed.between(at, now))
}

/**
 * How sync goes, as one quiet button; nothing at all while it is off. It stands out only for a problem the person has
 * to mend, and then leads to settings; otherwise it syncs now.
 */
@Composable
fun SyncMark(controls: SyncControls, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val state by controls.state.collectAsState()
    val now = state
    if (now == SyncState.Off) return
    val strings = SheafTheme.strings
    val summary = syncSummary(controls)
    val stuck = now is SyncState.Failed && !now.problem.passes
    IconButton(
        onClick = { if (stuck) onSettings() else controls.syncNow() },
        modifier = modifier.semantics { contentDescription = if (stuck) summary else "$summary. ${strings.syncNow}" },
    ) {
        when (now) {
            is SyncState.Running -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            is SyncState.Failed -> Icon(
                if (stuck) Icons.Outlined.SyncProblem else Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = if (stuck) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
