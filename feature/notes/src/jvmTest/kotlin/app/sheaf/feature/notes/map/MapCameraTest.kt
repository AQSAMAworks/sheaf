// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapCameraTest {
    private val phone = MapWindow(390f, 844f, top = 90f, bottom = 100f)

    private fun sheet(x: Float, y: Float) = MapSheet(NoteSummary(NoteId("$x $y"), "", "", 0, 0, false), 0, 0, x, y, 0f, 0)

    @Test
    fun allOfItFitsInTheClearPart() {
        val sheets = listOf(sheet(-900f, -300f), sheet(500f, 1500f), sheet(0f, 0f))
        val camera = phone.fit(MapBounds.around(sheets)!!)
        sheets.forEach { assertTrue(phone.shows(camera, it.x, it.y), "$it in $camera") }
        // One note alone isn't blown up to fill the window.
        assertEquals(1.1f, phone.fit(MapBounds.around(sheets.take(1))!!).scale)
    }

    @Test
    fun zoomingKeepsWhatIsUnderTheFingers() {
        val before = MapCamera(120f, -40f, 0.4f)
        val x = (70f - 195f) / 0.4f + 120f
        val y = (600f - 422f) / 0.4f - 40f
        val after = phone.zoom(before, 70f, 600f, 1.7f, 0.1f, 3f)
        assertEquals(0.68f, after.scale, 1e-4f)
        assertEquals(70f, phone.across(after, x), 0.01f)
        assertEquals(600f, phone.down(after, y), 0.01f)
        assertEquals(3f, phone.zoom(before, 0f, 0f, 100f, 0.1f, 3f).scale)
    }

    @Test
    fun aWayBetweenTwoCamerasEndsAtBothOfThem() {
        val a = MapCamera(0f, 0f, 0.2f)
        val b = MapCamera(400f, 90f, 1.6f)
        assertTrue(MapCamera.between(a, b, 0f).let { it.isAt(a) && hypot(it.x, it.y) < 0.1f })
        assertTrue(MapCamera.between(a, b, 1f).let { it.isAt(b) && hypot(it.x - 400f, it.y - 90f) < 0.1f })
        // What it is flown to is nearer to the middle of the window all the way.
        val way = (0..10).map { phone.across(MapCamera.between(a, b, it / 10f), 400f) }
        assertTrue(way.zipWithNext().all { (one, next) -> next <= one + 0.01f }, "$way")
        val same = MapCamera.between(a, a.copy(x = 100f), 0.5f)
        assertEquals(50f, same.x, 0.01f)
    }

    @Test
    fun aChosenNoteIsAlwaysOnScreen() {
        val low = phone.copy(bottom = 260f)
        val chosen = sheet(0f, 0f)
        val now = MapCamera(0f, 0f, 0.3f)
        val close = low.focus(chosen, listOf(sheet(200f, 40f), sheet(-150f, 200f)), now, least = 0.42f)
        assertTrue(low.shows(close, 200f, 40f) && low.shows(close, -150f, 200f))
        // What is too far is left out, and what is close still has its place.
        val far = low.focus(chosen, listOf(sheet(4000f, 0f), sheet(200f, 0f)), now, least = 0.42f)
        assertTrue(low.shows(far, 0f, 0f) && low.shows(far, 200f, 0f) && far.scale >= 0.62f)
        assertFalse(low.shows(far, 4000f, 0f))
        val alone = low.focus(chosen, listOf(sheet(4000f, 0f)), now, least = 0.42f)
        assertEquals(low.width / 2, low.across(alone, 0f), 0.01f)
    }

    @Test
    fun theWayIntoANoteBeginsBeforeItFillsTheWindow() {
        assertEquals(1.75f, phone.enterScale)
        assertTrue(MapWindow(300f, 700f).enterScale < 1.75f)
        assertEquals(390f / 132f, phone.pageScale)
    }
}
