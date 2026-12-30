// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.SaveTo
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.TimeFormat
import app.sheaf.core.model.WeekStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsCatalogTest {
    private val everything = SettingsOffer(dynamicColor = true, lock = true, sync = true, saveFolder = true, remindersOff = true, glass = true, glassOn = true, autoBackups = true, autoBackupsOn = true, backupClock = true, frames = true, fullRate = true, fontChosen = true, opening = true, space = true, cache = true, searchIndex = true, developer = true, breaking = true, reports = true, feedback = true, shake = true, updates = true, news = true, source = true, policy = true, donate = true, works = true, learn = true, keep = true)

    private fun first(query: String, s: SheafStrings, offer: SettingsOffer = everything) = searchSettings(query, s, offer).firstOrNull()

    private fun assertFinds(setting: Setting, query: String, s: SheafStrings) =
        assertTrue(searchSettings(query, s, everything).take(3).any { it.setting == setting }, "“$query” should find $setting, found ${searchSettings(query, s, everything)}")

    @Test
    fun everySettingIsOnItsPageOnce() {
        for (page in SettingsPage.entries) {
            assertEquals(Setting.entries.filter { it.page == page }.toSet(), settingsOn(page, EnglishStrings, everything).toSet(), "$page")
        }
        assertEquals(Setting.entries.size, SettingsPage.entries.sumOf { settingsOn(it, EnglishStrings, everything).size })
    }

    @Test
    fun everySettingIsFoundByItsOwnName() {
        for (s in listOf(EnglishStrings, ArabicStrings)) {
            for (setting in Setting.entries) assertEquals(setting, searchSettings(setting.title(s), s, everything).firstNotNullOfOrNull { it.setting }, "${setting.title(s)} in ${s.language}")
            for (page in SettingsPage.entries) assertTrue(searchSettings(page.title(s), s, everything).any { it == SettingHit(page, null) }, "$page")
        }
    }

    @Test
    fun wordsPeopleUseFindIt() {
        val e = EnglishStrings
        assertFinds(Setting.Theme, "DARK mode", e)
        assertFinds(Setting.Accent, "color", e)
        assertFinds(Setting.Accent, "colour", e)
        assertFinds(Setting.Accent, "verdig", e)
        assertFinds(Setting.AppLock, "fingerprint", e)
        assertFinds(Setting.TrashDays, "trash", e)
        assertFinds(Setting.BackUp, "backup", e)
        assertFinds(Setting.Restore, "recover", e)
        assertFinds(Setting.BackUp, "zip", e)
        assertFinds(Setting.AutoBackup, "automatic backup", e)
        assertFinds(Setting.BackupEvery, "schedule", e)
        assertFinds(Setting.DockParts, "bottom navigation", e)
        assertFinds(Setting.MotionPace, "animation speed", e)
        assertFinds(Setting.ClearCache, "cache", e)
        assertEquals(SettingHit(SettingsPage.Developer, null), first("developer options", e))
        // What the pages were called before.
        assertTrue(searchSettings("smoothness", e, everything).any { it.page == SettingsPage.Developer })
        assertFinds(Setting.LiquidGlass, "glass", e)
        assertFinds(Setting.Export, "markdown", e)
        assertFinds(Setting.TimeFormat, "24", e)
        assertFinds(Setting.WeekStart, "saturday", e)
        assertFinds(Setting.CheckedToBottom, "todo", e)
        assertFinds(Setting.CheckedToBottom, "to-do", e)
        assertEquals(SettingHit(SettingsPage.Sync, null), first("cloud", e))
    }

    @Test
    fun arabicIsFoundWithoutItsMarksHamzasOrArticle() {
        val a = ArabicStrings
        assertFinds(Setting.AppLock, "البصمه", a)
        assertFinds(Setting.AppLock, "بَصمة", a)
        assertFinds(Setting.AppLock, "امان", a)
        assertFinds(Setting.Language, "انجليزي", a)
        assertFinds(Setting.Language, "الإنجليزي", a)
        assertFinds(Setting.TimeFormat, "ساعه", a)
        assertFinds(Setting.TimeFormat, "٢٤", a)
        assertFinds(Setting.Font, "الخط", a)
        assertFinds(Setting.TrashDays, "سلة المهملات", a)
        assertFinds(Setting.Accent, "لون", a)
        assertFinds(Setting.BackUp, "نسخ احتياطي", a)
        assertFinds(Setting.BackUp, "مضغوط", a)
        assertFinds(Setting.AutoBackup, "تلقائي", a)
        assertFinds(Setting.BackupAt, "وقت", a)
        assertFinds(Setting.LiquidGlass, "زجاج", a)
        assertFinds(Setting.Restore, "استرجاع", a)
        // The other language works too, whatever the app is showing.
        assertFinds(Setting.Theme, "dark", a)
        assertFinds(Setting.Theme, "داكن", EnglishStrings)
    }

    @Test
    fun everyWordCountsAndNonsenseFindsNothing() {
        assertTrue(searchSettings("text size", EnglishStrings, everything).none { it.setting == Setting.Theme })
        assertTrue(searchSettings("giraffe", EnglishStrings, everything).isEmpty())
        assertTrue(searchSettings("dark giraffe", EnglishStrings, everything).isEmpty())
        assertTrue(searchSettings("  ", EnglishStrings, everything).isEmpty())
        assertTrue(searchSettings("؟!", ArabicStrings, everything).isEmpty())
    }

    /** What is only offered once automatic backups are on is still what someone looks for to turn them on. */
    @Test
    fun aScheduleIsFoundBeforeThereIsOne() {
        val off = SettingsOffer(backups = true, autoBackups = true)
        for (word in listOf("schedule", "weekly", "daily")) assertEquals(Setting.AutoBackup, searchSettings(word, EnglishStrings, off).first().setting, word)
        for (word in listOf("جدولة", "أسبوعي", "يومي")) assertEquals(Setting.AutoBackup, searchSettings(word, ArabicStrings, off).first().setting, word)
        // Notes that come from elsewhere in one file.
        assertTrue(searchSettings("obsidian", EnglishStrings, off).any { it.setting == Setting.ImportZip })
    }

    @Test
    fun whatTheDeviceLacksIsNeitherFoundNorListed() {
        val computer = SettingsOffer()
        assertTrue(searchSettings("fingerprint", EnglishStrings, computer).isEmpty())
        assertTrue(searchSettings("webdav", EnglishStrings, computer).isEmpty())
        assertEquals(false, computer.has(SettingsPage.Privacy))
        assertEquals(false, computer.has(SettingsPage.Sync))
        assertTrue(computer.has(SettingsPage.Saving))
    }

    private fun summary(page: SettingsPage, settings: AppSettings, s: SheafStrings, wallpaper: Boolean = false) =
        pageSummary(page, settings, s, wallpaper, systemWeekStart = 6, version = "0.1.0", folderName = ::lastFolder, syncSummary = null)

    @Test
    fun eachPageSaysItsState() {
        val e = EnglishStrings
        val a = ArabicStrings
        val chosen = AppSettings(
            theme = ThemeMode.Dark, accent = AccentSeed.Verdigris, language = AppLanguage.English, weekStart = WeekStart.Monday, timeFormat = TimeFormat.Hours24,
            defaultView = LibraryLayout.Gallery, sort = NoteSort.Title, saveTo = SaveTo.Folder, saveFolder = "/home/sara/Papers/",
            appLock = true, experiments = setOf(Experiment.PaintTicks, Experiment.LiquidGlass), dock = DockLayout.Default.show(DockItem.Calendar, true), font = NoteFont.Serif,
        )
        assertEquals("Dark, Verdigris", summary(SettingsPage.Appearance, chosen, e))
        assertEquals("داكن، زنجاري", summary(SettingsPage.Appearance, chosen, a))
        assertEquals("System, Wallpaper colours", summary(SettingsPage.Appearance, AppSettings(), e, wallpaper = true))
        // The switch means nothing where there is no wallpaper to read.
        assertEquals("System, Verdigris", summary(SettingsPage.Appearance, AppSettings(), e))
        assertEquals("Serif", summary(SettingsPage.Text, chosen, e))
        assertEquals("System font, Large", summary(SettingsPage.Text, AppSettings(textSize = TextSize.Large), e))
        assertEquals("Gallery, by title", summary(SettingsPage.Lists, chosen, e))
        assertEquals("English, week from Monday, 24-hour", summary(SettingsPage.Time, chosen, e))
        assertEquals("System, week from Saturday", summary(SettingsPage.Time, AppSettings(), e))
        // Whether the notes are kept anywhere but here comes before what the page is for.
        assertEquals(e.backUpSummary, summary(SettingsPage.Saving, chosen, e))
        assertEquals("No backup yet", pageSummary(SettingsPage.Saving, chosen, e, false, 6, "0.1.0", ::lastFolder, null, kept = "No backup yet"))
        assertEquals("App lock on", summary(SettingsPage.Privacy, chosen, e))
        assertEquals("2 on", summary(SettingsPage.Experiments, chosen, e))
        assertEquals("اثنتان مفعّلتان", summary(SettingsPage.Experiments, chosen, a))
        assertEquals("1 on", summary(SettingsPage.Experiments, AppSettings(), e), "the map")
        assertEquals("All off", summary(SettingsPage.Experiments, AppSettings().trying(Experiment.NoteMap, false), e))
        assertEquals("Version 0.1.0", summary(SettingsPage.About, chosen, e))
        assertNull(summary(SettingsPage.Sync, chosen, e))
    }
}
