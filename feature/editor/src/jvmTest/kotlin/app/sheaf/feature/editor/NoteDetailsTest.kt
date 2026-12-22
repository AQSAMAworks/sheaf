// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.noteColor
import app.sheaf.core.designsystem.noteColorOfHue
import app.sheaf.core.designsystem.noteHue
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkOnBlock
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.Stroke
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import java.awt.image.BufferedImage
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a note carries beside its words: ink over them, its day, its emoji and its colour. */
class NoteDetailsTest {
    private val store = noteEngine().openStore(Files.createTempDirectory("sheaf-details").toString())

    private suspend fun TestScope.editor(): EditorController {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        return EditorController(notes.open(notes.importMarkdown("# Trip\n\nPack\n\nLeave\n")))
    }

    private val line = Stroke(id = "", tool = InkTool.Pen, color = InkColor.Red, width = 12, points = intArrayOf(10, 10, 60, 10, 90, 40))
    private val EditorController.ink get() = content.value.blocks.map { it.ink.size }

    @Test
    fun writingOverTheNoteIsUndoneAStepAtATimeAndClearedInOne() = runTest {
        val editor = editor()
        val (pack, leave) = editor.content.value.blocks
        val first = assertNotNull(editor.addInk(pack.id, line))
        editor.addInk(leave.id, line)
        assertEquals(listOf(1, 1), editor.ink)
        assertTrue(editor.undo())
        assertEquals(listOf(1, 0), editor.ink)
        assertTrue(editor.redo())
        editor.eraseInk(listOf(InkOnBlock(pack.id, listOf(first))))
        assertEquals(listOf(0, 1), editor.ink)
        editor.undo()
        editor.clearInk()
        assertEquals(listOf(0, 0), editor.ink)
        editor.undo()
        assertEquals(listOf(1, 1), editor.ink)
        assertEquals(listOf("Pack", "Leave"), editor.content.value.blocks.map { it.text })
    }

    @Test
    fun aNoteInTheTrashTakesNoInkAndNoLook() = runTest {
        val editor = editor()
        editor.readOnly = true
        assertNull(editor.addInk(editor.content.value.blocks[0].id, line))
        editor.changeDetails { it.copy(color = "teal") }
        editor.clearInk()
        assertEquals(listOf(0, 0), editor.ink)
        assertNull(editor.content.value.details.color)
    }

    @Test
    fun undoLeavesTheLookAlone() = runTest {
        val editor = editor()
        editor.addInk(editor.content.value.blocks[0].id, line)
        editor.changeDetails { it.copy(color = "teal", emoji = "🏖️") }
        editor.undo()
        assertEquals(listOf(0, 0), editor.ink)
        assertEquals("teal", editor.content.value.details.color)
    }

    @Test
    fun severalBoxesAreTickedInOneStepAndKeepTheirOrderAtTheBottom() = runTest {
        val notes = NoteRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))
        val editor = EditorController(notes.open(notes.importMarkdown("- [ ] a\n- [ ] b\n- [ ] c\n- [ ] d\n\nend\n")))
        fun shown() = editor.content.value.blocks.joinToString(" ") { b -> b.text + ((b.kind as? BlockKind.Todo)?.let { if (it.checked) "+" else "-" } ?: "") }
        val before = shown()
        val ids = editor.content.value.blocks.map { it.id }
        // The slide went up, and took in a line that is no to-do.
        editor.setChecked(listOf(ids[4], ids[1], ids[0]), true, toBottom = true)
        assertEquals("c- d- a+ b+ end", shown())
        assertTrue(editor.undo())
        assertEquals(before, shown())
        editor.setChecked(listOf(ids[0], ids[1]), true)
        assertEquals("a+ b+ c- d- end", shown())
        editor.setChecked(listOf(ids[0], ids[1]), false, toBottom = true)
        assertEquals("a- b- c- d- end".split(" ").toSet(), shown().split(" ").toSet())
    }

    @Test
    fun remindersFallWhereTheirNamesSay() {
        val zone = TimeZone.of("Asia/Baghdad")
        fun from(at: RemindAt, now: String) = at.from(LocalDateTime.parse(now), zone)?.let { localTime(it, zone).toString() }
        assertEquals("2026-12-31T23:30", from(RemindAt.InAnHour, "2026-12-31T22:30"))
        assertEquals("2026-12-31T19:00", from(RemindAt.Tonight, "2026-12-31T17:59"))
        assertNull(from(RemindAt.Tonight, "2026-12-31T18:00"))
        assertEquals("2027-01-01T09:00", from(RemindAt.Tomorrow, "2026-12-31T22:30"))
        assertEquals("2027-01-07T09:00", from(RemindAt.NextWeek, "2026-12-31T08:00"))
        // An hour is an hour, also across the night the clocks go forward.
        val berlin = TimeZone.of("Europe/Berlin")
        assertEquals("2026-03-29T03:30", localTime(RemindAt.InAnHour.from(LocalDateTime.parse("2026-03-29T01:30"), berlin)!!, berlin).toString())
    }

    @Test
    fun onlyAnEmojiIsTakenFromTheKeyboard() {
        for (emoji in listOf("🏖️", "👩🏽‍🍳", "🇮🇶", "☀️", "1️⃣", " ⭐ ")) assertEquals(emoji.trim(), typedEmoji(emoji))
        for (other in listOf("", " ", "a", "ملاحظة", "12", "a🏖️")) assertNull(typedEmoji(other), other)
    }

    @Test
    fun aPictureLendsTheHueMostOfItHas() {
        fun picture(bands: List<Color>) = BufferedImage(40, bands.size * 10, BufferedImage.TYPE_INT_ARGB).apply {
            for (y in 0 until height) for (x in 0 until width) setRGB(x, y, bands[y / 10].toArgb())
        }.toComposeImageBitmap()
        val blue = assertNotNull(picture(listOf(Color(0xFF2266CC), Color(0xFF2266CC), Color(0xFFCC3322), Color.White)).noteColor())
        assertTrue(abs(assertNotNull(noteHue(blue)) - assertNotNull(noteHue("#2266cc"))) < 20)
        assertNull(picture(listOf(Color.White, Color.Gray, Color.Black)).noteColor())
        assertTrue(abs(assertNotNull(noteHue(noteColorOfHue(200f))) - 200f) < 6)
    }
}
