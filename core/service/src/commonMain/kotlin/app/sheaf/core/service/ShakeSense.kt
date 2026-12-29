// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

/**
 * Tells a shake that is meant from a phone that is carried, dropped on a table or run with: a few hard jerks close
 * together. [felt] takes the force on the phone in units of its own weight, and says when that was one.
 */
class ShakeSense {
    private var first = 0L
    private var last = 0L
    private var jerks = 0
    private var rest = 0L

    fun felt(force: Float, at: Long): Boolean {
        if (force < HARD || at < rest) return false
        // One swing is felt many times over.
        if (at - last < SWING_MS) return false
        if (at - first > WITHIN_MS) {
            first = at
            jerks = 0
        }
        last = at
        if (++jerks < ENOUGH) return false
        jerks = 0
        first = 0
        rest = at + REST_MS
        return true
    }

    private companion object {
        const val HARD = 2.4f
        const val ENOUGH = 4
        const val SWING_MS = 90L

        // Four steps of a run take a second or more.
        const val WITHIN_MS = 800L
        const val REST_MS = 2_500L
    }
}
