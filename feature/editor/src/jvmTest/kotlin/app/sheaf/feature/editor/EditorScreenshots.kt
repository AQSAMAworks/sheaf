// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.TextSize
import com.materialkolor.dynamicColorScheme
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
import kotlin.test.Test

/**
 * The editor's capture harness for design work: renders [NoteEditorScreen] with a synthetic note (checklist,
 * headings, code, quote, callout, toggle and a generated picture) in English and Arabic, light and dark, at a
 * phone size (390 x 844 dp at 3x) and a desktop size (1280 x 800 dp at 2x), plus the format panel, find and the
 * info sheet. PNGs go to `build/hillclimb/`. Nothing here asserts a look; it only has to render.
 */
@OptIn(ExperimentalTestApi::class)
class EditorScreenshots {
    private val out = File("build/hillclimb").apply { mkdirs() }

    private class Seeded(val notes: NoteRepository, val note: NoteId)

    private fun seed(strings: SheafStrings): Seeded = runBlocking {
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
    private fun samplePicture(): ByteArray {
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

    private fun shoot(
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
                SheafTheme(darkTheme = dark, strings = strings) {
                    // The scheme the app theme builds from Sheaf's seed when dynamic colour is off.
                    val scheme = dynamicColorScheme(seedColor = Color(0xFF3B6B5A), isDark = dark, isAmoled = false)
                    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, content = content)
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

    private fun ComposeUiTest.settle() {
        // Repository flows and picture loading run on IO threads; give them a moment, then let composition settle.
        repeat(8) {
            Thread.sleep(150)
            waitForIdle()
        }
    }

    @Test
    fun captureEditor() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val seeded = seed(strings)
            val lang = if (strings.rightToLeft) "ar" else "en"
            for (dark in listOf(false, true)) {
                val theme = if (dark) "dark" else "light"
                shoot("editor-$lang-$theme", dark, strings) {
                    NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, onNew = {}, pickImage = { null })
                }
            }
            shoot(
                "editor-$lang-end",
                dark = strings.rightToLeft,
                strings = strings,
                act = { onNode(hasScrollToIndexAction()).performScrollToIndex(12) },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, onNew = {}, pickImage = { null })
            }
            shoot(
                "editor-$lang-selection",
                dark = false,
                strings = strings,
                act = {
                    val item = onAllNodesWithText(if (strings.rightToLeft) "سترة خفيفة" else "Light jacket").onFirst()
                    item.requestFocus()
                    settle()
                    item.performTextInputSelection(TextRange(0, 5))
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
            shoot(
                "editor-$lang-format",
                dark = false,
                strings = strings,
                act = {
                    onAllNodesWithText(if (strings.rightToLeft) "سترة خفيفة" else "Light jacket").onFirst().requestFocus()
                    settle()
                    onNodeWithContentDescription(strings.format).performClick()
                    // The pointer leaves the panel, so no tooltip covers it in the capture.
                    onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(1f, 1f)) }
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
            shoot(
                "editor-$lang-find",
                dark = true,
                strings = strings,
                act = {
                    onNodeWithContentDescription(strings.moreActions).performClick()
                    settle()
                    onNodeWithText(strings.findInNote).performClick()
                    settle()
                    onAllNodesWithText(strings.findInNote).onFirst().performTextInput(if (strings.rightToLeft) "ال" else "e")
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
            // The format panel on a small phone with large text: every style label whole, nothing under the close button.
            shoot(
                "editor-$lang-format-small-font130",
                dark = false,
                strings = strings,
                widthDp = 320,
                heightDp = 690,
                fontScale = 1.3f,
                act = {
                    onAllNodesWithText(if (strings.rightToLeft) "سترة خفيفة" else "Light jacket").onFirst().requestFocus()
                    settle()
                    onNodeWithContentDescription(strings.format).performClick()
                    // The pointer leaves the panel, so no tooltip covers it in the capture.
                    onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(1f, 1f)) }
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
            // The same, with the caret in body text: the strip scrolls so Body shows whole, clear of the fades.
            shoot(
                "editor-$lang-format-small-body",
                dark = false,
                strings = strings,
                widthDp = 320,
                heightDp = 690,
                fontScale = 1.3f,
                act = {
                    onAllNodesWithText(if (strings.rightToLeft) "الجمعة" else "Friday", substring = true).onFirst().requestFocus()
                    settle()
                    onNodeWithContentDescription(strings.format).performClick()
                    onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(1f, 1f)) }
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
            shoot(
                "editor-$lang-wide",
                dark = false,
                strings = strings,
                widthDp = 1280,
                heightDp = 800,
                density = 2f,
                act = {
                    onAllNodesWithText(if (strings.rightToLeft) "الجمعة" else "Friday", substring = true).onFirst().requestFocus()
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = null, wide = true, onShare = { _, _ -> }, pickImage = { null }, folderPicker = { _, _, _ -> })
            }
        }
        // A large screen scrolled down to read: the floating toolbar has slid away.
        val wide = seed(EnglishStrings)
        shoot(
            "editor-en-wide-scrolled",
            dark = false,
            strings = EnglishStrings,
            widthDp = 1280,
            heightDp = 800,
            density = 2f,
            act = { onNode(hasScrollToIndexAction()).performTouchInput { swipeUp(startY = bottom - 300f, endY = top + 300f) } },
        ) {
            NoteEditorScreen(wide.notes, wide.note, onBack = null, wide = true, onShare = { _, _ -> }, pickImage = { null }, onNew = {})
        }
        // A note just made: no history yet, so no undo or redo in the bar, and the docked toolbar at the foot.
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val fresh = seed(strings)
            val id = runBlocking { fresh.notes.createNote() }
            shoot("editor-$lang-new", dark = false, strings = strings) {
                NoteEditorScreen(fresh.notes, id, onBack = {}, onShare = { _, _ -> }, isNew = true, pickImage = { null })
            }
            // A small phone with large text: the meta row wraps, the picture stays short, nothing is clipped.
            shoot("editor-$lang-small-font130", dark = false, strings = strings, widthDp = 320, heightDp = 690, fontScale = 1.3f) {
                NoteEditorScreen(fresh.notes, fresh.note, onBack = {}, onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, pickImage = { null })
            }
        }
        val seeded = seed(EnglishStrings)
        shoot(
            "editor-en-info",
            dark = false,
            strings = EnglishStrings,
            act = {
                onNodeWithContentDescription(EnglishStrings.moreActions).performClick()
                settle()
                onNodeWithText(EnglishStrings.noteInfo).performClick()
            },
        ) {
            NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
        }
        shoot(
            "editor-en-paper-large",
            dark = false,
            strings = EnglishStrings,
        ) {
            NoteEditorScreen(
                seeded.notes,
                seeded.note,
                onBack = {},
                settings = AppSettings(paper = PaperStyle.Lines, textSize = TextSize.Large),
                onShare = { _, _ -> },
                pickImage = { null },
            )
        }
        shoot("editor-en-grid-dark", dark = true, strings = EnglishStrings) {
            NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, settings = AppSettings(paper = PaperStyle.Grid), onShare = { _, _ -> }, pickImage = { null })
        }
        // A note in the trash opens only to be read: the banner with Restore, no toolbar, no pin.
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val trashed = seed(strings)
            runBlocking { trashed.notes.trash(trashed.note) }
            shoot("editor-$lang-trashed", dark = false, strings = strings) {
                NoteEditorScreen(trashed.notes, trashed.note, onBack = {}, onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, pickImage = { null })
            }
            shoot("editor-$lang-trashed-wide", dark = false, strings = strings, widthDp = 1280, heightDp = 800, density = 2f) {
                NoteEditorScreen(trashed.notes, trashed.note, onBack = null, wide = true, onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, pickImage = { null })
            }
        }
    }

