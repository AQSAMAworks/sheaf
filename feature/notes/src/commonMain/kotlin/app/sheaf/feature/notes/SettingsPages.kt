// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import app.sheaf.core.model.FileNaming
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.DragIndicator
import app.sheaf.core.designsystem.EditorBarSheet
import app.sheaf.core.designsystem.title
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.data.nextAt
import app.sheaf.core.designsystem.ExperimentWords
import app.sheaf.core.designsystem.frames.AppFigures
import app.sheaf.core.designsystem.glassRests
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.Reminders
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.systemWeekStart
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.SaveTo
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import app.sheaf.core.designsystem.frames.LocalFrameWatch
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.ShutterSpeed
import androidx.compose.material.icons.outlined.MonitorHeart
import app.sheaf.core.designsystem.family
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.TextFormat
import androidx.compose.material.icons.outlined.FormatPaint
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.ui.platform.LocalUriHandler
import app.sheaf.core.service.FeedbackKind
import app.sheaf.core.service.Makers

/** What the pages' rows act on. */
internal class SettingsActions(
    val onChange: ((AppSettings) -> AppSettings) -> Unit,
    val onImport: () -> Unit,
    val onExport: (() -> Unit)?,
    val onBackUp: (() -> Unit)?,
    val onRestore: (() -> Unit)?,
    val autoBackupPlace: AutoBackupPlace?,
    /** Makes an automatic backup at once, for when the last one didn't work. */
    val onBackUpNow: (suspend () -> Unit)?,
    val pickSaveFolder: (suspend () -> String?)?,
    val folderName: (String) -> String,
    val version: String,
    /** The system's say on reminders was changed from here, so what the pages offer may be different. */
    val onRemindersAsked: () -> Unit,
    /** Starts the test of how smoothly the app moves, which leaves settings and comes back. */
    val onTestSmoothness: (() -> Unit)?,
    /** Hands a text, under a title, to the platform's share sheet. */
    val onShareText: ((title: String, text: String) -> Unit)?,
    /** What the platform can say of the app itself. */
    val figures: AppFigures,
    /** Reads every note into the search index again, and returns how many there were. */
    val onRebuildSearch: (suspend () -> Int)?,
    /** Plays an icon's opening over the whole of settings. */
    val onPreviewLaunch: (AppIcon) -> Unit,
    val makers: Makers = Makers(),
    /** Opens the page to write to the makers on, about a part of the app if one is named. */
    val onWrite: ((kind: FeedbackKind?, about: String?) -> Unit)? = null,
    val onThread: (String) -> Unit = {},
    val onLearn: (() -> Unit)? = null,
    val onImportKeep: (() -> Unit)? = null,
)

/** Lets reminders through: asks where the system still lets an app ask, and opens its settings where it doesn't. */
internal suspend fun SettingsActions.askForReminders(reminders: Reminders?) {
    if (reminders?.allow() == false) reminders.openSettings()
    onRemindersAsked()
}

/** When everything was last backed up, as a list says it; null when it never was. */
internal fun AppSettings.lastBackupIn(s: SheafStrings): String? =
    lastBackup?.let { s.stamp(stamp(it, Clock.System.now().toEpochMilliseconds(), TimeZone.currentSystemDefault())) }

