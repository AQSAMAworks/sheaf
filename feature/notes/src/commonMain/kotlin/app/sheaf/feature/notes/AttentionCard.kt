// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NoEncryption
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.SyncProblem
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
 * At the top of the hub, only while there is something: what someone asked the settings for that isn't working, which
 * the system or another setting is in the way of. Each row leads to where that is changed, or changes it. How the backups
 * are going is no such thing, and is said on the row of the page they are on.
 */
@Composable
internal fun AttentionCard(glance: LibraryGlance, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, syncTrouble: String?, onHit: (SettingHit) -> Unit) {
    val s = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val reminders = LocalReminders.current
    val rows = buildList<@Composable (index: Int, count: Int) -> Unit> {
        if (syncTrouble != null) add { i, n -> HubRow(i, n, Icons.Outlined.SyncProblem, syncTrouble, s.sync, wants = true) { onHit(SettingHit(SettingsPage.Sync, null)) } }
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
