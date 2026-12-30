// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.EditorBarParts
import app.sheaf.core.designsystem.EditorBarSample
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.designsystem.pureBlack
import app.sheaf.core.designsystem.sheafColorScheme
import app.sheaf.core.designsystem.sheafExtras
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.ThemeMode
import kotlinx.coroutines.launch

// What the pages of settings have besides rows: pictures of choices, and the parts that say how something is going.

/** A corner of the app as it looks light or dark, in the colours it has now; the system's choice is half of each. */
@Composable
internal fun ThemePicture(mode: ThemeMode, black: Boolean) {
    val seed = MaterialTheme.colorScheme.primary
    val light = remember(seed) { sheafColorScheme(seed, dark = false) }
    val dark = remember(seed, black) { sheafColorScheme(seed, dark = true).let { if (black) it.pureBlack() else it } }
    Box(Modifier.fillMaxSize()) {
        if (mode != ThemeMode.Dark) WindowPicture(light)
        if (mode != ThemeMode.Light) WindowPicture(dark, if (mode == ThemeMode.System) Modifier.clip(LowerHalf) else Modifier)
    }
}

/** What is under a line from one corner to the other. */
private val LowerHalf = GenericShape { size, direction ->
    val end = if (direction == LayoutDirection.Ltr) size.width else 0f
    moveTo(end, 0f)
    lineTo(end, size.height)
    lineTo(size.width - end, size.height)
    close()
}

@Composable
private fun WindowPicture(scheme: ColorScheme, modifier: Modifier = Modifier) {
    val extras = remember(scheme) { scheme.sheafExtras() }
    Canvas(modifier.fillMaxSize()) {
        drawRect(extras.ground)
        val edge = 9.dp.toPx()
        val wide = size.width - 2 * edge
        bar(scheme.onSurface, edge, edge + 2.dp.toPx(), wide * 0.42f, 5.dp.toPx())
        for (i in 0..1) {
            val top = edge + 14.dp.toPx() + i * 25.dp.toPx()
            // In a lower picture there is one note, not one and a piece.
            if (top + 21.dp.toPx() > size.height - edge / 2) break
            bar(if (i == 0) scheme.primaryContainer else extras.listContainer, edge, top, wide, 21.dp.toPx(), 6.dp.toPx())
            bar(scheme.onSurface.copy(alpha = 0.75f), edge + 6.dp.toPx(), top + 5.dp.toPx(), wide * 0.5f, 3.5.dp.toPx())
            bar(scheme.onSurfaceVariant.copy(alpha = 0.5f), edge + 6.dp.toPx(), top + 12.dp.toPx(), wide * 0.72f, 3.dp.toPx())
        }
        val dot = 8.dp.toPx()
        drawCircle(scheme.primary, dot, Offset(if (layoutDirection == LayoutDirection.Ltr) size.width - edge - dot else edge + dot, size.height - 5.dp.toPx() - dot))
    }
}

/** Notes under each other, or beside each other. */
@Composable
internal fun LayoutPicture(layout: LibraryLayout, tiny: Boolean = false) {
    val extras = SheafTheme.extras
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxSize().background(extras.ground)) {
        val edge = (if (tiny) 6.dp else 9.dp).toPx()
        val gap = (if (tiny) 3.dp else 5.dp).toPx()
        val across = if (layout == LibraryLayout.List) 1 else if (tiny) 2 else 3
        val down = if (layout == LibraryLayout.Gallery) 2 else 3
        val wide = (size.width - 2 * edge - (across - 1) * gap) / across
        val tall = (size.height - 2 * edge - (down - 1) * gap) / down
        for (y in 0 until down) for (x in 0 until across) {
            val left = edge + x * (wide + gap)
            val top = edge + y * (tall + gap)
            if (tiny) {
                // Too small for words on them.
                bar(if (x + y == 0) colors.primary else colors.outlineVariant, left, top, wide, tall, 2.dp.toPx())
                continue
            }
            bar(if (x + y == 0) colors.primaryContainer else extras.listContainer, left, top, wide, tall, 5.dp.toPx())
            bar(colors.onSurface.copy(alpha = 0.7f), left + 6.dp.toPx(), top + tall * (if (across == 1) 0.36f else 0.22f), (wide - 12.dp.toPx()) * (if (across == 1) 0.45f else 0.7f), 3.5.dp.toPx())
        }
    }
}

