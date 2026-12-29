// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.GlassLook
import app.sheaf.core.designsystem.GlassWindow
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppSettings
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.captureToImage
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** The bars over a note go out of the way as it is read on, and are there again before anyone looks for them. */
@OptIn(ExperimentalTestApi::class)
class BarHidingTest {
    private val s = EnglishStrings

    private fun open(settings: AppSettings = AppSettings(), glass: GlassLook? = null, lines: Int = 60, keyboard: Boolean? = null, act: ComposeUiTest.() -> Unit) {
        val notes = NoteRepository(noteEngine().openStore(Files.createTempDirectory("sheaf-bars").toString()), scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val note = runBlocking { notes.importMarkdown("# Long\n\n" + (1..lines).joinToString("\n\n") { "Line $it." }) }
        runDesktopComposeUiTest(width = 390, height = 844) {
            setContent {
                SheafTheme(strings = s, glass = glass) { GlassWindow { CompositionLocalProvider(LocalKeyboardUp provides keyboard) { NoteEditorScreen(notes, note, onBack = {}, onNew = {}, settings = settings) } } }
            }
            settleUi()
            act()
        }
    }

    private fun ComposeUiTest.top() = onNodeWithContentDescription(s.backToNotes).fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
    private fun ComposeUiTest.foot() = onNodeWithContentDescription(s.format).fetchSemanticsNode().positionInRoot.y
    private fun ComposeUiTest.line(n: Int) = onNode(hasText("Line $n.")).fetchSemanticsNode().positionInRoot.y

    /** Kept when captures are asked for, to be looked at. */
    private fun ComposeUiTest.picture(name: String) {
        if (System.getProperty("sheaf.shots") == null) return
        val bytes = org.jetbrains.skia.Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).encodeToData()!!.bytes
        File("build/hillclimb").apply { mkdirs() }.resolve("$name.png").writeBytes(bytes)
    }

    private fun ComposeUiTest.drag(by: Float, steps: Int = 20, lift: Boolean = true) {
        // A mouse resting on a button has its name in a window of its own.
        onAllNodes(isRoot()).onFirst().performTouchInput {
            down(Offset(100f, if (by < 0) 700f else 200f))
            repeat(steps) { moveBy(Offset(0f, by / steps), delayMillis = 16) }
            if (lift) {
                // Without a throw at the end.
                repeat(6) { move(delayMillis = 30) }
                up()
            }
        }
        settleUi()
    }

    private fun ComposeUiTest.shown() {
        assertTrue(top() in 1f..120f, "the top bar is at ${top()}")
        assertTrue(foot() < 844f, "the toolbar is at ${foot()}")
    }

    private fun ComposeUiTest.hidden() {
        assertTrue(top() <= 0f, "the top bar is at ${top()}")
        assertTrue(foot() >= 844f, "the toolbar is at ${foot()}")
    }

    @Test
    fun theyGoWithTheFingerAndComeBackWithIt() {
        for (glass in listOf(null, GlassLook.Clear)) open(glass = glass) {
            shown()
            drag(-60f, lift = false)
            // Partly out of the way, with the page having moved no more than the finger.
            val part = top()
            assertTrue(part > 0f && foot() > 700f, "$part")
            onRoot().performTouchInput { up() }
            settleUi()
            drag(-400f)
            hidden()
            picture("bars-hidden-${glass?.name ?: "plain"}")
            val before = line(20)
            drag(120f)
            shown()
            picture("bars-back-${glass?.name ?: "plain"}")
            assertEquals(120f, line(20) - before, 20f, "the page itself only scrolls")
        }
    }

    @Test
    fun aTapThatPutsTheCaretInTheNoteBringsThemBack() = open {
        drag(-400f)
        hidden()
        onRoot().performTouchInput { click(Offset(60f, 400f)) }
        settleUi()
        shown()
    }

    @Test
    fun atTheEndTheyAreThereToGoOnWriting() = open(lines = 24) {
        repeat(4) { drag(-500f) }
        shown()
        assertTrue(line(24) < foot(), "the last line is clear of the toolbar")
    }

    @Test
    fun whatIsOpenOverTheNoteHoldsThem() = open {
        onNodeWithContentDescription(s.format).performClick()
        settleUi()
        val top = top()
        drag(-300f)
        assertEquals(top, top(), .5f)
    }

    @Test
    fun aJumpByAnotherWayLeavesThemAndTheSettingKeepsThem() {
        open {
            onNode(hasScrollToIndexAction()).performScrollToIndex(30)
            settleUi()
            shown()
        }
        open(AppSettings(hideBars = false)) {
            drag(-400f)
            shown()
        }
    }

    /** With the keyboard up there is little room: writing sends the bar at the top away, and only that one. */
    @Test
    fun writingSendsTheTopBarAway() = open(keyboard = true) {
        shown()
        drag(-300f)
        assertTrue(top() <= 0f, "reading on sends it away too: ${top()}")
        assertTrue(foot() < 844f, "the tools are what one writes with")
        drag(90f)
        shown()
        onNode(hasText("Line 8.") and hasSetTextAction()).performTextInput("More")
        settleUi()
        assertTrue(top() <= 0f, "the top bar is at ${top()}")
        assertTrue(foot() < 844f)
        picture("bars-writing")
        // A tap on what is left of it, in the middle at the top.
        onRoot().performTouchInput { click(Offset(195f, 8f)) }
        settleUi()
        shown()
        // Moving the caret isn't writing.
        onRoot().performTouchInput { click(Offset(60f, 400f)) }
        settleUi()
        shown()
    }
}
