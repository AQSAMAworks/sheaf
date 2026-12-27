// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.test.ExperimentalTestApi
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteDetails
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

/** What a note has on its cover shows in the lists too, before it is opened. */
@OptIn(ExperimentalTestApi::class)
class CoverListTest {
    private fun plain(color: Color) = ByteArrayOutputStream().also { out ->
        val image = BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().run {
            this.color = color
            fillRect(0, 0, 300, 200)
        }
        ImageIO.write(image, "png", out)
    }.toByteArray()

    @Test
    fun severalPicturesStandTogetherInEveryList() {
        for ((name, layout) in listOf("list" to LibraryLayout.List, "gallery" to LibraryLayout.Gallery, "pinned" to LibraryLayout.List)) for (arabic in listOf(false, true)) {
            val app = AppHarness { copy(defaultView = layout).let { if (arabic) it.arabic(dark = true) else it } }
            val colors = listOf(Color(0x2F6B55), Color(0xD98E73), Color(0x5E83B0), Color(0xE0B84C), Color(0x8A5A83))
            runBlocking {
                val hashes = colors.map { app.notes.putAttachment(plain(it), "image/png") }
                for (count in listOf(1, 2, 3, 5)) {
                    val id = app.note("# With $count\n\nWords about it")
                    app.notes.open(id).let { session ->
                        session.edit { setDetails(NoteDetails(covers = hashes.take(count))) }
                        session.close()
                    }
                    if (name == "pinned") app.notes.setPinned(id, true)
                }
            }
            app.run { keepShot("cover-in-$name-${if (arabic) "ar" else "en"}") }
            assertEquals(listOf(1, 2, 3, 5), app.all().map { it.covers.size }.sorted())
        }
    }
}
