// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.LayoutDirection
import app.sheaf.core.model.GlassLook
import app.sheaf.core.designsystem.motion.LocalLowPower
import app.sheaf.core.designsystem.motion.PACE
import app.sheaf.core.designsystem.motion.PacedMotionScheme
import app.sheaf.core.designsystem.motion.currentPace
import app.sheaf.core.designsystem.motion.lowPowerMotion
import androidx.compose.ui.text.font.FontFamily

val LocalSheafExtras = staticCompositionLocalOf { sheafColorScheme(dark = false).sheafExtras() }
val LocalSheafColors = staticCompositionLocalOf { sheafColorScheme(dark = false).toSheafColors(dark = false) }
val LocalSheafTypography = staticCompositionLocalOf { sheafMaterialTypography(arabic = false).toSheafTypography() }
val LocalSheafShapes = staticCompositionLocalOf { SheafShapes() }
val LocalSheafStrings = staticCompositionLocalOf<SheafStrings> { EnglishStrings }

/**
 * Root theme: Material 3 (Expressive) with Sheaf's colour, type, shapes and motion, plus [SheafExtras] and the
 * strings of the chosen language.
 *
 * Colour comes from the wallpaper when [dynamicColor] is on and the platform offers it (Android 12 and later);
 * otherwise it grows from [seed]. [pureBlack] puts the dark theme on a true black ground.
 *
 * With [haptics] off, nothing inside vibrates. With [hours24], times of day read 14:05 rather than 2:05 PM.
 *
 * With [glass], what floats over a page is that glass wherever the device can draw it and the screen says what lies
 * under it ([LocalGlassScene]); otherwise it is a plain surface.
 *
 * The layout direction follows [strings], so Arabic lays out right to left on every platform (desktop Compose
 * doesn't take the direction from the locale), and Arabic gets its own type tuning.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SheafTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    seed: Color = SheafSeed,
    pureBlack: Boolean = false,
    strings: SheafStrings = sheafStrings(Locale.current.toLanguageTag()),
    haptics: Boolean = true,
    hours24: Boolean = false,
    glass: GlassLook? = null,
    /** What notes are written in, unless one chooses another; null for the system's font. */
    noteFont: FontFamily? = null,
    /** What the app itself is written in. */
    appFont: FontFamily? = null,
    /** Speed multiplier for motion specs; 0 means instant transitions. */
    motionPace: Float = PACE,
    /** Reduce extra visual effects (stretch, press tilt, gravity glint) to minimize battery usage. */
    lowPower: Boolean = false,
    content: @Composable () -> Unit,
) {
    currentPace = motionPace
    lowPowerMotion = lowPower
    val wallpaper = if (dynamicColor) platformDynamicColorScheme(darkTheme) else null
    val scheme = remember(wallpaper, seed, darkTheme, pureBlack) {
        val base = wallpaper ?: sheafColorScheme(seed, darkTheme)
        if (darkTheme && pureBlack) base.pureBlack() else base
    }
    val typography = remember(strings.rightToLeft, appFont) { sheafMaterialTypography(arabic = strings.rightToLeft, family = appFont) }
    val extras = remember(scheme) { scheme.sheafExtras() }
    val legacyColors = remember(scheme, darkTheme) { scheme.toSheafColors(darkTheme) }
    val legacyType = remember(typography) { typography.toSheafTypography() }
    val device = crispHaptics(LocalHapticFeedback.current)
    val look = glass?.takeIf { glassAvailable }
    val motion = remember(motionPace) { PacedMotionScheme(MotionScheme.expressive()) }
    CompositionLocalProvider(
        LocalGlassLook provides look,
        LocalGlassLight provides rememberGlassLight(active = look != null && !lowPower),
        LocalLowPower provides lowPower,
        LocalHapticFeedback provides remember(device, haptics) { GatedHaptics(device, haptics) },
        LocalNoteFamily provides noteFont,
        LocalSheafExtras provides extras,
        LocalSheafColors provides legacyColors,
        LocalSheafTypography provides legacyType,
        LocalSheafShapes provides SheafShapes(),
        LocalSheafStrings provides remember(strings, hours24) { if (hours24) ClockStrings(strings) else strings },
        LocalSchemeMode provides SchemeMode(dark = darkTheme, pureBlack = pureBlack),
        LocalLayoutDirection provides if (strings.rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = motion,
            shapes = SheafMaterialShapes,
            typography = typography,
            content = content,
        )
    }
}

/** Material's expressive motion, at Sheaf's pace. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val SheafMotion = PacedMotionScheme(MotionScheme.expressive())

object SheafTheme {
    /** Roles Material 3 has no name for: search marks, paper lines, ticked to-dos. */
    val extras: SheafExtras
        @Composable @ReadOnlyComposable
        get() = LocalSheafExtras.current

    val strings: SheafStrings
        @Composable @ReadOnlyComposable
        get() = LocalSheafStrings.current

    /** The older colour names, mapped onto `MaterialTheme.colorScheme`. Prefer the scheme in new code. */
    val colors: SheafColors
        @Composable @ReadOnlyComposable
        get() = LocalSheafColors.current

    /** The older text style names, mapped onto `MaterialTheme.typography`. Prefer the type scale in new code. */
    val typography: SheafTypography
        @Composable @ReadOnlyComposable
        get() = LocalSheafTypography.current

    /** The older shape names, on the Material corner scale. Prefer `MaterialTheme.shapes` in new code. */
    val shapes: SheafShapes
        @Composable @ReadOnlyComposable
        get() = LocalSheafShapes.current
}

