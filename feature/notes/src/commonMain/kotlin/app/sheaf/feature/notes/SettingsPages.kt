// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.FileNaming
import app.sheaf.core.designsystem.title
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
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
import app.sheaf.core.designsystem.Stamp
import app.sheaf.core.designsystem.mixesFonts
import app.sheaf.core.designsystem.systemWeekStart
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.BackupRhythm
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
import app.sheaf.core.designsystem.family
import androidx.compose.foundation.layout.PaddingValues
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
    lastBackup?.let {
        val stamp = stamp(it, Clock.System.now().toEpochMilliseconds(), TimeZone.currentSystemDefault())
        // The time alone could be of any day, and which day it was is the question.
        if (stamp is Stamp.Time) s.todayAt(s.stamp(stamp)) else s.stamp(stamp)
    }

/** When the next automatic backup is due, day and time; null while none is, or after one failed. */
internal fun nextBackupIn(settings: AppSettings, library: LibraryGlance?, s: SheafStrings): String? {
    // The day too: a rhythm and a time of day don't say which one it falls on.
    val now = Clock.System.now().toEpochMilliseconds()
    val zone = TimeZone.currentSystemDefault()
    if (library == null || !settings.backups.on || settings.backups.failed) return null
    val at = settings.backups.nextAt(settings.lastBackup, library.changed, now, zone)?.takeIf { it > now } ?: return null
    val then = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
    return s.nextBackup(dayName(then.date, dayOf(now, zone), s), timeOfDay(then.hour * 60 + then.minute, s))
}

/** The cards of one page, top to bottom, as (title, settings). */
private fun cards(page: SettingsPage, s: SheafStrings, wallpaper: Boolean): List<Pair<String?, List<Setting>>> = when (page) {
    SettingsPage.Appearance -> listOf(
        s.theme to listOf(Setting.Theme, Setting.PureBlack),
        // Alone, the colours are named by their own row.
        (if (wallpaper) s.groupColors else null) to listOf(Setting.DynamicColor, Setting.Accent),
        s.groupTouch to listOf(Setting.Haptics, Setting.FullRate, Setting.LighterEffects),
    )
    SettingsPage.Text -> listOf(
        null to listOf(Setting.TextSize),
        s.groupPage to listOf(Setting.Font, Setting.ArabicFont, Setting.LatinFont, Setting.FontEverywhere),
        s.paper to listOf(Setting.Paper),
    )
    SettingsPage.Icon -> listOf(null to listOf(Setting.AppIcon, Setting.LaunchAnimation))
    SettingsPage.Sidebar -> listOf(null to listOf(Setting.DockParts, Setting.SidebarParts, Setting.WritingBar))
    SettingsPage.Notes -> listOf(
        null to listOf(Setting.RemindersOff),
        null to listOf(Setting.NewNote),
        s.todos to listOf(Setting.CheckedToBottom, Setting.DoneDates),
        s.groupWriting to listOf(Setting.HideBars, Setting.NoteDate, Setting.Sums, Setting.GripSide),
    )
    SettingsPage.Lists -> listOf(
        null to listOf(Setting.DefaultView, Setting.Sort, Setting.GroupByDate),
        s.groupEachNote to listOf(Setting.Previews, Setting.TodosInLists),
        s.deletedNotes to listOf(Setting.TrashDays, Setting.ConfirmDelete),
    )
    SettingsPage.Time -> listOf(
        null to listOf(Setting.Language),
        s.groupCalendar to listOf(Setting.WeekStart, Setting.TimeFormat),
    )
    SettingsPage.Saving -> listOf(
        null to listOf(Setting.BackUp, Setting.Restore),
        s.groupAutoBackup to listOf(Setting.AutoBackup, Setting.BackupEvery, Setting.BackupAt, Setting.BackupAfter, Setting.BackupFolder, Setting.BackupKeep),
    )
    SettingsPage.Files -> listOf(
        s.groupImport to listOf(Setting.ImportKeep, Setting.ImportZip, Setting.Import),
        null to listOf(Setting.Export),
        s.groupSaveFiles to listOf(Setting.SaveTo, Setting.SaveFolder, Setting.FileNaming, Setting.AskFileName),
        s.groupStorage to listOf(Setting.SpaceUsed, Setting.ClearCache),
    )
    SettingsPage.Privacy -> listOf(
        null to listOf(Setting.AppLock),
        s.groupSharing to listOf(Setting.ShareUsage, Setting.ShareCrashes, Setting.WhatWasSent),
    )
    SettingsPage.Experiments -> listOf(
        null to listOf(Setting.NoteMap, Setting.PaintTicks, Setting.ColorFromPicture),
        null to listOf(Setting.LiquidGlass, Setting.GlassKind),
    )
    SettingsPage.Developer -> listOf(
        null to listOf(Setting.MotionPace),
        s.groupMeasure to listOf(Setting.TestSmoothness, Setting.FrameMeter, Setting.OpeningTime),
        s.groupReport to listOf(Setting.LastHold, Setting.CopyDetails, Setting.RebuildSearch, Setting.BreakIt),
    )
    SettingsPage.Feedback -> listOf(null to listOf(Setting.Learn), null to listOf(Setting.WriteFeedback), null to listOf(Setting.Shake))
    SettingsPage.About -> listOf(
        null to listOf(Setting.Version),
        s.groupUpdates to listOf(Setting.UpdateNow, Setting.CheckUpdates, Setting.UpdateByItself, Setting.TryBetas),
        s.groupSupport to listOf(Setting.SendThanks, Setting.Star, Setting.Donate),
        s.groupProject to listOf(Setting.WhatsNew, Setting.SourceCode, Setting.PrivacyPolicy, Setting.Works, Setting.Licence),
    )
    SettingsPage.Sync -> emptyList()
}

