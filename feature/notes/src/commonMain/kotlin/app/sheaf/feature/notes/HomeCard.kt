// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TipsAndUpdates
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Hint
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.service.FeedbackDraft
import app.sheaf.core.service.FeedbackThread
import app.sheaf.core.service.UpdateOffer
import app.sheaf.core.service.UpdateState

/** What Sheaf itself has to say over the notes. There is one place for it, and one thing at a time in it. */
sealed interface HomeNews {
    data object Crashed : HomeNews

    data class Answered(val thread: FeedbackThread) : HomeNews

    data class Draft(val draft: FeedbackDraft) : HomeNews

    data class UpdateReady(val offer: UpdateOffer) : HomeNews

    /** The app was updated since it was last open; [words] is what is new. */
    data class Updated(val version: String, val words: String) : HomeNews

    data class Tip(val hint: Hint) : HomeNews

    data object Support : HomeNews
}

/** How the library stands, for choosing what to say. */
data class HomeFacts(val now: Long, val notes: Int, val pictures: Int = 0, val canShake: Boolean = false)

/**
 * The one thing to say now, the most pressing first; null, most of the time, for nothing. What only teaches or asks waits
 * until nothing else does, for a day since the last hint, and for a month before anyone is asked to help.
 */
fun homeNews(
    settings: AppSettings,
    facts: HomeFacts,
    code: Long = 0,
    version: String = "",
    news: String? = null,
    crash: String? = null,
    threads: List<FeedbackThread> = emptyList(),
    draft: FeedbackDraft? = null,
    update: UpdateState = UpdateState.Unknown,
): HomeNews? {
    // Where reports go by themselves there is nothing to ask.
    if (crash != null && settings.sharing.crashes != true) return HomeNews.Crashed
    threads.firstOrNull { it.unread }?.let { return HomeNews.Answered(it) }
    draft?.takeUnless { it.empty }?.let { return HomeNews.Draft(it) }
    (update as? UpdateState.Ready)?.let { return HomeNews.UpdateReady(it.offer) }
    if (news != null && settings.newsSeen in 1 until code) return HomeNews.Updated(version, news)
    if (facts.now - (settings.lastHint ?: 0) < DAY) return null
    Hint.entries.firstOrNull { it.name !in settings.hints && it.fits(settings, facts) }?.let { return HomeNews.Tip(it) }
    return HomeNews.Support.takeIf { !settings.supportAsked && facts.notes >= 10 && settings.since?.let { facts.now - it >= MONTH } == true }
}

/** Whether it would be of use now: about something that is there to be done, and not on the first day. */
private fun Hint.fits(settings: AppSettings, facts: HomeFacts): Boolean {
    val age = settings.since?.let { facts.now - it } ?: return false
    return when (this) {
        Hint.Swipe -> facts.notes >= 3
        Hint.Templates -> facts.notes >= 5
        Hint.SelectMany -> facts.notes >= 8
        Hint.Backup -> facts.notes >= 10 && age >= 3 * DAY && settings.lastBackup == null && !settings.backups.on && settings.sync.provider == SyncProvider.None
        Hint.Sums -> facts.notes >= 12 && settings.workOutSums
        Hint.NoteLook -> facts.notes >= 15
        Hint.Shake -> facts.canShake && age >= 2 * DAY
    }
}

private const val DAY = 24 * 60 * 60 * 1000L
private const val MONTH = 30 * DAY

private class CardWords(val icon: ImageVector, val title: String, val text: String?, val action: String?, val dismiss: String?)

private fun HomeNews.words(s: SheafStrings): CardWords = when (this) {
    HomeNews.Crashed -> CardWords(Icons.Outlined.BrokenImage, s.crashedTitle, s.crashedText, s.seeReport, s.dontSend)
    is HomeNews.Answered -> CardWords(Icons.Outlined.MarkChatUnread, s.answerCame, thread.replies.lastOrNull { !it.mine }?.text, s.open, null)
    is HomeNews.Draft -> CardWords(Icons.Outlined.Edit, s.draftWaits, draft.text.takeIf { it.isNotBlank() }, s.open, s.throwMessageAway)
    is HomeNews.UpdateReady -> CardWords(Icons.Outlined.SystemUpdate, s.updateReady(offer.version), s.updateReadyHint, s.updateInstall, s.notNow)
    is HomeNews.Updated -> CardWords(Icons.Outlined.AutoAwesome, s.updatedTo(version), words, null, s.gotIt)
    is HomeNews.Tip -> s.hint(hint).let { CardWords(Icons.Outlined.TipsAndUpdates, it.title, it.text, it.action, s.gotIt) }
    HomeNews.Support -> CardWords(Icons.Outlined.FavoriteBorder, s.supportTitle, s.supportText, s.supportAction, s.notNow)
}

/** [news] as a card over the notes, in the colours of something set beside them and not of a note. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeCard(news: HomeNews, onAct: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val words = news.words(SheafTheme.strings)
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = if (words.action == null && words.dismiss == null) 14.dp else 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Icon(words.icon, contentDescription = null, modifier = Modifier.padding(top = 2.dp).size(22.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(words.title, style = MaterialTheme.typography.titleMedium)
                    words.text?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = if (news is HomeNews.Updated) 12 else 3, overflow = TextOverflow.Ellipsis) }
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
                words.dismiss?.let { TextButton(onClick = onDismiss) { Text(it, color = scheme.onTertiaryContainer) } }
                words.action?.let { FilledTonalButton(onClick = onAct) { Text(it) } }
            }
        }
    }
}
