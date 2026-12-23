// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.ExperimentWords
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.systemWeekStart
import androidx.compose.material.icons.rounded.AutoAwesome
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.SaveFormat
import app.sheaf.core.model.SaveTo
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.model.TimeFormat
import app.sheaf.core.model.WeekStart
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/** What the pages' rows act on. */
internal class SettingsActions(
    val onChange: ((AppSettings) -> AppSettings) -> Unit,
    val onImport: () -> Unit,
    val onExport: (() -> Unit)?,
    val onBackUp: (() -> Unit)?,
    val onRestore: (() -> Unit)?,
    val pickSaveFolder: (suspend () -> String?)?,
    val folderName: (String) -> String,
    val version: String,
    /** The system's say on reminders was changed from here, so what the pages offer may be different. */
    val onRemindersAsked: () -> Unit,
    /** Plays an icon's opening over the whole of settings. */
    val onPreviewLaunch: (AppIcon) -> Unit,
)

/** The cards of one page, top to bottom, as (title, settings). */
private fun cards(page: SettingsPage, s: SheafStrings): List<Pair<String?, List<Setting>>> = when (page) {
    SettingsPage.Appearance -> listOf(
        s.groupColors to listOf(Setting.Theme, Setting.DynamicColor, Setting.Accent, Setting.PureBlack),
        s.groupPage to listOf(Setting.Font, Setting.TextSize, Setting.Paper),
        s.groupTouch to listOf(Setting.Haptics),
    )
    SettingsPage.Icon -> listOf(null to listOf(Setting.AppIcon, Setting.LaunchAnimation))
    SettingsPage.Sidebar -> listOf(null to listOf(Setting.SidebarParts))
    SettingsPage.Notes -> listOf(
        s.groupWriting to listOf(Setting.NewNote, Setting.NoteDate, Setting.CheckedToBottom, Setting.Sums, Setting.RemindersOff),
        s.groupLists to listOf(Setting.DefaultView, Setting.Sort, Setting.GroupByDate, Setting.Previews),
        s.deletedNotes to listOf(Setting.TrashDays, Setting.ConfirmDelete),
    )
    SettingsPage.Time -> listOf(
        null to listOf(Setting.Language),
        s.groupCalendar to listOf(Setting.WeekStart, Setting.TimeFormat),
    )
    SettingsPage.Saving -> listOf(
        s.groupBackup to listOf(Setting.BackUp, Setting.Restore),
        s.groupSaveFiles to listOf(Setting.SaveTo, Setting.SaveFolder, Setting.QuickSaveFormat),
        s.groupAllNotes to listOf(Setting.Import, Setting.Export),
    )
    SettingsPage.Privacy -> listOf(null to listOf(Setting.AppLock))
    SettingsPage.Experiments -> listOf(null to listOf(Setting.CalendarInDock, Setting.ColorFromPicture, Setting.PaintTicks))
    SettingsPage.About -> listOf(null to listOf(Setting.Version, Setting.Licence))
    SettingsPage.Sync -> emptyList()
}

/** The settings of [page] that this device has. Tested to hold every one, so none can be left off its page. */
internal fun settingsOn(page: SettingsPage, s: SheafStrings, offer: SettingsOffer): List<Setting> = cards(page, s).flatMap { it.second }.filter(offer::has)

/** Everything on [page] under its bar; the caller scrolls it. */
@Composable
internal fun SettingsPageContent(page: SettingsPage, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions, marked: Setting?, onMarkShown: () -> Unit) {
    val s = SheafTheme.strings
    if (page == SettingsPage.Experiments) PageText(s.experimentsIntro)
    CompositionLocalProvider(LocalChoiceSets provides segmentedChoices(page, s)) {
        cards(page, s).forEach { (title, all) ->
            SettingsCard(title, all.filter(offer::has), marked, onMarkShown) { SettingControl(it, settings, offer, actions) }
        }
    }
    when (page) {
        SettingsPage.Privacy -> Column(Modifier.padding(top = 8.dp)) { s.appLockFacts.forEach { PageText(it) } }
        SettingsPage.Experiments -> PageText(s.experimentsBack)
        else -> Unit
    }
}

@Composable
private fun PageText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
    )
}

/** The labels of the segmented rows [page] has, which decide together whether to stack. */
private fun segmentedChoices(page: SettingsPage, s: SheafStrings): List<List<String>> = when (page) {
    SettingsPage.Appearance -> listOf(themeOptions(s))
    SettingsPage.Notes -> listOf(newNoteOptions(s), layoutOptions(s))
    SettingsPage.Time -> listOf(languageOptions(s), clockOptions(s))
    SettingsPage.Saving -> listOf(formatOptions(s))
    else -> emptyList()
}.map { options -> options.map { it.second } }

