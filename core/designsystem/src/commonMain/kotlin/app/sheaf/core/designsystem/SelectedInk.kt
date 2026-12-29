// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * [content] on the fill of a selected row or card ([ColorScheme.secondaryContainer]) while [selected]. Wallpaper colours
 * can make that fill dark in a light theme (a high-contrast palette does), so an ink that can't be read on it gives
 * way to the one made for it.
 */
@Composable
fun SelectedInk(selected: Boolean, content: @Composable () -> Unit) {
    // Most rows of a list are never selected, and a theme for each of them is much of what a row costs. The first time one is, its
    // content moves into the theme made for that as it is, and stays there.
    val now by rememberUpdatedState(content)
    val kept = remember { movableContentOf { now() } }
    var themed by remember { mutableStateOf(selected) }
    if (selected) themed = true
    if (!themed) return kept()
    val scheme = MaterialTheme.colorScheme
    val extras = SheafTheme.extras
    val tags = if (selected && contrastRatio(extras.tagText, scheme.secondaryContainer) < 4.5) scheme.onSecondaryContainer else extras.tagText
    CompositionLocalProvider(LocalSheafExtras provides remember(extras, tags) { extras.copy(tagText = tags) }) {
        MaterialTheme(colorScheme = remember(scheme, selected) { if (selected) scheme.inkedForSelection() else scheme }, content = kept)
    }
}

internal fun ColorScheme.inkedForSelection(): ColorScheme {
    fun readable(ink: Color) = if (contrastRatio(ink, secondaryContainer) >= 4.5) ink else onSecondaryContainer
    return copy(onSurface = readable(onSurface), onSurfaceVariant = readable(onSurfaceVariant), primary = readable(primary))
}
