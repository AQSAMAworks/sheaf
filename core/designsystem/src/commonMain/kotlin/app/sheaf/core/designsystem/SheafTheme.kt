// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily

val LocalSheafColors = staticCompositionLocalOf { LightSheafColors }
val LocalSheafTypography = staticCompositionLocalOf { sheafTypography() }
val LocalSheafShapes = staticCompositionLocalOf { SheafShapes() }

/**
 * Root theme. Sheaf components read [SheafTheme.colors] and friends; the Material 3 scheme is mapped
 * from the same roles so any stock Material component (menus, dialogs, text selection) matches.
 */
@Composable
fun SheafTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkSheafColors else LightSheafColors
    val typography = sheafTypography(fontFamily)
    CompositionLocalProvider(
        LocalSheafColors provides colors,
        LocalSheafTypography provides typography,
        LocalSheafShapes provides SheafShapes(),
    ) {
        MaterialTheme(colorScheme = colors.toMaterialColorScheme(), content = content)
    }
}

object SheafTheme {
    val colors: SheafColors
        @Composable @ReadOnlyComposable
        get() = LocalSheafColors.current

    val typography: SheafTypography
        @Composable @ReadOnlyComposable
        get() = LocalSheafTypography.current

    val shapes: SheafShapes
        @Composable @ReadOnlyComposable
        get() = LocalSheafShapes.current
}

internal fun SheafColors.toMaterialColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentSoft,
        onPrimaryContainer = accentText,
        secondary = inkSecondary,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceRaised,
        onSurfaceVariant = inkSecondary,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceRaised,
        surfaceContainerHighest = surfaceRaised,
        outline = control,
        outlineVariant = border,
    )
}