/** The settings of [page] that this device has. Tested to hold every one, so none can be left off its page. */
internal fun settingsOn(page: SettingsPage, s: SheafStrings, offer: SettingsOffer): List<Setting> = cards(page, s, offer.dynamicColor).flatMap { it.second }.filter(offer::has)

/** Everything on [page] under its bar; the caller scrolls it. */
@Composable
internal fun SettingsPageContent(page: SettingsPage, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, library: LibraryGlance?, marked: Setting?, onMarkShown: () -> Unit, onGo: (Setting) -> Unit) {
    val s = SheafTheme.strings
    if (page == SettingsPage.Experiments) PageText(s.experimentsIntro)
    if (page == SettingsPage.Privacy) PrivacyHead(synced = settings.sync.provider != SyncProvider.None)
    CompositionLocalProvider(LocalChoiceSets provides segmentedChoices(page, s)) {
        val feedback = actions.makers.feedback
        val write = actions.onWrite
        cards(page, s, offer.dynamicColor).forEach { (title, all) ->
            // What was written before belongs to it, so it is a list of its own.
            if (Setting.WriteFeedback in all) {
                if (feedback != null && write != null) FeedbackList(feedback, onWrite = { write(null, null) }, onOpen = actions.onThread)
                return@forEach
            }
            SettingsCard(title, all.filter(offer::has), marked, onMarkShown) { SettingControl(it, settings, offer, actions, library) }
            if (Setting.AutoBackup in all && offer.autoBackupsOn) AutoBackupNote(settings, library)
            if (Setting.AppLock in all && offer.lock) LockFacts()
            // What the test found, straight under what starts it.
            if (Setting.TestSmoothness in all) SmoothnessResults(actions.version, actions.onShareText)
        }
    }
    // The tools over the keyboard are put together beside the other bars; whoever looks for them here is led there.
    if (page == SettingsPage.Notes) Box(Modifier.padding(top = 12.dp)) { ActionRow(s.writingBar, s.writingBarAbout, RowEnd.Opens) { onGo(Setting.WritingBar) } }
    ResetRow(page, settings, offer, actions.onChange)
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
        Column(Modifier.padding(top = 24.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    OutlinedButton(onClick = {
                        before = settings
                        onChange { now -> pageTaken(page, AppSettings(), now, offer) }
                    }) { Text(s.resetPage) }
                }
            }
            if (changed) Text(s.resetPageHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
    }
}

@Composable
internal fun PageText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
    )
}

/** The labels of the segmented rows [page] has, which decide together whether to stack. */
private fun segmentedChoices(page: SettingsPage, s: SheafStrings): List<List<String>> = when (page) {
    SettingsPage.Notes -> listOf(newNoteOptions(s), gripOptions(s))
    SettingsPage.Time -> listOf(languageOptions(s), clockOptions(s))
    SettingsPage.Developer -> listOf(paceOptions(s))
    else -> emptyList()
}.map { options -> options.map { it.second } }

private val TrashChoices = listOf(7, 30, 60, 0)
private val ChangeChoices = listOf(5, 10, 25, 50, 100)

