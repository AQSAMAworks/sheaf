// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Feature
import app.sheaf.core.model.Hint
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.Sharing
import app.sheaf.core.service.Makers
import app.sheaf.core.service.UpdateState
import app.sheaf.feature.notes.HomeCard
import app.sheaf.feature.notes.HomeFacts
import app.sheaf.feature.notes.HomeNews
import app.sheaf.feature.notes.WelcomeScreen
import app.sheaf.feature.notes.WordsSheet
import app.sheaf.feature.notes.homeNews
import kotlin.time.Clock
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What the card over the notes leads to. */
internal class HomeAsks(
    val onWrite: () -> Unit,
    val onThread: (String) -> Unit,
    val onHint: (Hint) -> Unit,
    val onSupport: () -> Unit,
    val say: (String) -> Unit,
)

/** The card with what Sheaf itself has to say over the notes; null when that is nothing. See [homeNews]. */
@Composable
internal fun homeCard(
    notes: NoteRepository,
    settings: AppSettings,
    change: ((AppSettings) -> AppSettings) -> Unit,
    makers: Makers,
    version: String,
    asks: HomeAsks,
): (@Composable (Modifier) -> Unit)? {
    // A copy that knows nothing of its makers is a test or a capture, and says nothing.
    if (makers.build.code == 0L) return null
    val s = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val count by remember(notes) { notes.notes.map { it.size } }.collectAsState(initial = 0)
    val nothing = remember { flowOf(null) }
    val crash by (makers.reports?.crash ?: nothing).collectAsState(initial = null)
    val threads by (makers.feedback?.threads ?: flowOf(emptyList())).let { flow -> remember(makers) { flow } }.collectAsState(initial = emptyList())
    val draft by (makers.feedback?.draft ?: nothing).collectAsState(initial = null)
    val update by (makers.updates?.state ?: flowOf(UpdateState.Unknown)).let { flow -> remember(makers) { flow } }.collectAsState(initial = UpdateState.Unknown)
    // The day it is once the app is open: a card doesn't come up under someone's finger because midnight passed.
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    var updateLater by rememberSaveable { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (settings.since == null || settings.newsSeen == 0L) {
            change { it.copy(since = it.since ?: now, newsSeen = if (it.newsSeen == 0L) makers.build.code else it.newsSeen) }
        }
    }
    val said = remember(s.language, makers) { makers.news(s.language) }
    val news = homeNews(
        settings,
        HomeFacts(now, count, canShake = makers.canShake && makers.feedback != null && (settings.shake ?: makers.build.trial)),
        code = makers.build.code,
        version = version,
        news = said,
        crash = crash,
        threads = threads,
        draft = draft,
        update = update.takeUnless { it is UpdateState.Ready && it.offer.version == updateLater } ?: UpdateState.Unknown,
    )
    crash?.takeIf { reading }?.let { report ->
        WordsSheet(s.crashedTitle, report, plain = false, actions = {
            Row {
                Button(onClick = {
                    reading = false
                    scope.launch { asks.say(if (makers.reports?.sendCrash() == true) s.reportSent else s.reportWaits) }
                }) { Text(s.sendReport) }
                TextButton(onClick = {
                    reading = false
                    scope.launch { makers.reports?.dropCrash() }
                }) { Text(s.dontSend) }
            }
        }) { reading = false }
    }
    if (news == null) return null
    fun hinted(hint: Hint) = change { it.copy(hints = it.hints + hint.name, lastHint = Clock.System.now().toEpochMilliseconds()) }
    return { modifier ->
        HomeCard(
            news,
            onAct = {
                when (news) {
                    HomeNews.Crashed -> reading = true
                    is HomeNews.Answered -> asks.onThread(news.thread.id)
                    is HomeNews.Draft -> asks.onWrite()
                    is HomeNews.UpdateReady -> scope.launch { makers.updates?.install() }
                    is HomeNews.Updated -> Unit
                    is HomeNews.Tip -> {
                        hinted(news.hint)
                        asks.onHint(news.hint)
                    }
                    HomeNews.Support -> {
                        change { it.copy(supportAsked = true) }
                        asks.onSupport()
                    }
                }
            },
            onDismiss = {
                when (news) {
                    HomeNews.Crashed -> scope.launch { makers.reports?.dropCrash() }
                    is HomeNews.Answered -> scope.launch { makers.feedback?.seen(news.thread.id) }
                    is HomeNews.Draft -> scope.launch { makers.feedback?.throwAway() }
                    is HomeNews.UpdateReady -> updateLater = news.offer.version
                    is HomeNews.Updated -> {
                        notes.did(Feature.WhatsNew)
                        change { it.copy(newsSeen = makers.build.code) }
                    }
                    is HomeNews.Tip -> hinted(news.hint)
                    HomeNews.Support -> change { it.copy(supportAsked = true) }
                }
            },
            modifier = modifier,
        )
    }
}

/** The note that shows the app, in the language it is in now. */
internal suspend fun NoteRepository.createLearnNote(s: SheafStrings): NoteId = createLearnNote(s.learnTitle, s.learnIntro, s.learnSteps, s.learnEnd)

/** [content], after the first screen for someone who hasn't read it. Nothing of theirs is sent before that is left. */
@Composable
internal fun Welcomed(notes: NoteRepository, settings: SettingsRepository, current: AppSettings, slots: SettingsSlots, restore: () -> Unit, content: @Composable () -> Unit) {
    // Settings that couldn't be read say nothing of whether someone is new.
    val welcoming = slots.welcome && settings.loaded && !current.welcomed
    val strings = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val latest by androidx.compose.runtime.rememberUpdatedState(strings)
    Crossfade(welcoming, animationSpec = tween(320), label = "welcome") { first ->
        if (!first) return@Crossfade content()
        fun enter(sharing: Sharing, learn: Boolean) = scope.launch {
            // Someone who had Sheaf before there was a welcome has notes, and knows their way.
            if (learn && notes.notes.first().isEmpty()) notes.createLearnNote(latest)
            settings.change { it.copy(sharing = sharing, welcomed = true) }
        }
        WelcomeScreen(
            settings = current,
            reports = slots.makers.reports?.takeIf { it.offered }?.let { !slots.makers.build.asksFirst },
            onLanguage = { language -> settings.change { it.copy(language = language) } },
            onStart = { enter(it, learn = true) },
            onRestore = slots.backups?.let {
                { sharing ->
                    enter(sharing, learn = false)
                    restore()
                }
            },
        )
    }
}
