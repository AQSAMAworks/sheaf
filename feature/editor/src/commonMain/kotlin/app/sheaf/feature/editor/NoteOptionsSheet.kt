// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Output
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Folder
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.launch
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import app.sheaf.core.designsystem.motion.squish

/** What the options sheet can do with the note; null leaves an action out. */
internal class NoteActions(
    val pin: ((Boolean) -> Unit)? = null,
    val lock: (() -> Unit)? = null,
    val remind: (() -> Unit)? = null,
    val share: (() -> Unit)? = null,
    /** Whether [share] reaches other apps; a desktop's only writes files. */
    val shares: Boolean = true,
    val save: ((ExportFormat) -> Unit)? = null,
    val find: () -> Unit = {},
    val goTo: (BlockId) -> Unit = {},
    val move: (() -> Unit)? = null,
    val map: (() -> Unit)? = null,
    val duplicate: (() -> Unit)? = null,
    val copyMarkdown: () -> Unit = {},
    val clearInk: (() -> Unit)? = null,
    val trash: (() -> Unit)? = null,
    val restore: (() -> Unit)? = null,
    val deleteForever: (() -> Unit)? = null,
)

/** The headings of a note, for going straight to one. */
internal fun headings(blocks: List<Block>): List<Block> = blocks.filter { it.kind is BlockKind.Heading && it.text.isNotBlank() }

/**
 * Everything about the note in one place: its day and title, what is done with it most as tiles under the thumb, the
 * rest as rows, and how long it is, when it was made and last edited.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteOptionsSheet(
    content: NoteRepository.NoteContent,
    summary: NoteSummary?,
    folder: Folder?,
    actions: NoteActions,
    onDismiss: () -> Unit,
) {
    val strings = SheafTheme.strings
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // An action runs once the sheet has gone, so what it opens doesn't open under it.
    fun leave(then: () -> Unit) {
        scope.launch { state.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }
    SheafSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(content, summary)
            Tiles(content, actions, ::leave)
            var outline by remember { mutableStateOf(false) }
            val headings = remember(content.blocks) { headings(content.blocks) }
            Group(
                buildList {
                    add(Entry(Icons.Rounded.Search, strings.findInNote) { leave(actions.find) })
                    if (headings.isNotEmpty()) add(Entry(Icons.AutoMirrored.Rounded.Toc, strings.contents, headings.size.toString()) { outline = !outline })
                    actions.move?.let { add(Entry(Icons.AutoMirrored.Rounded.DriveFileMove, strings.moveToFolder, folder?.name ?: strings.noFolder) { leave(it) }) }
                    actions.map?.let { add(Entry(Icons.Outlined.Hub, strings.showOnNoteMap) { leave(it) }) }
                    actions.duplicate?.let { add(Entry(Icons.Rounded.LibraryAdd, strings.duplicate) { leave(it) }) }
                    add(Entry(Icons.Rounded.ContentCopy, strings.copyAsMarkdown) { leave(actions.copyMarkdown) })
                    actions.clearInk?.let { add(Entry(Icons.Rounded.DeleteSweep, strings.clearInk) { leave(it) }) }
                },
                under = strings.contents,
            ) {
                AnimatedVisibility(outline, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column(Modifier.padding(bottom = 8.dp)) {
                        for (heading in headings) {
                            val level = (heading.kind as BlockKind.Heading).level
                            Surface(onClick = { leave { actions.goTo(heading.id) } }, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    heading.text,
                                    style = if (level == 1) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 56.dp + 16.dp * (level - 1), end = 16.dp).heightIn(min = 44.dp).padding(vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
            About(content, summary)
            Group(
                buildList {
                    actions.restore?.let { add(Entry(Icons.Rounded.RestoreFromTrash, strings.restore) { leave(it) }) }
                    actions.trash?.let { add(Entry(Icons.Rounded.Delete, strings.moveToTrash, danger = true) { leave(it) }) }
                    actions.deleteForever?.let { add(Entry(Icons.Rounded.DeleteForever, strings.deleteForever, danger = true) { leave(it) }) }
                },
            )
        }
    }
}

/** The note's day, large, then its month and year, its emoji across from them, and its title. */
@Composable
private fun Header(content: NoteRepository.NoteContent, summary: NoteSummary?) {
    val strings = SheafTheme.strings
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 8.dp)) {
        (content.details.date ?: summary?.createdAt)?.let { millis ->
            val at = localTime(millis)
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(at.day.toString(), style = type.displayMedium, fontWeight = FontWeight.SemiBold, color = scheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(strings.month(at.month.number), style = type.titleMedium)
                    Text("${strings.weekday(at.dayOfWeek.isoDayNumber)}  ${at.year}", style = type.bodyMedium, color = scheme.onSurfaceVariant)
                }
                content.details.emoji?.let { Text(it, fontSize = 34.sp) }
            }
        }
        Text(
            content.title.ifBlank { strings.untitled },
            style = type.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun Tiles(content: NoteRepository.NoteContent, actions: NoteActions, leave: (() -> Unit) -> Unit) {
    val strings = SheafTheme.strings
    var saving by remember { mutableStateOf(false) }
    val tiles = buildList<@Composable (Modifier) -> Unit> {
        actions.pin?.let { pin ->
            add { Tile(if (content.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, if (content.pinned) strings.unpin else strings.pin, it, on = content.pinned) { pin(!content.pinned) } }
        }
        actions.lock?.let { lock ->
            val on = content.details.locked
            add { Tile(if (on) Icons.Rounded.Lock else Icons.Rounded.LockOpen, if (on) strings.unlockNote else strings.lockNote, it, on = on) { leave(lock) } }
        }
        actions.remind?.let { remind ->
            val on = content.details.remindAt != null
            add { Tile(if (on) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications, strings.remindMe, it, on = on) { leave(remind) } }
        }
        actions.share?.let { share -> add { Tile(if (actions.shares) Icons.Rounded.Share else Icons.Rounded.Output, if (actions.shares) strings.share else strings.exportNote, it) { leave(share) } } }
        if (actions.save != null) add { Tile(Icons.Rounded.SaveAlt, strings.saveNote, it, on = if (saving) true else null) { saving = !saving } }
    }
    if (tiles.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tiles.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
        }
        val save = actions.save
        AnimatedVisibility(saving && save != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tile(Icons.Rounded.PictureAsPdf, strings.saveAsPdf, Modifier.weight(1f)) { leave { save?.invoke(ExportFormat.Pdf) } }
                Tile(Icons.Rounded.Image, strings.saveAsPicture, Modifier.weight(1f)) { leave { save?.invoke(ExportFormat.Image) } }
            }
        }
    }
}

