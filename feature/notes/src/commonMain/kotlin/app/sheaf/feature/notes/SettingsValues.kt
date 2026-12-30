// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.model.GripSide
import app.sheaf.core.designsystem.title
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.Stamp
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.GlassLook
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.MotionPace
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.SaveTo
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.model.TimeFormat
import app.sheaf.core.model.WeekStart

/** How a setting that is only on or off is read and changed. */
internal class OnOff(val isOn: (AppSettings) -> Boolean, val turn: AppSettings.(Boolean) -> AppSettings)

/** One of the fonts that come with Sheaf is chosen. */
internal val AppSettings.fontChosen: Boolean get() = arabicFont != null || latinFont != null

/** Null for a setting with more to choose, and for the app's lock, which changes only past an unlock. */
internal val Setting.onOff: OnOff?
    get() = when (this) {
        Setting.DynamicColor -> OnOff({ it.dynamicColor }) { copy(dynamicColor = it) }
        Setting.PureBlack -> OnOff({ it.pureBlack }) { copy(pureBlack = it) }
        Setting.FontEverywhere -> OnOff({ it.fontEverywhere }) { copy(fontEverywhere = it) }
        Setting.Haptics -> OnOff({ it.haptics }) { copy(haptics = it) }
        Setting.FullRate -> OnOff({ it.fullRate }) { copy(fullRate = it) }
        Setting.LighterEffects -> OnOff({ it.lighterEffects }) { copy(lighterEffects = it) }
        Setting.FrameMeter -> OnOff({ it.frameMeter }) { copy(frameMeter = it) }
        Setting.LaunchAnimation -> OnOff({ it.launchAnimation }) { copy(launchAnimation = it) }
        Setting.GroupByDate -> OnOff({ it.groupByDate }) { copy(groupByDate = it) }
        Setting.Previews -> OnOff({ it.showPreviews }) { copy(showPreviews = it) }
        Setting.NoteDate -> OnOff({ it.showNoteDate }) { copy(showNoteDate = it) }
        Setting.HideBars -> OnOff({ it.hideBars }) { copy(hideBars = it) }
        Setting.CheckedToBottom -> OnOff({ it.checkedToBottom }) { copy(checkedToBottom = it) }
        Setting.TodosInLists -> OnOff({ it.todosInLists }) { copy(todosInLists = it) }
        Setting.DoneDates -> OnOff({ it.doneDates }) { copy(doneDates = it) }
        Setting.AskFileName -> OnOff({ it.askFileName }) { copy(askFileName = it) }
        Setting.Sums -> OnOff({ it.workOutSums }) { copy(workOutSums = it) }
        Setting.ConfirmDelete -> OnOff({ it.confirmDelete }) { copy(confirmDelete = it) }
        // What isn't answered yet isn't sent, so it reads as off.
        Setting.ShareUsage -> OnOff({ it.sharing.usage == true }) { copy(sharing = sharing.copy(usage = it)) }
        Setting.ShareCrashes -> OnOff({ it.sharing.crashes == true }) { copy(sharing = sharing.copy(crashes = it)) }
        Setting.CheckUpdates -> OnOff({ it.updates.check }) { copy(updates = updates.copy(check = it)) }
        Setting.UpdateByItself -> OnOff({ it.updates.byItself }) { copy(updates = updates.copy(byItself = it)) }
        else -> experiment?.let { trial -> OnOff({ trial in it.experiments }) { on -> trying(trial, on) } }
    }

/** Why a switch does nothing as things are; null while it does. */
internal fun Setting.rests(settings: AppSettings, s: SheafStrings): String? = s.pureBlackNeedsDark.takeIf { this == Setting.PureBlack && settings.theme == ThemeMode.Light }

