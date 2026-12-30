// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedContent
import app.sheaf.core.designsystem.motion.animateFloatAsState
import androidx.compose.animation.core.snap
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.motion.fadeIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.luminance
import app.sheaf.core.designsystem.motion.PushPages
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.designsystem.AppIconLaunchSplash
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.NoDeviceLock
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.glassAvailable
import app.sheaf.core.designsystem.systemWeekStart
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.BuildSource
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.SaveTo
import app.sheaf.core.designsystem.frames.AppFigures
import app.sheaf.core.designsystem.frames.LocalFrameWatch
import androidx.compose.runtime.collectAsState
import app.sheaf.core.service.FeedbackKind
import app.sheaf.core.service.Makers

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
 *
 * [makers] is what this copy has to do with the people who make it. [onWrite] opens the page to write to them on, about a
 * part of the app, and [onThread] what was written before. [onLearn] makes the note that shows the app.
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
    /** Sync waits for the person to mend something, which is said at the top. */
    syncStuck: Boolean = false,
    onBackUp: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
    library: LibraryGlance? = null,
    autoBackupPlace: AutoBackupPlace? = null,
    onBackUpNow: (suspend () -> Unit)? = null,
    onTestSmoothness: (() -> Unit)? = null,
    onShareText: ((title: String, text: String) -> Unit)? = null,
    figures: AppFigures = AppFigures(),
    onRebuildSearch: (suspend () -> Int)? = null,
    makers: Makers = Makers(),
    onWrite: ((kind: FeedbackKind?, about: String?) -> Unit)? = null,
    onThread: (String) -> Unit = {},
    onLearn: (() -> Unit)? = null,
    onImportKeep: (() -> Unit)? = null,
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
        opening = figures.opening() != null,
        space = figures.space != null,
        cache = figures.clearCache != null,
        searchIndex = onRebuildSearch != null,
        developer = settings.developer || makers.build.trial,
        breaking = makers.breakIt != null,
        reports = makers.reports?.offered == true,
        feedback = makers.feedback != null && onWrite != null,
        shake = makers.canShake,
        updates = makers.updates != null,
        betas = makers.build.source != BuildSource.Preview,
        news = makers.news(SheafTheme.strings.language) != null,
        source = makers.build.sourceUrl.isNotEmpty(),
        policy = makers.build.privacyUrl.isNotEmpty(),
        donate = makers.build.donateUrl.isNotEmpty(),
        works = makers.works != null,
        learn = onLearn != null,
        keep = onImportKeep != null,
    )
    var launching by remember { mutableStateOf<AppIcon?>(null) }
    val actions = SettingsActions(onChange, onImport, onExport, onBackUp, onRestore, autoBackupPlace, onBackUpNow, pickSaveFolder, folderName, version, onRemindersAsked = { asked++ }, onTestSmoothness, onShareText, figures, onRebuildSearch, onPreviewLaunch = { launching = it }, makers, onWrite, onThread, onLearn, onImportKeep)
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
    val summary: (SettingsPage) -> String? = summaryOf(settings, dynamicColorAvailable, version, folderName, syncSummary, kept?.words, offer.feedback)
    val answered = makers.feedback?.threads?.collectAsState()?.value.orEmpty().any { it.unread }
    val hub: @Composable (SettingsPage?, (() -> Unit)?) -> Unit = { current, back ->
        SettingsHub(
            query = query,
            onQuery = { query = it },
            offer = offer,
            settings = settings,
            actions = actions,
            summary = summary,
            current = current,
            wanting = setOfNotNull(SettingsPage.Saving.takeIf { kept?.wants == true }, SettingsPage.Feedback.takeIf { answered }),
            scroll = hubScroll,
            onBack = back,
            attention = { library?.let { AttentionCard(it, settings, offer, actions, syncSummary.takeIf { syncStuck }) { hit -> show(hit.page, hit.setting) } } },
        ) { hit -> show(hit.page, hit.setting) }
    }
    val pageOf: @Composable (SettingsPage, (() -> Unit)?) -> Unit = { shown, back ->
        if (shown == SettingsPage.Sync) syncPage?.invoke(back) else Page(shown, settings, offer, actions, library, marked, { marked = null }, { show(it.page, it) }, back)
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
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        // Over the page before, which stays whole until it is covered: two that fade past each other blink.
                        AnimatedContent(current, transitionSpec = { fadeIn(tween(200)) togetherWith ExitTransition.KeepUntilTransitionsFinished }, label = "page") { Box(Modifier.fillMaxSize().windowGround()) { pageOf(it, null) } }
                    }
                }
                return@BoxWithConstraints
            }
            val progress = backProgress()
            // The hub has nowhere further to go inside settings, so a Back gesture on it leans the whole screen.
            val lean by animateFloatAsState(if (open == null) progress else 0f, if (progress > 0f) snap() else MaterialTheme.motionScheme.fastSpatialSpec(), label = "lean")
            PushPages(
                target = open,
                deeper = { _, to -> to != null },
                modifier = Modifier.graphicsLayer {
                    scaleX = 1f - 0.06f * lean
                    scaleY = scaleX
                },
                dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
                back = progress,
                under = null,
            ) { shown ->
                Box(Modifier.fillMaxSize().windowGround()) { if (shown == null) hub(null, onBack) else pageOf(shown) { show(null) } }
            }
        }
        launching?.let { icon -> AppIconLaunchSplash(icon, onFinished = { launching = null }) }
    }
}