/** The cards of one page, top to bottom, as (title, settings). */
private fun cards(page: SettingsPage, s: SheafStrings): List<Pair<String?, List<Setting>>> = when (page) {
    SettingsPage.Appearance -> listOf(
        s.groupColors to listOf(Setting.Theme, Setting.DynamicColor, Setting.Accent, Setting.PureBlack),
        s.groupPage to listOf(Setting.Font, Setting.ArabicFont, Setting.LatinFont, Setting.FontEverywhere, Setting.TextSize, Setting.Paper),
        s.groupTouch to listOf(Setting.Haptics),
        s.groupSpeed to listOf(Setting.FullRate, Setting.LighterEffects),
    )
    SettingsPage.Icon -> listOf(null to listOf(Setting.AppIcon, Setting.LaunchAnimation))
    SettingsPage.Sidebar -> listOf(null to listOf(Setting.SidebarParts))
    SettingsPage.Notes -> listOf(
        s.groupWriting to listOf(Setting.NewNote, Setting.NoteDate, Setting.WritingBar, Setting.GripSide, Setting.HideBars, Setting.CheckedToBottom, Setting.DoneDates, Setting.Sums, Setting.RemindersOff),
        s.groupLists to listOf(Setting.DefaultView, Setting.Sort, Setting.GroupByDate, Setting.Previews, Setting.TodosInLists),
        s.deletedNotes to listOf(Setting.TrashDays, Setting.ConfirmDelete),
    )
    SettingsPage.Time -> listOf(
        null to listOf(Setting.Language),
        s.groupCalendar to listOf(Setting.WeekStart, Setting.TimeFormat),
    )
    SettingsPage.Saving -> listOf(
        s.groupBackup to listOf(Setting.BackUp, Setting.Restore),
        s.groupAutoBackup to listOf(Setting.BackupEvery, Setting.BackupAt, Setting.BackupAfter, Setting.BackupFolder, Setting.BackupKeep),
        s.groupSaveFiles to listOf(Setting.SaveTo, Setting.SaveFolder, Setting.FileNaming, Setting.AskFileName),
        s.groupAllNotes to listOf(Setting.Import, Setting.ImportKeep, Setting.Export),
        s.groupStorage to listOf(Setting.SpaceUsed, Setting.ClearCache),
    )
    SettingsPage.Privacy -> listOf(
        null to listOf(Setting.AppLock),
        s.groupSharing to listOf(Setting.ShareUsage, Setting.ShareCrashes, Setting.WhatWasSent),
    )
    SettingsPage.Experiments -> listOf(
        s.dockBar to listOf(Setting.DockParts),
        s.groupTrials to listOf(Setting.LiquidGlass, Setting.GlassKind, Setting.NoteMap, Setting.ColorFromPicture, Setting.PaintTicks),
    )
    SettingsPage.Developer -> listOf(
        null to listOf(Setting.MotionPace),
        s.groupMeasure to listOf(Setting.TestSmoothness, Setting.FrameMeter, Setting.OpeningTime),
        s.groupReport to listOf(Setting.LastHold, Setting.CopyDetails, Setting.RebuildSearch, Setting.BreakIt),
    )
    SettingsPage.Feedback -> listOf(null to listOf(Setting.WriteFeedback), null to listOf(Setting.Shake))
    SettingsPage.About -> listOf(
        null to listOf(Setting.Version),
        s.groupUpdates to listOf(Setting.UpdateNow, Setting.CheckUpdates, Setting.UpdateByItself, Setting.TryBetas),
        s.groupSupport to listOf(Setting.SendThanks, Setting.Star, Setting.Donate),
        s.groupProject to listOf(Setting.WhatsNew, Setting.Learn, Setting.SourceCode, Setting.PrivacyPolicy, Setting.Works, Setting.Licence),
    )
    SettingsPage.Sync -> emptyList()
}

/** The settings of [page] that this device has. Tested to hold every one, so none can be left off its page. */
internal fun settingsOn(page: SettingsPage, s: SheafStrings, offer: SettingsOffer): List<Setting> = cards(page, s).flatMap { it.second }.filter(offer::has)

/** Everything on [page] under its bar; the caller scrolls it. */
@Composable
internal fun SettingsPageContent(page: SettingsPage, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, library: LibraryGlance?, marked: Setting?, onMarkShown: () -> Unit) {
    val s = SheafTheme.strings
    if (page == SettingsPage.Experiments) PageText(s.experimentsIntro)
    CompositionLocalProvider(LocalChoiceSets provides segmentedChoices(page, s)) {
        val feedback = actions.makers.feedback
        val write = actions.onWrite
        if (page == SettingsPage.Feedback && feedback != null && write != null) FeedbackList(feedback, onWrite = { write(null, null) }, onOpen = actions.onThread)
        cards(page, s).forEach { (title, all) ->
            // The list over them begins with it.
            if (Setting.WriteFeedback in all) return@forEach
            SettingsCard(title, all.filter(offer::has), marked, onMarkShown) { SettingControl(it, settings, offer, actions) }
            if (Setting.BackupEvery in all && offer.autoBackups) AutoBackupNote(settings, library, actions.onBackUpNow)
            // What the test found, straight under what starts it.
            if (Setting.TestSmoothness in all) SmoothnessResults(actions.version, actions.onShareText)
        }
    }
    ResetRow(page, settings, offer, actions.onChange)
    when (page) {
        SettingsPage.Privacy -> Column(Modifier.padding(top = 8.dp)) {
            PageText(s.nothingLeaves)
            if (offer.lock) s.appLockFacts.forEach { PageText(it) }
        }
        SettingsPage.Experiments -> PageText(s.experimentsBack)
        else -> Unit
    }
}

