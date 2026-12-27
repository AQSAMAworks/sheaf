// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import app.sheaf.core.model.Folder
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.MapPlaces
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.RelatedBy
import app.sheaf.core.model.RelatedNotes
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class MapLayoutTest {
    private fun note(n: Int, folder: Int? = null, tags: List<String> = emptyList(), pinned: Boolean = false) =
        NoteSummary(NoteId("note-$n"), "Note $n", "", createdAt = n * 1000L, updatedAt = n * 1000L, trashed = false, pinned = pinned, folder = folder?.let { FolderId("f$it") }, tags = tags)

    private fun folder(n: Int, parent: Int? = null) = Folder(FolderId("f$n"), "Folder $n", parent?.let { FolderId("f$it") }, 0, n)

    private fun link(a: Int, b: Int) = NoteLink(NoteId("note-$a"), NoteId("note-$b"), "", 0..0)

    /** A library of [n] notes in [folders] folders, linked here and there; the same every time. */
    private fun library(n: Int, folders: Int): Triple<List<NoteSummary>, List<Folder>, List<NoteLink>> {
        val random = Random(4)
        val notes = List(n) { note(it, folder = random.nextInt(folders + 1).takeIf { it < folders }) }
        val links = List(n) { link(random.nextInt(n), if (it % 3 == 0) random.nextInt(n) else random.nextInt(minOf(n, 12))) }.filter { it.from != it.to }
        return Triple(notes, List(folders) { folder(it) }, links)
    }

    private fun NoteMap.at(id: String) = sheets.first { it.note.id.value == id }.let { it.x to it.y }

    /** The most any two sheets lie over each other, as a share of a sheet. */
    private fun NoteMap.worstOverlap(): Float {
        var worst = 0f
        for (a in sheets.indices) for (b in a + 1 until sheets.size) {
            val across = (SHEET_WIDTH - abs(sheets[a].x - sheets[b].x)).coerceAtLeast(0f)
            val down = (SHEET_HEIGHT - abs(sheets[a].y - sheets[b].y)).coerceAtLeast(0f)
            worst = maxOf(worst, across * down / (SHEET_WIDTH * SHEET_HEIGHT))
        }
        return worst
    }

    private fun NoteMap.assertIslandsApart() {
        for (sheet in sheets) for ((n, island) in islands.withIndex()) {
            assertEquals(n == sheet.island, island.holds(sheet.x, sheet.y), "${sheet.note.title} on ${island.kind}")
        }
    }

    @Test
    fun everyNoteLiesOnTheIslandOfItsFolderAndOnNoOther() {
        for ((n, folders) in listOf(1 to 1, 3 to 1, 12 to 4, 160 to 6, 700 to 3)) {
            val (notes, all, links) = library(n, folders)
            val map = layOutMap(notes, all, links)
            assertEquals(n, map.sheets.size)
            map.sheets.forEach { sheet ->
                val kind = map.islands[sheet.island].kind
                assertEquals(sheet.note.folder, (kind as? IslandKind.InFolder)?.folder?.id)
            }
            map.assertIslandsApart()
            assertTrue(map.worstOverlap() < 0.12f, "$n notes: ${map.worstOverlap()}")
        }
    }

    @Test
    fun theSameLibraryAlwaysGivesTheSameMap() {
        val (notes, folders, links) = library(120, 5)
        val first = layOutMap(notes, folders, links)
        assertEquals(first.places, layOutMap(notes, folders, links).places)
        assertEquals(first.places, MapPlaces.decode(first.places.encode()).let { layOutMap(notes, folders, links, before = first.places).places })
    }

    @Test
    fun aNewNoteMovesNoOther() {
        val (notes, folders, links) = library(120, 5)
        val first = layOutMap(notes, folders, links)
        val hub = notes.first { it.folder == FolderId("f1") }
        val new = note(500, folder = 1)
        val next = layOutMap(notes + new, folders, links + NoteLink(new.id, hub.id, "", 0..0), before = first.places)
        // Within its island nothing moved at all, and the new one is as near as there was room to what it links to. At the
        // most, an island beside the one that grew gave way a little.
        assertEquals(first.places.notes, next.places.notes - new.id)
        val far = first.places.islands.maxOf { (key, at) -> next.places.islands.getValue(key).let { hypot(it.x - at.x, it.y - at.y) } }
        assertTrue(far < SHEET_WIDTH, "$far")
        val (x, y) = next.at("note-500")
        val (hx, hy) = next.at(hub.id.value)
        assertTrue(hypot(x - hx, y - hy) < 620f, "${hypot(x - hx, y - hy)}")
        next.assertIslandsApart()
        assertTrue(next.worstOverlap() < 0.12f)

        // A note taken away leaves its spot empty, and one renamed or edited stays.
        val less = layOutMap(notes.drop(3).map { it.copy(title = "Other", updatedAt = 9) }, folders, links, before = first.places)
        assertEquals(first.places.notes - notes.take(3).map { it.id }.toSet(), less.places.notes)
        assertEquals(first.places.islands, less.places.islands)
    }

    @Test
    fun aNoteThatChangesFolderChangesIslandAndNothingElseMoves() {
        val (notes, folders, links) = library(60, 3)
        val first = layOutMap(notes, folders, links)
        val gone = notes.first { it.folder == FolderId("f0") }
        val next = layOutMap(notes.map { if (it.id == gone.id) it.copy(folder = FolderId("f2")) else it }, folders, links, before = first.places)
        assertEquals("folder:f2", next.islands[next.sheets.first { it.note.id == gone.id }.island].kind.key)
        assertEquals(first.places.notes - gone.id, next.places.notes - gone.id)
        next.assertIslandsApart()
    }

    @Test
    fun aMapGrownBitByBitStaysWhole() {
        val (notes, folders, links) = library(240, 6)
        var places = MapPlaces()
        for (n in listOf(5, 9, 20, 60, 61, 62, 110, 170, 240)) {
            val some = notes.take(n)
            val here = some.map { it.id }.toSet()
            val map = layOutMap(some, folders, links.filter { it.from in here && it.to in here }, before = places)
            map.assertIslandsApart()
            assertTrue(map.worstOverlap() < 0.12f, "$n notes: ${map.worstOverlap()}")
            places = MapPlaces.decode(map.places.encode())
        }
    }

    @Test
    fun notesInNoFolderFallIntoPlacesOfTheirOwn() {
        val recipes = List(5) { note(it, tags = listOf(if (it == 0) "Recipes" else "recipes") + if (it == 1) listOf("home") else emptyList()) }
        val trip = List(5) { note(10 + it) }
        val rest = List(4) { note(20 + it, tags = if (it < 2) listOf("rare") else emptyList()) }
        val links = (11..14).map { link(it, 10) } + link(11, 12)
        val map = layOutMap(recipes + trip + rest, emptyList(), links)
        assertEquals(listOf(IslandKind.Tagged("Recipes"), IslandKind.Around(NoteId("note-10")), IslandKind.Loose), map.islands.map { it.kind })
        assertEquals(listOf(5, 5, 4), map.islands.map { it.sheets.size })

        // The others gather around another note now, but the island keeps its name while its people are the same.
        val more = links + (13..14).map { link(it, 11) }
        assertEquals(IslandKind.Around(NoteId("note-10")), layOutMap(recipes + trip + rest, emptyList(), more, before = map.places).islands[1].kind)

        // A handful of notes are not worth telling apart.
        val few = layOutMap(recipes, emptyList(), emptyList())
        assertEquals(listOf<IslandKind>(IslandKind.Loose), few.islands.map { it.kind })
        assertEquals(listOf<IslandKind>(IslandKind.Loose), layOutMap(listOf(note(1, folder = 9)), emptyList(), emptyList()).islands.map { it.kind }, "a folder that isn't here")
    }

    @Test
    fun aFolderInsideAnotherLiesBesideIt() {
        val folders = List(8) { folder(it) } + folder(8, parent = 0) + folder(9, parent = 0)
        val notes = List(100) { note(it, folder = it % 10) }
        val map = layOutMap(notes, folders, emptyList())
        fun far(a: Int, b: Int) = hypot(map.islands[a].x - map.islands[b].x, map.islands[a].y - map.islands[b].y)
        val mean = (1..7).map { far(0, it) }.average()
        assertTrue(far(0, 8) < mean && far(0, 9) < mean, "${far(0, 8)} and ${far(0, 9)}, others $mean")
    }

    @Test
    fun linksAreCountedOnceAndSuggestionsLeaveThemAlone() {
        val notes = List(6) { note(it, folder = it / 3) }
        val related = listOf(0 to 1, 0 to 2, 9 to 1).map { (a, b) -> RelatedNotes(NoteId("note-$a"), NoteId("note-$b"), RelatedBy.Shared(emptyList(), listOf("x")), 1.0) }
        val map = layOutMap(notes, List(2) { folder(it) }, listOf(link(0, 1), link(1, 0), link(3, 0), link(4, 1), link(2, 77)), related)
        assertEquals(3, map.threads.size)
        val both = map.threads.first { it.a + it.b == 1 }
        assertNotNull(both.link)
        assertNotNull(both.back)
        assertNull(map.threads.last().back)
        assertEquals(listOf(2, 2, 0, 1, 1, 0), map.sheets.map { it.links })
        assertEquals(listOf(2), map.bridges.map { it.threads })
        assertEquals(1, map.hints.size, "0 and 1 are linked already, and 9 isn't here")
        assertEquals(listOf(both, map.threads.first { it.a == 3 }), map.threads(0))
    }

    @Test
    fun pinnedAndMuchLinkedNotesAreTheLandmarks() {
        val notes = List(9) { note(it, pinned = it == 4) }
        val map = layOutMap(notes, emptyList(), listOf(link(1, 0), link(2, 0), link(3, 0)))
        assertEquals(listOf(4, 0), map.landmarks.take(2))
    }

    @Test
    fun aLargeLibraryIsLaidOutOffHandAndKeptQuickly() {
        val (notes, folders, links) = library(1500, 7)
        layOutMap(notes.take(300), folders, emptyList())
        var map = NoteMap.Empty
        val new = measureTime { map = layOutMap(notes, folders, links) }
        val again = measureTime { layOutMap(notes, folders, links, before = map.places) }
        println("1500 notes: $new to lay out, $again when they lie there already")
        assertTrue(new.inWholeMilliseconds < 4000 && again.inWholeMilliseconds < 400, "$new, $again")
        map.assertIslandsApart()
    }

    @Test
    fun placesThatCantBeReadAreLeftOut() {
        assertEquals(MapPlaces(), MapPlaces.decode(null))
        assertEquals(MapPlaces(), MapPlaces.decode("2\ni 0 0 loose"))
        val some = MapPlaces.decode("1\ni 5 x bad\ni 1 2 loose\nn 3 4 1 a\nn 3 4 0 b\nn 3 4 9 c\nn 99999999 4 1 d\nn 1 2\nrubbish")
        assertEquals(mapOf("loose" to MapPlaces.Spot(1f, 2f)), some.islands)
        assertEquals(mapOf(NoteId("a") to MapPlaces.Sheet("loose", 3f, 4f)), some.notes)
    }
}
