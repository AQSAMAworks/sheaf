// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import app.sheaf.core.designsystem.motion.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.slideInHorizontally
import app.sheaf.core.designsystem.motion.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.designsystem.AppIconLaunchSplash
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.NoDeviceLock
import app.sheaf.core.designsystem.SelectedInk
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.frames.LocalFrameWatch
import app.sheaf.core.designsystem.frames.StorageSnapshot
import app.sheaf.core.designsystem.glassAvailable
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.systemWeekStart
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.SaveTo
import kotlinx.coroutines.launch

/**
 * Settings: a hub with a search over every setting and a row for each page with its present state, and the pages
 * themselves. Each change is stored at once.
 *
 * [page] is the open page, or null for the hub; it belongs to the caller's route, so it survives rotation and the end
 * of the process, and [onPage] asks to change it. [onBack] leaves settings (null when they sit beside the list). Where
 * there is room for both, the hub stays beside the page and [page] null shows the first one.
 *
 * [backProgress] is how far a Back gesture has come (0 when there is none): the page follows it towards the hub.
 *
 * [dynamicColorAvailable] shows the wallpaper colour switch; [onImport] and [onExport] start the platform's import and
 * export. [pickSaveFolder] asks for a folder to save into and [folderName] says one's name. [syncPage] is the page for
 * syncing, with [syncSummary] on its row; without it the row is hidden. [onBackUp] and [onRestore] start making a backup
 * and taking one back; without them neither is offered. [library] is what the hub's first card says of the notes.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: (() -> Unit)?,
    dynamicColorAvailable: Boolean,
    onImport: () -> Unit,
    onExport: (() -> Unit)?,
    version: String,
    page: SettingsPage?,
    onPage: (SettingsPage?) -> Unit,
    modifier: Modifier = Modifier,
    backProgress: () -> Float = { 0f },
    pickSaveFolder: (suspend () -> String?)? = null,
    folderName: (String) -> String = ::lastFolder,
    syncPage: (@Composable (onBack: (() -> Unit)?) -> Unit)? = null,
    syncSummary: String? = null,
    onBackUp: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
    library: LibraryGlance? = null,
    autoBackupPlace: AutoBackupPlace? = null,
    onBackUpNow: (suspend () -> Unit)? = null,
    onTestSmoothness: (() -> Unit)? = null,
    onShareText: ((title: String, text: String) -> Unit)? = null,
    onRebuildSearchIndex: (suspend () -> Int)? = null,
    storageInfo: (suspend () -> StorageSnapshot)? = null,
    clearCache: (suspend () -> Long)? = null,
) {
    val reminders = LocalReminders.current
    // What the system says about notifications can change while the app is away, or from the row that asks.
    var asked by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        asked++
        onPauseOrDispose { }
    }
    val remindersOff = remember(asked, reminders) { reminders != null && reminders.available && !reminders.allowed }
    val frames = LocalFrameWatch.current?.source
    val offer = SettingsOffer(
        dynamicColor = dynamicColorAvailable,
        lock = LocalDeviceLock.current !== NoDeviceLock,
        sync = syncPage != null,
        export = onExport != null,
        backups = onBackUp != null,
        autoBackups = autoBackupPlace != null,
        autoBackupsOn = settings.backups.on,
        backupClock = settings.backups.every != BackupRhythm.Off,
        saveFolder = settings.saveTo == SaveTo.Folder && pickSaveFolder != null,
        remindersOff = remindersOff,
        glass = glassAvailable,
        glassOn = Experiment.LiquidGlass in settings.experiments,
        fontChosen = settings.fontChosen,
        frames = frames != null && onTestSmoothness != null,
        fullRate = frames?.canAskForFastest == true,
        storage = storageInfo != null,
        rebuildSearch = onRebuildSearchIndex != null,
        clearCache = clearCache != null,
    )
    var launching by remember { mutableStateOf<AppIcon?>(null) }
    val actions = SettingsActions(
        onChange = onChange,
        onImport = onImport,
        onExport = onExport,
        onBackUp = onBackUp,
        onRestore = onRestore,
        autoBackupPlace = autoBackupPlace,
        onBackUpNow = onBackUpNow,
        pickSaveFolder = pickSaveFolder,
        folderName = folderName,
        version = version,
        onRemindersAsked = { asked++ },
        onTestSmoothness = onTestSmoothness,
        onShareText = onShareText,
        onPreviewLaunch = { launching = it },
        onRebuildSearchIndex = onRebuildSearchIndex,
        onStorageInfo = storageInfo,
        onClearCache = clearCache,
    )
    var query by rememberSaveable { mutableStateOf("") }
    var marked by remember { mutableStateOf<Setting?>(null) }
    // A page saved by a version, or on a device, that had it.
    val open = page?.takeIf(offer::has)

    val keys = remember { FocusRequester() }

    fun show(next: SettingsPage?, mark: Setting? = null) {
        marked = mark
        // The row or field that was used is about to go. Its focus stays here, so Esc is still heard and the keyboard
        // goes away.
        runCatching { keys.requestFocus() }
        onPage(next)
    }

    // Kept here, so the hub is where it was after a visit to a page.
    val hubScroll = rememberScrollState()
    val kept = library?.let { safekeeping(it, settings, offer, SheafTheme.strings, settings.lastBackupIn(SheafTheme.strings)) }
    val summary: (SettingsPage) -> String? = summaryOf(settings, dynamicColorAvailable, version, folderName, syncSummary, kept?.words)
    val hub: @Composable (SettingsPage?, (() -> Unit)?) -> Unit = { current, back ->
        Hub(
            query = query,
            onQuery = { query = it },
            offer = offer,
            settings = settings,
            actions = actions,
            summary = summary,
            current = current,
            wanting = if (kept?.wants == true) setOf(SettingsPage.Saving) else emptySet(),
            scroll = hubScroll,
            onBack = back,
            attention = { library?.let { AttentionCard(it, settings, offer, actions) { hit -> show(hit.page, hit.setting) } } },
        ) { hit -> show(hit.page, hit.setting) }
    }
    val pageOf: @Composable (SettingsPage, (() -> Unit)?) -> Unit = { shown, back ->
        if (shown == SettingsPage.Sync) syncPage?.invoke(back) else Page(shown, settings, offer, actions, library, marked, { marked = null }, back)
    }

    var sideBySide by remember { mutableStateOf(false) }

    Box(modifier) {
        BoxWithConstraints(
            Modifier.fillMaxSize().windowGround().onKeyEvent { event ->
                // Esc from anywhere inside: first the words searched for, then the page, then settings themselves.
                if (event.type != KeyEventType.KeyDown || event.key != Key.Escape) return@onKeyEvent false
                when {
                    query.isNotEmpty() && open == null -> query = ""
                    page != null && !sideBySide -> show(null)
                    onBack != null -> onBack()
                    else -> return@onKeyEvent false
                }
                true
            }.focusRequester(keys).focusable(),
        ) {
            sideBySide = maxWidth >= SideBySideFrom
            if (sideBySide) {
                Row(Modifier.fillMaxSize()) {
                    val current = open ?: SettingsPage.Appearance
                    Box(Modifier.width(HubWidth).fillMaxHeight()) { hub(current, onBack) }
                    Box(Modifier.weight(1f).fillMaxHeight()) { AnimatedContent(current, transitionSpec = { fadeIn(tween(180, 60)) togetherWith fadeOut(tween(80)) }, label = "page") { pageOf(it, null) } }
                }
                return@BoxWithConstraints
            }
            val towards = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
            val seek = remember { SeekableTransitionState(open) }
            val progress = backProgress()
            LaunchedEffect(open, progress) {
                when {
                    // Under a Back gesture the page goes part of the way and waits; letting go finishes or takes it back.
                    open != null && progress > 0f -> seek.seekTo(progress * BACK_REACH, targetState = null)
                    seek.currentState != open -> seek.animateTo(open)
                    // Taken back: the way it came. Animating to the page it never left would play its entrance again.
                    else -> {
                        val from = seek.fraction
                        if (from > 0f) animate(from, 0f, animationSpec = tween((from * SLIDE_MS).toInt())) { at, _ -> launch { if (at > 0f) seek.seekTo(at) } }
                        seek.snapTo(open)
                    }
                }
            }
            val lean by animateFloatAsState(if (open == null) progress else 0f, if (progress > 0f) snap() else MaterialTheme.motionScheme.fastSpatialSpec(), label = "lean")
            rememberTransition(seek, label = "settings").AnimatedContent(
                // The hub has nowhere further to go inside settings, so a Back gesture on it leans the whole screen.
                modifier = Modifier.graphicsLayer {
                    scaleX = 1f - 0.06f * lean
                    scaleY = scaleX
                },
                transitionSpec = {
                    val deeper = if (targetState != null) towards else -towards
                    val slide = tween<IntOffset>(SLIDE_MS)
                    (slideInHorizontally(slide) { deeper * it / 4 } + fadeIn(tween(200, 60))) togetherWith
                        (slideOutHorizontally(slide) { -deeper * it / 4 } + fadeOut(tween(140)))
                },
            ) { shown ->
                if (shown == null) hub(null, onBack) else pageOf(shown) { show(null) }
            }
        }
        launching?.let { icon -> AppIconLaunchSplash(icon, onFinished = { launching = null }) }
    }
}

/** From here a pane holds the hub and a page side by side, with room for both. */
private val SideBySideFrom = 840.dp
private val HubWidth = 340.dp