/** What a setting with choices is set to, in words; null for the others. */
internal fun Setting.value(settings: AppSettings, s: SheafStrings, systemWeekStart: Int, folderName: (String) -> String): String? = when (this) {
    Setting.Theme -> themeOptions(s).nameOf(settings.theme)
    Setting.Accent -> s.accentNames[settings.accent.ordinal]
    Setting.Font -> s.fontSettingNames[settings.font.ordinal]
    Setting.ArabicFont -> settings.arabicFont?.title ?: s.systemFont
    Setting.LatinFont -> settings.latinFont?.title ?: s.systemFont
    Setting.TextSize -> s.textSizeNames[settings.textSize.ordinal]
    Setting.Paper -> paperOptions(s).nameOf(settings.paper)
    Setting.AppIcon -> s.appIconNames[settings.appIcon.ordinal]
    Setting.DefaultView -> layoutOptions(s).nameOf(settings.defaultView)
    Setting.Sort -> sortOptions(s).nameOf(settings.sort)
    Setting.NewNote -> newNoteOptions(s).nameOf(settings.newNoteStartsWith)
    Setting.TrashDays -> trashDaysName(settings.trashDays, s)
    Setting.Language -> languageOptions(s).nameOf(settings.language)
    Setting.WeekStart -> weekOptions(s, systemWeekStart).nameOf(settings.weekStart)
    Setting.TimeFormat -> clockOptions(s).nameOf(settings.timeFormat)
    Setting.SaveTo -> when (settings.saveTo) {
        SaveTo.Downloads -> s.saveToDownloads
        SaveTo.Folder -> settings.saveFolder?.let(folderName) ?: s.saveToFolder
        SaveTo.Ask -> s.saveToAsk
    }
    Setting.SaveFolder -> settings.saveFolder?.let(folderName)
    Setting.FileNaming -> s.fileNamings[settings.fileNaming.ordinal].first
    Setting.AutoBackup -> if (settings.backups.on) s.settingOn else s.settingOff
    Setting.BackupEvery -> rhythmOptions(s).nameOf(settings.backups.every)
    Setting.BackupAt -> timeOfDay(settings.backups.at, s)
    Setting.BackupAfter -> backupAfterName(settings.backups.afterChanges, s)
    Setting.BackupFolder -> settings.backups.folder?.let(folderName) ?: s.backupOwnFolder
    Setting.BackupKeep -> backupKeepName(settings.backups.keep, s)
    Setting.GlassKind -> glassOptions(s).nameOf(settings.glass)
    Setting.MotionPace -> paceOptions(s).nameOf(settings.motionPace)
    Setting.DockParts -> s.listed(settings.dock.shown.map { it.title(s) })
    Setting.WritingBar -> s.listed(settings.editorBar.shown.map { it.title(s) })
    Setting.GripSide -> gripOptions(s).nameOf(settings.gripSide)
    Setting.AppLock -> if (settings.appLock) s.lockOn else s.lockOff
    else -> null
}

internal fun <T> List<Pair<T, String>>.nameOf(value: T): String? = firstOrNull { it.first == value }?.second

internal fun themeOptions(s: SheafStrings) = listOf(ThemeMode.System to s.themeSystem, ThemeMode.Light to s.themeLight, ThemeMode.Dark to s.themeDark)

internal fun paperOptions(s: SheafStrings) = listOf(PaperStyle.Plain to s.paperPlain, PaperStyle.Lines to s.paperLines, PaperStyle.Grid to s.paperGrid)

internal fun languageOptions(s: SheafStrings) = listOf(AppLanguage.System to s.languageSystem, AppLanguage.English to ENGLISH, AppLanguage.Arabic to ARABIC)

internal fun newNoteOptions(s: SheafStrings) =
    listOf(NewNoteStyle.Title to s.startWithTitle, NewNoteStyle.Heading to s.startWithHeading, NewNoteStyle.Body to s.startWithBody)

internal fun layoutOptions(s: SheafStrings) = listOf(LibraryLayout.List to s.layoutList, LibraryLayout.Gallery to s.layoutGallery)

internal fun sortOptions(s: SheafStrings) =
    listOf(NoteSort.Edited to s.sortEdited, NoteSort.Created to s.sortCreated, NoteSort.Title to s.sortTitle, NoteSort.Manual to s.sortManual)

internal fun clockOptions(s: SheafStrings) = listOf(TimeFormat.System to s.timeSystem, TimeFormat.Hours12 to s.time12, TimeFormat.Hours24 to s.time24)

internal fun rhythmOptions(s: SheafStrings) =
    listOf(BackupRhythm.Off to s.backupNever, BackupRhythm.Daily to s.backupDaily, BackupRhythm.Weekly to s.backupWeekly, BackupRhythm.Monthly to s.backupMonthly)

internal fun backupAfterName(count: Int, s: SheafStrings) = if (count == 0) s.backupAfterOff else s.backupAfterCount(count)

internal fun backupKeepName(count: Int, s: SheafStrings) = if (count == 0) s.backupKeepAll else s.backupKeepCount(count)

/** What [setting] is set to in words, a switch included; null for what only does something. */
internal fun Setting.said(settings: AppSettings, s: SheafStrings, systemWeekStart: Int, folderName: (String) -> String): String? =
    onOff?.let { if (it.isOn(settings)) s.settingOn else s.settingOff } ?: value(settings, s, systemWeekStart, folderName)

/** The setting of [page] that is another in [after] than in [before], if one is. */
internal fun changedOn(page: SettingsPage, before: AppSettings, after: AppSettings): Setting? =
    if (before == after) null else Setting.entries.firstOrNull { it.page == page && it.taken(from = after, into = before) != before }

/** A time of day as the clock's setting writes it. */
internal fun timeOfDay(minutes: Int, s: SheafStrings) = s.stamp(Stamp.Time(minutes / 60, minutes % 60))

internal fun gripOptions(s: SheafStrings) = listOf(GripSide.LineEnd to s.gripLineEnd, GripSide.Right to s.gripRight, GripSide.Left to s.gripLeft)

