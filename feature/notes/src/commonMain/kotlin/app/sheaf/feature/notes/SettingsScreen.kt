// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.RadioButton
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.AnimatedAppIcon
import app.sheaf.core.designsystem.AppIconArtwork
import app.sheaf.core.designsystem.AppIconLaunchSplash
import app.sheaf.core.designsystem.AppIconMask
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.sheafColorScheme
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppIconCollection
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.ThemeMode

/**
 * Every setting on one scrolling page, grouped: appearance, notes, deleted notes, data and about. Each change is
 * stored at once. [onBack] shows a back button (null when the page sits beside the list). [dynamicColorAvailable]
 * shows the wallpaper colour switch; [onImport] and [onExport] start the platform's import and export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: (() -> Unit)?,
    dynamicColorAvailable: Boolean,
    onImport: () -> Unit,
    onExport: (() -> Unit)?,
    version: String,
    modifier: Modifier = Modifier,
) {
    val strings = SheafTheme.strings
    // One small bar, the title beside the back arrow: no empty band above a large title. It tints as the page
    // scrolls under it.
    val scroll = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    var launchPreview by remember { mutableStateOf<AppIcon?>(null) }
    Box(modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
            containerColor = SheafTheme.extras.ground,
            contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
            topBar = {
                TopAppBar(
                    title = { Text(strings.settings, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back) }
                        }
                    },
                    scrollBehavior = scroll,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = SheafTheme.extras.ground,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                // Every choice row sees every row's labels, so they all stay segmented or all stack together.
                val choiceSets = listOf(themeOptions(strings), paperOptions(strings), languageOptions(strings), newNoteOptions(strings), layoutOptions(strings))
                    .map { options -> options.map { it.second } }
                CompositionLocalProvider(LocalChoiceSets provides choiceSets) {
                    LazyColumn(
                        Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                    ) {
                        appearance(settings, onChange, dynamicColorAvailable, onPreviewLaunch = { launchPreview = it })
                        notesGroup(settings, onChange)
                        deletedGroup(settings, onChange)
                        dataGroup(onImport, onExport)
                        aboutGroup(version)
                    }
                }
            }
        }
        launchPreview?.let { icon ->
            AppIconLaunchSplash(icon = icon, onFinished = { launchPreview = null })
        }
    }
}

private fun LazyListScope.appearance(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    dynamicAvailable: Boolean,
    onPreviewLaunch: (AppIcon) -> Unit,
) {
    item(key = "h:appearance") { GroupTitle(SheafTheme.strings.appearance) }
    val rows = buildList<@Composable (Int, Int) -> Unit> {
        add { i, n ->
            val s = SheafTheme.strings
            ChoiceRow(i, n, Icons.Outlined.DarkMode, s.theme, themeOptions(s), settings.theme) { v ->
                onChange { it.copy(theme = v) }
            }
        }
        if (dynamicAvailable) {
            add { i, n ->
                val s = SheafTheme.strings
                SwitchRow(i, n, Icons.Outlined.Wallpaper, s.dynamicColor, s.dynamicColorHint, settings.dynamicColor) { v -> onChange { it.copy(dynamicColor = v) } }
            }
        }
        add { i, n -> AccentRow(i, n, settings, enabled = !(dynamicAvailable && settings.dynamicColor), onChange) }
        add { i, n ->
            val s = SheafTheme.strings
            SwitchRow(i, n, Icons.Outlined.Contrast, s.pureBlack, s.pureBlackHint, settings.pureBlack) { v -> onChange { it.copy(pureBlack = v) } }
        }
        add { i, n -> AppIconRow(i, n, settings, onChange, onPreviewLaunch) }
        add { i, n ->
            val s = SheafTheme.strings
            SwitchRow(i, n, Icons.Rounded.AutoAwesome, s.appIconLaunchAnimation, s.appIconLaunchAnimationHint, settings.launchAnimation) { v ->
                onChange { it.copy(launchAnimation = v) }
            }
        }
        add { i, n -> TextSizeRow(i, n, settings, onChange) }
        add { i, n ->
            val s = SheafTheme.strings
            SwitchRow(i, n, Icons.Rounded.Vibration, s.haptics, s.hapticsHint, settings.haptics) { v -> onChange { it.copy(haptics = v) } }
        }
        add { i, n ->
            val s = SheafTheme.strings
            ChoiceRow(i, n, Icons.Outlined.Texture, s.paper, paperOptions(s), settings.paper) { v ->
                onChange { it.copy(paper = v) }
            }
        }
        add { i, n ->
            val s = SheafTheme.strings
            ChoiceRow(
                i,
                n,
                Icons.Outlined.Language,
                s.languageSetting,
                languageOptions(s),
                settings.language,
            ) { v -> onChange { it.copy(language = v) } }
        }
    }
    groupItems("appearance", rows)
}

private fun LazyListScope.notesGroup(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    item(key = "h:notes") { GroupTitle(SheafTheme.strings.notes) }
    groupItems(
        "notes",
        listOf(
            { i, n ->
                val s = SheafTheme.strings
                ChoiceRow(
                    i, n, Icons.Outlined.Title, s.newNotesStartWith,
                    newNoteOptions(s),
                    settings.newNoteStartsWith,
                ) { v -> onChange { it.copy(newNoteStartsWith = v) } }
            },
            { i, n ->
                val s = SheafTheme.strings
                MenuRow(
                    i, n, Icons.AutoMirrored.Outlined.Sort, s.sortBy,
                    listOf(NoteSort.Edited to s.sortEdited, NoteSort.Created to s.sortCreated, NoteSort.Title to s.sortTitle),
                    settings.sort,
                ) { v -> onChange { it.copy(sort = v) } }
            },
            { i, n ->
                val s = SheafTheme.strings
                SwitchRow(i, n, Icons.Outlined.CalendarMonth, s.groupByDate, null, settings.groupByDate) { v -> onChange { it.copy(groupByDate = v) } }
            },
            { i, n ->
                val s = SheafTheme.strings
                SwitchRow(i, n, Icons.Outlined.ShortText, s.showPreviews, null, settings.showPreviews) { v -> onChange { it.copy(showPreviews = v) } }
            },
            { i, n ->
                val s = SheafTheme.strings
                ChoiceRow(i, n, Icons.Outlined.GridView, s.defaultView, layoutOptions(s), settings.defaultView) { v ->
                    onChange { it.copy(defaultView = v) }
                }
            },
            { i, n ->
                val s = SheafTheme.strings
                SwitchRow(i, n, Icons.Outlined.Checklist, s.checkedToBottom, null, settings.checkedToBottom) { v -> onChange { it.copy(checkedToBottom = v) } }
            },
            { i, n ->
                val s = SheafTheme.strings
                SwitchRow(i, n, Icons.Outlined.Calculate, s.workOutSums, s.workOutSumsHint, settings.workOutSums) { v -> onChange { it.copy(workOutSums = v) } }
            },
        ),
    )
}

private fun themeOptions(s: SheafStrings) = listOf(ThemeMode.System to s.themeSystem, ThemeMode.Light to s.themeLight, ThemeMode.Dark to s.themeDark)

private fun paperOptions(s: SheafStrings) = listOf(PaperStyle.Plain to s.paperPlain, PaperStyle.Lines to s.paperLines, PaperStyle.Grid to s.paperGrid)

/** Each language by its own name, so it can be found whatever the app is showing now. */
private fun languageOptions(s: SheafStrings) = listOf(AppLanguage.System to s.languageSystem, AppLanguage.English to "English", AppLanguage.Arabic to "العربية")