    private fun drawingIndex(seeded: Seeded): Int = runBlocking {
        val session = seeded.notes.open(seeded.note)
        val shown = session.content.value.blocks.filter { it.parent == null || it.kind !is BlockKind.Toggle }
        session.close()
        // The list's first rows are the title and meta lines; blocks follow.
        shown.indexOfFirst { it.kind is BlockKind.Drawing }
    }

    @Test
    fun captureDrawing() {
        val strokes = sampleSketch().size
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val seeded = seed(strings)
            val at = drawingIndex(seeded)
            for (dark in listOf(false, true)) {
                shoot(
                    "drawing-$lang-${if (dark) "dark" else "light"}",
                    dark,
                    strings,
                    act = { onNode(hasScrollToIndexAction()).performScrollToIndex(at) },
                ) {
                    NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
                }
            }
            for (dark in listOf(false, true)) {
                shoot(
                    "canvas-$lang-${if (dark) "dark" else "light"}",
                    dark,
                    strings,
                    act = {
                        onNode(hasScrollToIndexAction()).performScrollToIndex(at)
                        settle()
                        onNodeWithContentDescription(strings.drawingDescription(strokes)).performClick()
                    },
                ) {
                    NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
                }
            }
            shoot("canvas-$lang-wide", dark = false, strings = strings, widthDp = 1280, heightDp = 800, density = 2f, act = {
                onNode(hasScrollToIndexAction()).performScrollToIndex(at)
                settle()
                onNodeWithContentDescription(strings.drawingDescription(strokes)).performClick()
            }) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = null, wide = true, onShare = { _, _ -> }, pickImage = { null })
            }
        }
        // A new, empty drawing straight from the toolbar.
        val fresh = seed(EnglishStrings)
        val id = runBlocking { fresh.notes.createNote() }
        shoot("canvas-en-empty", dark = false, strings = EnglishStrings, act = {
            onNodeWithContentDescription(EnglishStrings.insertDrawing).performClick()
        }) {
            NoteEditorScreen(fresh.notes, id, onBack = {}, onShare = { _, _ -> }, isNew = true, pickImage = { null })
        }
    }

    @Test
    fun captureBlockDrag() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val seeded = seed(strings)
            shoot(
                "drag-$lang",
                dark = false,
                strings = strings,
                settleAfter = false,
                act = {
                    val row = onAllNodesWithText(if (strings.rightToLeft) "سترة خفيفة" else "Light jacket").onFirst()
                    row.performMouseInput { moveTo(center) }
                    settle()
                    val handle = onAllNodesWithContentDescription(strings.dragToMove).onFirst()
                    handle.performMouseInput {
                        moveTo(center)
                        press()
                        repeat(12) { moveBy(Offset(0f, 30f)) }
                    }
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
        }
    }

    private class FakeDelivery(override val canShare: Boolean) : ExportDelivery {
        override suspend fun share(file: ExportedFile) = Unit

        override suspend fun save(file: ExportedFile) = true
    }

    @Test
    fun captureExport() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val seeded = seed(strings)
            shoot("export-menu-$lang", dark = false, strings = strings, act = {
                onNodeWithContentDescription(strings.moreActions).performClick()
            }) {
                CompositionLocalProvider(LocalExportDelivery provides FakeDelivery(canShare = true)) {
                    NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
                }
            }
            for (dark in listOf(false, true)) {
                shoot("export-sheet-$lang-${if (dark) "dark" else "light"}", dark = dark, strings = strings, act = {
                    onNodeWithContentDescription(strings.moreActions).performClick()
                    settle()
                    onNodeWithText(strings.exportNote).performClick()
                }) {
                    CompositionLocalProvider(LocalExportDelivery provides FakeDelivery(canShare = true)) {
                        NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
                    }
                }
            }
        }
        // A desktop saves only.
        val wide = seed(EnglishStrings)
        shoot("export-sheet-en-wide", dark = false, strings = EnglishStrings, widthDp = 1280, heightDp = 800, density = 2f, act = {
            onNodeWithContentDescription(EnglishStrings.moreActions).performClick()
            settle()
            onNodeWithText(EnglishStrings.exportNote).performClick()
            settle()
            onNodeWithText(EnglishStrings.exportImage).performClick()
        }) {
            CompositionLocalProvider(LocalExportDelivery provides FakeDelivery(canShare = false)) {
                NoteEditorScreen(wide.notes, wide.note, onBack = null, wide = true, onShare = { _, _ -> }, pickImage = { null })
            }
        }
    }

    @Test
    fun captureSlashMenuAndLinks() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val seeded = seed(strings)
            val line = if (strings.rightToLeft) "سترة خفيفة" else "Light jacket"
            shoot("slash-$lang", dark = false, strings = strings, act = {
                val item = onAllNodesWithText(line).onFirst()
                item.requestFocus()
                settle()
                item.performTextInputSelection(TextRange(line.length))
                item.performTextInput(" /")
            }) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
            val again = seed(strings)
            shoot("slash-$lang-filtered", dark = true, strings = strings, act = {
                val item = onAllNodesWithText(line).onFirst()
                item.requestFocus()
                settle()
                item.performTextInputSelection(TextRange(line.length))
                item.performTextInput(if (strings.rightToLeft) " /عنو" else " /he")
            }) {
                NoteEditorScreen(again.notes, again.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
            val linked = seed(strings)
            val text = if (strings.rightToLeft) "الحجز على www.example.org/booking أو hotel@example.com" else "Book at www.example.org/booking or write to hotel@example.com"
            val id = runBlocking { linked.notes.importMarkdown((if (strings.rightToLeft) "# روابط\n\n" else "# Links\n\n") + text + "\n") }
            shoot("link-$lang", dark = false, strings = strings, act = {
                val item = onAllNodesWithText(text).onFirst()
                item.requestFocus()
                settle()
                item.performTextInputSelection(TextRange(text.indexOf("example.org") + 4))
            }) {
                NoteEditorScreen(linked.notes, id, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
            }
        }
    }

    /** A few notes that link to one another, with the one to open. */
    private fun seedLinked(strings: SheafStrings): Pair<Seeded, NoteId> = runBlocking {
        val seeded = seed(strings)
        val notes = seeded.notes
        val arabic = strings.rightToLeft
        val home = notes.folders.first().single().id
        val target = notes.importMarkdown(
            if (arabic) "# ميزانية الرحلة\n\nالإيجار = ٥٠٠\n\nالوقود ٣×٤٥\n" else "# Trip budget\n\nrent = 500\n\nFuel 3×45\n",
        )
        notes.moveNote(target, home)
        val url = "sheaf://note/${target.value}"
        notes.importMarkdown(
            if (arabic) {
                "# قائمة سارة\n\nاشترينا الخيمة أمس. الباقي موزّع في [ميزانية الرحلة]($url) حسب الأيام.\n"
            } else {
                "# Sara’s list\n\nWe bought the tent yesterday. What is left is split by day in the [trip budget]($url), so check it first.\n"
            },
        )
        val from = notes.importMarkdown(
            if (arabic) "# أفكار للصيف\n\nكم بقي في [الميزانية]($url)؟\n\nاسأل عن\n" else "# Summer ideas\n\nHow much is left in [the budget]($url)?\n\nAsk about\n",
        )
        seeded.notes.importMarkdown(if (arabic) "# رحلات سابقة\n\nالبحر\n" else "# Past trips\n\nThe coast\n")
        Seeded(notes, target) to from
    }

    @Test
    fun captureNoteLinksAndSums() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val arabic = strings.rightToLeft
            val lang = if (arabic) "ar" else "en"
            val last = if (arabic) "اسأل عن" else "Ask about"
            fun menu(name: String, typed: String, dark: Boolean = false, widthDp: Int = 390, heightDp: Int = 844, fontScale: Float = 1f, wide: Boolean = false) {
                val (seeded, from) = seedLinked(strings)
                shoot(
                    name, dark, strings, widthDp, heightDp, density = if (wide) 2f else 3f, fontScale = fontScale,
                    act = {
                        val item = onAllNodesWithText(last).onFirst()
                        item.requestFocus()
                        settle()
                        item.performTextInputSelection(TextRange(last.length))
                        item.performTextInput(typed)
                    },
                ) {
                    NoteEditorScreen(
                        seeded.notes, from, onBack = if (wide) null else ({}), onShare = { _, _ -> }, pickImage = { null },
                        folderPicker = { _, _, _ -> }, onOpenNote = {}, wide = wide,
                    )
                }
            }
            menu("notelink-$lang", " [[")
            menu("notelink-$lang-filtered-dark", if (arabic) " [[رحل" else " [[trip", dark = true)
            menu("notelink-$lang-small", if (arabic) " [[رحل" else " [[trip", widthDp = 320, heightDp = 690, fontScale = 1.3f)
            menu("notelink-$lang-wide", if (arabic) " [[رحل" else " [[trip", widthDp = 1280, heightDp = 800, wide = true)
            menu("sum-$lang", if (arabic) " ٣×(٤٥٫٥+٢)=" else " 3×(45.5+2)=")
            menu("sum-$lang-dark-negative", if (arabic) " 12-40.5=" else " 12-40.5=", dark = true)

            val (seeded, from) = seedLinked(strings)
            val linked = if (arabic) "الميزانية" else "the budget"
            shoot("notelink-$lang-bar", dark = false, strings = strings, act = {
                val item = onAllNodesWithText(linked, substring = true).onFirst()
                item.requestFocus()
                settle()
                item.performTextInputSelection(TextRange(if (arabic) 14 else 25))
            }) {
                NoteEditorScreen(seeded.notes, from, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
            for (dark in listOf(false, true)) {
                shoot("backlinks-$lang-${if (dark) "dark" else "light"}", dark = dark, strings = strings) {
                    NoteEditorScreen(
                        seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, folderPicker = { _, _, _ -> },
                        onOpenNote = {}, settings = AppSettings(paper = if (dark) PaperStyle.Lines else PaperStyle.Plain),
                    )
                }
            }
        }
    }
}
