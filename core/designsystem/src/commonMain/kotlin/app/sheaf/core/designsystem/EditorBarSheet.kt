// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.designsystem.motion.squish
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatListNumberedRtl
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.designsystem.motion.sizeSpec
import app.sheaf.core.model.EditorBarLayout
import app.sheaf.core.model.EditorTool

/** What a tool of the writing bar is called. */
fun EditorTool.title(s: SheafStrings): String = when (this) {
    EditorTool.Format -> s.format
    EditorTool.Checklist -> s.checklist
    EditorTool.Bullets -> s.bulletedList
    EditorTool.Numbers -> s.numberedList
    EditorTool.Attach -> s.attach
    EditorTool.MoveLine -> s.moveLineTool
    EditorTool.Undo -> s.undo
    EditorTool.Redo -> s.redo
    EditorTool.Heading -> s.styleHeading
    EditorTool.Bold -> s.bold
    EditorTool.Italic -> s.italic
    EditorTool.Underline -> s.underline
    EditorTool.Strikethrough -> s.strikethrough
    EditorTool.Highlight -> s.highlight
    EditorTool.Quote -> s.quote
    EditorTool.Callout -> s.callout
    EditorTool.Code -> s.styleMonospaced
    EditorTool.NoteLink -> s.linkToNote
    EditorTool.Outdent -> s.outdent
    EditorTool.Indent -> s.indent
    EditorTool.Drawing -> s.drawing
    EditorTool.Table -> s.table
    EditorTool.Divider -> s.divider
}

@Composable
fun EditorTool.icon(): ImageVector = when (this) {
    EditorTool.Format -> Icons.Rounded.TextFields
    EditorTool.Checklist -> Icons.Rounded.Checklist
    EditorTool.Bullets -> Icons.AutoMirrored.Rounded.FormatListBulleted
    // Its numbers on the side a list starts from.
    EditorTool.Numbers -> if (LocalLayoutDirection.current == LayoutDirection.Rtl) Icons.Rounded.FormatListNumberedRtl else Icons.Rounded.FormatListNumbered
    EditorTool.Attach -> Icons.Rounded.AttachFile
    EditorTool.MoveLine -> Icons.Rounded.SwapVert
    EditorTool.Undo -> Icons.AutoMirrored.Rounded.Undo
    EditorTool.Redo -> Icons.AutoMirrored.Rounded.Redo
    EditorTool.Heading -> Icons.Rounded.Title
    EditorTool.Bold -> Icons.Rounded.FormatBold
    EditorTool.Italic -> Icons.Rounded.FormatItalic
    EditorTool.Underline -> Icons.Rounded.FormatUnderlined
    EditorTool.Strikethrough -> Icons.Rounded.FormatStrikethrough
    EditorTool.Highlight -> Icons.Rounded.BorderColor
    EditorTool.Quote -> Icons.Rounded.FormatQuote
    EditorTool.Callout -> Icons.Rounded.Lightbulb
    EditorTool.Code -> Icons.Rounded.Code
    EditorTool.NoteLink -> Icons.Rounded.Link
    EditorTool.Outdent -> Icons.AutoMirrored.Rounded.FormatIndentDecrease
    EditorTool.Indent -> Icons.AutoMirrored.Rounded.FormatIndentIncrease
    EditorTool.Drawing -> Icons.Rounded.Draw
    EditorTool.Table -> Icons.Rounded.TableChart
    EditorTool.Divider -> Icons.Rounded.HorizontalRule
}

/** The writing bar, to put in order, take from and add to, with a picture of it as it will be on top. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun EditorBarSheet(layout: EditorBarLayout, onChange: (EditorBarLayout) -> Unit, onDismiss: () -> Unit) {
    SheafSheet(onDismissRequest = onDismiss, tall = true) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            Text(
                SheafTheme.strings.customiseBar,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 16.dp).semantics { heading() },
            )
            EditorBarParts(layout, onChange)
        }
    }
}

/** The tools of the writing bar, under each other in a column: what the sheet over a note and the page of the settings both show. The page shows the bar as it will be by itself, and asks for no [sample]. */
@Composable
fun EditorBarParts(layout: EditorBarLayout, onChange: (EditorBarLayout) -> Unit, sample: Boolean = true) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tall = 52.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    if (sample) EditorBarSample(layout)
    Text(strings.writingBarHint, style = type.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
    ReorderRows(layout.shown, tall, onOrder = { onChange(layout.inOrder(it)) }) { tool, lifted, handle ->
        val fill by animateColorAsState(if (lifted) colors.surfaceContainerHighest else SheafTheme.extras.listContainer, label = "row colour")
        Row(
            Modifier.fillMaxSize().padding(vertical = 1.dp).clip(MaterialTheme.shapes.medium).background(fill).testTag("tool:${tool.name}").padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(handle.size(44.dp).semantics { contentDescription = strings.dragToMove }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = colors.onSurfaceVariant)
            }
            Icon(tool.icon(), contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
            Text(tool.title(strings), style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (tool.canHide) {
                IconButton(onClick = { onChange(layout.show(tool, false)) }) {
                    Icon(Icons.Rounded.Remove, contentDescription = strings.removeFromBar(tool.title(strings)), tint = colors.onSurfaceVariant)
                }
            }
        }
    }
    if (layout.hidden.isNotEmpty()) {
        Text(strings.addToBar, style = type.titleSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 10.dp).semantics { heading() })
        // As many beside each other as fit: there are more of these than anyone wants to scroll past.
        FlowRow(Modifier.fillMaxWidth().animateContentSize(sizeSpec()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            layout.hidden.forEach { tool ->
                key(tool) {
                    Row(
                        Modifier
                            .squish()
                            .clip(CircleShape)
                            .background(SheafTheme.extras.listContainer)
                            .clickable(role = Role.Button) {
                                haptics.tick()
                                onChange(layout.show(tool, true))
                            }
                            .testTag("tool-add:${tool.name}")
                            .heightIn(min = 48.dp)
                            .padding(start = 14.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(tool.icon(), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Text(tool.title(strings), style = type.labelLarge)
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    AnimatedVisibility(layout != EditorBarLayout.Default, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        TextButton(onClick = { onChange(EditorBarLayout.Default) }, modifier = Modifier.padding(top = 8.dp)) { Text(strings.putBack) }
    }
}

/** The bar as it will be, as a picture. */
@Composable
fun EditorBarSample(layout: EditorBarLayout) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(SheafTheme.extras.ground).background(colors.surfaceContainerHighest.copy(alpha = 0.5f)).padding(12.dp).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(SheafTheme.extras.paperFloat).border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), CircleShape).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).animateContentSize(sizeSpec()), verticalAlignment = Alignment.CenterVertically) {
                layout.shown.forEach { tool ->
                    key(tool) { Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { Icon(tool.icon(), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp)) } }
                }
            }
            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.KeyboardHide, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp)) }
        }
    }
}
