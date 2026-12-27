// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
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
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind

/** Saves one table, drawing or picture of the note on its own, without leaving the note. */
internal class BlockExport(
    val canShare: Boolean,
    val save: (Block, ExportFormat) -> Unit,
    val share: (Block, ExportFormat) -> Unit,
)

/** Given by the screen when the platform can save files. */
internal val LocalBlockExport = staticCompositionLocalOf<BlockExport?> { null }

/** Whether [kind] is worth a file of its own. */
internal val BlockKind.savesAlone: Boolean get() = this is BlockKind.Table || (this is BlockKind.Drawing && strokes.isNotEmpty()) || this is BlockKind.Image || this is BlockKind.Audio

/** The name of a file of [kind] alone: the note's title, and what it is. */
internal fun partTitle(strings: SheafStrings, kind: BlockKind, note: String): String {
    val part = when (kind) {
        is BlockKind.Table -> strings.table
        is BlockKind.Drawing -> strings.drawing
        is BlockKind.Audio -> strings.recording
        else -> strings.picture
    }
    return strings.partOf(part, note.ifBlank { strings.untitled })
}

/** The ways to save [block] as menu entries; [close] shuts the menu they are in. */
@Composable
internal fun SaveEntries(block: Block, export: BlockExport, close: () -> Unit) {
    val strings = SheafTheme.strings
    @Composable
    fun entry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, run: () -> Unit) = SheafMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {
            close()
            run()
        },
    )
    // A picture is saved as it came, with nothing lost on the way.
    if (block.kind is BlockKind.Image) {
        entry(strings.savePicture, Icons.Rounded.SaveAlt) { export.save(block, ExportFormat.Image) }
        if (export.canShare) entry(strings.sharePicture, Icons.Rounded.Share) { export.share(block, ExportFormat.Image) }
        return
    }
    if (block.kind is BlockKind.Audio) {
        entry(strings.saveRecording, Icons.Rounded.SaveAlt) { export.save(block, ExportFormat.Image) }
        if (export.canShare) entry(strings.shareRecording, Icons.Rounded.Share) { export.share(block, ExportFormat.Image) }
        return
    }
    entry(strings.saveAsPicture, Icons.Rounded.Image) { export.save(block, ExportFormat.Image) }
    entry(strings.saveAsPdf, Icons.Rounded.PictureAsPdf) { export.save(block, ExportFormat.Pdf) }
    if (export.canShare) entry(strings.shareAsPicture, Icons.Rounded.Share) { export.share(block, ExportFormat.Image) }
}

/** The save button of a table or a drawing: its menu saves or shares that block alone. Nothing where files can't be saved. */
@Composable
internal fun SaveBlockButton(block: Block, modifier: Modifier = Modifier) {
    val export = LocalBlockExport.current ?: return
    if (!block.kind.savesAlone) return
    var open by remember { mutableStateOf(false) }
    MenuBox({ open = it }, modifier, SheafTheme.strings.savePart) {
        ToolButton(Icons.Rounded.SaveAlt, SheafTheme.strings.savePart) { open = !open }
        // Without taking focus, so a table's cell keeps its caret and the keyboard stays.
        EditorBackHandler(enabled = open) { open = false }
        SheafMenu(expanded = open, onDismissRequest = { open = false }, properties = PopupProperties(focusable = false)) {
            SaveEntries(block, export) { open = false }
        }
    }
}
