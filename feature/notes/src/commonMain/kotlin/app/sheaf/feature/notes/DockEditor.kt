// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.ReorderRows
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.designsystem.motion.sizeSpec
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout

/**
 * The phone's bottom bar, to put in order, take from and add to: what is in it, and under that what isn't. Whoever shows
 * this shows the bar as it will be over it ([DockStage]). What is taken out keeps its place among the others. Only what
 * [offers] allows can be put in.
 */
@Composable
internal fun DockEditor(layout: DockLayout, onChange: (DockLayout) -> Unit, modifier: Modifier = Modifier, offers: (DockItem) -> Boolean = { true }) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // Large text takes a line more for what a place is.
    val tall = LocalDensity.current.fontScale.let { if (it > 1.2f) 78.dp * it else 60.dp * it.coerceAtLeast(1f) }
    val hidden = layout.hidden.filter(offers)
    // A place that belongs to an experiment stays while that is on: putting the bar back isn't giving it up.
    val initial = DockLayout.Default.show(DockItem.Map, offers(DockItem.Map))
    Column(modifier.fillMaxWidth()) {
        Text(strings.dockHint(DockLayout.MAX_SHOWN), style = type.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
        // The order counts only among what is in the bar; what isn't stays where it was between them.
        ReorderRows(layout.shown, tall, onOrder = { onChange(layout.inOrder(it)) }) { item, lifted, handle ->
            val fill by animateColorAsState(if (lifted) colors.surfaceContainerHighest else SheafTheme.extras.listContainer, label = "row colour")
            Row(
                Modifier.fillMaxSize().padding(vertical = 1.dp).clip(MaterialTheme.shapes.medium).background(fill).testTag("dock-item:${item.name}").padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(handle.size(44.dp).semantics { contentDescription = strings.dragToMove }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = colors.onSurfaceVariant)
                }
                Icon(item.icon(), contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
                DockWords(item, Modifier.weight(1f))
                if (item.canHide) {
                    IconButton(onClick = { onChange(layout.show(item, false)) }) {
                        Icon(Icons.Rounded.Remove, contentDescription = strings.removeFromDock(item.title(strings)), tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
        if (hidden.isNotEmpty()) {
            Text(
                if (layout.canAddMore) strings.addToDock else strings.dockIsFull(DockLayout.MAX_SHOWN),
                style = type.titleSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
            )
            hidden.forEach { item ->
                Row(
                    Modifier
                        .padding(vertical = 1.dp)
                        .squish()
                        .fillMaxWidth()
                        .heightIn(min = tall)
                        .clip(MaterialTheme.shapes.medium)
                        .background(SheafTheme.extras.listContainer)
                        .clickable(enabled = layout.canAddMore, role = Role.Button) { onChange(layout.show(item, true)) }
                        .testTag("dock-add:${item.name}")
                        .padding(start = 11.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Where the bar is full, what can't go in steps back as a whole.
                    val there = if (layout.canAddMore) 1f else 0.6f
                    Icon(item.icon(), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.padding(start = 45.dp).alpha(there).size(22.dp))
                    DockWords(item, Modifier.weight(1f).alpha(there))
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = if (layout.canAddMore) colors.primary else colors.onSurface.copy(alpha = 0.38f), modifier = Modifier.size(24.dp))
                }
            }
        }
        AnimatedVisibility(layout != initial, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            TextButton(onClick = { onChange(initial) }, modifier = Modifier.padding(top = 4.dp)) { Text(strings.putBack) }
        }
    }
}

@Composable
private fun DockWords(item: DockItem, modifier: Modifier) {
    val strings = SheafTheme.strings
    Column(modifier) {
        Text(item.title(strings), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(strings.dockItemHint(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** [DockSample] on a piece of the page it floats over. */
@Composable
internal fun DockStage(layout: DockLayout) = Box(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(SheafTheme.extras.ground).background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)).padding(16.dp),
    contentAlignment = Alignment.Center,
) { DockSample(layout) }

/** The bar as it will be, as a picture: its places, the first of them chosen, and the button that makes a note. */
@Composable
internal fun DockSample(layout: DockLayout, modifier: Modifier = Modifier, small: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val tall = if (small) 28.dp else 52.dp
    val icon = if (small) 12.dp else 22.dp
    val bar = SheafTheme.extras.searchBar.let { if (glassChosen) it.copy(alpha = 0.6f) else it }
    Row(modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (small) 4.dp else 8.dp)) {
        Row(
            Modifier.height(tall).clip(CircleShape).background(bar).border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), CircleShape).padding(if (small) 3.dp else 5.dp).animateContentSize(sizeSpec()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            layout.shown.forEach { item ->
                key(item) {
                    // The list opens on all notes, so that is the place lit here too, wherever it stands.
                    val here = item == DockItem.Notes
                    Box(
                        Modifier.fillMaxHeight().clip(CircleShape).background(if (here) colors.secondaryContainer else Color.Transparent).padding(horizontal = if (small) 4.dp else 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Icon(item.icon(selected = here), contentDescription = null, tint = if (here) colors.onSecondaryContainer else colors.onSurfaceVariant, modifier = Modifier.size(icon)) }
                }
            }
        }
        Box(Modifier.size(tall).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(icon))
        }
    }
}
