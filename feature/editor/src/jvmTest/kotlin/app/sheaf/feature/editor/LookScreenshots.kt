// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.DeviceLock
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.Reminders
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteDetails
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A note's own look, writing over it, and its sheets, as people see them; what is written is checked too. */
@OptIn(ExperimentalTestApi::class)
class LookScreenshots : EditorHarness() {
    private class Saves : ExportDelivery {
        val kept = ArrayList<ExportedFile>()
        override val canShare = true

        override suspend fun share(file: ExportedFile) = Unit

        override suspend fun save(file: ExportedFile) = true

        override suspend fun keep(file: ExportedFile): Kept {
            kept += file
            return Kept.Saved("Downloads/Sheaf")
        }
    }

    private object Phone : DeviceLock, Reminders {
        override val available = true

        override suspend fun unlock(reason: String) = false

        override suspend fun allow() = true
    }

    @Composable
    private fun Screen(seeded: Seeded, saves: ExportDelivery = Saves(), settings: AppSettings = AppSettings(), wide: Boolean = false) =
        CompositionLocalProvider(LocalExportDelivery provides saves, LocalDeviceLock provides Phone, LocalReminders provides Phone) {
            NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, onNew = {}, media = TestMedia, onOpenNote = {}, settings = settings, wide = wide, folderPicker = { _, _, _ -> })
        }

    private fun Seeded.look(details: NoteDetails) = runBlocking { notes.changeDetails(note) { details } }

    private fun Seeded.blocks() = runBlocking {
        val session = notes.open(note)
        session.content.value.blocks.also { session.close() }
    }

    /** Writes a loop around where the finger starts, as one circles a word. */
    private fun ComposeUiTest.circle(x: Float, y: Float, rx: Float, ry: Float) {
        onNodeWithContentDescription(EnglishStrings.drawOnNoteCanvas).performTouchInput {
            down(Offset(x + rx, y))
            for (i in 1..24) {
                val a = i / 24.0 * 2 * Math.PI
                moveTo(Offset(x + rx * Math.cos(a).toFloat(), y + ry * Math.sin(a).toFloat()))
            }
            up()
        }
        waitForIdle()
    }

    @Test
    fun looks() {
        for (strings in listOf<SheafStrings>(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val seeded = seed(strings)
            seeded.look(NoteDetails(color = "indigo", font = "Serif", emoji = "\uD83C\uDFD6\uFE0F", date = 1_798_000_000_000))
            shoot("look-$lang-light", dark = false, strings = strings) { Screen(seeded) }
            seeded.look(NoteDetails(color = "rose", paper = "Lines"))
            shoot("look-$lang-dark", dark = true, strings = strings) { Screen(seeded) }
            shoot("look-$lang-sheet", dark = false, strings = strings, act = { onNodeWithContentDescription(strings.noteLook).performClick() }) { Screen(seeded) }
            shoot("look-$lang-options", dark = strings.rightToLeft, strings = strings, act = { onNodeWithContentDescription(strings.moreActions).performClick() }) { Screen(seeded) }
            shoot("look-$lang-remind", dark = false, strings = strings, act = {
                onNodeWithContentDescription(strings.moreActions).performClick()
                settle()
                onNodeWithText(strings.remindMe).performClick()
            }) { Screen(seeded) }
            seeded.look(NoteDetails(color = "teal", locked = true))
            shoot("look-$lang-locked", dark = false, strings = strings) { Screen(seeded) }
        }
    }

    @Test
    fun inkOverTheNote() {
        if (!asked("ink-en-writing") || !asked("ink-en-saved")) return
        val seeded = seed(EnglishStrings)
        val saves = Saves()
        shoot("ink-en-writing", dark = false, strings = EnglishStrings, act = {
            onNodeWithContentDescription(EnglishStrings.drawOnNote).performClick()
            settle()
            circle(420f, 900f, 260f, 70f)
            InkChoice.color = app.sheaf.core.model.InkColor.Red
            circle(700f, 1500f, 180f, 180f)
            InkChoice.color = app.sheaf.core.model.InkColor.Ink
        }) { Screen(seeded, saves) }
        val inked = seeded.blocks().filter { it.ink.isNotEmpty() }
        assertEquals(2, inked.sumOf { it.ink.size })
        assertTrue(inked.any { it.kind is BlockKind.Image }, "the second loop is on the picture")
        shoot("ink-en-read", dark = true, strings = EnglishStrings) { Screen(seeded) }
        shoot("ink-en-wide", dark = false, strings = EnglishStrings, widthDp = 1000, heightDp = 800, density = 1.5f) { Screen(seeded, wide = true) }
        // The picture of the whole note carries the ink too.
        shoot("ink-en-saved", dark = false, strings = EnglishStrings, act = {
            onNodeWithContentDescription(EnglishStrings.moreActions).performClick()
            settle()
            onNodeWithText(EnglishStrings.saveNote).performClick()
            settle()
            onNodeWithText(EnglishStrings.saveAsPicture).performClick()
            settle()
        }) { Screen(seeded, saves) }
        File(out, "ink-export.png").writeBytes(saves.kept.single().bytes)
    }

    @Test
    fun aDrawingIsSavedAlone() {
        if (!asked("save-drawing-done")) return
        val seeded = seed(EnglishStrings)
        val saves = Saves()
        shoot("save-drawing", dark = false, strings = EnglishStrings, act = {
            val drawing = seeded.blocks().indexOfFirst { it.kind is BlockKind.Drawing }
            onNode(hasScrollToIndexAction()).performScrollToIndex(drawing + 2)
            settle()
            onNodeWithContentDescription(EnglishStrings.savePart).performClick()
            settle()
        }) { Screen(seeded, saves) }
        shoot("save-drawing-done", dark = false, strings = EnglishStrings, act = {
            val drawing = seeded.blocks().indexOfFirst { it.kind is BlockKind.Drawing }
            onNode(hasScrollToIndexAction()).performScrollToIndex(drawing + 2)
            settle()
            onNodeWithContentDescription(EnglishStrings.savePart).performClick()
            settle()
            onNodeWithText(EnglishStrings.saveAsPicture).performClick()
            settle()
        }) { Screen(seeded, saves) }
        val file = saves.kept.single()
        assertTrue(file.title.startsWith("Weekend trip, drawing 20") && file.title.endsWith(" 01"), file.title)
        File(out, "drawing-export.png").writeBytes(file.bytes)
    }
}
