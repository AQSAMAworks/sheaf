// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.materialkolor.hct.Hct
import com.materialkolor.ktx.harmonize

/**
 * The colours a folder can wear: ten hues around the wheel, stored by [key]. They are drawn from the scheme, not
 * fixed: each hue leans a little towards the scheme's primary (harmonised, as Material does for brand colours)
 * and takes the scheme's tones, so a folder colour sits in a dark or a wallpaper scheme as well as in Sheaf's own.
 */
enum class FolderColor(val key: String, internal val hue: Double) {
    Rose("rose", 12.0),
    Tangerine("tangerine", 48.0),
    Amber("amber", 82.0),
    Lime("lime", 118.0),
    Green("green", 148.0),
    Teal("teal", 186.0),
    Sky("sky", 232.0),
    Indigo("indigo", 268.0),
    Violet("violet", 302.0),
    Berry("berry", 336.0),
    ;

    companion object {
        /** The colour stored as [key], or null for none (or one this version doesn't know). */
        fun of(key: String?): FolderColor? = key?.let { k -> entries.firstOrNull { it.key == k } }
    }
}

/**
 * One folder colour in one scheme: [accent] for its icon and dot (3:1 or more on every card and surface), and a
 * [container] with its [onContainer] ink for a filled chip or a selected row.
 */
@Immutable
data class FolderTones(val accent: Color, val container: Color, val onContainer: Color)

/** [color]'s tones in this scheme. */
fun ColorScheme.folderTones(color: FolderColor): FolderTones {
    val dark = surface.luminance() < 0.5f
    val base = Color(Hct.from(color.hue, 48.0, 50.0).toInt())
    // Harmonised: the hue turns up to 15 degrees towards the primary, so the folders feel of a piece with the app.
    val hue = Hct.fromInt(base.harmonize(primary).toArgb()).hue
    fun tone(t: Double, chroma: Double = 48.0) = Color(Hct.from(hue, chroma, t).toInt())
    return if (dark) {
        FolderTones(accent = tone(80.0), container = tone(30.0, 36.0), onContainer = tone(92.0, 16.0))
    } else {
        FolderTones(accent = tone(40.0), container = tone(90.0, 32.0), onContainer = tone(10.0, 24.0))
    }
}

private fun Color.toArgb(): Int {
    fun c(v: Float) = (v * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (c(alpha) shl 24) or (c(red) shl 16) or (c(green) shl 8) or c(blue)
}
