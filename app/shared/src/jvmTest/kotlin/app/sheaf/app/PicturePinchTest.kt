// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.Experiment
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Two fingers on a picture in a note size the picture, also where two fingers on the note would lead to the map. */
@OptIn(ExperimentalTestApi::class)
class PicturePinchTest {
    @Test
    fun aPictureIsMadeSmallerAndTheNoteStaysOpen() {
        val app = AppHarness { copy(experiments = experiments + Experiment.NoteMap) }
        val note = app.note("# Trip\n\nWords")
        val picture = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        runBlocking {
            val hash = app.notes.putAttachment(picture, "image/png")
            app.notes.open(note).let { session ->
                session.edit { insertBlock(null, 0, BlockKind.Image(hash), "Lake") }
                session.close()
            }
        }
        fun kind() = runBlocking { app.notes.open(note).let { s -> s.content.value.blocks.map { it.kind }.filterIsInstance<BlockKind.Image>().single().also { s.close() } } }
        app.run(start = ShellStart(ShellRoute().open(note))) {
            settleUi()
            val on = onAllNodes(hasContentDescription("Lake", substring = true)).onFirst().fetchSemanticsNode().boundsInRoot
            onAllNodes(isRoot()).onFirst().performTouchInput {
                pinch(on.center + Offset(-120f, -120f), on.center + Offset(-60f, -60f), on.center + Offset(120f, 120f), on.center + Offset(60f, 60f), 300)
            }
            settleUi()
            mainClock.advanceTimeBy(600)
            settleUi()
            assertEquals(0, onAllNodesWithTag("map-close").fetchSemanticsNodes(false).size, "the map stays shut")
            assertTrue(kind().width in 1..80, "sized to ${kind()}")
        }
    }
}