private fun newNoteOptions(s: SheafStrings) =
    listOf(NewNoteStyle.Title to s.startWithTitle, NewNoteStyle.Heading to s.startWithHeading, NewNoteStyle.Body to s.startWithBody)

private fun layoutOptions(s: SheafStrings) = listOf(LibraryLayout.List to s.layoutList, LibraryLayout.Gallery to s.layoutGallery)

/** The labels of every choice row on the page, so the rows decide together whether to stack. */
private val LocalChoiceSets = staticCompositionLocalOf<List<List<String>>> { emptyList() }

private val TrashChoices = listOf(7, 30, 60, 0)

private fun LazyListScope.deletedGroup(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    item(key = "h:deleted") { GroupTitle(SheafTheme.strings.deletedNotes) }
    groupItems(
        "deleted",
        listOf(
            { i, n ->
                val s = SheafTheme.strings
                val choices = (TrashChoices + settings.trashDays).distinct().map { days -> days to if (days == 0) s.keepForever else s.keepDays(days) }
                MenuRow(i, n, Icons.Outlined.DeleteSweep, s.keepDeletedFor, choices, settings.trashDays) { v -> onChange { it.copy(trashDays = v) } }
            },
            { i, n ->
                val s = SheafTheme.strings
                SwitchRow(i, n, Icons.Outlined.VerifiedUser, s.confirmDelete, s.confirmDeleteHint, settings.confirmDelete) { v -> onChange { it.copy(confirmDelete = v) } }
            },
        ),
    )
}

