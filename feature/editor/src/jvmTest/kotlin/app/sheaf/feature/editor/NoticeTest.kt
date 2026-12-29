// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.Notice
import app.sheaf.core.designsystem.NoticeKind
import app.sheaf.core.designsystem.SheafSnackbarHost
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.keepSaying
import app.sheaf.core.designsystem.say
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the app says of what just happened. */
@OptIn(ExperimentalTestApi::class)
class NoticeTest {
    @Test
    fun theNewestIsReadAtOnceAndTheOneBeforeItMakesRoom() = runDesktopComposeUiTest(width = 400, height = 300) {
        val state = SnackbarHostState()
        val answers = ArrayList<Pair<String, Boolean>>()
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            SheafTheme { SheafSnackbarHost(state) }
        }
        fun say(text: String) = scope.launch { answers += text to state.say(text, action = "Undo") }
        for (word in listOf("one", "two", "three")) runOnIdle { say(word) }
        mainClock.advanceTimeBy(600)
        onNodeWithText("three").assertExists()
        onNodeWithText("one").assertDoesNotExist()
        assertEquals(listOf("one" to false, "two" to false), answers)
        onNodeWithText("Undo").performClick()
        mainClock.advanceTimeBy(600)
        assertEquals("three" to true, answers.last())
        // It goes by itself, and before that at a flick.
        runOnIdle { say("four") }
        mainClock.advanceTimeBy(600)
        onNodeWithText("four").performTouchInput { swipeDown(center.y, center.y + 200f, 80) }
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("four").assertDoesNotExist()
        runOnIdle { say("five") }
        mainClock.advanceTimeBy(4_000)
        onNodeWithText("five").assertExists()
        mainClock.advanceTimeBy(2_500)
        onNodeWithText("five").assertDoesNotExist()
    }

    @Test
    fun oneThatWaitsForAnAnswerComesBackAfterOthers() = runDesktopComposeUiTest(width = 400, height = 300) {
        val state = SnackbarHostState()
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            SheafTheme { SheafSnackbarHost(state) }
        }
        val answers = ArrayList<Boolean>()
        runOnIdle { scope.launch { answers += state.keepSaying("not stored", NoticeKind.Problem, "Again") } }
        mainClock.advanceTimeBy(6_000)
        onNodeWithText("not stored").assertExists()
        // What happens meanwhile is said when it happens.
        for (word in listOf("copied", "deleted")) {
            runOnIdle { scope.launch { state.say(word) } }
            mainClock.advanceTimeBy(700)
            onNodeWithText(word).assertExists()
            onNodeWithText("not stored").assertDoesNotExist()
        }
        assertEquals(emptyList(), answers)
        mainClock.advanceTimeBy(5_000)
        onNodeWithText("deleted").assertDoesNotExist()
        onNodeWithText("Again").performClick()
        mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(true), answers)
        onNodeWithText("not stored").assertDoesNotExist()
    }

    @Test
    fun captureNotices() {
        val only = System.getProperty("sheaf.shots") ?: return
        if (only !in "notices") return
        for ((strings, dark) in listOf(EnglishStrings to false, ArabicStrings to true)) runDesktopComposeUiTest(width = 780, height = 1100) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(2f)) {
                    SheafTheme(darkTheme = dark, strings = strings) {
                        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), horizontalAlignment = Alignment.CenterHorizontally) {
                            val ar = strings.rightToLeft
                            for (notice in listOf(
                                Notice(fileNameRead(if (ar) "خطة الرحلة 2026-05-01 02.png" else "Trip plan 2026-05-01 02.png"), NoticeKind.Saved, strings.savedTo("Downloads/Sheaf"), strings.share),
                                Notice(strings.movedToFolder(if (ar) "العمل" else "Work"), NoticeKind.Moved, actionLabel = strings.undoAction),
                                Notice(strings.movedToTrash(3), NoticeKind.Trashed, actionLabel = strings.undoAction),
                                Notice(strings.copied, NoticeKind.Copied),
                                Notice(strings.exportFailed, NoticeKind.Problem),
                                Notice(strings.notStored, NoticeKind.Problem, actionLabel = strings.tryAgain, duration = SnackbarDuration.Indefinite, withDismissAction = true),
                            )) {
                                val state = remember { SnackbarHostState() }
                                LaunchedEffect(Unit) { state.showSnackbar(notice) }
                                Box { SheafSnackbarHost(state) }
                            }
                        }
                    }
                }
            }
            mainClock.advanceTimeBy(1_500)
            val file = File("build/hillclimb/notices-${if (dark) "ar" else "en"}.png").also { it.parentFile.mkdirs() }
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
        }
    }
}
