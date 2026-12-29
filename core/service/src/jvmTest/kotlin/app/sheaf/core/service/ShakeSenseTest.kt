// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

/** A shake that is meant, and what only looks like one. Forces are in the phone's own weight, one reading every 20 ms. */
class ShakeSenseTest {
    private fun shakes(from: Long = 10_000, lasts: Long, force: (Long) -> Float): Int {
        val sense = ShakeSense()
        return (0 until lasts step 20).count { sense.felt(force(it), from + it) }
    }

    /** Swings of [peak], [each] ms from one jerk to the next. */
    private fun swings(peak: Float, each: Long): (Long) -> Float = { t -> 1f + (peak - 1f) * abs(sin(PI * t / each)).toFloat() }

    @Test
    fun aShakeThatIsMeantIsFeltOnce() = assertEquals(1, shakes(lasts = 1_500, force = swings(3.5f, 180)))

    @Test
    fun aSlowShakeIsFeltToo() = assertEquals(1, shakes(lasts = 1_500, force = swings(3f, 240)))

    @Test
    fun aPhoneThatIsCarriedOrRunWithIsLeftAlone() {
        assertEquals(0, shakes(lasts = 60_000, force = swings(1.6f, 500)))
        // A hard run: strong steps, but far apart.
        assertEquals(0, shakes(lasts = 60_000) { t -> if (t % 340 < 60) 2.8f else 1f })
    }

    @Test
    fun aKnockOnTheTableIsNoShake() = assertEquals(0, shakes(lasts = 3_000) { t -> if (t in 500..560) 8f else 1f })

    @Test
    fun whoeverGoesOnShakingIsntAskedAgainAtOnce() = assertEquals(2, shakes(lasts = 4_000, force = swings(3.5f, 180)))
}