/** One action as an icon over its name; [on] fills it, and null means it isn't a switch. */
@Composable
private fun Tile(icon: ImageVector, label: String, modifier: Modifier, on: Boolean? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val lit = on == true
    Surface(
        onClick = onClick,
        shape = if (lit) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.large,
        color = if (lit) scheme.primary else scheme.surfaceContainerHigh,
        contentColor = if (lit) scheme.onPrimary else scheme.onSurface,
        modifier = modifier.squish().semantics {
            role = Role.Button
            if (on != null) toggleableState = ToggleableState(on)
        },
    ) {
        Column(
            Modifier.heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, contentDescription = null)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
            )
        }
    }
}

private class Entry(val icon: ImageVector, val label: String, val value: String? = null, val danger: Boolean = false, val run: () -> Unit)

/** Rows joined into one card; [more] unfolds under the row called [under]. */
@Composable
private fun Group(entries: List<Entry>, under: String? = null, more: @Composable () -> Unit = {}) {
    if (entries.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        entries.forEachIndexed { i, entry ->
            Surface(shape = joined(i, entries.size), color = scheme.surfaceContainerHigh, contentColor = if (entry.danger) scheme.error else scheme.onSurface) {
                Column {
                    Surface(onClick = entry.run, modifier = Modifier.squish(), color = Color.Transparent, contentColor = if (entry.danger) scheme.error else scheme.onSurface) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Icon(entry.icon, contentDescription = null, tint = if (entry.danger) scheme.error else scheme.onSurfaceVariant)
                            Text(entry.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            entry.value?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(.7f))
                            }
                        }
                    }
                    if (entry.label == under) more()
                }
            }
        }
    }
}

/** The shape of row [i] of [count] in one card: round at the card's own corners. */
private fun joined(i: Int, count: Int): Shape {
    val top = if (i == 0) 20.dp else 4.dp
    val bottom = if (i == count - 1) 20.dp else 4.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** How long the note is, and when it was made and last edited. */
@Composable
private fun About(content: NoteRepository.NoteContent, summary: NoteSummary?) {
    val strings = SheafTheme.strings
    val stats = remember(content.title, content.blocks) { noteStats(content.title, content.blocks) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val tile = Modifier.weight(1f).fillMaxHeight()
            StatTile(stats.words.toString(), strings.words, tile)
            StatTile(stats.characters.toString(), strings.characters, tile)
            StatTile(strings.minutesShort(readingMinutes(stats.words)), strings.readingTime, tile)
        }
        if (summary != null) {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Fact(strings.created, strings.dateTime(summary.createdAt))
                Fact(strings.lastEdited, strings.dateTime(summary.updatedAt))
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.padding(start = 16.dp)) { Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End) }
    }
}