private fun LazyListScope.dataGroup(onImport: () -> Unit, onExport: (() -> Unit)?) {
    item(key = "h:data") { GroupTitle(SheafTheme.strings.dataSection) }
    groupItems(
        "data",
        listOfNotNull<@Composable (Int, Int) -> Unit>(
            { i, n -> ActionRow(i, n, Icons.Outlined.FileDownload, SheafTheme.strings.importMarkdownEllipsis, null, onImport) },
            onExport?.let { export -> { i, n -> ActionRow(i, n, Icons.Outlined.FileUpload, SheafTheme.strings.exportAllEllipsis, null, export) } },
        ),
    )
}

private fun LazyListScope.aboutGroup(version: String) {
    item(key = "h:about") { GroupTitle(SheafTheme.strings.about) }
    groupItems(
        "about",
        listOf(
            { i, n ->
                val s = SheafTheme.strings
                ActionRow(i, n, Icons.Outlined.Info, s.appName, if (version.isBlank()) s.aboutTagline else s.version(version) + "\n" + s.aboutTagline, null)
            },
            { i, n -> ActionRow(i, n, Icons.Outlined.Gavel, SheafTheme.strings.licence, "GPL-3.0-or-later", null) },
        ),
    )
}

private fun LazyListScope.groupItems(group: String, rows: List<@Composable (Int, Int) -> Unit>) {
    rows.forEachIndexed { index, row ->
        item(key = "$group:$index") {
            Box(Modifier.padding(bottom = if (index < rows.lastIndex) SegmentGap else 0.dp)) { row(index, rows.size) }
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingRow(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val leading: @Composable () -> Unit = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    val headline: @Composable () -> Unit = { Text(title) }
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = segmentShapes(index, count),
            colors = rowColors(),
            modifier = modifier,
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = trailing,
            content = headline,
        )
    } else {
        SegmentedListItem(
            shapes = segmentShapes(index, count),
            colors = rowColors(),
            modifier = modifier,
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = trailing,
            content = headline,
        )
    }
}

@Composable
private fun SwitchRow(index: Int, count: Int, icon: ImageVector, title: String, hint: String?, checked: Boolean, onChecked: (Boolean) -> Unit) {
    SettingRow(
        index,
        count,
        icon,
        title,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChecked),
        supporting = hint?.let { { Text(it) } },
        trailing = { Switch(checked = checked, onCheckedChange = null) },
    )
}

@Composable
private fun ActionRow(index: Int, count: Int, icon: ImageVector, title: String, hint: String?, onClick: (() -> Unit)?) {
    SettingRow(index, count, icon, title, supporting = hint?.let { { Text(it) } }, onClick = onClick)
}

