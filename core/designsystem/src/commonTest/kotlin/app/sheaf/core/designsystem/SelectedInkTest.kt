// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

class SelectedInkTest {
    @Test
    fun darkFillInALightThemeTakesItsOwnInk() {
        val scheme = lightColorScheme(
            secondaryContainer = Color(0xFF6D7489),
            onSecondaryContainer = Color.White,
            onSurface = Color(0xFF1A1B20),
            onSurfaceVariant = Color(0xFF44464F),
            primary = Color(0xFF294174),
        ).inkedForSelection()
        assertEquals(listOf(Color.White, Color.White, Color.White), listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary))
    }

    @Test
    fun readableInksStay() {
        val scheme = lightColorScheme(secondaryContainer = Color(0xFFCEE9DA), onSurfaceVariant = Color(0xFF404943), primary = Color(0xFF1B6B52))
        assertEquals(scheme.onSurfaceVariant, scheme.inkedForSelection().onSurfaceVariant)
        assertEquals(scheme.primary, scheme.inkedForSelection().primary)
    }
}