/** How much of the way to the hub a whole Back gesture takes the page before it is let go. */
private const val BACK_REACH = 0.4f

/** How long a page takes to slide to or from the hub. */
private const val SLIDE_MS = 280

@Composable
private fun summaryOf(
    settings: AppSettings,
    dynamicColorAvailable: Boolean,
    version: String,
    folderName: (String) -> String,
    syncSummary: String?,
    kept: String?,
): (SettingsPage) -> String? {
    val strings = SheafTheme.strings
    val week = systemWeekStart()
    return { page -> pageSummary(page, settings, strings, dynamicColorAvailable, week, version, folderName, syncSummary, kept) }
}

/**
 * One answer of the search: where it is and what it is set to now. What is only on or off is changed here, and what
 * starts something (it asks before doing anything) starts here; the rest opens its page.
 */
@Composable
private fun HitRow(index: Int, count: Int, hit: SettingHit, settings: AppSettings, actions: SettingsActions, summary: (SettingsPage) -> String?, onOpen: () -> Unit) {
    val strings = SheafTheme.strings
    val setting = hit.setting ?: return HubRow(index, count, hit.page.icon, hit.page.title(strings), summary(hit.page), onClick = onOpen)
    val title = setting.title(strings)
    val onOff = setting.onOff
    HubRow(
        index,
        count,
        hit.page.icon,
        title,
        listOfNotNull(hit.page.title(strings), setting.value(settings, strings, systemWeekStart(), actions.folderName)).joinToString(" · "),
        trailing = onOff?.let {
            {
                Switch(
                    checked = it.isOn(settings),
                    onCheckedChange = { on -> actions.onChange { now -> it.turn(now, on) } },
                    modifier = Modifier.semantics { contentDescription = title },
                )
            }
        },
        onClick = when (setting) {
            Setting.BackUp -> actions.onBackUp
            Setting.Restore -> actions.onRestore
            Setting.Import -> actions.onImport
            Setting.Export -> actions.onExport
            Setting.TestSmoothness -> actions.onTestSmoothness
            else -> null
        } ?: onOpen,
    )
}

