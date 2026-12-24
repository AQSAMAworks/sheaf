// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.data.Backup
import app.sheaf.core.data.BackupFiles
import app.sheaf.core.data.BackupRequest
import app.sheaf.core.data.BackupWritten
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.SaveTo
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.sync.ConnectResult
import app.sheaf.core.sync.SyncControls
import app.sheaf.core.sync.SyncState
import app.sheaf.feature.notes.SettingsPage
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** Captures of the settings hub, each page and the lock, beside [Screenshots]' own; `-Dsheaf.shots=` picks among them too. */
@OptIn(ExperimentalTestApi::class)
abstract class SettingsShots(private val shard: Int) {
    private class Shot(
        val name: String,
        val page: SettingsPage?,
        val width: Int = 390,
        val height: Int = 844,
        val arabic: Boolean = false,
        val dark: Boolean = false,
        val font: Float = 1f,
        val locked: Boolean = false,
        val query: String? = null,
        /** The answer to tap; the shot is taken as its row glows. */
        val tap: String? = null,
        val change: AppSettings.() -> AppSettings = { this },
    )

    private val shots = buildList {
        for (arabic in listOf(false, true)) {
            val lang = if (arabic) "ar" else "en"
            add(Shot("hub-$lang", null, arabic = arabic))
            SettingsPage.entries.filter { it != SettingsPage.Sync }.forEach { page ->
                add(Shot("${page.name.lowercase()}-$lang", page, arabic = arabic, dark = page.ordinal % 2 == (if (arabic) 0 else 1)))
                add(Shot("small-${page.name.lowercase()}-$lang", page, width = 320, height = 700, arabic = arabic, font = 1.6f))
            }
            add(Shot("small-hub-$lang", null, width = 320, height = 700, arabic = arabic, font = 1.6f))
            add(Shot("search-$lang", null, arabic = arabic, query = if (arabic) "لون" else "color"))
            add(Shot("search-none-$lang", null, arabic = arabic, dark = true, query = if (arabic) "زرافة" else "giraffe"))
            add(Shot("found-$lang", null, arabic = arabic, dark = arabic, query = "24", tap = (if (arabic) ArabicStrings else EnglishStrings).timeFormat))
            add(Shot("lock-$lang", null, arabic = arabic, dark = !arabic, locked = true))
            add(Shot("tablet-appearance-$lang", SettingsPage.Appearance, width = 840, height = 1100, arabic = arabic))
            add(Shot("desktop-hub-$lang", null, width = 1280, height = 800, arabic = arabic, dark = arabic))
            add(Shot("wide-appearance-$lang", SettingsPage.Appearance, width = 1720, height = 960, arabic = arabic, dark = !arabic))
            val glass: AppSettings.() -> AppSettings = { copy(experiments = experiments + Experiment.LiquidGlass) }
            for (dark in listOf(false, true)) {
                val tone = "$lang-glass-${if (dark) "dark" else "light"}"
                add(Shot("hub-$tone", null, arabic = arabic, dark = dark, change = glass))
                add(Shot("appearance-$tone", SettingsPage.Appearance, arabic = arabic, dark = dark, change = glass))
                add(Shot("saving-$tone", SettingsPage.Saving, height = 1300, arabic = arabic, dark = dark) { glass().copy(backups = BackupPlan(BackupRhythm.Weekly, afterChanges = 25)) })
            }
            add(Shot("small-appearance-$lang-glass", SettingsPage.Appearance, width = 320, height = 700, arabic = arabic, font = 1.6f, change = glass))
            add(Shot("saving-$lang-failed", SettingsPage.Saving, height = 1300, arabic = arabic, dark = arabic) { copy(backups = BackupPlan(BackupRhythm.Daily, failed = true)) })
            add(Shot("desktop-hub-$lang-glass", null, width = 1280, height = 800, arabic = arabic, dark = arabic, change = glass))
            add(
                Shot("look-$lang", SettingsPage.Appearance, arabic = arabic, dark = !arabic) {
                    copy(accent = AccentSeed.Clay, font = NoteFont.Serif, textSize = TextSize.ExtraLarge, paper = PaperStyle.Lines, pureBlack = true)
                },
            )
        }
    }

