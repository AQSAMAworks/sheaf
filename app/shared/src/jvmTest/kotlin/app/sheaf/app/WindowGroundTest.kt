// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.AppSettings
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** What Android draws before the app does lies on the app's own ground, or the first frame would be a flash. */
@OptIn(ExperimentalTestApi::class)
class WindowGroundTest {
    private val colors = File("../android/src/main/res/values/colors.xml").readText()

    private fun named(name: String) = checkNotNull(Regex("name=\"$name\">#([0-9A-F]{8})<").find(colors)).groupValues[1]

    @Test
    fun theWindowHasTheGroundOfTheApp() = runDesktopComposeUiTest {
        val grounds = mutableMapOf<Boolean, Color>()
        setContent {
            for (dark in listOf(false, true)) SheafTheme(darkTheme = dark, dynamicColor = false, seed = Color(AppSettings().accent.argb)) { grounds[dark] = SheafTheme.extras.ground }
        }
        waitForIdle()
        fun hex(dark: Boolean) = "%08X".format(grounds.getValue(dark).toArgb())
        assertEquals("light ${hex(false)} dark ${hex(true)}", "light ${named("ground_own_light")} dark ${named("ground_own_dark")}")
    }
}