/** From here a pane holds the hub and a page side by side, with room for both. */
private val SideBySideFrom = 840.dp
private val HubWidth = 340.dp

@Composable
private fun summaryOf(
    settings: AppSettings,
    dynamicColorAvailable: Boolean,
    version: String,
    folderName: (String) -> String,
    syncSummary: String?,
    kept: String?,
    feedback: Boolean,
): (SettingsPage) -> String? {
    val strings = SheafTheme.strings
    val week = systemWeekStart()
    return { page -> pageSummary(page, settings, strings, dynamicColorAvailable, week, version, folderName, syncSummary, kept, feedback) }
}

/** The setting of [page] that was changed last while it is open; null until one is. */
@Composable
private fun lastTouched(page: SettingsPage, settings: AppSettings): Setting? {
    var touched by remember(page) { mutableStateOf<Setting?>(null) }
    var before by remember(page) { mutableStateOf(settings) }
    LaunchedEffect(page, settings) {
        changedOn(page, before, settings)?.let { touched = it }
        before = settings
    }
    return touched
}

@Composable
private fun Page(page: SettingsPage, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, library: LibraryGlance?, marked: Setting?, onMarkShown: () -> Unit, onGo: (Setting) -> Unit, onBack: (() -> Unit)?) {
    if (page == SettingsPage.Sidebar) return BarsPage(page, settings, actions, marked, onMarkShown, onBack)
    val content: @Composable ColumnScope.() -> Unit = { SettingsPageContent(page, settings, offer, actions, library, marked, onMarkShown, onGo) }
    val title = page.title(SheafTheme.strings)
    val part = page.sample ?: return BarredPage(title, onBack, icon = page.icon, badge = page.tones, content = content)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The sample stays in sight, small, while the settings under it are changed; a short window can't spare even that.
        val stays = maxHeight >= 420.dp * LocalDensity.current.fontScale
        val touched = lastTouched(page, settings)
        val look = SampleLook(settings, wallpaper = offer.dynamicColor && settings.dynamicColor, part, touched)
        BarredPage(title, onBack, icon = page.icon, badge = page.tones, sample = look.takeIf { stays }) {
            if (!stays) Box(Modifier.fillMaxWidth().height(SampleHeight)) { LookSample(look) }
            content()
        }
    }
}