/**
 * A setting with a few short choices, as connected segmented buttons under its name. The buttons take the row's
 * whole width, from under the icon to the end, and drop the check mark when each would be narrower than 96dp.
 * When a label still wouldn't fit whole in its button (a 320dp phone with a large font, a long translation), the
 * choices stack as a list of radio buttons instead, so no label is ever cut. The rows decide together: when any
 * choice row on the page would stack, they all do, so Theme and Language never look like two different controls.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> ChoiceRow(index: Int, count: Int, icon: ImageVector, title: String, options: List<Pair<T, String>>, current: T, onPick: (T) -> Unit) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    SegmentedListItem(
        shapes = segmentShapes(index, count),
        colors = rowColors(),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(title)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                val fitsOnPage = (LocalChoiceSets.current + listOf(options.map { it.second })).map { labels ->
                    segmentFit(maxWidth, labels.map { label -> with(density) { measurer.measure(label, labelStyle, maxLines = 1).size.width.toDp() } })
                }
                val fits = fitsOnPage.none { it == SegmentFit.Stack }
                // Every row shows the check mark, or none does.
                val roomy = fitsOnPage.all { it == SegmentFit.WithCheck }
                if (!fits) {
                    Column(Modifier.fillMaxWidth().selectableGroup()) {
                        options.forEach { (value, label) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .selectable(selected = value == current, role = Role.RadioButton) { onPick(value) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RadioButton(selected = value == current, onClick = null)
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    return@BoxWithConstraints
                }
                Row(
                    Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    options.forEachIndexed { i, (value, label) ->
                        val chosen = value == current
                        ToggleButton(
                            checked = chosen,
                            onCheckedChange = { onPick(value) },
                            shapes = when (i) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                            elevation = null,
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            // One of several, not an on and off switch, to a screen reader.
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                role = Role.RadioButton
                                selected = chosen
                            },
                        ) {
                            if (roomy && chosen) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                            }
                            Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** The room a segmented button keeps around its label: 10dp of padding each side, its gap and a little slack. */
private val SegmentPadding = 26.dp

/** The check mark a chosen segment shows before its label, with its gap. */
private val SegmentCheck = 26.dp

/** How a row of choices fits as segmented buttons: with the check mark, without it, or not at all (a radio list). */
internal enum class SegmentFit { WithCheck, NoCheck, Stack }

/**
 * Whether labels of [labelWidths] fit as segmented buttons sharing [rowWidth] evenly. The check mark shows only in
 * segments of 96dp and more that keep room for it; otherwise the labels are tried again without it before the row
 * gives up and stacks. Each test only gets easier as the row widens, so a row that fits on a small phone fits on
 * every wider screen too.
 */
internal fun segmentFit(rowWidth: Dp, labelWidths: List<Dp>): SegmentFit {
    val each = rowWidth / labelWidths.size
    val widest = labelWidths.maxOrNull() ?: 0.dp
    return when {
        each >= 96.dp && widest + SegmentPadding + SegmentCheck <= each -> SegmentFit.WithCheck
        widest + SegmentPadding <= each -> SegmentFit.NoCheck
        else -> SegmentFit.Stack
    }
}

/** A setting with more or longer choices: its value under its name, and a menu to change it. */
@Composable
private fun <T> MenuRow(index: Int, count: Int, icon: ImageVector, title: String, options: List<Pair<T, String>>, current: T, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SettingRow(
            index,
            count,
            icon,
            title,
            supporting = { Text(options.firstOrNull { it.first == current }?.second.orEmpty()) },
            onClick = { open = true },
        )
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        onPick(value)
                    },
                    trailingIcon = { if (value == current) Icon(Icons.Rounded.Check, contentDescription = SheafTheme.strings.current) },
                )
            }
        }
    }
}

