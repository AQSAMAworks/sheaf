// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.GlassLook
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.MotionPace
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.SaveTo
import app.sheaf.core.model.Sharing
import app.sheaf.core.model.SidebarItem
import app.sheaf.core.model.UpdatePlan
import app.sheaf.core.model.SidebarLayout
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.model.TimeFormat
import app.sheaf.core.model.WeekStart
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import app.sheaf.core.model.ArabicFont
import app.sheaf.core.model.LatinFont

class SettingsRepositoryTest {
    private val dir = Files.createTempDirectory("sheaf-settings").toString()

    private fun TestScope.settings(store: NoteStore) =
        SettingsRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))

    /** The bar of someone who does without the map. */
    private val withoutMap = DockLayout.Default.show(DockItem.Map, false)

    private val everythingChanged = AppSettings(
        theme = ThemeMode.Dark,
        language = AppLanguage.Arabic,
        sort = NoteSort.Title,
        groupByDate = false,
        showPreviews = false,
        checkedToBottom = false,
        workOutSums = false,
        newNoteStartsWith = NewNoteStyle.Body,
        textSize = TextSize.ExtraLarge,
        paper = PaperStyle.Grid,
        trashDays = 0,
        confirmDelete = false,
        defaultView = LibraryLayout.Gallery,
        dynamicColor = false,
        accent = AccentSeed.Plum,
        pureBlack = true,
        glass = GlassLook.Frosted,
        recentSearches = listOf("launch plan", "عدس"),
        foldedFolders = setOf(FolderId("one"), FolderId("two")),
        sidebar = SidebarLayout.Default.show(SidebarItem.Week, false).inOrder(SidebarItem.entries.reversed()),
        weekStart = WeekStart.Saturday,
        timeFormat = TimeFormat.Hours24,
        font = NoteFont.Serif,
        arabicFont = ArabicFont.MarkaziText,
        latinFont = LatinFont.SourceSans3,
        fontEverywhere = true,
        fullRate = false,
        frameMeter = true,
        showNoteDate = false,
        hideBars = false,
        saveTo = SaveTo.Folder,
        saveFolder = "/home/me/Papers",
        appLock = true,
        experiments = setOf(Experiment.ColorFromPicture, Experiment.PaintTicks),
        dock = withoutMap.show(DockItem.Pinned, true).show(DockItem.Search, false),
        motionPace = MotionPace.Quick,
        lighterEffects = true,
        sync = SyncSettings(
            provider = SyncProvider.WebDav,
            automatic = false,
            unmeteredOnly = true,
            webDavUrl = "https://cloud.example/dav",
            webDavUser = "me",
            folder = "/home/me/Sync",
            driveAccount = "me@example.com",
            lastSync = 12,
        ),
        appIcon = AppIcon.Pulse,
        launchAnimation = false,
        knowsMap = true,
        lastBackup = 34,
        backups = BackupPlan(BackupRhythm.Weekly, at = 7 * 60 + 30, afterChanges = 25, keep = 0, folder = "/home/me/Kept", failed = true),
        sharing = Sharing(usage = false, crashes = true),
        updates = UpdatePlan(check = false, betas = true, byItself = false),
        shake = false,
        developer = true,
        welcomed = true,
        hints = setOf("Dock", "Shake"),
        lastHint = 56,
        since = 7,
        supportAsked = true,
        newsSeen = 261228360,
    )

    @Test
    fun recentSearchesKeepTheNewestOnceAndForgetTheOldest() {
        var settings = AppSettings()
        listOf("one", "two", "  ", "One ").forEach { settings = settings.withRecentSearch(it) }
        assertEquals(listOf("One", "two"), settings.recentSearches)
        (1..12).forEach { settings = settings.withRecentSearch("q$it") }
        assertEquals(AppSettings.MAX_RECENT_SEARCHES, settings.recentSearches.size)
        assertEquals("q12", settings.recentSearches.first())
        assertEquals(emptyList(), settings.copy(recentSearches = emptyList()).recentSearches)
    }

    @Test
    fun aNewDeviceHasTheDefaults() = runTest {
        noteEngine().openStore(dir).use { store -> assertEquals(AppSettings(), settings(store).settings.value) }
    }

    @Test
    fun settingsSurviveReopeningTheStore() = runTest {
        noteEngine().openStore(dir).use { store ->
            val settings = settings(store)
            settings.update { everythingChanged }
            assertEquals(everythingChanged, settings.settings.value)
            settings.change { it.copy(trashDays = 7) }.join()
        }
        noteEngine().openStore(dir).use { store ->
            assertEquals(everythingChanged.copy(trashDays = 7), settings(store).settings.value)
        }
    }

    @Test
    fun unknownValuesFallBackToTheirDefaults() = runTest {
        noteEngine().openStore(dir).use { store ->
            store.setSettings(
                mapOf(
                    "theme" to "Purple",
                    "sort" to "Title",
                    "trashDays" to "-3",
                    "groupByDate" to "maybe",
                    "textSize" to "",
                    "someFutureSetting" to "on",
                    "accent" to "Magenta",
                    "dynamicColor" to "sometimes",
                    "pureBlack" to "true",
                    "appIcon" to "Papyrus",
                ),
            )
            assertEquals(AppSettings(sort = NoteSort.Title, pureBlack = true), settings(store).settings.value)
        }
    }

    /** A store whose settings can't be read once, as after a passing disk error. */
    private class FlakyStore(private val inner: NoteStore) : NoteStore by inner {
        var failReads = 1

        override fun allSettings(): Map<String, String> {
            if (failReads > 0) {
                failReads--
                error("disk busy")
            }
            return inner.allSettings()
        }
    }

    @Test
    fun aFailedReadRunsOnTheDefaultsWithoutLosingWhatWasStored() = runTest {
        noteEngine().openStore(dir).use { store ->
            store.setSettings(SettingsCodec.encode(AppSettings(trashDays = 0, theme = ThemeMode.Dark)))
            assertTrue(settings(store).loaded)

            val flaky = settings(FlakyStore(store))
            assertFalse(flaky.loaded, "the trash's retention must not be trusted")
            assertEquals(AppSettings(), flaky.settings.value)
            flaky.update { it.copy(accent = AccentSeed.Plum) }

            val stored = settings(store).settings.value
            assertEquals(AccentSeed.Plum, stored.accent)
            assertEquals(0, stored.trashDays, "a change stores only what changed")
            assertEquals(ThemeMode.Dark, stored.theme)
        }
    }

    @Test
    fun colourSettingsAreStoredByName() {
        val stored = SettingsCodec.encode(AppSettings(dynamicColor = false, accent = AccentSeed.Saffron, pureBlack = true))
        assertEquals("false", stored["dynamicColor"])
        assertEquals("Saffron", stored["accent"])
        assertEquals("true", stored["pureBlack"])
        for (seed in AccentSeed.entries) {
            assertEquals(seed, SettingsCodec.decode(mapOf("accent" to seed.name)).accent)
        }
    }

    /** The calendar was a trial of its own before the bar could be changed. */
    @Test
    fun whoeverTriedTheCalendarInTheBarStillHasItThere() {
        val tried = SettingsCodec.decode(mapOf("experiments" to "CalendarInDock PaintTicks"))
        assertEquals(withoutMap.show(DockItem.Calendar, true), tried.dock)
        assertEquals(setOf(Experiment.PaintTicks), tried.experiments)
        // Once the bar was changed by hand, that is what counts.
        val since = tried.copy(dock = withoutMap)
        assertEquals(withoutMap, SettingsCodec.decode(SettingsCodec.encode(since) + ("experiments" to "CalendarInDock")).dock)
    }

    @Test
    fun tryingSomethingElseDoesNotTakeTheCalendarOutOfTheBar() = runTest {
        noteEngine().openStore(dir).use { store ->
            store.setSettings(mapOf("experiments" to "CalendarInDock"))
            settings(store).update { it.copy(experiments = setOf(Experiment.PaintTicks)) }
            assertEquals(withoutMap.show(DockItem.Calendar, true), settings(store).settings.value.dock)
        }
    }

    /** The map is on for whoever never chose, and stays off for whoever did without it. */
    @Test
    fun theMapIsOnUntilSomeoneTurnsItOff() {
        val new = SettingsCodec.decode(emptyMap())
        assertEquals(setOf(Experiment.NoteMap), new.experiments)
        assertEquals(true, DockItem.Map in new.dock.shown)
        val off = SettingsCodec.decode(SettingsCodec.encode(new.trying(Experiment.NoteMap, false)))
        assertEquals(emptySet(), off.experiments)
        assertEquals(withoutMap, off.dock)
        assertEquals(withoutMap, SettingsCodec.decode(mapOf("experiments" to "PaintTicks")).dock)
    }

    @Test
    fun everySettingRoundTripsThroughStorage() {
        for (settings in listOf(AppSettings(), everythingChanged)) {
            assertEquals(settings, SettingsCodec.decode(SettingsCodec.encode(settings)))
        }
        assertEquals(AppSettings(), SettingsCodec.decode(emptyMap()))
    }
}
