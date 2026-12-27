// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

import androidx.compose.runtime.staticCompositionLocalOf

/** One frame as the platform saw it. Every time is in nanoseconds. */
class Frame(
    /** The tick of the display it was drawn for. */
    val at: Long,
    /** From that tick until it was ready to be shown. */
    val took: Long,
    /** How long it had. */
    val budget: Long,
    /** The app's own work for it: input, movement, layout and drawing orders. Zero, like the two below, where the platform doesn't say. */
    val app: Long = 0,
    /** Turning those orders into work for the graphics chip. */
    val draw: Long = 0,
    /** The graphics chip's own work. */
    val gpu: Long = 0,
) {
    val late: Boolean get() = took > budget
}

/** What the platform can tell about the frames it shows. */
interface FrameSource {
    /** How many frames a second the display shows now, and how many it could. */
    val rate: Float
    val fastest: Float

    /** Whether the app can ask the display for [fastest] and be heard. */
    val canAskForFastest: Boolean get() = false

    /** The device in the words of whoever reads a report: names and figures, nothing that says whose it is. */
    val device: List<Pair<String, String>> get() = emptyList()

    /** Hands every frame to [onFrame], on whichever thread the platform counts them, until what is returned is run. */
    fun listen(onFrame: (Frame) -> Unit): () -> Unit
}

/** Null where the platform can't say, and then the app offers no way to measure. */
val LocalFrameSource = staticCompositionLocalOf<FrameSource?> { null }

/** The app's one [FrameWatch], where there is a [FrameSource] to watch. */
val LocalFrameWatch = staticCompositionLocalOf<FrameWatch?> { null }

/** Where in the app a frame was drawn, in the order a report lists them. */
enum class FramePlace { Library, Search, Calendar, Note, Sidebar, Settings }

/** What a late frame spent the most of its time on. */
enum class FramePart { App, Draw, Gpu }
