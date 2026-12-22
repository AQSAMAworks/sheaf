// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import app.sheaf.core.sync.ConnectResult
import app.sheaf.core.sync.SkippedFiles
import app.sheaf.core.sync.SyncControls
import app.sheaf.core.sync.SyncProblem
import app.sheaf.core.sync.SyncProgress
import app.sheaf.core.sync.SyncStage
import app.sheaf.core.sync.SyncState
import app.sheaf.feature.notes.SyncPage
import app.sheaf.feature.notes.SyncStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** The sync page in each of its states, over controls that do nothing; captured as PNGs, and used as a person would. */
@OptIn(ExperimentalTestApi::class)
class SyncShots {
    private class Controls(now: SyncState, override val driveAvailable: Boolean = false) : SyncControls {
        override val state = MutableStateFlow(now)
        override val knowsMetered = true
        var asked: List<String>? = null
        var answer: ConnectResult = ConnectResult.Failed(SyncProblem.WrongPassword)

        override suspend fun connectWebDav(address: String, user: String, password: String): ConnectResult {
            asked = listOf(address, user, password)
            return answer
        }

        override suspend fun connectFolder() = ConnectResult.Cancelled
        override suspend fun connectDrive() = ConnectResult.Cancelled
        override fun cancelConnecting() = Unit
        override fun syncNow() = Unit
        override fun stop() = Unit
        override suspend fun disconnect() = Unit
        override fun folderName(folder: String) = folder
    }

    private val out = File("build/hillclimb").apply { mkdirs() }
    private val filter = System.getProperty("sheaf.shots").orEmpty().trim()
    private val dav = SyncSettings(SyncProvider.WebDav, webDavUrl = "https://cloud.example.com/remote.php/dav/files/sara/", webDavUser = "sara")

    private fun shoot(name: String, controls: Controls, settings: SyncSettings, step: SyncStep? = null, wide: Boolean = false, then: (SkikoComposeUiTest.() -> Unit)? = null) {
        for (arabic in listOf(false, true)) for (dark in listOf(false, true)) {
            val file = "sync-$name-${if (wide) "wide" else "phone"}-${if (arabic) "ar" else "en"}-${if (dark) "dark" else "light"}"
            if (filter.isNotEmpty() && filter !in file) continue
            val density = if (wide) 1.5f else 2f
            SkikoComposeUiTest((if (wide) 820 * density else 390 * density).toInt(), (820 * density).toInt(), density = Density(density)).runTest {
                mainClock.autoAdvance = false
                setContent {
                    SheafTheme(darkTheme = dark, strings = if (arabic) ArabicStrings else EnglishStrings) {
                        SyncPage(controls, settings, {}, onBack = {}, start = step)
                    }
                }
                mainClock.advanceTimeBy(600)
                if (then != null) {
                    then()
                    mainClock.advanceTimeBy(1_500)
                }
                File(out, "$file.png").writeBytes(Image.makeFromBitmap(captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
    }

    @Test
    fun captureSyncPage() {
        val now = System.currentTimeMillis()
        shoot("choose", Controls(SyncState.Off), SyncSettings())
        shoot("form", Controls(SyncState.Off), SyncSettings(), SyncStep.WebDav)
        shoot("done", Controls(SyncState.Idle(now - 5 * 60_000, SkippedFiles(unreadable = 3))), dav, wide = true)
        shoot("done", Controls(SyncState.Idle(now - 5 * 60_000)), dav)
        shoot("running", Controls(SyncState.Running(SyncProgress(SyncStage.Receiving, 12, 40))), dav)
        shoot("refused", Controls(SyncState.Failed(SyncProblem.WrongPassword, now - 3 * 3_600_000)), dav)
        shoot("offline", Controls(SyncState.Failed(SyncProblem.Offline, now - 86_400_000)), SyncSettings(SyncProvider.Folder, folder = "Documents/Sync"))
    }

    @Test
    fun aRefusedSignInSaysWhyAndAGoodOneIsSentAsTyped() {
        val controls = Controls(SyncState.Off)
        val strings = EnglishStrings
        // As tall as a phone leaves above its keyboard.
        SkikoComposeUiTest(780, 1000, density = Density(2f)).runTest {
            setContent { SheafTheme(strings = strings) { SyncPage(controls, SyncSettings(), {}, onBack = {}) } }
            onNodeWithText(strings.syncWebDav).performClick()
            onNode(hasSetTextAction() and hasText(strings.syncServerAddress)).performTextInput("cloud.example.com")
            onNode(hasSetTextAction() and hasText(strings.syncUser)).performTextInput("sara")
            onNode(hasSetTextAction() and hasText(strings.syncPassword)).performTextInput("secret")
            onNodeWithText(strings.syncConnect).performScrollTo().performClick()
            waitForIdle()
            assertEquals(listOf("cloud.example.com", "sara", "secret"), controls.asked)
            onNodeWithText(strings.syncWrongPasswordTitle).assertIsDisplayed()
            File(out, "sync-form-refused.png").writeBytes(Image.makeFromBitmap(captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }

    /** Sync in its place in the app: the mark in the drawer, the row in settings, and the page the row opens. */
    @Test
    fun theDrawerShowsItAndSettingsLeadToIt() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val arabic = strings === ArabicStrings
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val store = noteEngine().openStore(Files.createTempDirectory("sheaf-sync-shots").toString())
            val notes = NoteRepository(store, scope, Dispatchers.IO)
            val settings = SettingsRepository(store, scope, Dispatchers.IO)
            runBlocking {
                notes.importMarkdown("# Trip")
                settings.update { it.copy(language = if (arabic) AppLanguage.Arabic else AppLanguage.English, sync = dav) }
            }
            fun app(name: String, state: SyncState, start: ShellStart, then: SkikoComposeUiTest.() -> Unit) =
                SkikoComposeUiTest(780, 1640, density = Density(2f)).runTest {
                    setContent { SheafRoot(notes = notes, settings = settings, onShare = { _, _ -> }, saveExport = { true }, version = "0.1.0", start = start, sync = Controls(state)) }
                    waitForIdle()
                    then()
                    waitForIdle()
                    File(out, "sync-$name-${if (arabic) "ar" else "en"}.png").writeBytes(Image.makeFromBitmap(captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }
            val refused = SyncState.Failed(SyncProblem.WrongPassword, null)
            app("drawer", SyncState.Idle(System.currentTimeMillis()), ShellStart(drawerOpen = true)) {
                onNodeWithContentDescription(strings.syncNow, substring = true).assertIsDisplayed()
            }
            val atSettings = ShellStart(ShellRoute(detail = DetailKey.Settings))
            app("settings-row", refused, atSettings) {
                onNode(hasScrollToNodeAction()).performScrollToNode(hasText(strings.sync))
                onNodeWithText(strings.syncWrongPasswordTitle).assertIsDisplayed()
            }
            app("from-settings", refused, atSettings) {
                onNode(hasScrollToNodeAction()).performScrollToNode(hasText(strings.sync))
                onNodeWithText(strings.sync).performClick()
                waitForIdle()
                onNodeWithText(strings.syncSignInAgain).assertIsDisplayed()
            }
            scope.cancel()
        }
    }
}