/** The six accent seeds as round swatches; off while the wallpaper gives the colours. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentRow(index: Int, count: Int, settings: AppSettings, enabled: Boolean, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    val strings = SheafTheme.strings
    SettingRow(
        index,
        count,
        Icons.Outlined.Palette,
        strings.accentColor,
        supporting = {
            Column {
                if (!enabled) Text(strings.accentColorHint)
                // One row of six where it fits, else two even rows of three, never four and an orphaned two.
                // The 48dp touch targets already leave a 12dp gap between the visible circles.
                BoxWithConstraints {
                    FlowRow(
                        Modifier.padding(top = 4.dp),
                        maxItemsInEachRow = if (maxWidth >= 48.dp * AccentSeed.entries.size) AccentSeed.entries.size else (AccentSeed.entries.size + 1) / 2,
                    ) {
                        AccentSeed.entries.forEach { seed ->
                            val dark = MaterialTheme.colorScheme.surface.luminanceIsDark()
                            val swatch = remember(seed, dark) { sheafColorScheme(Color(seed.argb), dark) }
                            val chosen = seed == settings.accent
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton) { onChange { it.copy(accent = seed) } }
                                    .semantics {
                                        contentDescription = strings.accentNames[seed.ordinal]
                                        stateDescription = if (chosen) strings.selected else strings.notSelected
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (enabled) swatch.primaryContainer else swatch.primaryContainer.copy(alpha = 0.38f))
                                        .border(if (chosen) 3.dp else 0.dp, if (chosen) swatch.primary else Color.Transparent, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(Modifier.size(14.dp).clip(CircleShape).background(swatch.primary.copy(alpha = if (enabled) 1f else 0.38f)))
                                    if (chosen) Icon(Icons.Rounded.Check, contentDescription = null, tint = swatch.onPrimary, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

/**
 * The app's 40 icons: an interactive hero stage (drag for adaptive parallax, tap to replay its opening animation, or
 * preview the full-screen launch reveal), adaptive mask & themed monochrome preview toggles, collection filter chips,
 * and a responsive grid where every icon can be switched live.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AppIconRow(
    index: Int,
    count: Int,
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onPreviewLaunch: (AppIcon) -> Unit,
) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val current = settings.appIcon
    var selectedCollection by remember { mutableStateOf<AppIconCollection?>(null) }
    var previewMask by remember { mutableStateOf(AppIconMask.Squircle) }
    var replayKey by remember { mutableIntStateOf(0) }
    var dragTarget by remember { mutableStateOf(Offset.Zero) }
    val parallax by animateOffsetAsState(
        targetValue = dragTarget,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "icon parallax",
    )

    val visibleIcons = remember(selectedCollection) {
        if (selectedCollection == null) {
            AppIcon.entries.sortedBy {
                when (it.collection) {
                    AppIconCollection.Signature -> 0
                    AppIconCollection.Studio -> 1
                    AppIconCollection.Classic -> 2
                }
            }
        } else {
            AppIcon.entries.filter { it.collection == selectedCollection }
        }
    }
    val skill = current.skillTag
    val collectionBadge = when {
        skill != null -> strings.appIconCraftedWith(skill)
        current.collection == AppIconCollection.Signature -> strings.appIconSignature
        else -> strings.appIconClassic
    }
    val animationName = strings.appIconAnimationNames[current.animation.ordinal]

    SegmentedListItem(shapes = segmentShapes(index, count), colors = rowColors()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(strings.appIcon, modifier = Modifier.weight(1f))
                Text(
                    "${AppIcon.entries.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            // Interactive hero stage: drag for live adaptive parallax, tap to replay its opening animation.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AnimatedAppIcon(
                    icon = current,
                    mask = previewMask,
                    parallax = parallax,
                    replayKey = replayKey,
                    play = true,
                    modifier = Modifier
                        .size(88.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { dragTarget = Offset.Zero },
                                onDragCancel = { dragTarget = Offset.Zero },
                            ) { change, amount ->
                                change.consume()
                                dragTarget = Offset(
                                    x = (dragTarget.x + amount.x * 0.35f).coerceIn(-12f, 12f),
                                    y = (dragTarget.y + amount.y * 0.35f).coerceIn(-12f, 12f),
                                )
                            }
                        }
                        .clickable {
                            haptics.tick()
                            replayKey++
                        },
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(strings.appIconNames[current.ordinal], style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconMetaBadge(collectionBadge, primary = current.collection == AppIconCollection.Signature)
                        IconMetaBadge(animationName, primary = false)
                    }
                    // Always room for two lines, so the icons below don't jump from one choice to the next.
                    Text(
                        strings.appIconIdeas[current.ordinal],
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        minLines = 2,
                    )
                }
            }

            // Replay inline motion or open the full-screen launch animation preview.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssistChip(
                    onClick = {
                        haptics.tick()
                        replayKey++
                    },
                    label = { Text(strings.appIconReplay) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = {
                        haptics.tick()
                        onPreviewLaunch(current)
                    },
                    label = { Text(strings.appIconLaunchPreview) },
                    leadingIcon = { Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }

            // Adaptive launcher mask & Android 13+ themed monochrome preview selector.
            val maskOptions = listOf(
                AppIconMask.Squircle to strings.appIconShapeSquircle,
                AppIconMask.Circle to strings.appIconShapeCircle,
                AppIconMask.RoundedSquare to strings.appIconShapeRounded,
                AppIconMask.Monochrome to strings.appIconShapeMono,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(maskOptions, key = { it.first.name }) { (mask, label) ->
                    FilterChip(
                        selected = previewMask == mask,
                        onClick = {
                            haptics.tick()
                            previewMask = mask
                        },
                        label = { Text(label) },
                    )
                }
            }

            // Collection filter chips (All / Pure Creativity / Skill Studio / Classic).
            val collections = listOf(
                null to "${strings.appIconAll} (${AppIcon.entries.size})",
                AppIconCollection.Signature to "${strings.appIconSignature} (${AppIcon.entries.count { it.collection == AppIconCollection.Signature }})",
                AppIconCollection.Studio to "${strings.appIconStudio} (${AppIcon.entries.count { it.collection == AppIconCollection.Studio }})",
                AppIconCollection.Classic to "${strings.appIconClassic} (${AppIcon.entries.count { it.collection == AppIconCollection.Classic }})",
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(collections, key = { it.first?.name ?: "All" }) { (collection, label) ->
                    FilterChip(
                        selected = selectedCollection == collection,
                        onClick = {
                            haptics.tick()
                            selectedCollection = collection
                        },
                        label = { Text(label) },
                    )
                }
            }

            // Responsive adaptive grid: crisp 4..8 columns that never squish even with 40 icons.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = (maxWidth / AppIconCell).toInt().coerceIn(4, 8)
                val cell = minOf(maxWidth / columns, AppIconCell)
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    visibleIcons.chunked(columns).forEach { rowIcons ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            rowIcons.forEach { icon ->
                                AppIconChoice(
                                    icon = icon,
                                    mask = previewMask,
                                    chosen = icon == current,
                                    modifier = Modifier.size(cell),
                                ) {
                                    haptics.tick()
                                    onChange { it.copy(appIcon = icon) }
                                }
                            }
                            repeat(columns - rowIcons.size) { Spacer(Modifier.size(cell)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconMetaBadge(text: String, primary: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (primary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (primary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** The room each icon takes in the picker, its ring and its gap to the next included. */