/** The hub's cards: how the app looks and writes, where the notes go, and the rest. */
private val HubCards = listOf(
    listOf(SettingsPage.Appearance, SettingsPage.Icon, SettingsPage.Sidebar, SettingsPage.Notes, SettingsPage.Time),
    listOf(SettingsPage.Sync, SettingsPage.Saving, SettingsPage.Privacy),
    listOf(SettingsPage.Experiments, SettingsPage.Smoothness, SettingsPage.About),
)

private val SettingsPage.icon: ImageVector
    get() = when (this) {
        SettingsPage.Appearance -> Icons.Outlined.Palette
        SettingsPage.Icon -> Icons.Outlined.Apps
        SettingsPage.Sidebar -> Icons.Outlined.DashboardCustomize
        SettingsPage.Notes -> Icons.Outlined.EditNote
        SettingsPage.Time -> Icons.Outlined.Public
        SettingsPage.Sync -> Icons.Outlined.Sync
        SettingsPage.Saving -> Icons.Outlined.SaveAlt
        SettingsPage.Privacy -> Icons.Outlined.Shield
        SettingsPage.Experiments -> Icons.Outlined.Science
        SettingsPage.Smoothness -> Icons.Outlined.Code
        SettingsPage.About -> Icons.Outlined.Info
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Hub(
    query: String,
    onQuery: (String) -> Unit,
    offer: SettingsOffer,
    settings: AppSettings,
    actions: SettingsActions,
    summary: (SettingsPage) -> String?,
    current: SettingsPage?,
    /** Pages with something in them that could do with the person's attention. */
    wanting: Set<SettingsPage>,
    scroll: ScrollState,
    onBack: (() -> Unit)?,
    attention: @Composable () -> Unit,
    onHit: (SettingHit) -> Unit,
) {
    val strings = SheafTheme.strings
    val hits = remember(query, strings, offer) { searchSettings(query, strings, offer) }
    BarredPage(
        strings.settings,
        onBack,
        icon = Icons.Outlined.Settings,
        position = scroll,
        above = {
            GlassSurface(CircleShape, SheafTheme.extras.searchBar, Modifier.fillMaxWidth().padding(vertical = if (glassChosen) 0.dp else 4.dp), elevation = 0.dp) {
                SearchBarDefaults.InputField(
                    query = query,
                    onQueryChange = onQuery,
                    onSearch = { hits.firstOrNull()?.let(onHit) },
                    expanded = false,
                    onExpandedChange = {},
                    placeholder = { Text(strings.searchSettings, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    // Large text on a small phone needs the room for the hint while there is nothing to clear.
                    trailingIcon = if (query.isEmpty()) null else ({
                        IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, contentDescription = strings.clear) }
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        when {
            query.isBlank() -> {
                attention()
                HubCards.map { it.filter(offer::has) }.filter { it.isNotEmpty() }.forEach { card ->
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                        card.forEachIndexed { i, page ->
                            HubRow(
                                i,
                                card.size,
                                page.icon,
                                page.title(strings),
                                summary(page),
                                selected = page == current,
                                trailing = if (page in wanting) ({ WantsDot() }) else null,
                            ) { onHit(SettingHit(page, null)) }
                        }
                    }
                }
            }
            hits.isEmpty() -> Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(strings.noSettingFound(query.trim()), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(
                    strings.noSettingFoundHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            else -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                hits.forEachIndexed { i, hit -> HitRow(i, hits.size, hit, settings, actions, summary) { onHit(hit) } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HubRow(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    supporting: String?,
    selected: Boolean = false,
    /** It could do with the person's attention. */
    wants: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    SelectedInk(selected) {
        SegmentedListItem(
            selected = selected,
            onClick = onClick,
            shapes = paneShapes(index, count),
            colors = paneColors(),
            modifier = Modifier.squish().paneRim(index, count),
            leadingContent = {
                val colors = MaterialTheme.colorScheme
                Surface(
                    Modifier.size(40.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) colors.primary else if (wants) colors.tertiaryContainer else colors.secondaryContainer,
                    contentColor = if (selected) colors.onPrimary else if (wants) colors.onTertiaryContainer else colors.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp)) }
                }
            },
            supportingContent = supporting?.let { { Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis) } },
            trailingContent = trailing,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** A small mark at the end of a row whose words say what it is about. */
@Composable
private fun WantsDot() = Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.tertiary, CircleShape))

@Composable
private fun Page(page: SettingsPage, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, library: LibraryGlance?, marked: Setting?, onMarkShown: () -> Unit, onBack: (() -> Unit)?) {
    val content: @Composable ColumnScope.() -> Unit = { SettingsPageContent(page, settings, offer, actions, library, marked, onMarkShown) }
    if (page != SettingsPage.Appearance) return BarredPage(page.title(SheafTheme.strings), onBack, icon = page.icon, content = content)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val collapsePx = with(density) { 36.dp.roundToPx() }
    val recollapsePx = with(density) { 120.dp.roundToPx() }
    var manualCollapsed by remember { mutableStateOf<Boolean?>(null) }
    var manualAnchor by remember { mutableIntStateOf(0) }
    LaunchedEffect(scroll, recollapsePx) {
        snapshotFlow { scroll.value }.collect { offset ->
            when {
                // Returning to the top naturally restores auto-expand if the user had manually expanded down below.
                offset <= 8 && manualCollapsed == false -> manualCollapsed = null
                // If manually expanded while scrolled, re-collapse once the user scrolls noticeably further down.
                manualCollapsed == false && offset - manualAnchor > recollapsePx -> manualCollapsed = null
            }
        }
    }
    val autoCollapsed by remember(scroll, collapsePx) { derivedStateOf { scroll.value > collapsePx } }
    val sampleCollapsed = manualCollapsed ?: autoCollapsed
    val toggleSample: () -> Unit = {
        manualCollapsed = !sampleCollapsed
        manualAnchor = scroll.value
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Because the preview collapses into a slim live bar on scroll, it can stay handy on almost every screen height.
        val stays = maxHeight >= 400.dp * density.fontScale
        BarredPage(
            page.title(SheafTheme.strings),
            onBack,
            icon = page.icon,
            position = scroll,
            above = if (stays) {
                {
                    LookSample(
                        settings = settings,
                        collapsed = sampleCollapsed,
                        onToggleCollapsed = toggleSample,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                    )
                }
            } else {
                null
            },
        ) {
            if (!stays) {
                LookSample(
                    settings = settings,
                    collapsed = sampleCollapsed,
                    onToggleCollapsed = toggleSample,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            content()
        }
    }
}
