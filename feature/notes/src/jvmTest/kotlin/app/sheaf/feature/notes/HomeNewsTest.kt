// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Hint
import app.sheaf.core.model.Sharing
import app.sheaf.core.service.FeedbackDraft
import app.sheaf.core.service.FeedbackKind
import app.sheaf.core.service.FeedbackStatus
import app.sheaf.core.service.FeedbackThread
import app.sheaf.core.service.UpdateOffer
import app.sheaf.core.service.UpdateState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** The one card over the notes: what is said first, and how seldom anything is. */
class HomeNewsTest {
    private val day = 24 * 60 * 60 * 1000L
    private val start = 1_000 * day
    private val someone = AppSettings(since = start, newsSeen = 5)
    private val told = someone.copy(hints = Hint.entries.map { it.name }.toSet())
    private val answered = FeedbackThread("a", FeedbackKind.Problem, "It broke", start, FeedbackStatus.Seen, unread = true)
    private val offer = UpdateOffer("0.2.0", 6, 1)

    @Test
    fun theMostPressingComesFirst() {
        fun said(settings: AppSettings = someone, crash: String? = null, threads: List<FeedbackThread> = emptyList(), draft: FeedbackDraft? = null, update: UpdateState = UpdateState.Unknown) =
            homeNews(settings, HomeFacts(start + day, 50), code = 6, version = "0.2.0", news = "New things", crash = crash, threads = threads, draft = draft, update = update)
        val draft = FeedbackDraft("Half a thought")
        assertEquals(HomeNews.Crashed, said(crash = "report", threads = listOf(answered), draft = draft, update = UpdateState.Ready(offer)))
        assertEquals(HomeNews.Answered(answered), said(threads = listOf(answered), draft = draft, update = UpdateState.Ready(offer)))
        assertEquals(HomeNews.Draft(draft), said(draft = draft, update = UpdateState.Ready(offer)))
        assertEquals(HomeNews.UpdateReady(offer), said(update = UpdateState.Ready(offer)))
        assertEquals(HomeNews.Updated("0.2.0", "New things"), said())
        // Reports that go by themselves need no question.
        assertEquals(HomeNews.Answered(answered), said(someone.copy(sharing = Sharing(crashes = true)), crash = "report", threads = listOf(answered)))
    }

    @Test
    fun aDraftWithNothingInItIsNoNews() = assertNull(homeNews(told, HomeFacts(start + day, 50), draft = FeedbackDraft("  ")))

    @Test
    fun whatIsNewIsntSaidToSomeoneNew() =
        assertNull(homeNews(told.copy(newsSeen = 0), HomeFacts(start, 0), code = 6, version = "0.2.0", news = "New things"))

    @Test
    fun hintsComeOneADayEachOnce() {
        var settings = someone
        val seen = mutableListOf<Hint>()
        for (hour in 0 until 24 * 20) {
            val now = start + hour * 60 * 60 * 1000L
            val tip = homeNews(settings, HomeFacts(now, 50, canShake = true)) as? HomeNews.Tip ?: continue
            settings.lastHint?.let { assertEquals(true, now - it >= day) }
            settings = settings.copy(hints = settings.hints + tip.hint.name, lastHint = now)
            seen += tip.hint
        }
        assertEquals(Hint.entries.toSet(), seen.toSet())
        assertEquals(seen.size, seen.toSet().size)
    }

    @Test
    fun anEmptyLibraryIsTaughtNothing() = assertNull(homeNews(someone, HomeFacts(start + 10 * day, 0)))

    @Test
    fun supportIsAskedOnceAfterAMonth() {
        assertNull(homeNews(told, HomeFacts(start + 29 * day, 50)))
        assertIs<HomeNews.Support>(homeNews(told, HomeFacts(start + 30 * day, 50)))
        assertNull(homeNews(told, HomeFacts(start + 30 * day, 9)))
        assertNull(homeNews(told.copy(supportAsked = true), HomeFacts(start + 300 * day, 50)))
    }
}