private val AppIconCell = 64.dp

@Composable
private fun AppIconChoice(icon: AppIcon, mask: AppIconMask, chosen: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val strings = SheafTheme.strings
    val targetCorner = when {
        chosen -> 28
        mask == AppIconMask.RoundedSquare -> 22
        mask == AppIconMask.Squircle -> 34
        else -> 50
    }
    val corner by animateIntAsState(targetCorner, label = "icon corner")
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .padding(2.dp)
            .clip(shape)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onPick)
            .border(if (chosen) 3.dp else 0.dp, if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .padding(5.dp)
            .semantics {
                contentDescription = strings.appIconNames[icon.ordinal]
                stateDescription = if (chosen) strings.selected else strings.notSelected
            },
    ) {
        AppIconArtwork(icon = icon, mask = mask, shape = shape, modifier = Modifier.fillMaxSize())
    }
}

private fun Color.luminanceIsDark(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f

/**
 * Note text size as a four-step slider between a small and a large letter, with the chosen size's name, and a
 * sample paragraph that redraws at the size while the slider moves. Slider and sample take the row's whole width.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TextSizeRow(index: Int, count: Int, settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    val strings = SheafTheme.strings
    val sizes = TextSize.entries
    val at = sizes.indexOf(settings.textSize)
    val body = MaterialTheme.typography.bodyLarge
    SegmentedListItem(shapes = segmentShapes(index, count), colors = rowColors()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(strings.textSize, modifier = Modifier.weight(1f))
                Text(strings.textSizeNames[at], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(strings.textSizeGlyph, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
                Slider(
                    value = at.toFloat(),
                    onValueChange = { v -> onChange { it.copy(textSize = sizes[v.roundToInt().coerceIn(0, sizes.lastIndex)]) } },
                    valueRange = 0f..sizes.lastIndex.toFloat(),
                    steps = sizes.size - 2,
                    modifier = Modifier.weight(1f).semantics {
                        contentDescription = strings.textSize
                        stateDescription = strings.textSizeNames[at]
                    },
                )
                Text(strings.textSizeGlyph, fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
            }
            Text(
                strings.textSample,
                style = body.copy(fontSize = body.fontSize * settings.textSize.scale, lineHeight = body.lineHeight * settings.textSize.scale),
                color = MaterialTheme.colorScheme.onSurface,
                // A page of the row's own card, framed by a hairline: no darker slab in a dark theme.
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    .animateContentSize()
                    .padding(12.dp),
            )
        }
    }
}
