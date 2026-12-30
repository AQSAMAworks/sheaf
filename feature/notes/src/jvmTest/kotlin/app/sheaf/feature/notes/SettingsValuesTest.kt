// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.GlassLook
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.SaveTo
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.model.TimeFormat
import app.sheaf.core.model.Sharing
import app.sheaf.core.model.UpdatePlan
import app.sheaf.core.model.WeekStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import app.sheaf.core.model.ArabicFont
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.MotionPace
import app.sheaf.core.model.LatinFont

class SettingsValuesTest {
    private val everything = SettingsOffer(dynamicColor = true, lock = true, sync = true, saveFolder = true, remindersOff = true, glass = true, autoBackups = true, autoBackupsOn = true, backupClock = true, frames = true, fullRate = true, fontChosen = true, opening = true, space = true, cache = true, searchIndex = true, developer = true, breaking = true, reports = true, feedback = true, shake = true, updates = true, news = true, source = true, policy = true, donate = true, works = true, learn = true, keep = true)

    /** Every setting away from where it starts. */
    private val changed = AppSettings().let { start ->
        start.copy(
            theme = ThemeMode.Dark, dynamicColor = !start.dynamicColor, accent = AccentSeed.entries.last(), pureBlack = !start.pureBlack,
            font = NoteFont.Serif, textSize = TextSize.entries.last(), paper = PaperStyle.Grid, haptics = !start.haptics,
            appIcon = AppIcon.entries.last(), launchAnimation = !start.launchAnimation,
            defaultView = LibraryLayout.Gallery, sort = NoteSort.Title, groupByDate = !start.groupByDate, showPreviews = !start.showPreviews,
            newNoteStartsWith = NewNoteStyle.entries.first { it != start.newNoteStartsWith }, showNoteDate = !start.showNoteDate, hideBars = !start.hideBars,
            checkedToBottom = !start.checkedToBottom, workOutSums = !start.workOutSums, trashDays = 7, confirmDelete = !start.confirmDelete,
            arabicFont = ArabicFont.Amiri, latinFont = LatinFont.Lora, fontEverywhere = true, fullRate = !start.fullRate, frameMeter = !start.frameMeter,
            language = AppLanguage.Arabic, weekStart = WeekStart.Monday, timeFormat = TimeFormat.Hours24,
            saveTo = SaveTo.Ask, backups = BackupPlan(BackupRhythm.Weekly, at = 22 * 60, afterChanges = 25, keep = 0, folder = "/home/sara/Copies/"), appLock = true, experiments = Experiment.entries.toSet(), glass = GlassLook.Frosted,
            dock = DockLayout.Default.show(DockItem.Pinned, true).show(DockItem.Map, true), motionPace = MotionPace.Quick, lighterEffects = true,
            sharing = Sharing(usage = true, crashes = false), updates = UpdatePlan(check = false, betas = true, byItself = false), shake = true,
        )
    }

    @Test
    fun aPagePutBackIsAsItStartedAndTouchesNoOtherPage() {
        val back = SettingsPage.entries.associateWith { pageTaken(it, AppSettings(), changed, everything) }
        val start = AppSettings()
        assertEquals(changed.copy(theme = start.theme, dynamicColor = start.dynamicColor, accent = start.accent, pureBlack = start.pureBlack, haptics = start.haptics, fullRate = start.fullRate, lighterEffects = false), back[SettingsPage.Appearance])
        assertEquals(changed.copy(font = start.font, arabicFont = null, latinFont = null, fontEverywhere = false, textSize = start.textSize, paper = start.paper), back[SettingsPage.Text])
        assertEquals(changed.copy(experiments = start.experiments, glass = start.glass), back[SettingsPage.Experiments])
        // The language someone reads, and a lock or backups someone set, are not swept along.
        assertEquals(changed, back[SettingsPage.Saving])
        assertEquals(changed.copy(saveTo = start.saveTo), back[SettingsPage.Files])
        assertEquals(changed.copy(weekStart = start.weekStart, timeFormat = start.timeFormat), back[SettingsPage.Time])
        // Nor is what someone answered about what may be sent.
        assertEquals(changed, back[SettingsPage.Privacy])
        // All of them together leave nothing but those.
        val all = SettingsPage.entries.fold(changed) { now, page -> pageTaken(page, AppSettings(), now, everything) }
        assertEquals(start.copy(language = AppLanguage.Arabic, appLock = true, backups = changed.backups, sharing = changed.sharing), all)
    }

    @Test
    fun whatAPageLostComesBackAndLaterChangesElsewhereStay() {
        val reset = pageTaken(SettingsPage.Appearance, AppSettings(), changed, everything)
        val later = reset.copy(trashDays = 60)
        assertEquals(changed.copy(trashDays = 60), pageTaken(SettingsPage.Appearance, changed, later, everything))
    }

    /** The switch that shows which glass is on the page it is put back with. */
    @Test
    fun theKindOfGlassGoesAndComesBackWithTheGlass() {
        val reset = pageTaken(SettingsPage.Experiments, AppSettings(), changed, everything)
        assertEquals(changed, pageTaken(SettingsPage.Experiments, changed, reset, everything))
        // With glass off again, a kind chosen before isn't something to put back.
        val off = AppSettings(glass = GlassLook.Frosted)
        assertEquals(off, pageTaken(SettingsPage.Experiments, AppSettings(), off, everything))
    }

