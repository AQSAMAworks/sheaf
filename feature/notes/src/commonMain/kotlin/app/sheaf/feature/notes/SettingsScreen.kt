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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sheaf.core.designsystem.FittedLabel
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.NoDeviceLock
import app.sheaf.core.designsystem.SelectedInk
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.glassAvailable
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.systemWeekStart
import androidx.compose.material.icons.outlined.Apps
import app.sheaf.core.designsystem.AppIconLaunchSplash
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppSettings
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
) {
    val reminders = LocalReminders.current
    // What the system says about notifications can change while the app is away, or from the row that asks.
    var asked by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        asked++
        onPauseOrDispose { }
    }
    val remindersOff = remember(asked, reminders) { reminders != null && reminders.available && !reminders.allowed }
    val offer = SettingsOffer(
        dynamicColor = dynamicColorAvailable,
        lock = LocalDeviceLock.current !== NoDeviceLock,
        sync = syncPage != null,
        export = onExport != null,
        backups = onBackUp != null,
        saveFolder = settings.saveTo == SaveTo.Folder && pickSaveFolder != null,
        remindersOff = remindersOff,
        glass = glassAvailable,
        glassOn = Experiment.LiquidGlass in settings.experiments,
    )
    var launching by remember { mutableStateOf<AppIcon?>(null) }
    val actions = SettingsActions(onChange, onImport, onExport, onBackUp, onRestore, pickSaveFolder, folderName, version, onRemindersAsked = { asked++ }, onPreviewLaunch = { launching = it })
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
    val summary: (SettingsPage) -> String? = summaryOf(settings, dynamicColorAvailable, version, folderName, syncSummary)
    val hub: @Composable (SettingsPage?, (() -> Unit)?) -> Unit = { current, back ->
        Hub(
            query = query,
            onQuery = { query = it },
            offer = offer,
            settings = settings,
            actions = actions,
            summary = summary,
            current = current,
            scroll = hubScroll,
            onBack = back,
            glance = { library?.let { GlanceCard(it, settings, offer, actions) { hit -> show(hit.page, hit.setting) } } },
        ) { hit -> show(hit.page, hit.setting) }
    }
    val pageOf: @Composable (SettingsPage, (() -> Unit)?) -> Unit = { shown, back ->
        if (shown == SettingsPage.Sync) syncPage?.invoke(back) else Page(shown, settings, offer, actions, marked, { marked = null }, back)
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
): (SettingsPage) -> String? {
    val strings = SheafTheme.strings
    val week = systemWeekStart()
    return { page -> pageSummary(page, settings, strings, dynamicColorAvailable, week, version, folderName, syncSummary) }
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
            else -> null
        } ?: onOpen,
    )
}

/** The hub's cards: how the app looks and writes, where the notes go, and the rest. */
private val HubCards = listOf(
    listOf(SettingsPage.Appearance, SettingsPage.Icon, SettingsPage.Sidebar, SettingsPage.Notes, SettingsPage.Time),
    listOf(SettingsPage.Sync, SettingsPage.Saving, SettingsPage.Privacy),
    listOf(SettingsPage.Experiments, SettingsPage.About),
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
    scroll: ScrollState,
    onBack: (() -> Unit)?,
    glance: @Composable () -> Unit,
    onHit: (SettingHit) -> Unit,
) {
    val strings = SheafTheme.strings
    val hits = remember(query, strings, offer) { searchSettings(query, strings, offer) }
    BarredPage(
        strings.settings,
        onBack,
        position = scroll,
        above = {
            Surface(shape = CircleShape, color = SheafTheme.extras.searchBar, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
                SearchBarDefaults.InputField(
                    query = query,
                    onQueryChange = onQuery,
                    onSearch = { hits.firstOrNull()?.let(onHit) },
                    expanded = false,
                    onExpandedChange = {},
                    placeholder = { Text(strings.searchSettings, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, contentDescription = strings.clear) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        when {
            query.isBlank() -> {
                glance()
                HubCards.map { it.filter(offer::has) }.filter { it.isNotEmpty() }.forEach { card ->
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                        card.forEachIndexed { i, page ->
                            HubRow(i, card.size, page.icon, page.title(strings), summary(page), selected = page == current) { onHit(SettingHit(page, null)) }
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
            shapes = segmentShapes(index, count),
            colors = rowColors(),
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

@Composable
private fun Page(page: SettingsPage, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, marked: Setting?, onMarkShown: () -> Unit, onBack: (() -> Unit)?) {
    val content: @Composable ColumnScope.() -> Unit = { SettingsPageContent(page, settings, offer, actions, marked, onMarkShown) }
    if (page != SettingsPage.Appearance) return BarredPage(page.title(SheafTheme.strings), onBack, content = content)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The sample stays in sight while the settings under it are changed; a short window can't spare the height.
        val stays = maxHeight >= 520.dp * LocalDensity.current.fontScale
        BarredPage(
            page.title(SheafTheme.strings),
            onBack,
            above = if (stays) ({ LookSample(settings, Modifier.padding(top = 4.dp, bottom = 8.dp)) }) else null,
        ) {
            if (!stays) LookSample(settings, Modifier.padding(top = 4.dp))
            content()
        }
    }
}

/** A page under a small bar, the title beside the back arrow: [above] stays put and [content] scrolls under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarredPage(title: String, onBack: (() -> Unit)?, position: ScrollState = rememberScrollState(), above: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    Scaffold(
        modifier = Modifier.windowGround().nestedScroll(scroll.nestedScrollConnection),
        containerColor = onWindowGround,
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
        topBar = {
            TopAppBar(
                // At the largest text a page's name gets smaller before it loses letters.
                title = { FittedLabel(title, LocalTextStyle.current, LocalContentColor.current, smallest = 16.sp) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = SheafTheme.strings.back) }
                    }
                },
                scrollBehavior = scroll,
                // It tints as the page scrolls under it, unless something that stays lies between them.
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = onWindowGround,
                    scrolledContainerColor = if (above == null) MaterialTheme.colorScheme.surfaceContainerHigh else onWindowGround,
                ),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            val column = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp)
            if (above != null) Box(column) { above() }
            // The scroll takes the whole width, so the wheel works beside the column too.
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(position), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(column.padding(bottom = 32.dp), content = content)
            }
        }
    }
}
