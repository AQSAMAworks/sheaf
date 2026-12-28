// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.ReorderRows
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.SidebarItem
import app.sheaf.core.model.SidebarLayout

/** The smart view behind a tile of the drawer; null for the parts that aren't one. */
internal val SidebarItem.view: NoteView?
    get() = when (this) {
        SidebarItem.All -> NoteView.All
        SidebarItem.Todos -> NoteView.Todos
        SidebarItem.Calendar -> NoteView.Calendar
        SidebarItem.Pinned -> NoteView.Pinned
        SidebarItem.Pictures -> NoteView.Pictures
        SidebarItem.Unfiled -> NoteView.Unfiled
        SidebarItem.Week, SidebarItem.Folders, SidebarItem.Tags -> null
    }

internal fun SidebarItem.title(strings: SheafStrings): String = when (this) {
    SidebarItem.Week -> strings.yourWeek
    SidebarItem.All -> strings.allNotes
    SidebarItem.Todos -> strings.todos
    SidebarItem.Calendar -> strings.calendar
    SidebarItem.Pinned -> strings.pinnedSection
    SidebarItem.Pictures -> strings.picturesView
    SidebarItem.Unfiled -> strings.notInFolder
    SidebarItem.Folders -> strings.folders
    SidebarItem.Tags -> strings.tags
}

private val SidebarItem.icon: ImageVector
    get() = when (this) {
        SidebarItem.Week -> Icons.Outlined.CalendarViewWeek
        SidebarItem.Folders -> Icons.Outlined.Folder
        SidebarItem.Tags -> Icons.Outlined.Tag
        else -> viewIcon(view ?: NoteView.All, null, selected = false)
    }

/**
 * The parts of the drawer, to put in order and to hide: in the drawer itself, where it is opened from, and on its page
 * in the settings. A part turned off keeps its place, so turning it on again brings it back where it was.
 */
@Composable
internal fun SidebarEditor(layout: SidebarLayout, onChange: (SidebarLayout) -> Unit, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Text(strings.sidebarHint, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 12.dp))
        val row = 64.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        ReorderRows(layout.entries.map { it.item }, row, onOrder = { onChange(layout.inOrder(it)) }) { item, lifted, handle ->
            val shown = layout.entries.first { it.item == item }.shown
            val fill by animateColorAsState(if (lifted) colors.surfaceContainerHighest else SheafTheme.extras.listContainer, label = "row colour")
            val hint = if (item.canHide) strings.sidebarItemHint(item) else strings.alwaysShown
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(vertical = 1.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(fill)
                    .then(if (item.canHide) Modifier.toggleable(shown, role = Role.Switch) { onChange(layout.show(item, it)) } else Modifier)
                    .testTag("sidebar:${item.name}")
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(handle.size(44.dp).semantics { contentDescription = strings.dragToMove }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = colors.onSurfaceVariant)
                }
                Icon(item.icon, contentDescription = null, tint = if (shown) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(22.dp).alpha(if (shown) 1f else 0.6f))
                Column(Modifier.weight(1f).alpha(if (shown) 1f else 0.6f)) {
                    Text(item.title(strings), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (item.canHide) Switch(checked = shown, onCheckedChange = null)
            }
        }
        AnimatedVisibility(layout != SidebarLayout.Default, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            TextButton(onClick = { onChange(SidebarLayout.Default) }, modifier = Modifier.padding(top = 4.dp)) { Text(strings.putBack) }
        }
    }
}
