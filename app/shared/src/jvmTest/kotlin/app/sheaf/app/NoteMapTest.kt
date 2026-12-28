// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeLeft
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the walks over the map have in common. */
@OptIn(ExperimentalTestApi::class)
internal abstract class MapWalk {
    internal val s = EnglishStrings

    internal fun ComposeUiTest.there(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes(false).isNotEmpty()

    internal fun ComposeUiTest.rest() {
        settleUi()
        mainClock.advanceTimeBy(600)
        settleUi()
    }

    internal fun ComposeUiTest.openMap() {
        onNodeWithTag("dock:map").performClick()
        rest()
    }

    internal fun sheet(id: NoteId) = "map-sheet:${id.value}"

    internal fun ComposeUiTest.choose(id: NoteId) {
        onNodeWithTag(sheet(id)).performSemanticsAction(SemanticsActions.OnClick)
        rest()
    }

    internal fun ComposeUiTest.placeOf(id: NoteId) = onNodeWithTag(sheet(id)).fetchSemanticsNode().boundsInRoot

    internal fun ComposeUiTest.nextCard() {
        onNodeWithTag("map-cards").performTouchInput { swipeLeft(right - 40f, left + 40f, 180) }
        rest()
    }

    internal fun ComposeUiTest.tapCard() {
        onNodeWithTag("map-cards").performTouchInput { click(percentOffset(0.4f, 0.45f)) }
        rest()
    }

    internal fun ComposeUiTest.inNote() = onAllNodes(hasContentDescription(s.backToNotes)).fetchSemanticsNodes(false).isNotEmpty()

    internal fun ComposeUiTest.leaveNote() {
        onAllNodes(hasContentDescription(s.backToNotes)).onFirst().performClick()
        rest()
    }

    internal fun ComposeUiTest.escape() {
        onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(Key.Escape) }
        rest()
    }
}