    /** Trying the map puts it on the dock, where it is seen, and giving it up takes it off and leaves the rest. */
    @Test
    fun theMapComesOntoTheDockWithItsSwitch() {
        val map = Setting.entries.first { it.experiment == Experiment.NoteMap }.onOff!!
        val without = AppSettings().trying(Experiment.NoteMap, false)
        val mine = without.copy(dock = without.dock.show(DockItem.Calendar, true))
        val tried = map.turn(mine, true)
        assertEquals(mine.dock.shown + DockItem.Map, tried.dock.shown)
        assertEquals(mine, map.turn(tried, false))
        // There is room for five, so on a full dock it waits to be put there.
        val full = mine.copy(dock = mine.dock.show(DockItem.Pinned, true))
        assertEquals(DockLayout.MAX_SHOWN, full.dock.shown.size)
        assertEquals(full.dock, map.turn(full, true).dock)
    }

    @Test
    fun aSwitchThisDeviceLacksIsNotCounted() {
        val computer = SettingsOffer()
        val settings = AppSettings().copy(dynamicColor = !AppSettings().dynamicColor)
        assertEquals(settings, pageTaken(SettingsPage.Appearance, AppSettings(), settings, computer))
        assertNotEquals(settings, pageTaken(SettingsPage.Appearance, AppSettings(), settings, everything))
    }

    @Test
    fun eachSettingIsASwitchOrSaysItsValueOrDoesSomething() {
        val does = setOf(Setting.SidebarParts, Setting.AutoBackup, Setting.RemindersOff, Setting.BackUp, Setting.Restore, Setting.Import, Setting.Export, Setting.TestSmoothness, Setting.OpeningTime, Setting.SpaceUsed, Setting.RebuildSearch, Setting.ClearCache, Setting.LastHold, Setting.CopyDetails, Setting.Version, Setting.Licence,
            Setting.ImportKeep, Setting.ImportZip, Setting.WhatWasSent, Setting.BreakIt, Setting.WriteFeedback, Setting.Shake, Setting.UpdateNow, Setting.TryBetas, Setting.SendThanks, Setting.Star, Setting.Donate,
            Setting.WhatsNew, Setting.Learn, Setting.SourceCode, Setting.PrivacyPolicy, Setting.Works)
        val settings = changed.copy(saveFolder = "/home/sara/Papers/")
        for (s in listOf(EnglishStrings, ArabicStrings)) {
            for (setting in Setting.entries - does) {
                val value = setting.value(settings, s, systemWeekStart = 6, folderName = ::lastFolder)
                if (setting.onOff == null) assertNotNull(value, "$setting") else assertNull(value, "$setting")
            }
        }
        // The lock is no switch to flip in passing.
        assertNull(Setting.AppLock.onOff)
        for (setting in Setting.entries) {
            val onOff = setting.onOff ?: continue
            for (on in listOf(true, false)) assertEquals(on, onOff.isOn(onOff.turn(settings, on)), "$setting")
        }
    }

    @Test
    fun thePageWithTheBackupsSaysWhetherTheNotesAreKeptElsewhere() {
        fun said(notes: Int = 48, changed: Int = 0, provider: SyncProvider = SyncProvider.None, offer: SettingsOffer = everything, backedUp: String? = null, plan: BackupPlan = BackupPlan()) =
            safekeeping(LibraryGlance(notes, 6, changed, reminding = false), AppSettings(sync = SyncSettings(provider = provider), backups = plan), offer, EnglishStrings, backedUp)
                ?.run { words to wants }
        assertEquals("No backup yet" to true, said())
        assertEquals("7 notes changed since the last backup" to false, said(changed = 7, backedUp = "Yesterday"))
        assertEquals("Last backup: Yesterday" to false, said(backedUp = "Yesterday"))
        // One that failed matters only while someone wants them made.
        assertEquals("The last automatic backup didn’t work" to true, said(backedUp = "Yesterday", plan = BackupPlan(BackupRhythm.Daily, failed = true)))
        assertEquals("Last backup: Yesterday" to false, said(backedUp = "Yesterday", plan = BackupPlan(failed = true)))
        assertNull(said(notes = 0))
        assertNull(said(provider = SyncProvider.WebDav))
        assertNull(said(offer = everything.copy(backups = false)))
    }

    /** A small sample says the setting in hand. */
    @Test
    fun thePageKnowsWhichOfItsSettingsWasChanged() {
        val before = AppSettings()
        assertNull(changedOn(SettingsPage.Notes, before, before))
        val after = before.copy(hideBars = !before.hideBars)
        assertEquals(Setting.HideBars, changedOn(SettingsPage.Notes, before, after))
        assertNull(changedOn(SettingsPage.Lists, before, after), "it is on another page")
        assertEquals("Off", Setting.HideBars.said(before.copy(hideBars = false), EnglishStrings, 1) { it })
        assertEquals("By title".lowercase(), Setting.Sort.said(before.copy(sort = NoteSort.Title), EnglishStrings, 1) { it }?.let { "by " + it.lowercase() })
    }

    @Test
    fun aSwitchThatDoesNothingNowSaysWhy() {
        assertEquals(EnglishStrings.pureBlackNeedsDark, Setting.PureBlack.rests(AppSettings(theme = ThemeMode.Light), EnglishStrings))
        assertEquals(null, Setting.PureBlack.rests(AppSettings(theme = ThemeMode.System), EnglishStrings))
        assertEquals(null, Setting.Haptics.rests(AppSettings(theme = ThemeMode.Light), EnglishStrings))
    }
}
