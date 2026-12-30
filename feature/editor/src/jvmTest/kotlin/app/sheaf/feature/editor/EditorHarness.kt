// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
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
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.GlassWindow
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.GlassLook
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
import kotlin.coroutines.EmptyCoroutineContext

/** A platform with pictures to choose, and nothing chosen. */
internal val TestMedia = NoteMedia(choosePictures = { _, _ -> }, photograph = { _, _ -> })

/** What every editor capture shares: a note with one of everything, and a way to draw a screen of it to a file. */
@OptIn(ExperimentalTestApi::class)
abstract class EditorHarness {
    internal val out = File("build/hillclimb").apply { mkdirs() }
    private val filter = System.getProperty("sheaf.shots").orEmpty().trim()

    /** Whether [name] is among the captures asked for. A test that goes on from what a capture did ends early without it. */
    internal fun asked(name: String) = filter.isEmpty() || filter in name

    /**
     * Off while a screen settles. Every frame of that would otherwise be drawn at full size in software, which took
     * most of the harness's time, and nobody sees them; only the final frame before capture is drawn.
     */
    private var drawn by mutableStateOf(false)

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

    /** A soft landscape, drawn once per JVM and reused so seeding never re-encodes a 1200x720 PNG. */
    internal fun samplePicture(): ByteArray = SAMPLE_PICTURE

    internal fun shoot(
        name: String,
        dark: Boolean,
        strings: SheafStrings,
        widthDp: Int = 390,
        heightDp: Int = 844,
        density: Float = 3f,
        fontScale: Float = 1f,
        settleAfter: Boolean = true,
        glass: GlassLook? = null,
        still: Boolean = glass != null,
        act: ComposeUiTest.() -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        if (!asked(name)) return
        // Menus and sheets have windows of their own, which [drawn] doesn't reach. A frame of glass takes a second to draw
        // in software, so nothing moves under glass: it is where it is going at once, as on a phone with animations off.
        // So it is with [still], for what is as slow to draw, as a map flying across the world.
        val motion = if (still) NoMotion else EmptyCoroutineContext
        runDesktopComposeUiTest(width = (widthDp * density).toInt(), height = (heightDp * density).toInt(), effectContext = motion) {
            drawn = false
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                    // The app's own theme, with its seed colours: what a phone without wallpaper colours shows.
                    SheafTheme(darkTheme = dark, strings = strings, glass = glass) {
                        GlassWindow(Modifier.drawWithContent { if (drawn) drawContent() }) { content() }
                    }
                }
            }
            settle()
            act()
            if (settleAfter) {
                settle(drawFinal = true)
            } else {
                drawn = false
                repeat(19) { mainClock.advanceTimeByFrame() }
                drawn = true
                mainClock.advanceTimeByFrame()
            }
            val roots = onAllNodes(isRoot()).fetchSemanticsNodes()
            val node: SemanticsNodeInteraction = if (roots.size == 1) onNode(isRoot()) else onAllNodes(isRoot())[roots.lastIndex]
            val bitmap = node.captureToImage().asSkiaBitmap()
            val png = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
            File(out, "$name.png").writeBytes(png)
        }
    }

    /** Puts the caret in the line holding [text], scrolled into view first: a lazy list has no line it doesn't show. */
    internal fun ComposeUiTest.focusLine(text: String) {
        onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text, substring = true))
        onAllNodesWithText(text, substring = true).onFirst().requestFocus()
    }

    internal fun ComposeUiTest.settle(drawFinal: Boolean = false) {
        // Repository flows and picture loading run on IO threads; let them land, then let composition settle.
        // Skip rasterizing intermediate frames; only draw once at the end when capturing.
        drawn = false
        settleUi()
        if (drawFinal) {
            drawn = true
            waitForIdle()
        }
    }

    private object NoMotion : MotionDurationScale {
        override val scaleFactor = 0f
    }

    private companion object {
        val SAMPLE_PICTURE: ByteArray by lazy {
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
            surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
    }
}

/**
 * Waits until nothing runs in the background: no coroutine worker (repository flows, pictures being decoded) is
 * busy at [checks] looks in a row, [everyMillis] apart, or [atMostMillis] have passed. Returns whether any worker
 * was observed busy while waiting. Quicker than a fixed sleep on a fast machine and surer on a slow one, where the
 * work takes longer than any sleep that seemed enough.
 */
internal fun awaitQuietBackground(checks: Int, everyMillis: Long, atMostMillis: Long): Boolean {
    val workers = arrayOfNulls<Thread>(1024)
    val end = System.nanoTime() + atMostMillis * 1_000_000
    var quiet = 0
    var sawBusy = false
    while (quiet < checks && System.nanoTime() < end) {
        Thread.sleep(everyMillis)
        val count = Thread.enumerate(workers)
        var busy = false
        for (i in 0 until count) {
            val thread = workers[i] ?: continue
            val state = thread.state
            if (
                (state == Thread.State.RUNNABLE || state == Thread.State.BLOCKED) &&
                thread.name.startsWith("DefaultDispatcher-worker")
            ) {
                busy = true
                break
            }
        }
        if (busy) {
            sawBusy = true
            quiet = 0
        } else {
            quiet++
        }
    }
    return sawBusy
}

/** Drains Compose and background IO work without burning fixed sleeps once both are quiet. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.settleUi() {
    waitForIdle()
    for (pass in 0 until 5) {
        val hadBg = awaitQuietBackground(checks = 2, everyMillis = 5, atMostMillis = 2000)
        waitForIdle()
        if (pass >= 1 && !hadBg) break
    }
}
