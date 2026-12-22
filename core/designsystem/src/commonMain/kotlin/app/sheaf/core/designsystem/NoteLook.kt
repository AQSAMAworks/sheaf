// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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
 * The schemes grown lately. A list draws many notes in few colours, and growing a scheme for each row as it scrolls in
 * is work enough to be felt. Used from composition only.
 */
private val grown = LinkedHashMap<Pair<Color, Boolean>, ColorScheme>()

private fun grownScheme(seed: Color, dark: Boolean): ColorScheme {
    if (grown.size > 24) grown.remove(grown.keys.first())
    return grown.getOrPut(seed to dark) { sheafColorScheme(seed, dark) }
}

/**
 * Draws [content] in the colours of a note: a whole scheme grown from [color] (see [noteColor]), so buttons, marks
 * and menus over the note belong to it, and a page washed lightly with it. Null draws in the app's own; [content]
 * keeps its state when the colour comes, goes or changes.
 */
@Composable
fun NoteTheme(color: String?, content: @Composable () -> Unit) {
    val seed = noteSeed(color)
    val mode = LocalSchemeMode.current
    val own = remember(seed, mode) {
        seed?.let { grownScheme(it, mode.dark) }?.let { if (mode.dark && mode.pureBlack) it.pureBlack() else it }
    }
    val extras = remember(own, mode) { own?.noteExtras(mode) }
    val older = remember(own, mode) { own?.toSheafColors(mode.dark) }
    CompositionLocalProvider(
        LocalSheafExtras provides (extras ?: LocalSheafExtras.current),
        LocalSheafColors provides (older ?: LocalSheafColors.current),
    ) {
        MaterialTheme(colorScheme = own ?: MaterialTheme.colorScheme, content = content)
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
    val dark = LocalSchemeMode.current.dark
    return remember(seed, dark, card) { washOf(grownScheme(seed, dark), card, dark) }
}

internal fun washOf(scheme: ColorScheme, card: Color, dark: Boolean): Color =
    scheme.primaryContainer.copy(alpha = if (dark) 0.35f else 0.5f).compositeOver(card)

/** A note's [color] in the calendar: a strong fill, the same in every scheme but for light and dark. Null for none. */
@Composable
fun noteFill(color: String?): Color? {
    val seed = noteSeed(color) ?: return null
    return grownScheme(seed, LocalSchemeMode.current.dark).primaryContainer
}
