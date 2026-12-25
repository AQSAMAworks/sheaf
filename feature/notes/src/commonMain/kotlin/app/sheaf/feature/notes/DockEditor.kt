// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout

internal fun DockItem.title(strings: SheafStrings): String = when (this) {
    DockItem.Notes -> strings.railNotes
    DockItem.Todos -> strings.todos
    DockItem.Calendar -> strings.calendar
    DockItem.Pinned -> strings.pinnedSection
    DockItem.Pictures -> strings.picturesView
    DockItem.Unfiled -> strings.notInFolder
    DockItem.Search -> strings.search
}

internal fun DockItem.icon(selected: Boolean = false): ImageVector = when (this) {
    DockItem.Notes -> if (selected) Icons.AutoMirrored.Rounded.Notes else Icons.AutoMirrored.Outlined.Notes
    DockItem.Todos -> if (selected) Icons.Rounded.Checklist else Icons.Outlined.Checklist
    DockItem.Calendar -> if (selected) Icons.Rounded.CalendarMonth else Icons.Outlined.CalendarMonth
    DockItem.Pinned -> if (selected) Icons.Rounded.PushPin else Icons.Outlined.PushPin
    DockItem.Pictures -> if (selected) Icons.Rounded.Image else Icons.Outlined.Image
    DockItem.Unfiled -> if (selected) Icons.Rounded.Inbox else Icons.Outlined.Inbox
    DockItem.Search -> Icons.Rounded.Search
}

/**
 * Customises the phone's bottom navigation bar inside Experimental settings: drag active items to reorder, tap to
 * remove items you don't use, or add new destinations from the chips below, with a live miniature preview of the bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DockEditor(
    layout: DockLayout,
    onChange: (DockLayout) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val shown = layout.shown
    val hidden = layout.hidden
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            strings.dockBarHint,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        // Live miniature preview of the bottom bar and its detached create button.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.weight(1f).height(48.dp),
                shape = CircleShape,
                color = SheafTheme.extras.searchBar,
                tonalElevation = 1.dp,
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    shown.forEachIndexed { index, item ->
                        val active = index == 0
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.secondaryContainer else colors.surface.copy(alpha = 0f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                item.icon(selected = active),
                                contentDescription = item.title(strings),
                                tint = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            Surface(
                modifier = Modifier.size(48.dp),
                shape = MaterialTheme.shapes.large,
                color = colors.primary,
                contentColor = colors.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(22.dp))
                }
            }
        }
        // Active items: drag to reorder, tap remove button to hide.
        val rowHeight = 60.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        ReorderRows(
            items = shown,
            rowHeight = rowHeight,
            onOrder = { reordered -> onChange(layout.inOrder(reordered + hidden)) },
        ) { item, lifted, handle ->
            val fill by animateColorAsState(if (lifted) colors.surfaceContainerHighest else SheafTheme.extras.listContainer, label = "dock row")
            val hint = if (item.canHide) strings.dockItemHint(item) else strings.alwaysShown
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(vertical = 1.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(fill)
                    .testTag("dock-editor:${item.name}")
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(handle.size(44.dp).semantics { contentDescription = strings.dragToMove }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = colors.onSurfaceVariant)
                }
                Icon(item.icon(selected = false), contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title(strings), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (item.canHide) {
                    IconButton(onClick = { onChange(layout.show(item, false)) }) {
                        Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = strings.dockRemoveItem, tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
        // Hidden items ready to be added.
        if (hidden.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (layout.canAddMore) strings.dockAddItem else strings.dockMaxReached(DockLayout.MAX_SHOWN),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    hidden.forEach { item ->
                        AssistChip(
                            onClick = { onChange(layout.show(item, true)) },
                            enabled = layout.canAddMore,
                            label = { Text(item.title(strings)) },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("dock-add:${item.name}"),
                        )
                    }
                }
            }
        }
        AnimatedVisibility(layout != DockLayout.Default, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            TextButton(onClick = { onChange(DockLayout.Default) }) { Text(strings.putBack) }
        }
    }
}
