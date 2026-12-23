// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Sheaf's motion has one pace, set in the design system's `motion` package; a spec taken from Compose itself would not keep it. */
class PaceTest {
    private val sources = listOf("../../app", "../../core", "../../feature").flatMap { folder ->
        File(folder).walkTopDown().onEnter { it.name != "build" }.filter { it.extension == "kt" && "Main" in it.path && "/kotlin/" in it.path }.toList()
    }

    /** What the `motion` package has in Compose's place. */
    private val paced = File("../../core/designsystem/src/commonMain/kotlin/app/sheaf/core/designsystem/motion/Motion.kt")
        .readLines().mapNotNull { Regex("^(?:@Composable )?fun (?:<[^>]*> )?(\\w+)\\(").find(it)?.groupValues?.get(1) }
        .toSet()

    @Test
    fun everyAnimationTakesItsPaceFromTheMotionPackage() {
        assertTrue(sources.size > 100 && "tween" in paced && "spring" in paced && "fadeIn" in paced, "$paced")
        val strays = sources.filter { it.parentFile.name != "motion" && it.name !in unpaced }.flatMap { file ->
            file.readLines()
                .mapNotNull { Regex("^import androidx\\.compose\\.animation\\.(?:core\\.)?(\\w+)$").find(it)?.groupValues?.get(1) }
                .filter { it in paced }
                .map { "${file.name}: $it" }
        }
        assertEquals(emptyList(), strays)
    }

    private companion object {
        /** The mark on the setting a search led to is there to be seen, not waited for. */
        val unpaced = setOf("SettingsRows.kt")
    }
}
