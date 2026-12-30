// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.data.BackupFiles
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.NoDeviceLock
import app.sheaf.core.designsystem.Reminders
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.ThemeMode
import app.sheaf.feature.editor.ExportDelivery
import app.sheaf.feature.editor.LocalExportDelivery
import app.sheaf.feature.editor.NoteMedia
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import androidx.compose.runtime.Composable
import app.sheaf.core.designsystem.frames.FrameSource
import app.sheaf.core.designsystem.frames.LocalFrameSource

/** The whole app over a library of its own, for tests that walk through it with a finger. */
internal class AppHarness(private val backups: BackupFiles? = null, private val lock: DeviceLock = NoDeviceLock, private val reminders: Reminders? = null, private val delivery: ExportDelivery? = null, private val autoBackups: AutoBackupPlace? = null, private val pickFolder: (suspend () -> String?)? = null, private val backUpNow: (suspend () -> Unit)? = null, private val frames: @Composable () -> FrameSource? = { null }, private val media: NoteMedia = NoteMedia.None, change: AppSettings.() -> AppSettings = { this }) {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-app").toString())
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val notes = NoteRepository(store, scope, Dispatchers.IO)
    val settings = SettingsRepository(store, scope, Dispatchers.IO)

    init {
        runBlocking { settings.update { it.copy(language = AppLanguage.English).change() } }
    }

    fun note(markdown: String): NoteId = runBlocking { notes.importMarkdown(markdown) }

    fun all() = runBlocking { notes.notes.first() }

    fun folders() = runBlocking { notes.folders.first() }

    /** Runs [block] on a phone (or a window [width] dp wide) showing the app from [start]. */
    @OptIn(ExperimentalTestApi::class)
    fun run(width: Int = 390, height: Int = 844, density: Float = 1f, fontScale: Float = 1f, start: ShellStart = ShellStart(), block: suspend ComposeUiTest.() -> Unit) {
        SkikoComposeUiTest(width = (width * density).toInt(), height = (height * density).toInt(), density = Density(density, fontScale)).runTest {
            setContent {
                CompositionLocalProvider(LocalDeviceLock provides lock, LocalReminders provides reminders, LocalExportDelivery provides delivery, LocalFrameSource provides frames()) {
                    SheafRoot(notes = notes, settings = settings, start = start, saveExport = { true }, onShare = { _, _ -> }, media = media, version = "0.1.0", slots = SettingsSlots(pickSaveFolder = pickFolder, backups = backups, autoBackups = autoBackups, backUpNow = backUpNow))
                }
            }
            settleUi()
            block()
        }
    }
}

/** Keeps a picture of what is on screen as `build/hillclimb/<name>.png`, when captures are asked for by [name]. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.keepShot(name: String) {
    val filter = System.getProperty("sheaf.shots").orEmpty().trim()
    if (filter.isEmpty() || filter !in name) return
    settleUi()
    keepShotNow(name)
}

/** [keepShot] of the very frame that is up, for something on its way. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.keepShotNow(name: String) {
    val filter = System.getProperty("sheaf.shots").orEmpty().trim()
    if (filter.isEmpty() || filter !in name) return
    val bitmap = (this as SkikoComposeUiTest).captureToImage().asSkiaBitmap()
    File("build/hillclimb").apply { mkdirs() }.resolve("$name.png").writeBytes(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
}

/** Arabic and dark on every other look, so a walk's captures cover both. */
internal fun AppSettings.arabic(dark: Boolean = false) = copy(language = AppLanguage.Arabic, theme = if (dark) ThemeMode.Dark else ThemeMode.Light)
