// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import app.sheaf.core.model.ArabicFont
import app.sheaf.core.model.LatinFont
import app.sheaf.core.model.NoteFont

/**
 * Whether one text can take its Arabic letters from one font and its Latin ones from another. Where it can't, a chosen
 * [ArabicFont] writes both, with the Latin letters each of them has.
 */
expect val mixesFonts: Boolean

/**
 * [arabic] and [latin] as one family, or null with neither, which leaves the text to the system's font. With one of
 * them, what it has no letters for comes from the system.
 */
fun bundledFamily(arabic: ArabicFont?, latin: LatinFont?): FontFamily? = if (arabic == null && latin == null) null else platformFamily(arabic, latin)

internal expect fun platformFamily(arabic: ArabicFont?, latin: LatinFont?): FontFamily

/** Where the font files lie, among the app's resources. */
internal const val FONT_FOLDER = "composeResources/app.sheaf.core.designsystem.resources/files/fonts"

/** The family chosen for notes in the settings, or null for the system's. */
internal val LocalNoteFamily = staticCompositionLocalOf<FontFamily?> { null }

/** What a note in this typeface is written in: for [NoteFont.Default] the fonts chosen in the settings. Null leaves the theme's own. */
val NoteFont.family: FontFamily?
    @Composable @ReadOnlyComposable
    get() = when (this) {
        NoteFont.Default -> LocalNoteFamily.current
        NoteFont.Serif -> FontFamily.Serif
        NoteFont.Mono -> FontFamily.Monospace
        NoteFont.Hand -> FontFamily.Cursive
    }
