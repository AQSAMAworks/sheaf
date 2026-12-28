// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.FolderColor
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.sizeSpec
import app.sheaf.core.designsystem.motion.slideInHorizontally
import app.sheaf.core.designsystem.motion.slideOutHorizontally
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.LibraryCounts
import app.sheaf.core.model.NoteView
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Picks a folder for a note, or for several: no folder, any folder, or a new one made on the spot, on the same sheet.
 * The [current] folder is marked, unless the notes come from different ones ([mixed]). Used by the library's Move action
 * and by the editor's folder chip.
 */
@Composable
fun FolderPickerSheet(notes: NoteRepository, current: FolderId?, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit, mixed: Boolean = false) {
    val strings = SheafTheme.strings
    val folders by notes.folders.collectAsState(initial = remember { notes.lastFolders })
    val counts by notes.counts.collectAsState(initial = LibraryCounts())
    FolderChooserSheet(
        title = strings.moveToFolder,
        folders = folders,
        choices = remember(folders) { folderTree(folders).map { it.folder } },
        none = strings.noFolder,
        noneUnder = strings.noteCount(counts.unfiled).takeIf { folders.isNotEmpty() },
        isCurrent = { !mixed && it == current },
        onPick = onPick,
        onDismiss = onDismiss,
        onCreate = { draft -> notes.createFolder(draft, parent = null) },
    )
}

/**
 * Where to move a folder: the top level, or any folder outside its own branch (so it can never go inside itself).
 * It lands last among the folders there.
 */
@Composable
internal fun MoveFolderSheet(folder: Folder, folders: List<Folder>, onPick: (FolderId?) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    FolderChooserSheet(
        title = strings.moveFolderInto(folder.name),
        folders = folders,
        choices = remember(folders, folder.id) { folderTargets(folders, folder.id).map { it.folder } },
        none = strings.topLevel,
        isCurrent = { it == folder.parent },
        onPick = onPick,
        onDismiss = onDismiss,
    )
}

/** Makes the folder that was drafted on a sheet, look and all. */
internal suspend fun NoteRepository.createFolder(draft: FolderDraft, parent: FolderId?): FolderId {
    val id = createFolder(draft.name, parent)
    if (draft.color != null || draft.icon != null) setFolderLook(id, draft.color, draft.icon)
    return id
}

