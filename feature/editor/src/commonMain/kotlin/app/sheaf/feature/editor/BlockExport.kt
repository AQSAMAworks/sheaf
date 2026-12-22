// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.SaveFormat

/** Saves one table, drawing or picture of the note on its own, without leaving the note. */
internal class BlockExport(
    /** What a save is offered as first. */
    val preferred: SaveFormat,
    val canShare: Boolean,
    val save: (Block, ExportFormat) -> Unit,
    val share: (Block, ExportFormat) -> Unit,
)

/** Given by the screen when the platform can save files. */
internal val LocalBlockExport = staticCompositionLocalOf<BlockExport?> { null }

/** Whether [kind] is worth a file of its own. */
internal val BlockKind.savesAlone: Boolean get() = this is BlockKind.Table || (this is BlockKind.Drawing && strokes.isNotEmpty()) || this is BlockKind.Image

internal val SaveFormat.export: ExportFormat get() = if (this == SaveFormat.Pdf) ExportFormat.Pdf else ExportFormat.Image

/** The name of a file of [kind] alone: the note's title, and what it is. */
internal fun partTitle(strings: SheafStrings, kind: BlockKind, note: String): String {
    val part = when (kind) {
        is BlockKind.Table -> strings.table
        is BlockKind.Drawing -> strings.drawing
        else -> strings.picture
    }
    return strings.partOf(part, note.ifBlank { strings.untitled })
}

/** The ways to save [block] as menu entries, the format chosen in settings first; [close] shuts the menu they are in. */
@Composable
internal fun SaveEntries(block: Block, export: BlockExport, close: () -> Unit) {
    val strings = SheafTheme.strings
    @Composable
    fun entry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, run: () -> Unit) = DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {
            close()
            run()
        },
    )
    val formats = listOf(ExportFormat.Image, ExportFormat.Pdf).sortedByDescending { it == export.preferred.export }
    for (format in formats) {
        if (format == ExportFormat.Image) {
            entry(strings.saveAsPicture, Icons.Rounded.Image) { export.save(block, format) }
        } else {
            entry(strings.saveAsPdf, Icons.Rounded.PictureAsPdf) { export.save(block, format) }
        }
    }
    if (export.canShare) entry(strings.shareAsPicture, Icons.Rounded.Share) { export.share(block, ExportFormat.Image) }
}

/** The save button of a table or a drawing: its menu saves or shares that block alone. Nothing where files can't be saved. */
@Composable
internal fun SaveBlockButton(block: Block, modifier: Modifier = Modifier) {
    val export = LocalBlockExport.current ?: return
    if (!block.kind.savesAlone) return
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        ToolButton(Icons.Rounded.SaveAlt, SheafTheme.strings.savePart) { open = !open }
        // Without taking focus, so a table's cell keeps its caret and the keyboard stays.
        EditorBackHandler(enabled = open) { open = false }
        SheafMenu(expanded = open, onDismissRequest = { open = false }, properties = PopupProperties(focusable = false)) {
            SaveEntries(block, export) { open = false }
        }
    }
}
