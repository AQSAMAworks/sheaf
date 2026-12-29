// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import kotlinx.coroutines.flow.StateFlow

/** A newer version. */
data class UpdateOffer(val version: String, val code: Long, val bytes: Long, private val notes: Map<String, String> = emptyMap()) {
    /** What is new in it, in [language] if it was written, else in English. */
    fun news(language: String): String = notes[language] ?: notes["en"].orEmpty()
}

sealed interface UpdateState {
    data object Unknown : UpdateState

    data object Checking : UpdateState

    /** Asked, and there is none. */
    data object Newest : UpdateState

    /** There is one, and it waits for Wi-Fi or for someone to say so. */
    data class Offered(val offer: UpdateOffer) : UpdateState

    data class Coming(val offer: UpdateOffer, val share: Float) : UpdateState

    /** It is on the phone, checked, and can be installed. */
    data class Ready(val offer: UpdateOffer) : UpdateState

    data class Installing(val offer: UpdateOffer) : UpdateState

    data class Failed(val why: UpdateProblem, val offer: UpdateOffer? = null) : UpdateState
}

enum class UpdateProblem {
    /** Nothing could be asked: no connection, or no answer. */
    Offline,

    /** What came is not what was announced. */
    Damaged,

    /** Android didn't install it. */
    Refused,
}

/** The updates of a copy that can install them itself. */
interface Updates {
    val state: StateFlow<UpdateState>

    /** Looks for one now, and fetches it. */
    suspend fun look()

    /** Fetches the one that was offered, over any connection. */
    suspend fun fetch()

    /** Installs the one that is ready. The app closes while Android does it. */
    suspend fun install()
}
