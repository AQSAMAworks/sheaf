// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Putting a note in a folder, one that is there or a new one, and opening a note and coming back. */
@OptIn(ExperimentalTestApi::class)
class FolderFlowTest {
    private val s = EnglishStrings

    private fun ComposeUiTest.openPicker(title: String) {
        val at = onAllNodes(hasText(title)).onFirst().fetchSemanticsNode().boundsInRoot.center
        onAllNodes(isRoot()).onFirst().performTouchInput { longClick(Offset(at.x, at.y)) }
        settleUi()
        onAllNodes(hasText(s.move) or hasContentDescription(s.move)).onFirst().performClick()
        settleUi()
    }

    private fun app() = AppHarness(change = { copy(theme = ThemeMode.Light) }).apply {
        note("# Bread\n\nFlour and water")
        runBlocking { notes.createFolder("Home", null) }
    }

    private fun AppHarness.bread() = all().single { it.title == "Bread" }

    @Test
    fun aNoteGoesIntoAFolderAndUndoTakesItOut() {
        val app = app()
        app.run {
            openPicker("Bread")
            keepShot("folder-flow-pick")
            onAllNodes(hasText("Home")).onLast().performClick()
            waitUntil("it is in the folder", 5_000) { app.bread().folder != null }
            assertEquals("Home", runBlocking { app.notes.folders.first() }.single { it.id == app.bread().folder }.name)
            waitUntil("undo is offered", 5_000) { onAllNodes(hasText(s.undoAction)).fetchSemanticsNodes().isNotEmpty() }
            onAllNodes(hasText(s.undoAction)).onFirst().performClick()
            waitUntil("it is out again", 5_000) { app.bread().folder == null }
        }
    }

    @Test
    fun aNewFolderIsMadeInTheSameSheetAndTakesTheNote() {
        val app = app()
        app.run {
            openPicker("Bread")
            onAllNodes(hasText(s.newFolder)).onLast().performClick()
            settleUi()
            onAllNodes(hasSetTextAction()).onLast().performTextInput("Baking")
            settleUi()
            keepShot("folder-flow-new")
            onAllNodes(hasText(s.create)).onLast().performClick()
            waitUntil("the note is in it", 5_000) { app.bread().folder != null }
            val made = assertNotNull(runBlocking { app.notes.folders.first() }.firstOrNull { it.name == "Baking" })
            assertEquals(made.id, app.bread().folder)
        }
    }

    @Test
    fun backFromANoteEndsOnTheListAlone() {
        val app = app()
        app.run {
            repeat(2) {
                onAllNodes(hasText("Bread")).onFirst().performClick()
                settleUi()
                assertTrue(onAllNodes(hasContentDescription(s.backToNotes)).fetchSemanticsNodes().isNotEmpty(), "the note is open")
                onAllNodes(hasContentDescription(s.backToNotes)).onFirst().performClick()
                settleUi()
                assertTrue(onAllNodes(hasContentDescription(s.backToNotes)).fetchSemanticsNodes().isEmpty(), "and gone")
            }
        }
        assertNull(app.bread().folder)
    }
}