/** The map of the notes, walked through with a finger: in from the list, to a note and its neighbours, and all the way back. */
@OptIn(ExperimentalTestApi::class)
internal class NoteMapTest : MapWalk() {
    @Test
    fun aNoteOpenedFromTheMapComesBackToTheSamePlace() = MapLibrary.of().let { library ->
        library.app.run {
            onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText("Draft 3"))
            settleUi()
            val row = onAllNodes(hasText("Draft 3")).onFirst().fetchSemanticsNode().boundsInRoot
            openMap()
            assertTrue(there("map-close") && !there("map-home"), "it opens on the whole map")
            val project = library.ids[7]
            choose(project)
            assertTrue(there("map-cards") && there("map-home"))
            // Once round to the first neighbour, whose card says why it is one.
            nextCard()
            onNodeWithText(s.neighbourAt(1, 5)).assertExists()
            val at = placeOf(project)
            tapCard()
            assertTrue(inNote())
            leaveNote()
            assertTrue(!inNote() && there("map-cards"), "back on the map")
            onNodeWithText(s.neighbourAt(1, 5)).assertExists()
            assertEquals(at, placeOf(project), "nothing moved")
            // The first Back only puts the card away, and the next one leads out.
            onNodeWithTag("map-close").performClick()
            rest()
            assertTrue(there("map-close") && !there("map-cards"))
            onNodeWithTag("map-close").performClick()
            rest()
            assertFalse(there("map-close"))
            assertEquals(row, onAllNodes(hasText("Draft 3")).onFirst().fetchSemanticsNode().boundsInRoot, "the list is where it was left")
        }
    }

    /** The same place in the dock closes it, and so does the list's own. */
    @Test
    fun theDockOpensAndClosesTheMap() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            openMap()
            assertFalse(there("map-close"))
            openMap()
            onNodeWithTag("dock:notes").performClick()
            rest()
            assertFalse(there("map-close"))
        }
    }

    @Test
    fun twoFingersOnTheListLeadToTheMapAndTwoFingersIntoANote() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            val root = onAllNodes(isRoot()).onFirst()
            // A little, and it goes back.
            root.performTouchInput { pinch(center + Offset(-80f, -60f), center + Offset(-72f, -54f), center + Offset(80f, 60f), center + Offset(72f, 54f), 200) }
            rest()
            assertFalse(there("map-close"), "a small pinch changes its mind")
            root.performTouchInput { pinch(center + Offset(-120f, -120f), center + Offset(-20f, -20f), center + Offset(120f, 120f), center + Offset(20f, 20f), 300) }
            rest()
            assertTrue(there("map-close"))
            assertFalse(inNote())
            // On a note until it fills the page.
            val note = library.ids[4]
            choose(note)
            repeat(3) {
                if (inNote()) return@repeat
                val at = placeOf(note).center
                onNodeWithTag("note-map").performTouchInput { pinch(at + Offset(-30f, -20f), at + Offset(-110f, -90f), at + Offset(30f, 20f), at + Offset(110f, 90f), 300) }
                rest()
            }
            assertTrue(inNote(), "zooming in opens the note")
            onAllNodes(hasText(library.title(4))).onFirst().assertExists()
            // And two fingers together lead out of it again, to its place.
            root.performTouchInput { pinch(center + Offset(-120f, -160f), center + Offset(-15f, -20f), center + Offset(120f, 160f), center + Offset(15f, 20f), 300) }
            rest()
            keepShot("walk-pinchout")
            assertTrue(!inNote() && there(sheet(note)) && there("map-cards"))
        }
    }

    @Test
    fun aSuggestedLinkIsMadeAndUndone() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            fun links() = runBlocking { library.app.notes.links.first() }
            val summer = library.ids[22]
            // An emoji is part of what a note goes by, and of no sentence about it.
            runBlocking { library.app.notes.changeDetails(library.ids[4]) { it.copy(emoji = "✈️") } }
            val before = runBlocking { library.app.notes.exportMarkdown(summer) }
            openMap()
            val were = links().size
            onNodeWithTag("map-offers").performClick()
            rest()
            // The surest first: a note that says another's title. The words that say it take the link.
            onAllNodes(hasContentDescription(s.mayBelongWith("✈️ ${library.title(4)}"), substring = true)).onFirst().assertExists()
            onAllNodes(hasText(s.linkThem)).onFirst().performClick()
            rest()
            keepShot("walk-link")
            assertEquals(were + 1, links().size)
            assertTrue(links().any { it.from == summer && it.to == library.ids[4] })
            assertEquals(before.replace("Istanbul trip", "[Istanbul trip](sheaf://note/${library.ids[4].value})"), runBlocking { library.app.notes.exportMarkdown(summer) })
            onNodeWithText(s.undoAction).performClick()
            rest()
            assertEquals(were, links().size)
            assertEquals(before, runBlocking { library.app.notes.exportMarkdown(summer) })
        }
    }

    /** Two that have nothing to do with each other aren't offered again, unless that is taken back. */
    @Test
    fun aSuggestionThatIsWrongStaysAway() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            onNodeWithTag("map-offers").performClick()
            rest()
            onAllNodes(hasText(s.notRelated)).onFirst().performClick()
            rest()
            rest()
            assertTrue(onAllNodes(hasContentDescription(s.mayBelongWith(library.title(4)), substring = true)).fetchSemanticsNodes().isEmpty(), "the next one takes its place, or the whole map")
            assertEquals(1, runBlocking { library.app.notes.apart.first() }.size)
            onNodeWithText(s.undoAction).performClick()
            rest()
            assertEquals(0, runBlocking { library.app.notes.apart.first() }.size)
        }
    }

    /** Held, a sheet comes along with the finger, and on another island its note is in that folder. */
    @Test
    fun aSheetCarriedToAnotherIslandChangesFolder() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            val note = library.ids[9]
            fun folder() = library.app.all().single { it.id == note }.folder
            val flat = library.app.folders().single { it.name == "Flat" }.id
            fun island(name: String) = onAllNodesWithTag("map-island:folder:${library.app.folders().single { it.name == name }.id.value}").onFirst().fetchSemanticsNode().boundsInRoot
            fun carry(to: Offset) {
                val at = placeOf(note).center
                onNodeWithTag("note-map").performTouchInput { down(at) }
                mainClock.advanceTimeBy(800)
                rest()
                onNodeWithTag("note-map").performTouchInput { repeat(6) { i -> moveTo(at + (to - at) * ((i + 1) / 6f)) } }
                rest()
                keepShot("walk-carry")
                onNodeWithTag("note-map").performTouchInput { up() }
                rest()
            }
            // Let go over nothing, it goes home.
            carry(Offset(20f, 200f))
            assertEquals(null, folder())
            carry(island("Flat").let { Offset(it.center.x, it.bottom + 60f) })
            keepShot("walk-carried")
            assertEquals(flat, folder())
            onNodeWithText(s.undoAction).performClick()
            rest()
            assertEquals(null, folder())
        }
    }

    /** A pinch that is over before the map is drawn under the note leaves the note as it was. */
    @Test
    fun aPinchOnANoteThatEndsAtOnceChangesNothing() = MapLibrary.of(fill = 0).let { library ->
        library.app.run(start = ShellStart(ShellRoute().open(library.ids[4]))) {
            rest()
            val root = onAllNodes(isRoot()).onFirst()
            root.performTouchInput {
                down(0, center + Offset(-120f, -160f))
                down(1, center + Offset(120f, 160f))
                updatePointerTo(0, center + Offset(-90f, -120f))
                updatePointerTo(1, center + Offset(90f, 120f))
                move(16)
                up(0)
                up(1)
            }
            rest()
            assertTrue(inNote())
            leaveNote()
            assertTrue(!inNote() && !there("map-close"), "Back works as ever")
        }
    }

    /** The door goes with the fingers, and not only once they are gone. */
    @Test
    fun theMapComesWithTheFingers() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            rest()
            mainClock.advanceTimeBy(2_000)
            rest()
            val root = onAllNodes(isRoot()).onFirst()
            fun ends(at: Float) = Offset(160f * at, 200f * at)
            fun picture() = root.captureToImage().toPixelMap()
            val list = picture()
            root.performTouchInput {
                down(0, center - ends(1f))
                down(1, center + ends(1f))
            }
            mainClock.autoAdvance = false
            for (i in 1..12) {
                root.performTouchInput {
                    updatePointerTo(0, center - ends(1f - i * 0.03f))
                    updatePointerTo(1, center + ends(1f - i * 0.03f))
                    move(16)
                }
                mainClock.advanceTimeByFrame()
            }
            keepShot("walk-follows")
            assertTrue(there("note-map"))
            val half = picture()
            val spots = (0 until list.width step 7).flatMap { x -> (0 until list.height step 7).map { x to it } }
            val changed = spots.count { (x, y) -> list[x, y] != half[x, y] }
            mainClock.autoAdvance = true
            root.performTouchInput { up(0); up(1) }
            rest()
            assertTrue(changed > spots.size / 4, "$changed of ${spots.size} changed while the fingers moved")
            assertTrue(there("map-close"))
        }
    }

    /** Search and options close before the map does, and what was looked at before a search is looked at after it. */
    @Test
    fun whatIsOverTheMapClosesFirst() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            onNodeWithTag("map-options").performClick()
            rest()
            onNodeWithText(s.offerLinks).assertExists()
            escape()
            assertTrue(there("map-close") && onAllNodes(hasText(s.offerLinks)).fetchSemanticsNodes().isEmpty())
            onNodeWithTag("dock:search").performClick()
            rest()
            onNodeWithTag("map-search").performTextInput("Istanbul")
            rest()
            assertTrue(there("map-home"), "it goes to what was found")
            escape()
            keepShot("walk-search")
            assertTrue(there("map-close") && !there("map-search") && !there("map-home"))
            choose(library.ids[7])
            escape()
            keepShot("walk-escape")
            assertTrue(there("map-close") && !there("map-cards"))
            escape()
            assertFalse(there("map-close"))
        }
    }
}

