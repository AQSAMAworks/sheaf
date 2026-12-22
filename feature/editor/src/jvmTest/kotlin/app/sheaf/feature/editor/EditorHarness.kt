// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import java.nio.file.Files

/** What every editor capture shares: a note with one of everything, and a way to draw a screen of it to a file. */
@OptIn(ExperimentalTestApi::class)
abstract class EditorHarness {
    internal val out = File("build/hillclimb").apply { mkdirs() }

    /**
     * Off while a screen settles. Every frame of that would otherwise be drawn at full size in software, which took
     * most of the harness's time, and nobody sees them; each step ends with one drawn frame.
     */
    private var drawn by mutableStateOf(true)

    internal class Seeded(val notes: NoteRepository, val note: NoteId)

    internal fun seed(strings: SheafStrings): Seeded = runBlocking {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-editor-shots").toString())
        val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val arabic = strings.rightToLeft
        val home = notes.createFolder(if (arabic) "المنزل" else "Home")
        val id = notes.importMarkdown(
            if (arabic) {
                "# رحلة نهاية الأسبوع\n\nنغادر صباح الجمعة ونعود مساء السبت. #رحلات\n\n" +
                    "## الأغراض\n\n- [ ] شاحن الهاتف\n- [ ] سترة خفيفة\n- [x] التذاكر\n- [ ] قهوة **مختصة**\n\n" +
                    "## الطريق\n\n1. الانطلاق عند السابعة\n2. استراحة في منتصف الطريق\n\n" +
                    "> لا تنسَ أن تأخذ صورًا عند الغروب.\n\n" +
                    "> [!NOTE]\n> الفندق يقبل الدفع نقدًا فقط.\n\n" +
                    "```\nwifi: guest-2026\n```\n"
            } else {
                "# Weekend trip\n\nWe leave Friday morning and come back Saturday night. #trips\n\n" +
                    "## Packing\n\n- [ ] Phone charger\n- [ ] Light jacket\n- [x] Tickets\n- [ ] Coffee **beans**\n\n" +
                    "## Route\n\n1. Leave at seven\n2. Stop halfway for lunch\n\n" +
                    "> Take photos at sunset.\n\n" +
                    "- نلتقي عند المحطة.\n\n" +
                    "> [!NOTE]\n> The hotel only takes cash.\n\n" +
                    "```\nwifi: guest-2026\n```\n"
            },
        )
        notes.moveNote(id, home)
        val picture = notes.putAttachment(samplePicture(), "image/png")
        val session = notes.open(id)
        session.edit {
            val blocks = blocks().filter { it.parent == null }
            val afterIntro = blocks.indexOfFirst { it.kind == BlockKind.Paragraph } + 1
            insertBlock(null, afterIntro, BlockKind.Image(picture))
            val top = blocks().count { it.parent == null }
            val toggle = insertBlock(null, top, BlockKind.Toggle, if (arabic) "تفاصيل الحجز" else "Booking details")
            insertBlock(toggle, 0, BlockKind.Paragraph, if (arabic) "رقم الحجز 4821" else "Confirmation 4821")
            // A sketch of the route, after the numbered list.
            val beforeQuote = blocks().filter { it.parent == null }.indexOfFirst { it.kind == BlockKind.Quote }
            val drawing = insertBlock(null, beforeQuote, BlockKind.Drawing())
            for (stroke in sampleSketch()) addStroke(drawing, stroke)
        }
        session.close()
        Seeded(notes, id)
    }

    /** A soft landscape, drawn here so the harness needs no image files. */
    internal fun samplePicture(): ByteArray {
        val surface = Surface.makeRasterN32Premul(1200, 720)
        val canvas = surface.canvas
        // A sky fading from blue to warm sand, in bands.
        val top = intArrayOf(0x9C, 0xC9, 0xD9)
        val bottom = intArrayOf(0xF3, 0xD9, 0xB1)
        for (band in 0 until 72) {
            val t = band / 71f
            val rgb = IntArray(3) { (top[it] + (bottom[it] - top[it]) * t).toInt() }
            val paint = Paint().apply { color = (0xFF shl 24) or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2] }
            canvas.drawRect(Rect.makeXYWH(0f, band * 10f, 1200f, 10f), paint)
        }
        canvas.drawCircle(860f, 300f, 90f, Paint().apply { color = 0xFFFFF1CC.toInt() })
        val hills = Paint().apply { color = 0xFF5C8A6E.toInt() }
        canvas.drawCircle(250f, 900f, 480f, hills)
        canvas.drawCircle(950f, 1000f, 560f, Paint().apply { color = 0xFF3F6B55.toInt() })
        return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    internal fun shoot(
        name: String,
        dark: Boolean,
        strings: SheafStrings,
        widthDp: Int = 390,
        heightDp: Int = 844,
        density: Float = 3f,
        fontScale: Float = 1f,
        settleAfter: Boolean = true,
        act: ComposeUiTest.() -> Unit = {},
        content: @Composable () -> Unit,
    ) = runDesktopComposeUiTest(width = (widthDp * density).toInt(), height = (heightDp * density).toInt()) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                // The app's own theme, with its seed colours: what a phone without wallpaper colours shows.
                SheafTheme(darkTheme = dark, strings = strings) {
                    Box(Modifier.drawWithContent { if (drawn) drawContent() }, propagateMinConstraints = true) { content() }
                }
            }
        }
        settle()
        act()
        if (settleAfter) settle() else repeat(20) { mainClock.advanceTimeByFrame() }
        val roots = onAllNodes(isRoot()).fetchSemanticsNodes()
        val node: SemanticsNodeInteraction = if (roots.size == 1) onNode(isRoot()) else onAllNodes(isRoot())[roots.lastIndex]
        val bitmap = node.captureToImage().asSkiaBitmap()
        val png = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
        File(out, "$name.png").writeBytes(png)
    }

    /** Puts the caret in the line holding [text], scrolled into view first: a lazy list has no line it doesn't show. */
    internal fun ComposeUiTest.focusLine(text: String) {
        onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text, substring = true))
        onAllNodesWithText(text, substring = true).onFirst().requestFocus()
    }

    internal fun ComposeUiTest.settle() {
        // Repository flows and picture loading run on IO threads; let them land, then let composition settle. What
        // lands can ask for more (a note's blocks, then their pictures), so a few rounds.
        repeat(5) {
            drawn = false
            awaitQuietBackground(checks = 3, everyMillis = 15, atMostMillis = 2000)
            waitForIdle()
            drawn = true
            waitForIdle()
        }
    }
}

/**
 * Waits until nothing runs in the background: no coroutine worker (repository flows, pictures being decoded) is
 * busy at [checks] looks in a row, [everyMillis] apart, or [atMostMillis] have passed. Quicker than a fixed sleep on
 * a fast machine and surer on a slow one, where the work takes longer than any sleep that seemed enough.
 */
internal fun awaitQuietBackground(checks: Int, everyMillis: Long, atMostMillis: Long) {
    val workers = arrayOfNulls<Thread>(1024)
    val end = System.nanoTime() + atMostMillis * 1_000_000
    var quiet = 0
    while (quiet < checks && System.nanoTime() < end) {
        Thread.sleep(everyMillis)
        val busy = workers.take(Thread.enumerate(workers)).any {
            it != null && it.name.startsWith("DefaultDispatcher-worker") && it.state in setOf(Thread.State.RUNNABLE, Thread.State.BLOCKED)
        }
        quiet = if (busy) 0 else quiet + 1
    }
}
