// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.model.Feature
import app.sheaf.core.model.Usage

/**
 * One visit to the app, counted up in memory and told in a single event when it ends: how long it was, what was done and
 * how often, and how smoothly it ran on each screen.
 */
class UsageTally(private val trail: Trail, private val now: () -> Long = System::currentTimeMillis) : Usage {
    private class Frames(var all: Int = 0, var late: Int = 0, var worst: Long = 0)

    private var from = 0L
    private val done = java.util.EnumMap<Feature, Int>(Feature::class.java)
    private val frames = HashMap<String, Frames>()
    private val opened = ArrayList<Long>()
    private var screen = "list"

    @Synchronized
    override fun did(feature: Feature) {
        done.merge(feature, 1, Int::plus)
        // Typing is told by the letter; one step of the trail is enough for it.
        trail.step(feature.name)
    }

    /** The person is on [name] now: `list`, `note`, `settings`, `map`. */
    @Synchronized
    fun on(name: String) {
        screen = name
        trail.step("on:$name")
    }

    /** One frame took [took] of the [budget] it had, both in nanoseconds. */
    @Synchronized
    fun frame(took: Long, budget: Long) {
        val f = frames.getOrPut(screen, ::Frames)
        f.all++
        if (took > budget) f.late++
        if (took > f.worst) f.worst = took
    }

    /** A note was opened, and could be read after [ms]. */
    @Synchronized
    fun openedNote(ms: Long) {
        if (opened.size < 200) opened += ms
    }

    @Synchronized
    fun begin() {
        if (from == 0L) from = now()
    }

    /** Ends the visit and says what it came to; null when there was none. */
    @Synchronized
    fun end(): Map<String, Any?>? {
        if (from == 0L) return null
        val seconds = (now() - from) / 1000
        val said = buildMap {
            put("seconds", seconds)
            done.forEach { (feature, times) -> put("did_" + feature.name.snake(), times) }
            frames.forEach { (screen, f) ->
                if (f.all >= ENOUGH_FRAMES) {
                    put("frames_$screen", f.all)
                    put("late_permille_$screen", f.late * 1000 / f.all)
                    put("worst_ms_$screen", f.worst / 1_000_000)
                }
            }
            if (opened.isNotEmpty()) put("open_note_ms", opened.sorted()[opened.size / 2])
        }
        from = 0
        done.clear()
        frames.clear()
        opened.clear()
        return said
    }

    private companion object {
        const val ENOUGH_FRAMES = 60
    }
}

/** `NewNote` as `new_note`. */
internal fun String.snake(): String = replace(Regex("(?<=[a-z0-9])[A-Z]"), "_$0").lowercase()