/** A round-ended bar [start] in from where a line begins. */
private fun DrawScope.bar(color: Color, start: Float, top: Float, wide: Float, tall: Float, corner: Float = tall / 2) =
    drawRoundRect(color, Offset(if (layoutDirection == LayoutDirection.Ltr) start else size.width - start - wide, top), Size(wide, tall), CornerRadius(corner))

/** A mark in a circle, for the state of something that matters. */
@Composable
internal fun StateMark(icon: ImageVector, fill: Color, ink: Color) =
    Box(Modifier.size(48.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp)) }

/** [words] beside their [mark], or under it where large text needs the whole width. */
@Composable
private fun Marked(mark: @Composable () -> Unit, modifier: Modifier = Modifier, words: @Composable () -> Unit) {
    if (LocalDensity.current.fontScale > LARGE_TEXT) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            mark()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { words() }
        }
    } else {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            mark()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { words() }
        }
    }
}

/** A slash that a line never ends at, so that the name of a folder stays in one piece. */
private const val WHOLE_SLASH = "\u2060/\u2060"

/** How the backups are going, in words before anything is asked, with the way to make one now. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupStatus(settings: AppSettings, library: LibraryGlance?, actions: SettingsActions) {
    val s = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val last = settings.lastBackupIn(s)
    val failed = settings.backups.on && settings.backups.failed
    val changed = library?.changed ?: 0
    // Copies that would be lost with the notes are half a backup, and are not ticked off as a whole one.
    val onlyHere = settings.backups.on && !failed && settings.backups.folder == null
    WideRow(null) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Marked({
                when {
                    failed -> StateMark(Icons.Outlined.ErrorOutline, colors.errorContainer, colors.onErrorContainer)
                    last == null -> StateMark(Icons.Outlined.Inventory2, colors.tertiaryContainer, colors.onTertiaryContainer)
                    onlyHere -> StateMark(Icons.Outlined.PhoneAndroid, colors.tertiaryContainer, colors.onTertiaryContainer)
                    else -> StateMark(Icons.Outlined.CheckCircle, colors.primaryContainer, colors.onPrimaryContainer)
                }
            }) {
                Text(if (failed) s.autoBackupFailed else last?.let(s::lastBackup) ?: s.noBackupYet, style = MaterialTheme.typography.titleMedium)
                // After a failure, what there still is to go back to comes first.
                if (failed) Text(last?.let(s::lastBackup) ?: s.noBackupYet, style = MaterialTheme.typography.bodyMedium)
                Text(
                    when {
                        failed -> s.autoBackupFailedHint((settings.backups.folder?.let(actions.folderName) ?: s.backupOwnFolder).replace("/", WHOLE_SLASH))
                        last == null -> s.noBackupYetHint
                        changed > 0 -> s.changedSince(changed)
                        library == null -> ""
                        library.locked > 0 -> s.lockedMayBeOut
                        else -> s.backedUpAll
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                if (onlyHere) Text(s.backupOnDevice, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                nextBackupIn(settings, library, s)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
            }
            if (failed) {
                // The two ways to mend it, then the way around it.
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TryAgain(actions, Modifier.fillMaxWidth())
                    OtherFolder(actions, s.chooseOtherFolder, Modifier.fillMaxWidth())
                    actions.onBackUp?.let { make -> TextButton(onClick = make, Modifier.fillMaxWidth()) { Text(s.backUpByHand) } }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    actions.onBackUp?.let { make -> Button(onClick = make) { Text(s.backUpEllipsis) } }
                    if (onlyHere) OtherFolder(actions, s.keepElsewhere)
                }
            }
        }
    }
}

/** Makes the automatic backup that failed again, at once. */
@Composable
private fun TryAgain(actions: SettingsActions, modifier: Modifier) {
    val s = SheafTheme.strings
    val make = actions.onBackUpNow ?: return
    val scope = rememberCoroutineScope()
    var trying by remember { mutableStateOf(false) }
    Button(
        modifier = modifier,
        enabled = !trying,
        onClick = {
            trying = true
            scope.launch {
                try {
                    make()
                } finally {
                    trying = false
                }
            }
        },
    ) { Text(if (trying) s.makingBackup else s.backUpNow) }
}

