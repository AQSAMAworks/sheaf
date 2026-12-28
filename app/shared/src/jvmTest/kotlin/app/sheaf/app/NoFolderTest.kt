// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import app.sheaf.core.model.NoteView
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The notes in no folder as a place beside the folders: in the drawer, where folders are managed and picked, in the search and on the map. */
@OptIn(ExperimentalTestApi::class)
internal class NoFolderTest : MapWalk() {
    private val drawer = ShellStart(drawerOpen = true)

    private fun app(folder: Boolean = true) = AppHarness().apply {
        note("# Bread\n\nFlour and water")
        val filed = note("# Rent\n\nFlour is not in this one")
        if (folder) runBlocking { notes.moveNote(filed, notes.createFolder("Home", null)) }
    }

    private fun ComposeUiTest.sees(words: String) = onAllNodes(hasText(words, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun itIsCountedAndOpenedAmongTheFolders() = app().run(start = drawer) {
        keepShot("no-folder-drawer")
        val row = onNodeWithTag("drawer-no-folder").performScrollTo()
        row.assertTextContains(s.noFolder).assertTextContains("1")
        val home = onAllNodes(hasText("Home") and hasClickAction()).onFirst().fetchSemanticsNode().boundsInRoot
        assertTrue(home.bottom <= row.fetchSemanticsNode().boundsInRoot.top, "the last of them")
        row.performClick()
        settleUi()
        keepShot("no-folder-list")
        assertTrue(sees("Bread"))
        assertFalse(sees("Rent"))
        // The dock says where this is, as it does in a folder.
        onNodeWithTag("dock:notes").assertTextContains(s.noFolder)
    }

    @Test
    fun withoutFoldersThereIsNoSuchPlace() = app(folder = false).run(start = drawer) {
        onNodeWithTag("drawer-no-folder").assertDoesNotExist()
        assertFalse(sees(s.noFolder))
    }

    @Test
    fun itIsMarkedAndOpenedWhereFoldersAreManaged() = app().run(1280, 800, start = ShellStart(ShellRoute(view = ViewKey.Unfiled, detail = DetailKey.Folders))) {
        onNodeWithTag("drawer-no-folder").performScrollTo().assertIsSelected()
        keepShot("no-folder-manage")
        onNodeWithTag("manage-no-folder").performClick()
        settleUi()
        assertTrue(sees("Bread"))
    }

    @Test
    fun aSearchLooksInItAsInAFolder() = app().run {
        onNodeWithTag("dock:search").performClick()
        settleUi()
        onAllNodes(hasSetTextAction()).onLast().performTextInput("Flour")
        settleUi()
        assertTrue(sees(s.results(2, "Flour")))
        onAllNodes(hasText(s.inFolderFilter)).onFirst().performClick()
        settleUi()
        keepShot("no-folder-search")
        onAllNodes(hasText(s.noFolder)).onLast().performClick()
        settleUi()
        assertTrue(sees(s.results(1, "Flour")))
        // The same chip lets go of it.
        onNode(hasText(s.noFolder) and isSelected()).performClick()
        settleUi()
        assertTrue(sees(s.results(2, "Flour")))
    }

    private fun ComposeUiTest.land() = onNodeWithTag("map-island:loose").fetchSemanticsNode().boundsInRoot

    @Test
    fun onTheMapItIsOneLandToPutANoteDownOn() = MapLibrary.of(fill = 0, made = 2).let { library ->
        library.app.run {
            openMap()
            keepShot("no-folder-map")
            assertTrue(there("map-hood:tag:book"), "with neighbourhoods")
            assertEquals(3, onAllNodes(SemanticsMatcher("an island") { node -> node.config.getOrElse(SemanticsProperties.TestTag) { "" }.startsWith("map-island:") }).fetchSemanticsNodes().size)
            val note = library.ids[1]
            val at = placeOf(note).center
            onNodeWithTag("note-map").performTouchInput { down(at) }
            mainClock.advanceTimeBy(800)
            rest()
            // Over a neighbourhood it is still the land that takes it.
            val to = onNodeWithTag("map-hood:tag:book").fetchSemanticsNode().boundsInRoot.let { Offset(it.center.x, it.bottom + 30f) }
            onNodeWithTag("note-map").performTouchInput { repeat(6) { i -> moveTo(at + (to - at) * ((i + 1) / 6f)) } }
            rest()
            keepShot("no-folder-map-carried")
            onAllNodes(hasText(s.dropOn(s.noFolder))).onFirst().assertExists()
            onNodeWithTag("note-map").performTouchInput { up() }
            rest()
            assertEquals(null, library.app.all().single { it.id == note }.folder)
            onNodeWithText(s.undoAction).assertExists()
        }
    }

    @Test
    fun aNeighbourhoodIsGoneToAndNamed() = MapLibrary.of(fill = 0, made = 2).let { library ->
        library.app.run {
            openMap()
            onNodeWithTag("map-hood:tag:book").performSemanticsAction(SemanticsActions.OnClick)
            rest()
            keepShot("no-folder-map-hood")
            onAllNodes(hasText("#book")).onFirst().assertExists()
            // A note of it says where it is.
            choose(library.ids[24])
            assertTrue(onAllNodes(hasText("#book", substring = true)).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test
    fun theMapOpensOnTheLandFromItsList() = MapLibrary.of(fill = 0, made = 5).let { library ->
        library.app.run(start = ShellStart(ShellRoute(view = ViewKey.of(NoteView.Unfiled)))) {
            openMap()
            keepShot("no-folder-map-from-list")
            assertTrue(land().width > 200, "${land()}")
        }
    }

    @Test
    fun withoutFoldersTheNeighbourhoodsAreTheMap() = MapLibrary.of(fill = 0, folders = false).run {
        app.run {
            openMap()
            assertTrue(there("map-hood:tag:book"))
            assertTrue(sees(s.allNotes))
            assertFalse(sees(s.noFolder))
        }
    }
}
