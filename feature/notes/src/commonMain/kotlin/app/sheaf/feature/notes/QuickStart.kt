// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.NoteId
import kotlinx.datetime.TimeZone
import app.sheaf.core.designsystem.motion.elastic

/** The most notes the quick start lists under Recently edited. */
internal const val RECENT_NOTES = 5

/**
 * What sits beside the list when no note is open: the ways to start (a note, a checklist, a template) as large
 * buttons, then what is still to do, ticked right here, and the notes edited last. [besideAllNotes] leaves those out,
 * and [besideTodos] the to-dos: the list next to it starts with the very same ones.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun QuickStart(
    notes: NoteRepository,
    onNewNote: (NewNoteKind) -> Unit,
    onTemplates: () -> Unit,
    onOpen: (NoteId) -> Unit,
    modifier: Modifier = Modifier,
    besideAllNotes: Boolean = false,
    besideTodos: Boolean = false,
    checkedToBottom: Boolean = true,
    doneDates: Boolean = true,
) {
    val strings = SheafTheme.strings
    val all by notes.notes.collectAsState(initial = emptyList())
    val folders by notes.folders.collectAsState(initial = emptyList())
    val folderMap = remember(folders) { folders.associateBy { it.id } }
    val recent = remember(all) { all.sortedByDescending { it.updatedAt }.take(RECENT_NOTES) }
    val scope = rememberCoroutineScope()
    val toBottom by rememberUpdatedState(checkedToBottom)
    val ticks = remember(notes) { TodoTicks(notes, scope) { toBottom } }
    remember(ticks, all) { ticks.take(all.filter { it.openTodos > 0 }.sortedByDescending { it.updatedAt }.take(TODO_NOTES), all) }
    val now by rememberNow()
    val zone = remember { TimeZone.currentSystemDefault() }
    Box(
        modifier
            .fillMaxSize()
            .elastic()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(start = 32.dp, end = 32.dp, top = 56.dp, bottom = 32.dp),
        ) {
            Text(
                strings.quickStartTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                strings.quickStartHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            // An Expressive button group: a pressed button widens as its neighbours give way. Where the three don't
            // fit on one line (a narrow pane, a large font), they wrap instead, each as large as before.
            val tall = Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight)
            val padding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight)
            val measurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.titleMedium
            val density = LocalDensity.current
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                val labels = listOf(strings.newNote, strings.newChecklist, strings.fromTemplate)
                // Each button: its label, its icon and the gap after it, and its padding on both sides.
                val needed = with(density) {
                    labels.sumOf { measurer.measure(it, labelStyle, maxLines = 1).size.width }.toDp() +
                        (ButtonDefaults.IconSize + ButtonDefaults.IconSpacing + QuickButtonPadding * 2) * labels.size + 12.dp * (labels.size - 1)
                }
                if (needed <= maxWidth) {
                    ButtonGroup(
                        overflowIndicator = { menu -> ButtonGroupDefaults.OverflowIndicator(menuState = menu) },
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        customItem(
                            buttonGroupContent = {
                                val press = remember { MutableInteractionSource() }
                                Button(
                                    onClick = { onNewNote(NewNoteKind.Text) },
                                    modifier = tall.animateWidth(press),
                                    interactionSource = press,
                                    shapes = ButtonDefaults.shapes(),
                                    contentPadding = padding,
                                ) { ButtonLabel(Icons.Rounded.Edit, strings.newNote) }
                            },
                            menuContent = { menu -> GroupMenuItem(Icons.Rounded.Edit, strings.newNote) { menu.dismiss(); onNewNote(NewNoteKind.Text) } },
                        )
                        customItem(
                            buttonGroupContent = {
                                val press = remember { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = { onNewNote(NewNoteKind.Checklist) },
                                    modifier = tall.animateWidth(press),
                                    interactionSource = press,
                                    shapes = ButtonDefaults.shapes(),
                                    contentPadding = padding,
                                ) { ButtonLabel(Icons.Rounded.Checklist, strings.newChecklist) }
                            },
                            menuContent = { menu -> GroupMenuItem(Icons.Rounded.Checklist, strings.newChecklist) { menu.dismiss(); onNewNote(NewNoteKind.Checklist) } },
                        )
                        customItem(
                            buttonGroupContent = {
                                val press = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = onTemplates,
                                    modifier = tall.animateWidth(press),
                                    interactionSource = press,
                                    shapes = ButtonDefaults.shapes(),
                                    contentPadding = padding,
                                ) { ButtonLabel(Icons.Outlined.PostAdd, strings.fromTemplate) }
                            },
                            menuContent = { menu -> GroupMenuItem(Icons.Outlined.PostAdd, strings.fromTemplate) { menu.dismiss(); onTemplates() } },
                        )
                    }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { onNewNote(NewNoteKind.Text) }, modifier = tall, shapes = ButtonDefaults.shapes(), contentPadding = padding) {
                            ButtonLabel(Icons.Rounded.Edit, strings.newNote)
                        }
                        FilledTonalButton(onClick = { onNewNote(NewNoteKind.Checklist) }, modifier = tall, shapes = ButtonDefaults.shapes(), contentPadding = padding) {
                            ButtonLabel(Icons.Rounded.Checklist, strings.newChecklist)
                        }
                        OutlinedButton(onClick = onTemplates, modifier = tall, shapes = ButtonDefaults.shapes(), contentPadding = padding) {
                            ButtonLabel(Icons.Outlined.PostAdd, strings.fromTemplate)
                        }
                    }
                }
            }
            if (ticks.shown.isNotEmpty() && !besideTodos) {
                SectionHeader(strings.todos, inset = 0.dp, modifier = Modifier.padding(top = 20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ticks.shown.take(TODO_NOTES).forEach { note ->
                        key(note.id.value) {
                            TodoCard(
                                note = note,
                                notes = notes,
                                ticks = ticks,
                                folder = note.folder?.let(folderMap::get),
                                selecting = false,
                                selected = false,
                                active = false,
                                onOpen = { onOpen(note.id) },
                                onLongClick = { onOpen(note.id) },
                                dates = doneDates,
                            )
                        }
                    }
                }
            }
            if (recent.isNotEmpty() && !besideAllNotes) {
                SectionHeader(strings.recentlyEdited, inset = 0.dp, modifier = Modifier.padding(top = 20.dp))
                recent.forEachIndexed { index, note ->
                    NoteRow(
                        note = note,
                        notes = notes,
                        index = index,
                        count = recent.size,
                        time = noteTime(note, byCreated = false, now, zone, strings),
                        folderName = folderLabel(note, folderMap, null),
                        folder = note.folder?.let(folderMap::get),
                        day = ownDay(note, now, zone, strings),
                        showPreview = false,
                        selecting = false,
                        selected = false,
                        active = false,
                        onClick = { onOpen(note.id) },
                        onLongClick = null,
                        modifier = Modifier.padding(bottom = if (index < recent.lastIndex) SegmentGap else 0.dp),
                    )
                }
            }
        }
    }
}

/** Notes with something to do that the quick start shows. */
private const val TODO_NOTES = 2

/** A medium button's padding on each side, as the button group's fit is reckoned (a little over Material's 24dp). */
private val QuickButtonPadding = 28.dp

@Composable
private fun GroupMenuItem(icon: ImageVector, text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, contentDescription = null) }, onClick = onClick)
}

@Composable
private fun ButtonLabel(icon: ImageVector, text: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(text)
}