/**
 * Puts the page back to how Sheaf came, once something on it is different. It happens at once, and for as long as the
 * page stays that way the same place offers it back.
 */
@Composable
private fun ResetRow(page: SettingsPage, settings: AppSettings, offer: SettingsOffer, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    val s = SheafTheme.strings
    var before by remember(page) { mutableStateOf<AppSettings?>(null) }
    val changed = pageTaken(page, AppSettings(), settings, offer) != settings
    val undo = before
    AnimatedVisibility(changed || undo != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!changed && undo != null) {
                Text(
                    s.pageWasReset,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextButton(onClick = {
                    before = null
                    onChange { now -> pageTaken(page, undo, now, offer) }
                }) { Text(s.undoAction) }
            } else {
                TextButton(onClick = {
                    before = settings
                    onChange { now -> pageTaken(page, AppSettings(), now, offer) }
                }) { Text(s.resetPage) }
            }
        }
    }
}

@Composable
private fun PageText(text: String, ink: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = ink,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
    )
}

/** The labels of the segmented rows [page] has, which decide together whether to stack. */
private fun segmentedChoices(page: SettingsPage, s: SheafStrings): List<List<String>> = when (page) {
    SettingsPage.Appearance -> listOf(themeOptions(s), glassOptions(s))
    SettingsPage.Notes -> listOf(newNoteOptions(s), layoutOptions(s))
    SettingsPage.Time -> listOf(languageOptions(s), clockOptions(s))
    SettingsPage.Developer -> listOf(paceOptions(s))
    else -> emptyList()
}.map { options -> options.map { it.second } }

private val TrashChoices = listOf(7, 30, 60, 0)
private val ChangeChoices = listOf(0, 5, 10, 25, 50, 100)
private val KeepChoices = listOf(3, 5, 10, 30, 0)

private enum class BackupPlaceChoice { Own, Chosen, Pick }

/** The time of day backups are made at, picked on a clock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupTimeRow(title: String, at: Int, onPick: (Int) -> Unit) {
    val s = SheafTheme.strings
    var picking by remember { mutableStateOf(false) }
    ActionRow(Icons.Outlined.Schedule, title, timeOfDay(at, s)) { picking = true }
    if (!picking) return
    // Half past two in the afternoon reads "14:30" only on a 24-hour clock.
    val state = rememberTimePickerState(at / 60, at % 60, is24Hour = "14" in timeOfDay(14 * 60 + 30, s))
    TimePickerDialog(
        onDismissRequest = { picking = false },
        title = { Text(title) },
        confirmButton = {
            TextButton(onClick = {
                picking = false
                onPick(state.hour * 60 + state.minute)
            }) { Text(s.done) }
        },
        dismissButton = { TextButton(onClick = { picking = false }) { Text(s.cancel) } },
    ) { TimePicker(state) }
}

/** Under the automatic backups: how they are going, and what anyone who turns them on should know. */
@Composable
private fun AutoBackupNote(settings: AppSettings, library: LibraryGlance?, onBackUpNow: (suspend () -> Unit)?) {
    val s = SheafTheme.strings
    if (!settings.backups.on) return PageText(s.autoBackupAbout)
    if (settings.backups.failed) {
        PageText(s.autoBackupFailedHint, MaterialTheme.colorScheme.error)
        val scope = rememberCoroutineScope()
        var trying by remember { mutableStateOf(false) }
        if (onBackUpNow != null) {
            TextButton(
                enabled = !trying,
                onClick = {
                    trying = true
                    scope.launch {
                        try {
                            onBackUpNow()
                        } finally {
                            trying = false
                        }
                    }
                },
            ) { Text(if (trying) s.makingBackup else s.backUpNow) }
        }
    }
    // The day only: a rhythm and a time of day don't say which one it falls on.
    val now = Clock.System.now().toEpochMilliseconds()
    val zone = TimeZone.currentSystemDefault()
    val next = library?.let { settings.backups.nextAt(settings.lastBackup, it.changed, now, zone) }?.takeIf { it > now && !settings.backups.failed }?.let { at ->
        val then = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
        s.nextBackup(dayName(then.date, dayOf(now, zone), s), timeOfDay(then.hour * 60 + then.minute, s))
    }
    PageText(listOfNotNull(next, s.autoBackupOpen, library?.locked?.takeIf { it > 0 }?.let(s::autoBackupLocked)).joinToString(" "))
}

