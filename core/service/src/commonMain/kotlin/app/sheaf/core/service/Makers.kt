// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.model.AppBuild
import app.sheaf.core.model.BuildSource

/** A piece of someone else's work in the app, and what allows it. [text] is the licence, whole. */
data class UsedWork(val name: String, val version: String, val licence: String, val url: String, val text: String = "")

/**
 * What this copy of Sheaf has to do with the people who make it: which build it is, and the ways between them that it
 * has. What is null isn't there, and the app says nothing about it.
 */
class Makers(
    val build: AppBuild = AppBuild(BuildSource.Desktop, ""),
    val updates: Updates? = null,
    val feedback: Feedback? = null,
    val reports: SharedReports? = null,
    /** What is new in the version that is running, in a language; null when there is nothing to say. */
    val news: (language: String) -> String? = { null },
    /** The fonts and libraries it is made with. */
    val works: (suspend () -> List<UsedWork>)? = null,
    /** The phone can be shaken to write to them. */
    val canShake: Boolean = false,
    /** Breaks the app on purpose, to see that a report of it arrives. */
    val breakIt: (() -> Unit)? = null,
)

/** A part of a picture to be painted over, in shares of its width and height. */
data class CoveredPart(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** What only the platform can do for the picture that goes along with a message. */
class FeedbackPictures(
    /** Asks for a picture; a JPEG small enough to send, or null when the person backs out. */
    val choose: (suspend () -> ByteArray?)? = null,
    /** The picture at [CoveredPart]s' path with them painted over, so that what was under them is gone. */
    val cover: (suspend (path: String, parts: List<CoveredPart>) -> ByteArray?)? = null,
)