/** Another place for the automatic backups, where the one they had may be gone; the next one is made there at once. */
@Composable
private fun OtherFolder(actions: SettingsActions, words: String, modifier: Modifier = Modifier) {
    val pick = actions.pickSaveFolder ?: return
    val scope = rememberCoroutineScope()
    FilledTonalButton(modifier = modifier, onClick = {
        scope.launch { pick()?.let { picked -> actions.onChange { it.copy(backups = it.backups.copy(folder = picked, failed = false)) } } }
    }) { Text(words) }
}

/** What the privacy page is about, before its switches: where the notes are. */
@Composable
internal fun PrivacyHead(synced: Boolean) {
    val s = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    Marked({ StateMark(if (synced) Icons.Outlined.CloudSync else Icons.Outlined.PhoneAndroid, colors.primaryContainer, colors.onPrimaryContainer) }, Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
        Text(if (synced) s.notesGoToSync else s.notesStayHere, style = MaterialTheme.typography.titleMedium)
        Text(if (synced) s.onlyWhereYouSync else s.nothingLeaves, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

/** What the app's lock does and what it doesn't, for whoever asks. */
@Composable
internal fun LockFacts() {
    val s = SheafTheme.strings
    var open by rememberSaveable { mutableStateOf(false) }
    val turned by animateFloatAsState(if (open) 180f else 0f, label = "facts arrow")
    PageText(s.appLockLimit)
    TextButton(
        onClick = { open = !open },
        contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
        modifier = Modifier.semantics { stateDescription = if (open) s.expanded else s.collapsed },
    ) {
        Text(s.appLockAbout, modifier = Modifier.weight(1f, fill = false))
        Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(20.dp).graphicsLayer { rotationZ = turned })
    }
    AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Column { s.appLockFacts.forEach { PageText(it) } }
    }
}

/** The settings of the page of the bars, one for each of its parts, in the order of their names. */
private val BarSettings = listOf(Setting.DockParts, Setting.SidebarParts, Setting.WritingBar)

/**
 * The three bars someone can put together, one at a time: at the foot of a phone, at the side, and the one for writing.
 * Each has its own way back to how it came. A search that led to one of them opens it.
 */
@Composable
internal fun BarsPage(page: SettingsPage, settings: AppSettings, actions: SettingsActions, marked: Setting?, onMarkShown: () -> Unit, onBack: (() -> Unit)?) {
    val s = SheafTheme.strings
    val change = actions.onChange
    var part by rememberSaveable { mutableIntStateOf(BarSettings.indexOf(marked).coerceAtLeast(0)) }
    LaunchedEffect(marked) {
        val at = BarSettings.indexOf(marked)
        if (at >= 0) {
            part = at
            onMarkShown()
        }
    }
    val sample: @Composable () -> Unit = {
        when (BarSettings[part]) {
            Setting.DockParts -> DockStage(settings.dock)
            Setting.WritingBar -> EditorBarSample(settings.editorBar)
            // The side bar is as long as the page: its rows are what it looks like.
            else -> Unit
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The bar being put together stays in sight over what is dragged, where the window can spare it.
        val stays = maxHeight >= 420.dp * LocalDensity.current.fontScale
        BarredPage(
            page.title(s),
            onBack,
            icon = page.icon,
            badge = page.tones,
            above = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BoxWithConstraints {
                        // Their labels may shrink a little before they give way to shorter ones.
                        Segments((if (segmentsFit(maxWidth * 1.15f, s.barTabs)) s.barTabs else s.barTabsShort).mapIndexed { i, name -> i to name }, part) { part = it }
                    }
                    if (stays) sample()
                }
            },
        ) {
            if (!stays) sample()
            when (BarSettings[part]) {
                Setting.DockParts -> DockEditor(settings.dock, offers = { it != DockItem.Map || Experiment.NoteMap in settings.experiments }, onChange = { layout -> change { it.copy(dock = layout) } })
                Setting.SidebarParts -> SidebarEditor(settings.sidebar, onChange = { layout -> change { it.copy(sidebar = layout) } })
                else -> EditorBarParts(settings.editorBar, onChange = { layout -> change { it.copy(editorBar = layout) } }, sample = false)
            }
        }
    }
}