private fun themeOptions(s: SheafStrings) = listOf(ThemeMode.System to s.themeSystem, ThemeMode.Light to s.themeLight, ThemeMode.Dark to s.themeDark)

private fun paperOptions(s: SheafStrings) = listOf(PaperStyle.Plain to s.paperPlain, PaperStyle.Lines to s.paperLines, PaperStyle.Grid to s.paperGrid)

private fun languageOptions(s: SheafStrings) = listOf(AppLanguage.System to s.languageSystem, AppLanguage.English to ENGLISH, AppLanguage.Arabic to ARABIC)

private fun newNoteOptions(s: SheafStrings) =
    listOf(NewNoteStyle.Title to s.startWithTitle, NewNoteStyle.Heading to s.startWithHeading, NewNoteStyle.Body to s.startWithBody)

private fun layoutOptions(s: SheafStrings) = listOf(LibraryLayout.List to s.layoutList, LibraryLayout.Gallery to s.layoutGallery)

private fun clockOptions(s: SheafStrings) = listOf(TimeFormat.System to s.timeSystem, TimeFormat.Hours12 to s.time12, TimeFormat.Hours24 to s.time24)

private fun formatOptions(s: SheafStrings) = listOf(SaveFormat.Image to s.formatImage, SaveFormat.Pdf to s.formatPdf)

private val TrashChoices = listOf(7, 30, 60, 0)