/** Ways to the map and out of it that aren't the dock, and what it says to a screen reader. */
@OptIn(ExperimentalTestApi::class)
internal class NoteMapWaysTest : MapWalk() {
    @Test
    fun aMapOfThePastSaysSoAndComesBackInOneTap() = MapLibrary.of(months = 14).app.run {
        openMap()
        onNodeWithTag("map-options").performClick()
        rest()
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { it(5f) }
        rest()
        assertFalse(there("map-past"), "the options say it themselves")
        onNodeWithTag("map-options").performClick()
        rest()
        assertTrue(there("map-past"))
        onNodeWithTag("map-past").performClick()
        rest()
        assertFalse(there("map-past"))
        onNodeWithText("97").assertExists()
    }

    /** Everything a finger does on the map has a name for a screen reader, and only what is in sight is read out. */
    @Test
    fun aScreenReaderFindsIslandsAndNotes() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            val islands = onAllNodes(hasContentDescription(s.islandWithNotes("Work", 6), substring = true)).fetchSemanticsNodes()
            assertTrue(islands.isNotEmpty(), "an island says its name and how many notes it has")
            val mark = onNodeWithTag(sheet(library.ids[7])).fetchSemanticsNode()
            assertTrue(mark.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { library.title(7) in it })
            assertEquals(s.chooseOnMap, mark.config[SemanticsActions.OnClick].label)
            val open = mark.config[SemanticsActions.CustomActions].single { it.label == s.openNote }
            runOnUiThread { open.action() }
            rest()
            assertTrue(inNote())
            assertFalse(there("map-close"), "under a note the map isn't read out")
        }
    }

    /** A new note made on the map goes to the folder in sight, and lies there when it is left. */
    @Test
    fun aNoteMadeOnTheMapLandsOnTheIslandInSight() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            choose(library.ids[4])
            onAllNodes(hasContentDescription(s.newNote)).onFirst().performClick()
            rest()
            onAllNodes(hasSetTextAction()).onFirst().performTextInput("Ferry times")
            rest()
            leaveNote()
            val made = library.app.all().single { it.title == "Ferry times" }
            assertEquals(library.app.all().single { it.id == library.ids[4] }.folder, made.folder)
            assertTrue(there(sheet(made.id)), "it is in sight")
        }
    }

    /** From a note's own menu to its place, on a phone and beside a rail. */
    @Test
    fun aNoteIsShownOnTheMap() {
        for (width in listOf(390, 1000)) MapLibrary.of(fill = 0).let { library ->
            library.app.run(width = width, start = ShellStart(ShellRoute().open(library.ids[4]))) {
                onAllNodes(hasContentDescription(s.moreActions)).onLast().performClick()
                rest()
                keepShot("walk-options-$width")
                onNodeWithText(s.showOnNoteMap).performClick()
                rest()
                assertTrue(there(sheet(library.ids[4])), "$width")
                assertEquals(width >= 600, inNote(), "beside a rail the note stays open")
            }
        }
    }

    /** Two notes someone knows belong together: one is chosen, the other touched, and what was done can be taken back. */
    @Test
    fun aLinkIsMadeByHand() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            fun links() = runBlocking { library.app.notes.links.first() }.map { it.from to it.to }
            val (plumber, simplicity) = library.ids[9] to library.ids[24]
            val were = links()
            openMap()
            choose(plumber)
            onAllNodesWithTag("map-link").onFirst().performClick()
            rest()
            assertTrue(there("map-joining") && !there("map-cards"))
            // Back only ends the waiting.
            escape()
            assertTrue(!there("map-joining") && there("map-cards"))
            onAllNodesWithTag("map-link").onFirst().performClick()
            rest()
            // It may have to be looked for, as anything on the map.
            onNodeWithTag("dock:search").performClick()
            rest()
            onNodeWithTag("map-search").performTextInput(library.title(24))
            rest()
            assertTrue(there("map-joining"), "the next touch still links, so it is still said")
            choose(simplicity)
            rest()
            keepShot("walk-by-hand")
            assertEquals(were + (plumber to simplicity), links().sortedBy { it !in were })
            onAllNodes(hasContentDescription(s.mentionedIn(library.title(9)), substring = true)).onFirst().assertExists()
            onNodeWithText(s.undoAction).performClick()
            rest()
            assertEquals(were.toSet(), links().toSet())
        }
    }

    /** The way to another folder that needs no carrying, on every width. */
    @Test
    fun aCardMovesItsNote() {
        for (width in listOf(320, 1000)) MapLibrary.of(fill = 0).let { library ->
            library.app.run(width = width, fontScale = 1.3f) {
                if (width < 600) openMap() else onNode(hasText(s.noteMap) and hasTestTag("drawer-map").not()).performClick()
                rest()
                choose(library.ids[7])
                onAllNodes(hasContentDescription(s.moveToFolder)).onFirst().performClick()
                rest()
                keepShot("walk-move-$width")
                onAllNodes(hasText("Flat") and hasClickAction()).onLast().performClick()
                rest()
                val flat = library.app.folders().single { it.name == "Flat" }.id
                assertEquals(flat, library.app.all().single { it.id == library.ids[7] }.folder, "$width")
                onNodeWithText(s.undoAction).assertExists()
            }
        }
    }

    /** What the system takes out of the hand, for a call or the home screen, was not put down anywhere. */
    @Test
    fun aCarryThatIsTakenAwayMovesNothing() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            val at = placeOf(library.ids[9]).center
            val flat = library.app.folders().single { it.name == "Flat" }.id
            onNodeWithTag("note-map").performTouchInput { down(at) }
            mainClock.advanceTimeBy(800)
            rest()
            val to = onNodeWithTag("map-island:folder:${flat.value}").fetchSemanticsNode().boundsInRoot.let { Offset(it.center.x, it.bottom + 60f) }
            onNodeWithTag("note-map").performTouchInput { repeat(6) { i -> moveTo(at + (to - at) * ((i + 1) / 6f)) } }
            rest()
            onAllNodes(hasText(s.dropOn("Flat"))).onFirst().assertExists()
            onNodeWithTag("note-map").performTouchInput { cancel() }
            rest()
            assertEquals(null, library.app.all().single { it.id == library.ids[9] }.folder)
        }
    }

    /** The cards stay under a note that is opened from them, and it may be gone when they are seen again. */
    @Test
    fun aNoteThrownAwayFromItsCardLeavesTheMapWhole() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            // The one that was written in the longest ago is the last of the map's.
            val last = library.app.all().minBy { it.updatedAt }.id
            openMap()
            onNodeWithTag("dock:search").performClick()
            rest()
            onNodeWithTag("map-search").performTextInput(library.app.all().single { it.id == last }.title)
            rest()
            choose(last)
            val open = onNodeWithTag(sheet(last)).fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == s.openNote }
            runOnUiThread { open.action() }
            rest()
            assertTrue(inNote())
            runBlocking { library.app.notes.trash(last) }
            rest()
            if (inNote()) leaveNote()
            assertTrue(there("map-close") && !there("map-cards"))
            // And with several at once, whichever is chosen.
            if (there("map-home")) onNodeWithTag("map-home").performClick()
            rest()
            choose(library.ids[7])
            runBlocking { library.app.all().filter { it.id != library.ids[7] }.drop(3).forEach { library.app.notes.trash(it.id) } }
            rest()
            assertTrue(there("map-cards"))
        }
    }

    /** The map's numbers change with every note that is written, and what a finger is on doesn't. */
    @Test
    fun aNoteThatComesInWhileOneIsHeldLeavesTheHeldOneInTheHand() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            val held = library.ids[9]
            val at = placeOf(held).center
            val flat = library.app.folders().single { it.name == "Flat" }.id
            val before = library.app.all().associate { it.id to it.folder }
            onNodeWithTag("note-map").performTouchInput { down(at) }
            repeat(3) { library.app.note("# Came in $it") }
            settleUi()
            mainClock.advanceTimeBy(800)
            rest()
            val to = onNodeWithTag("map-island:folder:${flat.value}").fetchSemanticsNode().boundsInRoot.let { Offset(it.center.x, it.bottom + 60f) }
            onNodeWithTag("note-map").performTouchInput { repeat(6) { i -> moveTo(at + (to - at) * ((i + 1) / 6f)) } }
            rest()
            onNodeWithTag("note-map").performTouchInput { up() }
            rest()
            val after = library.app.all().associate { it.id to it.folder }
            assertEquals(mapOf(held to flat), before.keys.filter { after[it] != before[it] }.associateWith { after[it] })
        }
    }

    /** What was found may be gone again before the map has gone there. */
    @Test
    fun aNoteThrownAwayWhileItIsLookedForLeavesTheMapWhole() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            val oldest = library.app.all().sortedBy { it.updatedAt }
            openMap()
            onNodeWithTag("dock:search").performClick()
            rest()
            onNodeWithTag("map-search").performTextInput(oldest[0].title)
            for (note in oldest.take(4)) {
                runBlocking { library.app.notes.trash(note.id) }
                mainClock.advanceTimeByFrame()
            }
            rest()
            assertTrue(there("map-search"))
            // Nor does a note wait for its link once it is gone.
            onAllNodes(hasContentDescription(s.closeSearch)).onFirst().performClick()
            rest()
            choose(library.ids[7])
            onAllNodesWithTag("map-link").onFirst().performClick()
            rest()
            assertTrue(there("map-joining"))
            runBlocking { library.app.notes.trash(library.ids[7]) }
            rest()
            assertFalse(there("map-joining"))
        }
    }

    /** The first time it says how it is used, and never again. */
    @Test
    fun theMapSaysOnceHowItIsUsed() = MapLibrary.of(fill = 0, known = false).let { library ->
        library.app.run {
            openMap()
            assertTrue(there("map-tip") && !there("map-offers"))
            choose(library.ids[7])
            onNodeWithTag("map-home").performClick()
            rest()
            assertTrue(!there("map-tip") && there("map-offers"))
            assertTrue(runBlocking { library.app.notes.knowsNoteMap() })
        }
    }

    /** Without the switch nothing of the map is there, and turning it off while it is open leads back to the list. */
    @Test
    fun onlyWithItsSwitch() = MapLibrary.of(fill = 0).let { library ->
        library.app.run {
            openMap()
            runBlocking { library.app.settings.update { it.trying(Experiment.NoteMap, false) } }
            rest()
            assertFalse(there("map-close") || there("dock:map"))
            // The first of those that are not pinned: what stands further down lies under the dock.
            onAllNodes(hasText("Marcus the builder")).onFirst().performClick()
            rest()
            keepShot("walk-off")
            assertTrue(inNote() && !there("note-surroundings"))
        }
    }
}
