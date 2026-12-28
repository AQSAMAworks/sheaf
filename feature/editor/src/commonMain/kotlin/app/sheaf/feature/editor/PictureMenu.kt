// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.material.icons.rounded.Restore
import app.sheaf.core.model.Caret
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.step
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.PictureLayout
import app.sheaf.core.model.PictureSide

/** The pictures that stand together with [id], itself among them, in the note's order. */
internal fun pictureRun(blocks: List<Block>, id: BlockId): List<Block> =
    PageShape(400f, emptyMap()).rows(blocks).let { rows ->
        val at = rows.indexOfFirst { row -> row.blocks.any { it.id == id } }
        if (at < 0) return emptyList()
        // A group may be several rows, from the one that opens it to the one that closes it.
        val from = (at downTo 0).first { rows[it].opens }
        val to = (at..rows.lastIndex).first { rows[it].closes }
        rows.subList(from, to + 1).flatMap { it.blocks }
    }

private val PictureLayout.icon: ImageVector
    get() = when (this) {
        PictureLayout.Grid -> Icons.Rounded.GridView
        PictureLayout.Row -> Icons.Rounded.ViewWeek
        PictureLayout.Column -> Icons.Rounded.ViewAgenda
        PictureLayout.Stack -> Icons.Rounded.Style
    }

/** What can be done with a picture, [part] hundredths of the page wide now. Pictures that stand together begin it with how they do. */
@Composable
internal fun PictureMenu(block: Block, kind: BlockKind.Image, tools: PictureTools, part: Int, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    val controller = tools.controller
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val run = remember(block.id) { pictureRun(controller.content.value.blocks, block.id) }
    EditorBackHandler(enabled = true, onBack = onDismiss)
    SheafMenu(expanded = true, onDismissRequest = onDismiss, offset = DpOffset((-8).dp, 4.dp), properties = PopupProperties(focusable = false)) {
        val item = @Composable { label: String, icon: ImageVector, danger: Boolean, run: () -> Unit ->
            val ink = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            SheafMenuItem(
                text = { Text(label, color = ink) },
                leadingIcon = { Icon(icon, contentDescription = null, tint = ink) },
                onClick = {
                    onDismiss()
                    run()
                },
            )
        }
        if (run.size > 1) {
            LayoutChoice((run.first().kind as BlockKind.Image).layout) { layout ->
                onDismiss()
                controller.layOutPictures(run.map { it.id }, layout)
            }
            HorizontalDivider()
        }
        tools.edit?.let { edit -> item(strings.editPicture, Icons.Rounded.Crop, false) { edit(block) } }
        if (kind.original.isNotEmpty() && tools.edit != null) item(strings.originalPictureBack, Icons.Rounded.Restore, false) { controller.restorePicture(block.id) }
        item(if (block.text.isBlank()) strings.addCaption else strings.editCaption, Icons.Rounded.Subtitles, false) { tools.caption(block) }
        item(strings.writeBeside, Icons.Rounded.EditNote, false) {
            controller.writeBeside(block.id, if (kind.side.leaves(rtl)) PictureSide.Right else PictureSide.Left)
        }
        item(strings.pictureSize, Icons.Rounded.PhotoSizeSelectLarge, false) { tools.sizing.begin(block.id, kind, part) }
        if ((block.kind as? BlockKind.Image)?.isPlaced == true) item(strings.pictureSizeAuto, Icons.Rounded.AutoFixHigh, false) { controller.placePicture(block.id, 0, PictureSide.Center) }
        val covers = controller.content.value.details.covers
        if (kind.attachment !in covers && covers.size < NoteDetails.MAX_COVERS) {
            item(if (covers.isEmpty()) strings.makeCover else strings.addToCover, Icons.Outlined.Wallpaper, false) { controller.changeDetails { it.copy(covers = it.covers + kind.attachment) } }
        }
        HorizontalDivider()
        LocalBlockExport.current?.let {
            SaveEntries(block, it, onDismiss)
            HorizontalDivider()
        }
        // The beginning of a selection that can grow over the lines around it, to move or copy them together.
        item(strings.selectBlock, Icons.Rounded.SelectAll, false) { controller.range.select(Caret(block.id, 0), Caret(block.id, 1)) }
        item(strings.duplicatePicture, Icons.Outlined.ContentCopy, false) { controller.duplicate(block.id) }
        item(strings.deletePicture, Icons.Outlined.Delete, true) { controller.delete(block.id) }
    }
}

/** The four ways pictures stand together, the one they have now filled. */
@Composable
private fun LayoutChoice(now: PictureLayout, choose: (PictureLayout) -> Unit) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text("${strings.picturesTogether} · ${strings.pictureLayout(now)}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (layout in PictureLayout.entries) {
                val on = layout == now
                Box(
                    Modifier
                        .squish()
                        .width(48.dp)
                        .height(44.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (on) colors.secondaryContainer else Color.Transparent)
                        .selectable(on, role = Role.RadioButton) {
                            haptics.step()
                            choose(layout)
                        }
                        .semantics { contentDescription = strings.pictureLayout(layout) },
                    contentAlignment = Alignment.Center,
                ) { Icon(layout.icon, contentDescription = null, tint = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant, modifier = Modifier.size(22.dp)) }
            }
        }
    }
}
