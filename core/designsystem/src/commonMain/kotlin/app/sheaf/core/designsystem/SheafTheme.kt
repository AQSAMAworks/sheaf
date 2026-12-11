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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.LayoutDirection

val LocalSheafColors = staticCompositionLocalOf { LightSheafColors }
val LocalSheafTypography = staticCompositionLocalOf { sheafTypography() }
val LocalSheafShapes = staticCompositionLocalOf { SheafShapes() }
val LocalSheafStrings = staticCompositionLocalOf<SheafStrings> { EnglishStrings }

/**
 * Root theme. Sheaf components read [SheafTheme.colors] and friends; the Material 3 scheme is mapped
 * from the same roles so any stock Material component (menus, dialogs, text selection) matches.
 *
 * [strings] defaults to the device language, and the layout direction follows the catalog, so Arabic lays
 * out right to left on every platform (desktop Compose doesn't take the direction from the locale).
 */
@Composable
fun SheafTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontFamily: FontFamily = FontFamily.Default,
    strings: SheafStrings = sheafStrings(Locale.current.toLanguageTag()),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkSheafColors else LightSheafColors
    val typography = sheafTypography(fontFamily)
    CompositionLocalProvider(
        LocalSheafColors provides colors,
        LocalSheafTypography provides typography,
        LocalSheafShapes provides SheafShapes(),
        LocalSheafStrings provides strings,
        LocalLayoutDirection provides if (strings.rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr,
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

    val strings: SheafStrings
        @Composable @ReadOnlyComposable
        get() = LocalSheafStrings.current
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