    private object ShotLock : DeviceLock {
        override val available = true

        override suspend fun unlock(reason: String): Boolean = awaitCancellation()
    }

    private object NoBackups : BackupFiles {
        override suspend fun save(notes: NoteRepository, name: String, request: BackupRequest, progress: (Float) -> Unit): BackupWritten? = null

        override suspend fun open(notes: NoteRepository): Backup? = null
    }

    @Test
    fun capture() {
        val filter = System.getProperty("sheaf.shots").orEmpty().trim()
        val out = File("build/hillclimb").apply { mkdirs() }
        val wanted = shots.filter { filter.isEmpty() || filter in "settings-${it.name}" }.filterIndexed { i, _ -> i % SHARDS == shard }
        if (wanted.isEmpty()) return
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-settings-shots").toString())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val notes = NoteRepository(store, scope, Dispatchers.IO)
        val settings = SettingsRepository(store, scope, Dispatchers.IO)
        runBlocking { notes.importMarkdown("# Launch plan\n\nWe ship on Sunday.") }
        for (shot in wanted) {
            runBlocking {
                settings.update {
                    AppSettings(
                        theme = if (shot.dark) ThemeMode.Dark else ThemeMode.Light,
                        language = if (shot.arabic) AppLanguage.Arabic else AppLanguage.English,
                        saveTo = SaveTo.Folder,
                        saveFolder = "/home/sara/Papers",
                        experiments = setOf(Experiment.PaintTicks),
                        appLock = true,
                    ).run(shot.change)
                }
            }
            val lock = AppLock({ 0 }).apply { if (!shot.locked) pass() }
            SkikoComposeUiTest(shot.width * 2, shot.height * 2, density = Density(2f, shot.font)).runTest {
                mainClock.autoAdvance = false
                // Only the frame that is kept is drawn, as in [Screenshots].
                var drawn by mutableStateOf(false)
                setContent {
                    CompositionLocalProvider(LocalDeviceLock provides ShotLock) {
                        Box(Modifier.fillMaxSize().drawWithContent { if (drawn) drawContent() }) {
                            SheafRoot(
                                notes,
                                settings,
                                saveExport = { true },
                                version = "0.1.0",
                                start = ShellStart(ShellRoute(detail = DetailKey.Settings, settingsPage = shot.page?.name)),
                                slots = SettingsSlots(pickSaveFolder = { null }, backups = NoBackups, autoBackups = AutoBackupPlace.Downloads, backUpNow = {}),
                                sync = ShotSync,
                                lock = lock,
                            )
                        }
                    }
                }
                settle()
                if (shot.query != null) {
                    onNode(hasSetTextAction()).performTextInput(shot.query)
                    settle()
                }
                if (shot.tap != null) {
                    onNode(hasText(shot.tap) and hasClickAction()).performClick()
                    mainClock.advanceTimeBy(700)
                }
                drawn = true
                mainClock.advanceTimeByFrame()
                val png = Image.makeFromBitmap(captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes
                File(out, "settings-${shot.name}.png").writeBytes(png)
            }
        }
    }

    private fun ComposeUiTest.settle() = repeat(4) {
        awaitQuietBackground(checks = 2, everyMillis = 10, atMostMillis = 500)
        mainClock.advanceTimeBy(300)
    }
}

private const val SHARDS = 3

class SettingsShotsA : SettingsShots(0)

class SettingsShotsB : SettingsShots(1)

class SettingsShotsC : SettingsShots(2)

private object ShotSync : SyncControls {
    override val state = MutableStateFlow<SyncState>(SyncState.Off)
    override val driveAvailable = true
    override val knowsMetered = true

    override suspend fun connectWebDav(address: String, user: String, password: String) = ConnectResult.Cancelled
    override suspend fun connectFolder() = ConnectResult.Cancelled
    override suspend fun connectDrive() = ConnectResult.Cancelled
    override fun cancelConnecting() = Unit
    override fun syncNow() = Unit
    override fun stop() = Unit
    override suspend fun disconnect() = Unit
    override fun folderName(folder: String) = folder
}
