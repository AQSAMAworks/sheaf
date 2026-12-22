// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct

/** How the theme around was made, so a note's own colours can be grown the same way. */
internal data class SchemeMode(val dark: Boolean, val pureBlack: Boolean)

internal val LocalSchemeMode = staticCompositionLocalOf { SchemeMode(dark = false, pureBlack = false) }

/**
 * The colour a note's details name: a [FolderColor] by key, or `#rrggbb`. Null for none, and for a name this version
 * doesn't know.
 */
fun noteSeed(color: String?): Color? {
    if (color == null) return null
    FolderColor.of(color)?.let { return Color(Hct.from(it.hue, 48.0, 50.0).toInt()) }
    if (color.length != 7 || color[0] != '#') return null
    return color.drop(1).takeIf { hex -> hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
}

/** [color] as the name [noteSeed] reads back. */
fun noteColorName(color: Color): String {
    fun part(v: Float) = (v * 255f + 0.5f).toInt().coerceIn(0, 255).toString(16).padStart(2, '0')
    return "#" + part(color.red) + part(color.green) + part(color.blue)
}

/**
 * The colour a note wears: its own, or else its [folder]'s, or null to wear the app's. `none` keeps the app's
 * colours in a folder that has one.
 */
fun noteColor(own: String?, folder: String?): String? = when {
    own == PLAIN_NOTE -> null
    noteSeed(own) != null -> own
    else -> folder?.takeIf { noteSeed(it) != null }
}

/** The name of a note's choice to wear the app's colours whatever its folder's are. */
const val PLAIN_NOTE = "none"

/**
 * Draws [content] in the colours of a note: a whole scheme grown from [color] (see [noteColor]), so buttons, marks
 * and menus over the note belong to it, and a page washed lightly with it. Null draws in the app's own.
 */
@Composable
fun NoteTheme(color: String?, content: @Composable () -> Unit) {
    val seed = noteSeed(color)
    val mode = LocalSchemeMode.current
    val app = MaterialTheme.colorScheme
    val scheme = remember(seed, mode, app) {
        if (seed == null) app else sheafColorScheme(seed, mode.dark).let { if (mode.dark && mode.pureBlack) it.pureBlack() else it }
    }
    val extras = SheafTheme.extras.let { of -> remember(scheme, of) { if (seed == null) of else scheme.noteExtras(mode) } }
    // The same shape with a colour or without, so a note keeps its place and what is open over it as its colour changes.
    CompositionLocalProvider(
        LocalSheafExtras provides extras,
        LocalSheafColors provides remember(scheme) { scheme.toSheafColors(mode.dark) },
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/**
 * A coloured note's own roles: in light its page is tinted, enough to tell it at a glance and little enough that every
 * ink keeps its contrast; its cards step down from there. Dark schemes already carry the hue in their containers.
 */
private fun ColorScheme.noteExtras(mode: SchemeMode): SheafExtras {
    val base = sheafExtras()
    if (mode.dark) {
        if (mode.pureBlack) return base
        return base.copy(paper = primaryContainer.copy(alpha = 0.22f).compositeOver(surfaceContainerLow))
    }
    return base.copy(
        paper = primaryContainer.copy(alpha = 0.38f).compositeOver(surfaceContainerLowest),
        paperCard = primaryContainer.copy(alpha = 0.6f).compositeOver(surfaceContainerLowest),
        paperFloat = primaryContainer.copy(alpha = 0.55f).compositeOver(surfaceContainer),
    )
}

/** A list card in a note's [color], for a list or a gallery that shows notes in their own colours. */
@Composable
fun noteWash(color: String?): Color {
    val card = SheafTheme.extras.listContainer
    val seed = noteSeed(color) ?: return card
    val mode = LocalSchemeMode.current
    return remember(seed, mode, card) {
        sheafColorScheme(seed, mode.dark).primaryContainer.copy(alpha = if (mode.dark) 0.35f else 0.5f).compositeOver(card)
    }
}

/** The colour of a [hue] from 0 to 360, as a note keeps it. */
fun noteColorOfHue(hue: Float): String = noteColorName(Color(Hct.from(hue.toDouble().coerceIn(0.0, 360.0), 48.0, 50.0).toInt()))

/** The hue of a note's [color], from 0 to 360; null when it isn't one. */
fun noteHue(color: String?): Float? = noteSeed(color)?.let { Hct.fromInt(it.toArgb()).hue.toFloat() }

/**
 * The colour a picture lends a note: the hue most of its colourful pixels share, or null for a grey picture. A small
 * copy of the picture is enough.
 */
fun ImageBitmap.noteColor(): String? {
    val pixels = IntArray(width * height).also { readPixels(it) }
    val weights = DoubleArray(HUE_BINS)
    val step = (pixels.size / MAX_SAMPLES).coerceAtLeast(1)
    var looked = 0
    for (i in pixels.indices step step) {
        looked++
        val hct = Hct.fromInt(pixels[i] or (0xFF shl 24))
        // Shadows, glare and greys have a hue only on paper.
        if (hct.chroma < 14.0 || hct.tone !in 15.0..95.0) continue
        weights[(hct.hue / 360.0 * HUE_BINS).toInt().coerceIn(0, HUE_BINS - 1)] += hct.chroma
    }
    if (looked == 0 || weights.sum() / looked < 2.0) return null
    // Neighbouring bins count half, so a hue lying between two isn't beaten by a lesser one that isn't.
    val best = weights.indices.maxBy { weights[it] + (weights[(it + 1) % HUE_BINS] + weights[(it + HUE_BINS - 1) % HUE_BINS]) / 2 }
    return noteColorOfHue((best + 0.5f) / HUE_BINS * 360f)
}

private const val HUE_BINS = 24
private const val MAX_SAMPLES = 4096
