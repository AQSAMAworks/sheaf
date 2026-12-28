// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.AnimatedAppIcon
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.elastic
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.model.AppSettings
import app.sheaf.core.service.FeedbackKind
import app.sheaf.core.service.Makers
import app.sheaf.core.service.SharedReports
import app.sheaf.core.service.UpdateProblem
import app.sheaf.core.service.UpdateState
import app.sheaf.core.service.Updates
import app.sheaf.core.service.UsedWork
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

internal val FeedbackKind.icon: ImageVector
    get() = when (this) {
        FeedbackKind.Problem -> Icons.Outlined.BugReport
        FeedbackKind.Request -> Icons.Outlined.Lightbulb
        FeedbackKind.Opinion -> Icons.Outlined.ChatBubbleOutline
        FeedbackKind.Thanks -> Icons.Outlined.FavoriteBorder
    }

/** How many taps on the version show the Developer page. */
internal const val DEVELOPER_TAPS = 7

/**
 * The head of the About page: the icon someone chose, which opens again when it is touched, and which Sheaf this is. A tap
 * on the version copies it, and enough of them show the Developer page.
 */
@Composable
internal fun AboutHead(settings: AppSettings, makers: Makers, version: String, developerShown: Boolean, onDeveloper: () -> Unit) {
    val s = SheafTheme.strings
    var replays by remember { mutableIntStateOf(0) }
    var taps by remember { mutableIntStateOf(0) }
    var said by remember { mutableStateOf<String?>(null) }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val day = makers.build.day
    LaunchedEffect(said, taps) {
        if (said == null) return@LaunchedEffect
        delay(SAID_MS)
        said = null
        taps = 0
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AnimatedAppIcon(
            settings.appIcon,
            Modifier.size(96.dp).squish().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = s.appIconLaunchAnimation) { replays++ },
            replayKey = replays,
            play = settings.launchAnimation,
        )
        Text(s.appName, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 10.dp).semantics { heading() })
        Text(s.aboutTagline, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (version.isNotBlank()) {
            Column(
                Modifier.squish().clickable(onClickLabel = s.copyVersion, role = Role.Button) {
                    clipboard.setText(AnnotatedString(versionLine(makers, version)))
                    taps++
                    said = when {
                        developerShown -> s.copied
                        taps >= DEVELOPER_TAPS -> s.developerFound.also { onDeveloper() }
                        taps >= DEVELOPER_TAPS - 3 -> s.developerSteps(DEVELOPER_TAPS - taps)
                        else -> s.copied
                    }
                }.padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(s.version(version), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                Text(
                    said ?: day?.let { (year, month, date) -> s.builtOn(date, month, year) } ?: s.copyVersion,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

private const val SAID_MS = 2_500L

/** What someone is asked for first when they write of a problem, in one line. */
internal fun versionLine(makers: Makers, version: String): String =
    listOf("Sheaf $version", makers.build.code.takeIf { it > 0 }?.toString(), makers.build.commit.take(7), makers.build.pull.takeIf { it.isNotEmpty() }?.let { "PR $it" }, makers.build.source.name)
        .filterNot { it.isNullOrEmpty() }.joinToString(" · ")

/** How an update is coming along, and what can be done about it. */
@Composable
internal fun UpdateRow(updates: Updates) {
    val s = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val state by updates.state.collectAsState()
    val now = state
    val words = now.words(s)
    val problem = now is UpdateState.Failed
    WideRow(Icons.Outlined.SystemUpdate, s.updateNow, words) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (now is UpdateState.Coming) LinearProgressIndicator(progress = { now.share }, modifier = Modifier.fillMaxWidth())
            when (now) {
                is UpdateState.Ready -> {
                    now.offer.news(s.language).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Button(onClick = { scope.launch { updates.install() } }) { Text(s.updateInstall) }
                }
                is UpdateState.Offered -> {
                    now.offer.news(s.language).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Button(onClick = { scope.launch { updates.fetch() } }) { Text(s.updateFetch) }
                }
                is UpdateState.Coming, UpdateState.Checking, is UpdateState.Installing -> Unit
                UpdateState.Unknown, UpdateState.Newest, is UpdateState.Failed ->
                    TextButton(onClick = { scope.launch { if (problem && (now as UpdateState.Failed).offer != null) updates.fetch() else updates.look() } }) { Text(if (problem) s.tryAgain else s.updateCheck) }
            }
        }
    }
}

internal fun UpdateState.words(s: SheafStrings): String? = when (this) {
    UpdateState.Unknown -> null
    UpdateState.Checking -> s.updateChecking
    UpdateState.Newest -> s.updateNewest
    is UpdateState.Offered -> s.updateOffered(offer.version, offer.bytes)
    is UpdateState.Coming -> s.updateComing(offer.version, (share * 100).toInt())
    is UpdateState.Ready -> s.updateReady(offer.version) + "\n" + s.updateReadyHint
    is UpdateState.Installing -> s.updateInstalling
    is UpdateState.Failed -> when (why) {
        UpdateProblem.Offline -> s.updateOffline
        UpdateProblem.Damaged -> s.updateDamaged
        UpdateProblem.Refused -> s.updateRefused
    }
}

/** A page of words under a title, from the foot of the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordsSheet(title: String, text: String, plain: Boolean = true, actions: (@Composable () -> Unit)? = null, onDismiss: () -> Unit) {
    SheafSheet(onDismissRequest = onDismiss, tall = true) {
        Column(Modifier.elastic().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            actions?.invoke()
            SelectionContainer {
                Text(text, style = if (plain) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Every report this device sent lately, with all it said. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SentSheet(reports: SharedReports, onDismiss: () -> Unit) {
    val s = SheafTheme.strings
    val sent by reports.sent.collectAsState()
    val zone = remember { TimeZone.currentSystemDefault() }
    SheafSheet(onDismissRequest = onDismiss, tall = true) {
        LazyColumn(Modifier.elastic().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(s.whatWasSent, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text(if (sent.isEmpty()) s.nothingSent else s.whatWasSentHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            }
            items(sent) { report ->
                SelectionContainer {
                    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                        Text("${report.name} · ${s.stamp(stamp(report.at, Clock.System.now().toEpochMilliseconds(), zone))}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(report.says.joinToString("\n") { (name, value) -> "$name: $value" }, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** The fonts and libraries, each with its licence a tap away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorksSheet(works: suspend () -> List<UsedWork>, onDismiss: () -> Unit) {
    val s = SheafTheme.strings
    val links = LocalUriHandler.current
    val all by produceState(emptyList<UsedWork>()) { value = works() }
    var open by remember { mutableStateOf<UsedWork?>(null) }
    SheafSheet(onDismissRequest = onDismiss, tall = true) {
        LazyColumn(Modifier.elastic().padding(horizontal = 24.dp)) {
            item {
                Text(s.licencesUsed, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text(s.licencesUsedHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            }
            items(all) { work ->
                Column(
                    Modifier.fillMaxWidth().squish().clickable { if (work.text.isNotEmpty()) open = work else if (work.url.isNotEmpty()) runCatching { links.openUri(work.url) } }.padding(vertical = 8.dp),
                ) {
                    Text(listOf(work.name, work.version).filter { it.isNotEmpty() }.joinToString(" "), style = MaterialTheme.typography.bodyLarge)
                    Text(work.licence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    open?.let { work ->
        WordsSheet(work.name, work.text, plain = false, actions = if (work.url.isEmpty()) null else ({ TextButton(onClick = { runCatching { links.openUri(work.url) } }) { Text(work.url) } })) { open = null }
    }
}
