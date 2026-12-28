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
        // A neighbourhood lies all of it on its land, with its name, and holds its own notes and no others.
        for ((n, part) in parts.withIndex()) {
            val land = islands[part.within ?: continue]
            assertTrue(part.left > land.left && part.right < land.right && part.top - HOOD_NAME >= land.top && part.bottom < land.bottom, "${part.kind}")
            for (sheet in sheets) assertEquals(n == sheet.part, part.holds(sheet.x, sheet.y), "${sheet.note.title} in ${part.kind}")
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

    /** A long land beside round folders, in as many ways as there are libraries. */
    @Test
    fun theLandGrowsIntoNoFolder() {
        for (folders in 1..7) for (tags in listOf(0, 3, 6)) {
            val (plain, all, links) = library(180, folders)
            val notes = plain.map { if (it.folder == null && tags > 0) note(it.id.value.substringAfter("-").toInt(), tags = listOf("tag${it.id.value.hashCode().mod(tags)}")) else it }
            var places = MapPlaces()
            for (n in listOf(15, 40, 90, 180)) {
                val here = notes.take(n).map { it.id }.toSet()
                val map = layOutMap(notes.take(n), all, links.filter { it.from in here && it.to in here }, before = places)
                map.assertIslandsApart()
                places = map.places
            }
        }
    }

    /** Names don't get smaller with the map, so a large one has more room between the grounds that lie under each other. */
    @Test
    fun aLargeLibraryLeavesRoomForTheNamesOfItsNeighbourhoods() {
        fun room(n: Int): Float = layOutMap(List(n) { note(it, tags = listOf("tag${it % 6}")) } + note(n, folder = 0), listOf(folder(0)), emptyList()).let { map ->
            map.assertIslandsApart()
            val land = map.islands.last()
            map.parts.filter { it.within != null }.minOf { it.top } - land.top
        }
        assertTrue(room(1200) > room(60) * 2, "${room(60)}, ${room(1200)}")
    }

    @Test
    fun notesInNoFolderFallIntoPlacesOfTheirOwn() {
        val recipes = List(5) { note(it, tags = listOf(if (it == 0) "Recipes" else "recipes") + if (it == 1) listOf("home") else emptyList()) }
        val trip = List(5) { note(10 + it) }
        val rest = List(4) { note(20 + it, tags = if (it < 2) listOf("rare") else emptyList()) }
        val links = (11..14).map { link(it, 10) } + link(11, 12)
        val map = layOutMap(recipes + trip + rest, emptyList(), links)
        assertEquals(listOf<IslandKind>(IslandKind.Loose), map.islands.map { it.kind }, "one land")
        assertEquals(listOf(IslandKind.Tagged("Recipes"), IslandKind.Around(NoteId("note-10")), IslandKind.Rest), map.parts.map { it.kind })
        assertEquals(listOf(5, 5, 4), map.parts.map { it.sheets.size })
        map.assertIslandsApart()

        // The others gather around another note now, but the island keeps its name while its people are the same.
        val more = links + (13..14).map { link(it, 11) }
        assertEquals(IslandKind.Around(NoteId("note-10")), layOutMap(recipes + trip + rest, emptyList(), more, before = map.places).parts[1].kind)

        // A handful of notes are not worth telling apart.
        val few = layOutMap(recipes, emptyList(), emptyList())
        assertEquals(listOf<IslandKind>(IslandKind.Loose), few.islands.map { it.kind })
        assertEquals(listOf<IslandKind>(IslandKind.Loose), layOutMap(listOf(note(1, folder = 9)), emptyList(), emptyList()).islands.map { it.kind }, "a folder that isn't here")
    }

    /** Notes in no folder of every sort: two hashtags, a group of links, and many that only have a date. */
    private fun unfiled(): Pair<List<NoteSummary>, List<NoteLink>> {
        val month = 30L * 86_400_000
        val tagged = List(20) { note(it, tags = listOf(if (it < 12) "book" else "travel")) }
        val linked = List(6) { note(30 + it) }
        val dated = List(40) { note(100 + it).copy(createdAt = it * month / 2, updatedAt = it * month / 2) }
        return tagged + linked + dated to (31..35).map { link(it, 30) }
    }

    @Test
    fun theFirstFolderMovesNothingButWhatIsPutIntoIt() {
        val (notes, links) = unfiled()
        val first = layOutMap(notes, emptyList(), links)
        first.assertIslandsApart()
        assertTrue(first.parts.any { it.kind is IslandKind.Written } && first.parts.size > 4, "${first.parts.map { it.kind }}")
        val filed = notes.map { if (it.id.value == "note-3") it.copy(folder = FolderId("f0")) else it }
        val next = layOutMap(filed, listOf(folder(0)), links, before = MapPlaces.decode(first.places.encode()))
        next.assertIslandsApart()
        assertEquals(listOf("folder:f0", "loose"), next.islands.map { it.kind.key })
        assertEquals(first.parts.map { it.kind.key }, next.parts.drop(1).map { it.kind.key })
        val moved = NoteId("note-3")
        assertEquals(first.places.notes - moved, next.places.notes - moved)
        val shift = first.sheets.filter { it.note.id != moved }.map { was -> next.at(was.note.id.value).let { (x, y) -> x - was.x to y - was.y } }.distinct()
        assertEquals(1, shift.size, "the land stays in one piece: $shift")

        // Back out of it, and the folder gone: the map is what it was.
        val back = layOutMap(notes, emptyList(), links, before = next.places)
        assertEquals(first.parts.map { it.kind.key }, back.parts.map { it.kind.key })
        assertEquals(first.places.notes - moved, back.places.notes - moved)
    }

    @Test
    fun besideFoldersTheNotesInNoneAreOneLand() {
        val (loose, links) = unfiled()
        val filed = List(40) { note(200 + it, folder = it % 3) }
        val folders = List(3) { folder(it) }
        val map = layOutMap(loose + filed, folders, links + link(31, 200) + link(1, 201))
        map.assertIslandsApart()
        assertTrue(map.worstOverlap() < 0.12f, "${map.worstOverlap()}")
        assertEquals(listOf("folder:f0", "folder:f1", "folder:f2", "loose"), map.islands.map { it.kind.key })
        assertEquals(loose.size, map.islands.last().sheets.size)
        assertEquals(3, map.parts.count { it.within == null })
        assertTrue(map.parts.drop(3).all { it.within == 3 })

        // Grown note by note, it stays whole too.
        var places = map.places
        repeat(12) { n ->
            val more = List(n + 1) { note(300 + it, tags = listOf(if (it % 2 == 0) "book" else "new")) }
            val grown = layOutMap(loose + filed + more, folders, links, before = places)
            grown.assertIslandsApart()
            places = grown.places
        }
    }

    /** Before they shared a land, the groups were islands of their own among the folders. */
    @Test
    fun aMapKeptFromBeforeKeepsItsFoldersAndItsGroups() {
        val (loose, links) = unfiled()
        val folders = List(3) { folder(it) }
        val now = layOutMap(loose + List(30) { note(200 + it, folder = it % 3) }, folders, links)
        fun old(key: String) = key.removePrefix("loose>").let { if (it == "rest") "loose" else it }
        val before = MapPlaces(
            now.places.islands.filterKeys { it != "loose" }.mapKeys { old(it.key) }.mapValues { (key, at) -> if (key.startsWith("folder:")) at else MapPlaces.Spot(at.x + 3000, at.y) },
            now.places.notes.mapValues { (_, at) -> at.copy(island = old(at.island)) },
        )
        val map = layOutMap(now.sheets.map { it.note }, folders, links, before = before)
        map.assertIslandsApart()
        assertEquals(now.places.notes, map.places.notes)
        for (n in 0..2) assertEquals(before.islands["folder:f$n"], map.places.islands["folder:f$n"])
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
