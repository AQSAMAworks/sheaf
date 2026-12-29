// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.AnimatedAppIcon
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.elastic
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Sharing

/**
 * The first screen, once: which language, that the app sends numbers and how to stop it, and the way in. Someone who had
 * Sheaf before this was asked finds only the question here.
 *
 * [reports] is null where nothing is ever sent, else whether the switch starts on; what it stands at is the answer when
 * the screen is left, and not a moment sooner.
 */
@Composable
fun WelcomeScreen(
    settings: AppSettings,
    reports: Boolean?,
    onLanguage: (AppLanguage) -> Unit,
    onStart: (Sharing) -> Unit,
    onRestore: ((Sharing) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val s = SheafTheme.strings
    var send by rememberSaveable { mutableStateOf(reports == true) }
    val answer = { if (reports == null) settings.sharing else Sharing(usage = send, crashes = send) }
    Column(
        modifier.fillMaxSize().windowGround().systemBarsPadding().elastic().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 440.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedAppIcon(settings.appIcon, Modifier.padding(top = 40.dp).size(112.dp), play = settings.launchAnimation)
            Text(s.appName, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 24.dp).semantics { heading() })
            Text(s.welcomeLine, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // The words around them are in the one that is in use, whether chosen or the phone's.
                listOf(AppLanguage.Arabic to ARABIC, AppLanguage.English to ENGLISH).forEach { (language, name) ->
                    FilterChip(selected = (language == AppLanguage.Arabic) == s.rightToLeft, onClick = { onLanguage(language) }, label = { Text(name) })
                }
            }
            Spacer(Modifier.size(40.dp))
            Button(onClick = { onStart(answer()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(s.welcomeStart, style = MaterialTheme.typography.titleMedium) }
            if (onRestore != null) TextButton(onClick = { onRestore(answer()) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) { Text(s.welcomeRestore) }
            if (reports != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 32.dp).clip(MaterialTheme.shapes.large).toggleable(send, role = Role.Switch) { send = it }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(if (reports) s.welcomeSharing else s.welcomeSharingAsk, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Switch(checked = send, onCheckedChange = null)
                }
            }
        }
    }
}