@Composable
private fun SettingControl(setting: Setting, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions) {
    val s = SheafTheme.strings
    val title = setting.title(s)
    val hint = setting.hint(s)
    val change = actions.onChange
    val scope = rememberCoroutineScope()

    @Composable
    fun OnOffRow(icon: ImageVector, words: String? = hint) = setting.onOff?.let { onOff ->
        SwitchRow(icon, title, words, onOff.isOn(settings)) { on -> change { onOff.turn(it, on) } }
    }

    /** Changes the plan of the automatic backups. Where the device has no place of its own for them, turning them on asks for one first. */
    fun plan(edit: (BackupPlan) -> BackupPlan) {
        val pick = actions.pickSaveFolder
        val homeless = actions.autoBackupPlace == AutoBackupPlace.ChosenOnly && settings.backups.folder == null
        if (!homeless || pick == null || !edit(settings.backups).on) return change { it.copy(backups = edit(it.backups)) }
        scope.launch {
            val folder = pick() ?: return@launch
            change { it.copy(backups = edit(it.backups).copy(folder = folder)) }
        }
    }

    fun chooseFolder() {
        val pick = actions.pickSaveFolder ?: return
        scope.launch {
            val folder = pick() ?: return@launch
            change { it.copy(saveTo = SaveTo.Folder, saveFolder = folder) }
        }
    }

    when (setting) {
        Setting.Theme -> ChoiceRow(Icons.Outlined.DarkMode, title, themeOptions(s), settings.theme) { v -> change { it.copy(theme = v) } }
        Setting.DynamicColor -> OnOffRow(Icons.Outlined.Wallpaper)
        Setting.Accent -> AccentRow(settings.accent, enabled = !(offer.dynamicColor && settings.dynamicColor)) { v -> change { it.copy(accent = v) } }
        Setting.PureBlack -> OnOffRow(Icons.Outlined.Contrast)
        Setting.Font -> TileRow(Icons.Outlined.TextFields, title, hint, NoteFont.entries.map { it to s.fontSettingNames[it.ordinal] }, settings.font, { v -> change { it.copy(font = v) } }) { font ->
            Text(s.textSizeGlyph + if (s.rightToLeft) "ب" else "a", style = MaterialTheme.typography.headlineSmall, fontFamily = font.family)
        }
        // Choosing one is asking to see it, so notes go back to being written in it.
        Setting.ArabicFont -> FontRow(Icons.Outlined.FontDownload, title, hint, remember(s) { arabicFontChoices(s.systemFont) }, settings.arabicFont, ARABIC_SAMPLE, rightToLeft = true) { v ->
            change { it.copy(arabicFont = v, font = NoteFont.Default) }
        }
        Setting.LatinFont -> FontRow(Icons.Outlined.TextFormat, title, hint, remember(s) { latinFontChoices(s.systemFont) }, settings.latinFont, LATIN_SAMPLE, rightToLeft = false) { v ->
            change { it.copy(latinFont = v, font = NoteFont.Default) }
        }
        Setting.FontEverywhere -> OnOffRow(Icons.Outlined.FormatPaint)
        Setting.TextSize -> TextSizeRow(settings.textSize) { v -> change { it.copy(textSize = v) } }
        Setting.Paper -> TileRow(Icons.Outlined.Texture, title, hint, paperOptions(s), settings.paper, { v -> change { it.copy(paper = v) } }) { paper ->
            Box(Modifier.fillMaxSize().paper(paper, 13.dp))
        }
        Setting.Haptics -> OnOffRow(Icons.Rounded.Vibration)

        Setting.AppIcon -> AppIconRow(settings, change, actions.onPreviewLaunch)
        Setting.LaunchAnimation -> OnOffRow(Icons.Rounded.AutoAwesome)

        Setting.SidebarParts -> SidebarEditor(settings.sidebar, onChange = { layout -> change { it.copy(sidebar = layout) } })

        Setting.DefaultView -> ChoiceRow(Icons.Outlined.GridView, title, layoutOptions(s), settings.defaultView) { v -> change { it.copy(defaultView = v) } }
        Setting.Sort -> MenuRow(
            Icons.AutoMirrored.Outlined.Sort,
            title,
            sortOptions(s),
            settings.sort,
        ) { v -> change { it.copy(sort = v) } }
        Setting.GroupByDate -> OnOffRow(Icons.Outlined.CalendarMonth, if (settings.sort == NoteSort.Title || settings.sort == NoteSort.Manual) s.groupByDateUnused else hint)
        Setting.Previews -> OnOffRow(Icons.Outlined.ShortText)
        Setting.NewNote -> ChoiceRow(Icons.Outlined.Title, title, newNoteOptions(s), settings.newNoteStartsWith) { v -> change { it.copy(newNoteStartsWith = v) } }
        Setting.WritingBar -> {
            var open by rememberSaveable { mutableStateOf(false) }
            ActionRow(Icons.Outlined.EditNote, title, s.listed(settings.editorBar.shown.map { it.title(s) })) { open = true }
            if (open) EditorBarSheet(settings.editorBar, onChange = { layout -> change { it.copy(editorBar = layout) } }, onDismiss = { open = false })
        }
        Setting.GripSide -> ChoiceRow(Icons.Rounded.DragIndicator, title, gripOptions(s), settings.gripSide, hint = hint) { v -> change { it.copy(gripSide = v) } }
        Setting.HideBars -> OnOffRow(Icons.Outlined.Fullscreen)
        Setting.NoteDate -> OnOffRow(Icons.Outlined.Today)
        Setting.CheckedToBottom -> OnOffRow(Icons.Outlined.Checklist)
        Setting.TodosInLists -> OnOffRow(Icons.Outlined.TaskAlt)
        Setting.DoneDates -> OnOffRow(Icons.Outlined.EventAvailable)
        Setting.Sums -> OnOffRow(Icons.Outlined.Calculate)
        Setting.TrashDays -> {
            // A number set elsewhere stays among the choices, so opening the menu never loses it.
            val choices = (TrashChoices + settings.trashDays).distinct().map { days -> days to trashDaysName(days, s) }
            MenuRow(Icons.Outlined.DeleteSweep, title, choices, settings.trashDays) { v -> change { it.copy(trashDays = v) } }
        }
        Setting.ConfirmDelete -> OnOffRow(Icons.Outlined.VerifiedUser)
        Setting.RemindersOff -> {
            val reminders = LocalReminders.current
            ActionRow(Icons.Outlined.NotificationsOff, title, hint) {
                scope.launch { actions.askForReminders(reminders) }
            }
        }

        Setting.Language -> ChoiceRow(Icons.Outlined.Language, title, languageOptions(s), settings.language) { v -> change { it.copy(language = v) } }
        Setting.WeekStart -> MenuRow(Icons.Outlined.CalendarViewWeek, title, weekOptions(s, systemWeekStart()), settings.weekStart) { v -> change { it.copy(weekStart = v) } }
        Setting.TimeFormat -> ChoiceRow(Icons.Outlined.Schedule, title, clockOptions(s), settings.timeFormat) { v -> change { it.copy(timeFormat = v) } }

        Setting.SaveTo -> {
            val places = buildList {
                add(RadioOption(SaveTo.Downloads, s.saveToDownloads, s.saveToDownloadsHint))
                if (actions.pickSaveFolder != null || settings.saveTo == SaveTo.Folder) add(RadioOption(SaveTo.Folder, s.saveToFolder, s.saveToFolderHint))
                add(RadioOption(SaveTo.Ask, s.saveToAsk, s.saveToAskHint))
            }
            RadioRow(Icons.Outlined.SaveAlt, title, places, settings.saveTo) { v ->
                // A folder is only chosen once there is one; the picker may be left without an answer.
                if (v == SaveTo.Folder && settings.saveFolder == null) chooseFolder() else change { it.copy(saveTo = v) }
            }
        }
        Setting.SaveFolder -> ActionRow(Icons.Outlined.FolderOpen, title, settings.saveFolder?.let(actions.folderName) ?: s.chooseFolder, ::chooseFolder)
        Setting.FileNaming -> RadioRow(Icons.Outlined.DriveFileRenameOutline, title, s.fileNamings.mapIndexed { i, (name, example) -> RadioOption(FileNaming.entries[i], name, example) }, settings.fileNaming) { v -> change { it.copy(fileNaming = v) } }
        Setting.AskFileName -> OnOffRow(Icons.Outlined.EditNote)
        Setting.BackUp -> ActionRow(Icons.Outlined.Inventory2, title, s.lastBackup(settings.lastBackupIn(s)), actions.onBackUp)
        Setting.Restore -> ActionRow(Icons.Outlined.SettingsBackupRestore, title, hint, actions.onRestore)
        Setting.BackupEvery -> MenuRow(Icons.Outlined.EventRepeat, title, rhythmOptions(s), settings.backups.every) { v -> plan { it.copy(every = v) } }
        Setting.BackupAt -> BackupTimeRow(title, settings.backups.at) { v -> plan { it.copy(at = v) } }
        Setting.BackupAfter -> {
            val choices = (ChangeChoices + settings.backups.afterChanges).distinct().sorted().map { it to backupAfterName(it, s) }
            MenuRow(Icons.Outlined.EditNote, title, choices, settings.backups.afterChanges) { v -> plan { it.copy(afterChanges = v) } }
        }
        Setting.BackupFolder -> {
            val folder = settings.backups.folder
            val places = buildList {
                if (actions.autoBackupPlace == AutoBackupPlace.Downloads) add(BackupPlaceChoice.Own to s.backupOwnFolder)
                if (folder != null) add(BackupPlaceChoice.Chosen to actions.folderName(folder))
                if (actions.pickSaveFolder != null) add(BackupPlaceChoice.Pick to s.chooseFolder)
            }
            MenuRow(Icons.Outlined.FolderOpen, title, places, if (folder == null) BackupPlaceChoice.Own else BackupPlaceChoice.Chosen) { v ->
                when (v) {
                    BackupPlaceChoice.Own -> plan { it.copy(folder = null) }
                    BackupPlaceChoice.Chosen -> Unit
                    BackupPlaceChoice.Pick -> scope.launch { actions.pickSaveFolder?.invoke()?.let { picked -> change { it.copy(backups = it.backups.copy(folder = picked, failed = false)) } } }
                }
            }
        }
        Setting.BackupKeep -> {
            val choices = (KeepChoices + settings.backups.keep).distinct().map { it to backupKeepName(it, s) }
            MenuRow(Icons.Outlined.Layers, title, choices, settings.backups.keep) { v -> plan { it.copy(keep = v) } }
        }
        Setting.Import -> ActionRow(Icons.Outlined.FileDownload, title, hint, actions.onImport)
        Setting.Export -> ActionRow(Icons.Outlined.FileUpload, title, hint, actions.onExport)

        Setting.AppLock -> {
            val lock = LocalDeviceLock.current
            val ready = lock.available
            SwitchRow(Icons.Outlined.Fingerprint, title, if (ready) hint else s.appLockNeedsScreenLock, checked = settings.appLock && ready, enabled = ready) { on ->
                // Passing once first, both ways: nobody is locked out by a sensor that doesn't know them, and nobody
                // handed the phone can take the lock off.
                scope.launch { if (lock.unlock(if (on) s.unlockToTurnOn else s.unlockToTurnOff)) change { it.copy(appLock = on) } }
            }
        }

        Setting.LiquidGlass -> SwitchRow(
            Icons.Outlined.WaterDrop,
            title,
            hint = null,
            checked = Experiment.LiquidGlass in settings.experiments,
            supporting = {
                Column {
                    Text((if (glassRests(settings) && Experiment.LiquidGlass in settings.experiments) s.glassResting else hint).orEmpty())
                    AskOpinion(setting, settings, actions)
                }
            },
        ) { on -> change { it.trying(Experiment.LiquidGlass, on) } }
        Setting.GlassKind -> ChoiceRow(Icons.Outlined.BlurOn, title, glassOptions(s), settings.glass, hint) { v -> change { it.copy(glass = v) } }
        Setting.DockParts -> DockEditor(settings.dock, offers = { it != DockItem.Map || Experiment.NoteMap in settings.experiments }, onChange = { layout -> change { it.copy(dock = layout) } })
        Setting.ColorFromPicture -> ExperimentRow(setting, s.experimentColor, settings, actions)
        Setting.PaintTicks -> ExperimentRow(setting, s.experimentPaint, settings, actions)
        Setting.NoteMap -> ExperimentRow(setting, s.experimentMap, settings, actions)

        Setting.FullRate -> OnOffRow(Icons.Outlined.ShutterSpeed, LocalFrameWatch.current?.source?.fastest?.let { s.fullRateHint((it + 0.5f).toInt()) })
        Setting.TestSmoothness -> ActionRow(Icons.Outlined.Speed, title, hint, actions.onTestSmoothness)
        Setting.FrameMeter -> OnOffRow(Icons.Outlined.MonitorHeart)
        Setting.MotionPace -> ChoiceRow(Icons.Outlined.Animation, title, paceOptions(s), settings.motionPace, hint) { v -> change { it.copy(motionPace = v) } }
        Setting.LighterEffects -> OnOffRow(Icons.Outlined.BatterySaver)
        Setting.OpeningTime -> ActionRow(Icons.Outlined.Timer, title, actions.figures.opening()?.let { s.openingTimes(it.notes, it.screen) }, null)
        Setting.SpaceUsed -> SpaceRow(title, actions.figures)
        Setting.RebuildSearch -> WorkRow(Icons.Outlined.ManageSearch, title, hint, s.rebuildingSearch, actions.onRebuildSearch) { notes, took -> s.searchRebuilt(notes, took) }
        Setting.ClearCache -> WorkRow(Icons.Outlined.CleaningServices, title, hint, hint, actions.figures.clearCache) { freed, _ -> s.cacheCleared(freed) }
        Setting.LastHold -> ActionRow(Icons.Outlined.TouchApp, title, app.sheaf.feature.notes.LastHold.report?.let { holdSaid(it, s) } ?: hint, null)
        Setting.CopyDetails -> CopyDetailsRow(title, hint, settings, actions)

        Setting.ImportKeep -> ActionRow(Icons.Outlined.FileDownload, title, hint, actions.onImportKeep)
        Setting.ShareUsage -> OnOffRow(Icons.Outlined.BarChart)
        Setting.ShareCrashes -> OnOffRow(Icons.Outlined.BugReport)
        Setting.WhatWasSent -> {
            var open by remember { mutableStateOf(false) }
            ActionRow(Icons.Outlined.ReceiptLong, title, hint) { open = true }
            actions.makers.reports?.takeIf { open }?.let { SentSheet(it) { open = false } }
        }
        Setting.BreakIt -> ActionRow(Icons.Outlined.BugReport, title, hint, actions.makers.breakIt)
        Setting.WriteFeedback -> ActionRow(Icons.Outlined.RateReview, title, hint, actions.onWrite?.let { write -> { write(null, null) } })
        Setting.Shake -> SwitchRow(Icons.Outlined.Vibration, title, hint, checked = settings.shake ?: actions.makers.build.trial) { on -> change { it.copy(shake = on) } }

        Setting.Version -> AboutHead(settings, actions.makers, actions.version, offer.developer) { change { it.copy(developer = true) } }
        Setting.UpdateNow -> actions.makers.updates?.let { UpdateRow(it) }
        Setting.CheckUpdates -> OnOffRow(Icons.Outlined.EventRepeat)
        Setting.UpdateByItself -> OnOffRow(Icons.Outlined.DownloadDone)
        Setting.TryBetas -> SwitchRow(Icons.Outlined.Science, title, hint, checked = settings.updates.betas ?: actions.makers.build.trial) { on ->
            change { it.copy(updates = it.updates.copy(betas = on)) }
        }
        Setting.SendThanks -> ActionRow(Icons.Outlined.FavoriteBorder, title, hint) { actions.onWrite?.invoke(FeedbackKind.Thanks, null) }
        Setting.Star -> LinkRow(Icons.Outlined.StarOutline, title, hint, actions.makers.build.sourceUrl)
        Setting.Donate -> LinkRow(Icons.Outlined.VolunteerActivism, title, hint, actions.makers.build.donateUrl)
        Setting.WhatsNew -> {
            var open by remember { mutableStateOf(false) }
            ActionRow(Icons.Outlined.NewReleases, title, s.version(actions.version)) { open = true }
            if (open) WordsSheet(title, actions.makers.news(s.language).orEmpty()) { open = false }
        }
        Setting.Learn -> ActionRow(Icons.Outlined.School, title, hint, actions.onLearn)
        Setting.SourceCode -> LinkRow(Icons.Outlined.Code, title, hint, actions.makers.build.sourceUrl)
        Setting.PrivacyPolicy -> LinkRow(Icons.Outlined.PrivacyTip, title, hint, actions.makers.build.privacyUrl)
        Setting.Works -> {
            var open by remember { mutableStateOf(false) }
            ActionRow(Icons.Outlined.Handshake, title, hint) { open = true }
            actions.makers.works?.takeIf { open }?.let { WorksSheet(it) { open = false } }
        }
        Setting.Licence -> ActionRow(Icons.Outlined.Gavel, title, "GPL-3.0-or-later", null)
    }
}