@Composable
private fun SettingControl(setting: Setting, settings: AppSettings, offer: SettingsOffer, actions: SettingsActions) {
    val s = SheafTheme.strings
    val title = setting.title(s)
    val hint = setting.hint(s)
    val change = actions.onChange
    val scope = rememberCoroutineScope()

    fun chooseFolder() {
        val pick = actions.pickSaveFolder ?: return
        scope.launch {
            val folder = pick() ?: return@launch
            change { it.copy(saveTo = SaveTo.Folder, saveFolder = folder) }
        }
    }

    when (setting) {
        Setting.Theme -> ChoiceRow(Icons.Outlined.DarkMode, title, themeOptions(s), settings.theme) { v -> change { it.copy(theme = v) } }
        Setting.DynamicColor -> SwitchRow(Icons.Outlined.Wallpaper, title, hint, settings.dynamicColor) { v -> change { it.copy(dynamicColor = v) } }
        Setting.Accent -> AccentRow(settings.accent, enabled = !(offer.dynamicColor && settings.dynamicColor)) { v -> change { it.copy(accent = v) } }
        Setting.PureBlack -> SwitchRow(Icons.Outlined.Contrast, title, hint, settings.pureBlack) { v -> change { it.copy(pureBlack = v) } }
        Setting.Font -> TileRow(Icons.Outlined.TextFields, title, hint, NoteFont.entries.map { it to s.fontSettingNames[it.ordinal] }, settings.font, { v -> change { it.copy(font = v) } }) { font ->
            Text(s.textSizeGlyph + if (s.rightToLeft) "ب" else "a", style = MaterialTheme.typography.headlineSmall, fontFamily = font.family)
        }
        Setting.TextSize -> TextSizeRow(settings.textSize) { v -> change { it.copy(textSize = v) } }
        Setting.Paper -> TileRow(Icons.Outlined.Texture, title, hint, paperOptions(s), settings.paper, { v -> change { it.copy(paper = v) } }) { paper ->
            Box(Modifier.fillMaxSize().paper(paper, 13.dp))
        }
        Setting.Haptics -> SwitchRow(Icons.Rounded.Vibration, title, hint, settings.haptics) { v -> change { it.copy(haptics = v) } }

        Setting.AppIcon -> AppIconRow(settings, change, actions.onPreviewLaunch)
        Setting.LaunchAnimation -> SwitchRow(Icons.Rounded.AutoAwesome, title, hint, settings.launchAnimation) { v -> change { it.copy(launchAnimation = v) } }

        Setting.SidebarParts -> SidebarEditor(settings.sidebar, onChange = { layout -> change { it.copy(sidebar = layout) } })

        Setting.DefaultView -> ChoiceRow(Icons.Outlined.GridView, title, layoutOptions(s), settings.defaultView) { v -> change { it.copy(defaultView = v) } }
        Setting.Sort -> MenuRow(
            Icons.AutoMirrored.Outlined.Sort,
            title,
            listOf(NoteSort.Edited to s.sortEdited, NoteSort.Created to s.sortCreated, NoteSort.Title to s.sortTitle, NoteSort.Manual to s.sortManual),
            settings.sort,
        ) { v -> change { it.copy(sort = v) } }
        Setting.GroupByDate -> SwitchRow(Icons.Outlined.CalendarMonth, title, hint, settings.groupByDate) { v -> change { it.copy(groupByDate = v) } }
        Setting.Previews -> SwitchRow(Icons.Outlined.ShortText, title, hint, settings.showPreviews) { v -> change { it.copy(showPreviews = v) } }
        Setting.NewNote -> ChoiceRow(Icons.Outlined.Title, title, newNoteOptions(s), settings.newNoteStartsWith) { v -> change { it.copy(newNoteStartsWith = v) } }
        Setting.NoteDate -> SwitchRow(Icons.Outlined.Today, title, hint, settings.showNoteDate) { v -> change { it.copy(showNoteDate = v) } }
        Setting.CheckedToBottom -> SwitchRow(Icons.Outlined.Checklist, title, hint, settings.checkedToBottom) { v -> change { it.copy(checkedToBottom = v) } }
        Setting.Sums -> SwitchRow(Icons.Outlined.Calculate, title, hint, settings.workOutSums) { v -> change { it.copy(workOutSums = v) } }
        Setting.TrashDays -> {
            // A number set elsewhere stays among the choices, so opening the menu never loses it.
            val choices = (TrashChoices + settings.trashDays).distinct().map { days -> days to if (days == 0) s.keepForever else s.keepDays(days) }
            MenuRow(Icons.Outlined.DeleteSweep, title, choices, settings.trashDays) { v -> change { it.copy(trashDays = v) } }
        }
        Setting.ConfirmDelete -> SwitchRow(Icons.Outlined.VerifiedUser, title, hint, settings.confirmDelete) { v -> change { it.copy(confirmDelete = v) } }
        Setting.RemindersOff -> {
            val reminders = LocalReminders.current
            ActionRow(Icons.Outlined.NotificationsOff, title, hint) {
                scope.launch {
                    if (reminders?.allow() == false) reminders.openSettings()
                    actions.onRemindersAsked()
                }
            }
        }

        Setting.Language -> ChoiceRow(Icons.Outlined.Language, title, languageOptions(s), settings.language) { v -> change { it.copy(language = v) } }
        Setting.WeekStart -> {
            val system = systemWeekStart()
            val days = WeekStart.entries.map { it to if (it == WeekStart.System) s.systemIs(s.weekStartDay(system)) else s.weekStartDay(it.day(system)) }
            MenuRow(Icons.Outlined.CalendarViewWeek, title, days, settings.weekStart) { v -> change { it.copy(weekStart = v) } }
        }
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
        Setting.QuickSaveFormat -> ChoiceRow(Icons.Outlined.InsertDriveFile, title, formatOptions(s), settings.quickSaveFormat, hint) { v -> change { it.copy(quickSaveFormat = v) } }
        Setting.BackUp -> ActionRow(Icons.Outlined.Inventory2, title, s.lastBackup(settings.lastBackup?.let { s.stamp(stamp(it, Clock.System.now().toEpochMilliseconds(), TimeZone.currentSystemDefault())) }), actions.onBackUp)
        Setting.Restore -> ActionRow(Icons.Outlined.SettingsBackupRestore, title, hint, actions.onRestore)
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

        Setting.CalendarInDock -> ExperimentRow(setting, s.experimentCalendar, settings, change)
        Setting.ColorFromPicture -> ExperimentRow(setting, s.experimentColor, settings, change)
        Setting.PaintTicks -> ExperimentRow(setting, s.experimentPaint, settings, change)

        Setting.Version -> ActionRow(Icons.Outlined.Info, title, if (actions.version.isBlank()) s.aboutTagline else s.version(actions.version) + "\n" + s.aboutTagline, null)
        Setting.Licence -> ActionRow(Icons.Outlined.Gavel, title, "GPL-3.0-or-later", null)
    }
}

/** A change on trial: what it changes and where to try it, with its switch. */
@Composable
private fun ExperimentRow(setting: Setting, words: ExperimentWords, settings: AppSettings, change: ((AppSettings) -> AppSettings) -> Unit) {
    val experiment = setting.experiment ?: return
    val icon = when (setting) {
        Setting.CalendarInDock -> Icons.Outlined.CalendarMonth
        Setting.ColorFromPicture -> Icons.Outlined.Colorize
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
            }
        },
    ) { on -> change { it.copy(experiments = if (on) it.experiments + experiment else it.experiments - experiment) } }
}