/**
 * [choices] of [folders] as cards in their own colours, two beside each other on a phone, after a card for [none] and, with
 * [onCreate], one that turns the sheet into the form of a new folder. A pick shows on its card before the sheet goes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderChooserSheet(
    title: String,
    folders: List<Folder>,
    choices: List<Folder>,
    none: String,
    isCurrent: (FolderId?) -> Boolean,
    onPick: (FolderId?) -> Unit,
    onDismiss: () -> Unit,
    onCreate: (suspend (FolderDraft) -> FolderId)? = null,
    noneUnder: String? = null,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var creating by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Picked?>(null) }
    fun leave(with: Picked, after: Long) {
        if (picked != null) return
        picked = with
        scope.launch {
            delay(after)
            // The last of the way down is out of sight, and what was picked shouldn't wait for it.
            withTimeoutOrNull(SHEET_LEAVES_MS) { sheet.hide() }
        }.invokeOnCompletion { onPick(with.folder) }
    }
    // A pick shows at once where it was made; until then it is the folder the notes are in.
    fun marked(id: FolderId?) = picked?.let { it.folder == id } ?: isCurrent(id)

    SheafSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
        AnimatedContent(
            creating,
            transitionSpec = {
                val to = if (targetState) way else -way
                val slide = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 420f)
                (slideInHorizontally(slide) { to * it / 3 } + fadeIn(tween(200, delayMillis = 50))) togetherWith
                    (slideOutHorizontally(slide) { -to * it / 3 } + fadeOut(tween(110))) using SizeTransform(clip = false) { _, _ -> sizeSpec() }
            },
            label = "folder sheet",
        ) { form ->
            if (form && onCreate != null) {
                FolderForm(
                    title = strings.newFolder,
                    confirmLabel = strings.create,
                    draft = remember { FolderDraft(color = nextFolderColor(folders)) },
                    onBack = { creating = false },
                    onConfirm = { draft -> scope.launch { leave(Picked(onCreate(draft)), after = 0) } },
                )
                return@AnimatedContent
            }
            Column(Modifier.fillMaxWidth()) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp).semantics { heading() },
                )
                LazyVerticalGrid(
                    // Two to a row on any phone, one with very large text.
                    columns = GridCells.Adaptive(148.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)),
                    contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 8.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).navigationBarsPadding(),
                ) {
                    if (onCreate != null) {
                        item(key = "new", contentType = "folder") {
                            FolderCard(
                                name = strings.newFolder,
                                chosen = false,
                                container = Color.Transparent,
                                tile = colors.primaryContainer,
                                ink = colors.primary,
                                dashed = true,
                                onClick = { creating = true },
                            ) { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, tint = colors.onPrimaryContainer) }
                        }
                    }
                    item(key = "none", contentType = "folder") {
                        FolderCard(none, chosen = marked(null), container = colors.surfaceContainerHigh, tile = colors.surfaceContainerHighest, ink = colors.onSurface, under = noneUnder, onClick = { leave(Picked(null), PICK_SHOWS_MS) }) {
                            Icon(viewIcon(NoteView.Unfiled, null, selected = false), contentDescription = null, tint = colors.onSurfaceVariant)
                        }
                    }
                    items(choices, key = { it.id.value }, contentType = { "folder" }) { folder ->
                        val tones = folderTones(folder)
                        FolderCard(
                            name = folder.name,
                            chosen = marked(folder.id),
                            container = tones?.container?.copy(alpha = 0.55f) ?: colors.surfaceContainerHigh,
                            tile = tones?.container ?: colors.surfaceContainerHighest,
                            ink = colors.onSurface,
                            // A folder inside another says which, since two may share a name.
                            inside = folder.parent?.let { parent -> folders.firstOrNull { it.id == parent }?.name },
                            under = strings.noteCount(folder.noteCount),
                            onClick = { leave(Picked(folder.id), PICK_SHOWS_MS) },
                        ) { FolderGlyph(folder, selected = true, plain = colors.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

/** What was picked, which may be no folder. */
private class Picked(val folder: FolderId?)

/** How long a pick is seen on its card before the sheet leaves with it. */
private const val PICK_SHOWS_MS = 170L

/** How long a sheet is seen to leave. */
private const val SHEET_LEAVES_MS = 230L

/** A colour for a new folder: the first that no folder wears yet, so that each is told apart without anyone choosing. */
internal fun nextFolderColor(folders: List<Folder>): String? {
    val worn = folders.groupingBy { it.color }.eachCount()
    return FolderColorTurns.minByOrNull { worn[it.key] ?: 0 }?.key
}

/** The colours in the order they are handed out: each far from the one before it. */
private val FolderColorTurns = listOf(
    FolderColor.Indigo, FolderColor.Tangerine, FolderColor.Teal, FolderColor.Berry, FolderColor.Green,
    FolderColor.Violet, FolderColor.Amber, FolderColor.Sky, FolderColor.Rose, FolderColor.Lime,
)

/** One folder to choose: its icon on a tile of its colour, its name, and a line [under] it. */
@Composable
private fun FolderCard(
    name: String,
    chosen: Boolean,
    container: Color,
    tile: Color,
    ink: Color,
    onClick: () -> Unit,
    inside: String? = null,
    under: String? = null,
    dashed: Boolean = false,
    glyph: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.largeIncreased
    Box(Modifier.squish(tilt = 3f)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .then(if (dashed) Modifier.dashedOutline(colors.primary.copy(alpha = 0.55f)) else Modifier)
                .clip(shape)
                .background(container)
                .then(if (chosen) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                .selectable(selected = chosen, role = if (dashed) Role.Button else Role.RadioButton, onClick = onClick)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.medium).background(tile), contentAlignment = Alignment.Center) { glyph() }
            Column(Modifier.weight(1f)) {
                if (inside != null) Text(inside, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = ink, maxLines = if (inside == null) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (under != null) Text(under, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        PickedBadge(chosen)
    }
}

/** The outline of something that isn't there yet. */
private fun Modifier.dashedOutline(color: Color): Modifier = drawBehind {
    val line = 1.5.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(line / 2, line / 2),
        size = Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(20.dp.toPx()),
        style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
    )
}