/** Under an experiment that is on: the way to say what one thinks of it, to whoever decides what becomes of it. */
@Composable
private fun AskOpinion(setting: Setting, settings: AppSettings, actions: SettingsActions) {
    val write = actions.onWrite?.takeIf { actions.makers.feedback != null } ?: return
    if (setting.experiment !in settings.experiments) return
    TextButton(onClick = { write(FeedbackKind.Opinion, setting.name) }, contentPadding = PaddingValues(horizontal = 0.dp)) { Text(SheafTheme.strings.whatDoYouThink) }
}

/** A row that leads out of the app, to a page of the project's. */
@Composable
private fun LinkRow(icon: ImageVector, title: String, hint: String?, url: String) {
    val links = LocalUriHandler.current
    ActionRow(icon, title, hint) { runCatching { links.openUri(url) } }
}

/** A change on trial: what it changes and where to try it, with its switch. */
@Composable
private fun ExperimentRow(setting: Setting, words: ExperimentWords, settings: AppSettings, actions: SettingsActions) {
    val experiment = setting.experiment ?: return
    val change = actions.onChange
    val icon = when (setting) {
        Setting.ColorFromPicture -> Icons.Outlined.Colorize
        Setting.NoteMap -> Icons.Outlined.Hub
        else -> Icons.Outlined.DoneAll
    }
    val tryIt = SheafTheme.strings.experimentTry
    SwitchRow(
        icon,
        words.name,
        hint = null,
        checked = experiment in settings.experiments,
        supporting = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(words.change)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)) { append("$tryIt: ") }
                        append(words.tryIt)
                    },
                )
                AskOpinion(setting, settings, actions)
            }
        },
    ) { on -> change { it.trying(experiment, on) } }
}
