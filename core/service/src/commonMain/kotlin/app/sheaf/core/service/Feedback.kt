// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import kotlinx.coroutines.flow.StateFlow

enum class FeedbackKind { Problem, Request, Opinion, Thanks }

/** How far a message has come. */
enum class FeedbackStatus {
    /** It is written and hasn't left the phone yet. */
    Waiting,
    Sent,

    /** Read by a person. */
    Seen,
    Planned,
    Done,

    /** It won't be done; the answer says why. */
    Declined,
}

data class FeedbackReply(val id: String, val text: String, val at: Long, val mine: Boolean)

/** One message to the makers, and what was said about it since. */
data class FeedbackThread(
    val id: String,
    val kind: FeedbackKind,
    val text: String,
    val at: Long,
    val status: FeedbackStatus,
    /** The picture that went along: a file on this device. */
    val picture: String? = null,
    val replies: List<FeedbackReply> = emptyList(),
    /** There is an answer nobody has looked at. */
    val unread: Boolean = false,
    /** As in [FeedbackDraft.about]. */
    val about: String? = null,
)

/** What is being written. There is one at a time, kept until it is sent or thrown away. */
data class FeedbackDraft(
    val text: String = "",
    val kind: FeedbackKind = FeedbackKind.Problem,
    val picture: String? = null,
    /** The part of the app it is about, such as an experiment, by the app's own name for it. */
    val about: String? = null,
) {
    val empty: Boolean get() = text.isBlank() && picture == null
}

/** Messages to the people who make Sheaf. They are kept apart from the notes: not synced, searched, counted or backed up. */
interface Feedback {
    val threads: StateFlow<List<FeedbackThread>>
    val draft: StateFlow<FeedbackDraft?>

    /** Everything that goes along with a message besides what was written, as it will be sent. */
    val alongside: List<Pair<String, String>>

    /** Goes on with the draft there is, or begins one, with [picture] (a JPEG) unless the draft has one of its own. */
    suspend fun begin(picture: ByteArray? = null, about: String? = null, kind: FeedbackKind? = null)
    suspend fun write(change: (FeedbackDraft) -> FeedbackDraft)

    /** Puts [picture] in the place of the draft's, or takes it out. */
    suspend fun picture(picture: ByteArray?)
    suspend fun throwAway()

    /** Sends the draft. False when it waits for a connection; it then goes by itself. */
    suspend fun send(): Boolean

    /** Says something more in a thread. False when it couldn't be sent, and then nothing is kept. */
    suspend fun answer(id: String, text: String): Boolean

    /** Sends what waits and asks for answers. */
    suspend fun look()
    suspend fun seen(id: String)

    /** Deletes a thread here and at the makers'. False when they couldn't be reached. */
    suspend fun delete(id: String): Boolean
}
