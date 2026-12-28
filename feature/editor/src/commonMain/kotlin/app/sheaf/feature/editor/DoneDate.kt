// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.doneLine
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.time.Clock

/**
 * When a to-do was done, in small under it. A tap offers every date it was ticked on, since a box may have been touched by
 * mistake and ticked again, another date, or none.
 */
@Composable
internal fun DoneDate(id: BlockId, kind: BlockKind.Todo, controller: EditorController, readOnly: Boolean) {
    val at = kind.doneAt.takeIf { kind.checked }
    // Kept while it folds away.
    val last = remember { arrayOf(at) }
    if (at != null) last[0] = at
    AnimatedVisibility(at != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        val shown = last[0] ?: return@AnimatedVisibility
        val strings = SheafTheme.strings
        var menu by remember { mutableStateOf(false) }
        var picking by remember { mutableStateOf(false) }
        Box {
            Box(
                Modifier
                    .offset(x = (-8).dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(enabled = !readOnly, onClickLabel = strings.changeDoneDate, role = Role.Button) { menu = true }
                    .heightIn(min = 28.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(strings.doneLine(shown), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            EditorBackHandler(enabled = menu) { menu = false }
            SheafMenu(expanded = menu, onDismissRequest = { menu = false }, properties = PopupProperties(focusable = false)) {
                // Read as the menu opens: the dates are asked for only here.
                val dates = remember { (controller.doneDates(id) + shown).distinct().sorted() }
                dates.forEachIndexed { i, date ->
                    SheafMenuItem(
                        text = {
                            Column {
                                Text(strings.doneLine(date))
                                val which = when {
                                    dates.size < 2 -> null
                                    i == 0 -> strings.firstTick
                                    i == dates.lastIndex -> strings.lastTick
                                    else -> null
                                }
                                if (which != null) Text(which, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        leadingIcon = { Icon(if (date == shown) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, contentDescription = null) },
                        onClick = {
                            menu = false
                            controller.setDoneDate(id, date)
                        },
                    )
                }
                HorizontalDivider()
                SheafMenuItem(
                    text = { Text(strings.anotherDate) },
                    leadingIcon = { Icon(Icons.Outlined.EditCalendar, contentDescription = null) },
                    onClick = {
                        menu = false
                        picking = true
                    },
                )
                SheafMenuItem(
                    text = { Text(strings.noDoneDate) },
                    leadingIcon = { Icon(Icons.Outlined.EventBusy, contentDescription = null) },
                    onClick = {
                        menu = false
                        controller.setDoneDate(id, null)
                    },
                )
            }
        }
        if (picking) DoneDateDialogs(shown, onDone = { chosen ->
            picking = false
            if (chosen != null) controller.setDoneDate(id, chosen)
        })
    }
}

/** A day, then a time on it. Nothing is done before it happens, so a later moment becomes now. */
@Composable
private fun DoneDateDialogs(at: Long, onDone: (Long?) -> Unit) {
    val was = remember { localTime(at) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    when (val chosen = day) {
        null -> DayDialog(was.date, onPick = { day = it }, onDismiss = { onDone(null) })
        else -> TimeDialog(was.time, onPick = { onDone(minOf(LocalDateTime(chosen, it).millis(), Clock.System.now().toEpochMilliseconds())) }, onDismiss = { onDone(null) })
    }
}
