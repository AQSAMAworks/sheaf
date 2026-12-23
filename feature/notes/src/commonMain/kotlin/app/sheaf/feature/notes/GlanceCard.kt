// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NoEncryption
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.AppSettings
import kotlinx.coroutines.launch

/**
 * The hub's first card: how much there is, whether it is backed up, and only when there is something, what in the settings
 * isn't doing what it was asked to. Each row leads to where that is changed, or changes it.
 */
@Composable
internal fun GlanceCard(glance: LibraryGlance, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, onHit: (SettingHit) -> Unit) {
    val s = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val reminders = LocalReminders.current
    val kept = safekeeping(glance, settings, offer, s, settings.lastBackupIn(s))
    val rows = buildList<@Composable (index: Int, count: Int) -> Unit> {
        if (kept != null) {
            add { i, n ->
                HubRow(
                    i,
                    n,
                    Icons.Outlined.Inventory2,
                    s.backupHolds(glance.notes, glance.folders, 0),
                    kept.words,
                    wants = settings.lastBackup == null,
                    trailing = actions.onBackUp?.takeIf { kept.due }?.let { backUp -> { FilledTonalButton(onClick = backUp) { Text(s.backUpNow) } } },
                ) { onHit(SettingHit(SettingsPage.Saving, null)) }
            }
        }
        if (offer.remindersOff && glance.reminding) {
            add { i, n -> HubRow(i, n, Icons.Outlined.NotificationsOff, s.reminderChannel, s.remindersOffHint, wants = true) { scope.launch { actions.askForReminders(reminders) } } }
        }
        if (offer.lock && settings.appLock && !LocalDeviceLock.current.available) {
            add { i, n -> HubRow(i, n, Icons.Outlined.NoEncryption, s.appLock, s.appLockNeedsScreenLock, wants = true) { onHit(SettingHit(SettingsPage.Privacy, Setting.AppLock)) } }
        }
    }
    if (rows.isEmpty()) return
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        rows.forEachIndexed { i, row -> row(i, rows.size) }
    }
}