/** After how many changes a backup is made where someone asks for that instead of a clock. */
private const val USUAL_CHANGES = 10
private val KeepChoices = listOf(3, 5, 10, 30, 0)

private enum class BackupPlaceChoice { Own, Chosen, Pick }

/** The time of day backups are made at, picked on a clock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupTimeRow(title: String, at: Int, onPick: (Int) -> Unit) {
    val s = SheafTheme.strings
    var picking by remember { mutableStateOf(false) }
    ActionRow(title, hint = null, end = RowEnd.Opens, value = timeOfDay(at, s)) { picking = true }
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

/** Under the automatic backups: when the next is due, and what anyone who has them should know. */
@Composable
private fun AutoBackupNote(settings: AppSettings, library: LibraryGlance?) {
    val s = SheafTheme.strings
    PageText(listOfNotNull(s.autoBackupOpen, library?.locked?.takeIf { it > 0 }?.let(s::autoBackupLocked)).joinToString(" "))
}

@Composable
private fun SettingControl(setting: Setting, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, library: LibraryGlance?) {
    val s = SheafTheme.strings
    val title = setting.title(s)
    val hint = setting.hint(s)
    val change = actions.onChange
    val scope = rememberCoroutineScope()

    @Composable
    fun OnOffRow(words: String? = hint) = setting.onOff?.let { onOff ->
        SwitchRow(title, words, onOff.isOn(settings)) { on -> change { onOff.turn(it, on) } }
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
        Setting.Theme -> TileRow(null, null, themeOptions(s), settings.theme, { v -> change { it.copy(theme = v) } }, tall = 96.dp) { ThemePicture(it, settings.pureBlack) }
        Setting.DynamicColor -> OnOffRow()
        Setting.Accent -> AccentRow(settings.accent, wallpaper = offer.dynamicColor && settings.dynamicColor) { v ->
            // Picking a colour is asking to see it, so the wallpaper's give way.
            change { it.copy(accent = v, dynamicColor = if (offer.dynamicColor) false else it.dynamicColor) }
        }
        // It is a black for the dark: in the light it has nothing to do, and says so.
        Setting.PureBlack -> setting.rests(settings, s).let { why -> SwitchRow(title, why ?: hint, checked = settings.pureBlack, enabled = why == null) { on -> change { it.copy(pureBlack = on) } } }
        Setting.Font -> TileRow(title, hint, NoteFont.entries.map { it to s.fontSettingNames[it.ordinal] }, settings.font, { v -> change { it.copy(font = v) } }) { font ->
            Text(s.textSizeGlyph + if (s.rightToLeft) "ب" else "a", style = MaterialTheme.typography.headlineSmall, fontFamily = font.family)
        }
        // Choosing one is asking to see it, so notes go back to being written in it.
        Setting.ArabicFont -> FontRow(title, if (settings.font == NoteFont.Default) hint else s.fontRests, remember(s) { arabicFontChoices(s.systemFont) }, settings.arabicFont, ARABIC_SAMPLE, rightToLeft = true, rests = settings.font != NoteFont.Default) { v ->
            change { it.copy(arabicFont = v, font = NoteFont.Default) }
        }
        // Where a note has one font only, that is news once the Arabic one is chosen.
        Setting.LatinFont -> FontRow(title, if (settings.font != NoteFont.Default) s.fontRests else hint.takeIf { mixesFonts || settings.arabicFont != null }, remember(s) { latinFontChoices(s.systemFont) }, settings.latinFont, LATIN_SAMPLE, rightToLeft = false, rests = settings.font != NoteFont.Default) { v ->
            change { it.copy(latinFont = v, font = NoteFont.Default) }
        }
        Setting.FontEverywhere -> OnOffRow()
        Setting.TextSize -> TextSizeRow(settings.textSize) { v -> change { it.copy(textSize = v) } }
        Setting.Paper -> TileRow(null, hint, paperOptions(s), settings.paper, { v -> change { it.copy(paper = v) } }) { paper ->
            Box(Modifier.fillMaxSize().paper(paper, 13.dp))
        }
        Setting.Haptics -> OnOffRow()

        Setting.AppIcon -> AppIconRow(settings, change, actions.onPreviewLaunch)
        Setting.LaunchAnimation -> OnOffRow()

        // Their page shows them one at a time: see [BarsPage].
        Setting.DockParts, Setting.SidebarParts, Setting.WritingBar -> Unit

        Setting.DefaultView -> TileRow(title, null, layoutOptions(s), settings.defaultView, { v -> change { it.copy(defaultView = v) } }, tall = 76.dp) { LayoutPicture(it) }
        Setting.Sort -> MenuRow(
            title,
            sortOptions(s),
            settings.sort,
        ) { v -> change { it.copy(sort = v) } }
        Setting.GroupByDate -> OnOffRow(if (settings.sort == NoteSort.Title || settings.sort == NoteSort.Manual) s.groupByDateUnused else hint)
        Setting.Previews -> OnOffRow()
        Setting.NewNote -> ChoiceRow(title, newNoteOptions(s), settings.newNoteStartsWith) { v -> change { it.copy(newNoteStartsWith = v) } }
        Setting.GripSide -> ChoiceRow(title, gripOptions(s), settings.gripSide, hint = hint) { v -> change { it.copy(gripSide = v) } }
        Setting.HideBars -> OnOffRow()
        Setting.NoteDate -> OnOffRow()
        Setting.CheckedToBottom -> OnOffRow()
        Setting.TodosInLists -> OnOffRow()
        Setting.DoneDates -> OnOffRow()
        Setting.Sums -> OnOffRow()
        Setting.TrashDays -> {
            // A number set elsewhere stays among the choices, so opening the menu never loses it.
            val choices = (TrashChoices + settings.trashDays).distinct().map { days -> days to trashDaysName(days, s) }
            MenuRow(title, choices, settings.trashDays) { v -> change { it.copy(trashDays = v) } }
        }
        Setting.ConfirmDelete -> OnOffRow()
        Setting.RemindersOff -> {
            val reminders = LocalReminders.current
            ActionRow(title, hint) {
                scope.launch { actions.askForReminders(reminders) }
            }
        }

        Setting.Language -> ChoiceRow(title, languageOptions(s), settings.language) { v -> change { it.copy(language = v) } }
        Setting.WeekStart -> MenuRow(title, weekOptions(s, systemWeekStart()), settings.weekStart) { v -> change { it.copy(weekStart = v) } }
        Setting.TimeFormat -> ChoiceRow(title, clockOptions(s), settings.timeFormat) { v -> change { it.copy(timeFormat = v) } }

        Setting.SaveTo -> {
            val places = buildList {
                add(SaveTo.Downloads to s.saveToDownloads)
                if (actions.pickSaveFolder != null || settings.saveTo == SaveTo.Folder) add(SaveTo.Folder to s.saveToFolder)
                add(SaveTo.Ask to s.saveToAsk)
            }
            val said = when (settings.saveTo) {
                SaveTo.Downloads -> s.saveToDownloadsHint
                SaveTo.Folder -> s.saveToFolderHint
                SaveTo.Ask -> s.saveToAskHint
            }
            MenuRow(title, places, settings.saveTo, hint = said) { v ->
                // A folder is only chosen once there is one; the picker may be left without an answer.
                if (v == SaveTo.Folder && settings.saveFolder == null) chooseFolder() else change { it.copy(saveTo = v) }
            }
        }
        Setting.SaveFolder -> ActionRow(title, hint = null, end = RowEnd.Opens, value = settings.saveFolder?.let(actions.folderName) ?: s.chooseFolder, onClick = ::chooseFolder)
        Setting.FileNaming -> MenuRow(title, s.fileNamings.mapIndexed { i, (name, _) -> FileNaming.entries[i] to name }, settings.fileNaming, hint = s.fileNamings[settings.fileNaming.ordinal].second) { v -> change { it.copy(fileNaming = v) } }
        Setting.AskFileName -> OnOffRow()
        Setting.BackUp -> BackupStatus(settings, library, actions)
        Setting.Restore -> ActionRow(title, hint, RowEnd.Opens, onClick = actions.onRestore)
        // One switch for what is two questions, by the clock and by what changed: either is an answer to "by itself".
        Setting.AutoBackup -> SwitchRow(
            title,
            settings.backups.run { if (!on) "$hint ${if (actions.autoBackupPlace == AutoBackupPlace.ChosenOnly || folder != null) s.backupWhereChosen else s.backupWhereHere}" else if (every == BackupRhythm.Off) backupAfterName(afterChanges, s) else s.autoBackupSays(rhythmOptions(s).nameOf(every).orEmpty()) },
            checked = settings.backups.on,
        ) { on ->
            plan { if (on) it.copy(every = BackupRhythm.Weekly) else it.copy(every = BackupRhythm.Off, afterChanges = 0) }
        }
        Setting.BackupEvery -> MenuRow(title, rhythmOptions(s), settings.backups.every) { v ->
            plan { it.copy(every = v, afterChanges = if (v == BackupRhythm.Off && it.afterChanges == 0) USUAL_CHANGES else it.afterChanges) }
        }
        Setting.BackupAt -> BackupTimeRow(title, settings.backups.at) { v -> plan { it.copy(at = v) } }
        Setting.BackupAfter -> {
            // Without a clock this is all there is, so it can't be off: that is the switch's to say.
            val none = if (settings.backups.every == BackupRhythm.Off) emptyList() else listOf(0)
            val choices = (none + ChangeChoices + settings.backups.afterChanges).distinct().sorted().map { it to backupAfterName(it, s) }
            MenuRow(if (none.isEmpty()) s.backupWhenChanged else title, choices, settings.backups.afterChanges) { v -> plan { it.copy(afterChanges = v) } }
        }
        Setting.BackupFolder -> {
            val folder = settings.backups.folder
            val places = buildList {
                if (actions.autoBackupPlace == AutoBackupPlace.Downloads) add(BackupPlaceChoice.Own to s.backupOwnFolder)
                if (folder != null) add(BackupPlaceChoice.Chosen to actions.folderName(folder))
                if (actions.pickSaveFolder != null) add(BackupPlaceChoice.Pick to s.chooseFolder)
            }
            MenuRow(title, places, if (folder == null) BackupPlaceChoice.Own else BackupPlaceChoice.Chosen, hint = s.backupInFolder.takeIf { folder != null }) { v ->
                when (v) {
                    BackupPlaceChoice.Own -> plan { it.copy(folder = null) }
                    BackupPlaceChoice.Chosen -> Unit
                    BackupPlaceChoice.Pick -> scope.launch { actions.pickSaveFolder?.invoke()?.let { picked -> change { it.copy(backups = it.backups.copy(folder = picked, failed = false)) } } }
                }
            }
        }
        Setting.BackupKeep -> {
            val choices = (KeepChoices + settings.backups.keep).distinct().map { it to backupKeepName(it, s) }
            MenuRow(title, choices, settings.backups.keep) { v -> plan { it.copy(keep = v) } }
        }
        Setting.Import -> ActionRow(title, hint, RowEnd.Opens, onClick = actions.onImport)
        // A backup and a ZIP of Markdown are opened by the same hand, which sees what it was given.
        Setting.ImportZip -> ActionRow(title, hint, RowEnd.Opens, onClick = actions.onRestore)
        Setting.Export -> ActionRow(title, hint, RowEnd.Opens, onClick = actions.onExport)

        Setting.AppLock -> {
            val lock = LocalDeviceLock.current
            val ready = lock.available
            SwitchRow(title, if (ready) hint else s.appLockNeedsScreenLock, checked = settings.appLock && ready, enabled = ready) { on ->
                // Passing once first, both ways: nobody is locked out by a sensor that doesn't know them, and nobody
                // handed the phone can take the lock off.
                scope.launch { if (lock.unlock(if (on) s.unlockToTurnOn else s.unlockToTurnOff)) change { it.copy(appLock = on) } }
            }
        }

        Setting.LiquidGlass -> SwitchRow(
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
        Setting.GlassKind -> ChoiceRow(title, glassOptions(s), settings.glass, hint) { v -> change { it.copy(glass = v) } }
        Setting.ColorFromPicture -> ExperimentRow(setting, s.experimentColor, settings, actions)
        Setting.PaintTicks -> ExperimentRow(setting, s.experimentPaint, settings, actions)
        Setting.NoteMap -> ExperimentRow(setting, s.experimentMap, settings, actions)

        Setting.FullRate -> OnOffRow(LocalFrameWatch.current?.source?.fastest?.let { s.fullRateHint((it + 0.5f).toInt()) })
        Setting.TestSmoothness -> ActionRow(title, hint, RowEnd.Opens, onClick = actions.onTestSmoothness)
        Setting.FrameMeter -> OnOffRow()
        Setting.MotionPace -> ChoiceRow(title, paceOptions(s), settings.motionPace, hint) { v -> change { it.copy(motionPace = v) } }
        Setting.LighterEffects -> OnOffRow()
        Setting.OpeningTime -> ActionRow(title, actions.figures.opening()?.let { s.openingTimes(it.notes, it.screen) }, onClick = null)
        Setting.SpaceUsed -> SpaceRow(title, actions.figures, offer.developer)
        Setting.RebuildSearch -> WorkRow(title, hint, s.rebuildingSearch, actions.onRebuildSearch) { notes, took -> s.searchRebuilt(notes, took) }
        Setting.ClearCache -> ClearRow(title, hint, actions.figures)
        Setting.LastHold -> ActionRow(title, app.sheaf.feature.notes.LastHold.report?.let { holdSaid(it, s) } ?: hint, onClick = null)
        Setting.CopyDetails -> CopyDetailsRow(title, hint, settings, actions)

        Setting.ImportKeep -> ActionRow(title, hint, RowEnd.Opens, onClick = actions.onImportKeep)
        Setting.ShareUsage -> OnOffRow()
        Setting.ShareCrashes -> OnOffRow()
        Setting.WhatWasSent -> {
            var open by remember { mutableStateOf(false) }
            ActionRow(title, hint, RowEnd.Opens) { open = true }
            actions.makers.reports?.takeIf { open }?.let { SentSheet(it) { open = false } }
        }
        Setting.BreakIt -> ActionRow(title, hint, onClick = actions.makers.breakIt)
        Setting.WriteFeedback -> ActionRow(title, hint, RowEnd.Opens, onClick = actions.onWrite?.let { write -> { write(null, null) } })
        Setting.Shake -> SwitchRow(title, hint, checked = settings.shake ?: actions.makers.build.trial) { on -> change { it.copy(shake = on) } }

        Setting.Version -> AboutHead(settings, actions.makers, actions.version, offer.developer) { change { it.copy(developer = true) } }
        Setting.UpdateNow -> actions.makers.updates?.let { UpdateRow(it) }
        Setting.CheckUpdates -> OnOffRow()
        Setting.UpdateByItself -> OnOffRow()
        Setting.TryBetas -> SwitchRow(title, hint, checked = settings.updates.betas ?: actions.makers.build.trial) { on ->
            change { it.copy(updates = it.updates.copy(betas = on)) }
        }
        Setting.SendThanks -> ActionRow(title, hint, RowEnd.Opens) { actions.onWrite?.invoke(FeedbackKind.Thanks, null) }
        Setting.Star -> LinkRow(title, hint, actions.makers.build.sourceUrl)
        Setting.Donate -> LinkRow(title, hint, actions.makers.build.donateUrl)
        Setting.WhatsNew -> {
            var open by remember { mutableStateOf(false) }
            ActionRow(title, s.version(actions.version), RowEnd.Opens) { open = true }
            if (open) WordsSheet(title, actions.makers.news(s.language).orEmpty()) { open = false }
        }
        Setting.Learn -> ActionRow(title, hint, RowEnd.Opens, onClick = actions.onLearn)
        Setting.SourceCode -> LinkRow(title, hint, actions.makers.build.sourceUrl)
        Setting.PrivacyPolicy -> LinkRow(title, hint, actions.makers.build.privacyUrl)
        Setting.Works -> {
            var open by remember { mutableStateOf(false) }
            ActionRow(title, hint, RowEnd.Opens) { open = true }
            actions.makers.works?.takeIf { open }?.let { WorksSheet(it) { open = false } }
        }
        Setting.Licence -> ActionRow(title, "GPL-3.0-or-later", onClick = null)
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
private fun LinkRow(title: String, hint: String?, url: String) {
    val links = LocalUriHandler.current
    ActionRow(title, hint, RowEnd.Leaves) { runCatching { links.openUri(url) } }
}

/** A change on trial: what it changes, where to try it once it is on, and its switch. */
@Composable
private fun ExperimentRow(setting: Setting, words: ExperimentWords, settings: AppSettings, actions: SettingsActions) {
    val experiment = setting.experiment ?: return
    val change = actions.onChange
    val tryIt = SheafTheme.strings.experimentTry
    val on = experiment in settings.experiments
    SwitchRow(
        words.name,
        hint = null,
        checked = on,
        supporting = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(words.change)
                // Where to find it is news once it is there.
                if (on) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)) { append("$tryIt: ") }
                            append(words.tryIt)
                        },
                    )
                }
                AskOpinion(setting, settings, actions)
            }
        },
    ) { want -> change { it.trying(experiment, want) } }
}