internal fun glassOptions(s: SheafStrings) = listOf(GlassLook.Clear to s.glassClear, GlassLook.Frosted to s.glassFrosted)

internal fun paceOptions(s: SheafStrings) = MotionPace.entries.map { it to s.motionPaceNames[it.ordinal] }

internal fun weekOptions(s: SheafStrings, system: Int) =
    WeekStart.entries.map { it to if (it == WeekStart.System) s.systemIs(s.weekStartDay(system)) else s.weekStartDay(it.day(system)) }

internal fun trashDaysName(days: Int, s: SheafStrings) = if (days == 0) s.keepForever else s.keepDays(days)

/**
 * [into] with this setting as it is in [from]. A few stay as they are: the lock, which changes only past an unlock; the
 * sidebar, which has a way back of its own; and the language, since a page put back into one that someone can't read
 * would leave them stranded; and what may be sent, which is an answer to a question and not a taste.
 */
internal fun Setting.taken(from: AppSettings, into: AppSettings): AppSettings {
    if (this == Setting.ShareUsage || this == Setting.ShareCrashes) return into
    onOff?.let { return it.turn(into, it.isOn(from)) }
    return when (this) {
        Setting.Theme -> into.copy(theme = from.theme)
        Setting.Accent -> into.copy(accent = from.accent)
        Setting.Font -> into.copy(font = from.font)
        Setting.ArabicFont -> into.copy(arabicFont = from.arabicFont)
        Setting.LatinFont -> into.copy(latinFont = from.latinFont)
        Setting.TextSize -> into.copy(textSize = from.textSize)
        Setting.Paper -> into.copy(paper = from.paper)
        Setting.AppIcon -> into.copy(appIcon = from.appIcon)
        Setting.DefaultView -> into.copy(defaultView = from.defaultView)
        Setting.Sort -> into.copy(sort = from.sort)
        Setting.NewNote -> into.copy(newNoteStartsWith = from.newNoteStartsWith)
        Setting.TrashDays -> into.copy(trashDays = from.trashDays)
        Setting.WeekStart -> into.copy(weekStart = from.weekStart)
        Setting.TimeFormat -> into.copy(timeFormat = from.timeFormat)
        Setting.SaveTo -> into.copy(saveTo = from.saveTo)
        Setting.FileNaming -> into.copy(fileNaming = from.fileNaming)
        Setting.GlassKind -> into.copy(glass = from.glass)
        Setting.MotionPace -> into.copy(motionPace = from.motionPace)
        Setting.DockParts -> into.copy(dock = from.dock)
        Setting.Shake -> into.copy(shake = from.shake)
        Setting.TryBetas -> into.copy(updates = into.updates.copy(betas = from.updates.betas))
        Setting.WritingBar -> into.copy(editorBar = from.editorBar)
        Setting.GripSide -> into.copy(gripSide = from.gripSide)
        else -> into
    }
}

/** [into] with everything [page] shows here as it is in [from]. With new [AppSettings], that puts the page back. */
internal fun pageTaken(page: SettingsPage, from: AppSettings, into: AppSettings, offer: SettingsOffer): AppSettings {
    // Which glass is only shown while glass is on, a switch of the same page: the two go together, and come back together.
    // So do the fonts and where they are used.
    val shown = offer.copy(
        glassOn = listOf(from, into).any { Experiment.LiquidGlass in it.experiments },
        fontChosen = listOf(from, into).any { it.fontChosen },
    )
    return Setting.entries.filter { it.page == page && shown.has(it) }.fold(into) { settings, setting -> setting.taken(from, settings) }
}

/** What the settings say about the notes themselves. */
class LibraryGlance(
    val notes: Int,
    val folders: Int,
    /** Notes made or changed since the last backup of everything. */
    val changed: Int,
    /** A note has a reminder still to come. */
    val reminding: Boolean,
    /** Locked notes, which a backup made without anyone there leaves out. */
    val locked: Int = 0,
)

/** Whether the notes are kept anywhere but here, in a few words. [wants] when that could do with someone's attention. */
internal class Safekeeping(val words: String, val wants: Boolean)

/**
 * [backedUp] is when everything was last backed up, in words. Null when there is nothing to keep, where backups can't be
 * made, and when the notes are synced: the row of that page already says how that is going.
 */
internal fun safekeeping(glance: LibraryGlance, settings: AppSettings, offer: SettingsOffer, s: SheafStrings, backedUp: String?): Safekeeping? = when {
    glance.notes == 0 || !offer.backups || (offer.sync && settings.sync.provider != SyncProvider.None) -> null
    offer.autoBackups && settings.backups.on && settings.backups.failed -> Safekeeping(s.autoBackupFailed, wants = true)
    backedUp == null -> Safekeeping(s.noBackupYet, wants = true)
    glance.changed > 0 -> Safekeeping(s.changedSince(glance.changed), wants = false)
    else -> Safekeeping(s.lastBackup(backedUp), wants = false)
}
