// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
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
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.TextSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test

/**
 * The editor's capture harness for design work: renders [NoteEditorScreen] with a synthetic note (checklist,
 * headings, code, quote, callout, toggle and a generated picture) in English and Arabic (a class each,
 * so they run side by side), light and dark, at a
 * phone size (390 x 844 dp at 3x) and a desktop size (1280 x 800 dp at 2x), plus the format panel, find and the
 * info sheet. PNGs go to `build/hillclimb/`. Nothing here asserts a look; it only has to render.
 */
@OptIn(ExperimentalTestApi::class)
abstract class EditorScreenshots(private val strings: SheafStrings) : EditorHarness() {
    @Test
    fun captureEditor() {
        run {
            val seeded = seed(strings)
            val lang = if (strings.rightToLeft) "ar" else "en"
            for (dark in listOf(false, true)) {
                val theme = if (dark) "dark" else "light"
                shoot("editor-$lang-$theme", dark, strings) {
                    NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, onNew = {}, pickImage = { null }, onOpenNote = {})
                }
            }
            shoot(
                "editor-$lang-end",
                dark = strings.rightToLeft,
                strings = strings,
                act = { onNode(hasScrollToIndexAction()).performScrollToIndex(12) },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, onNew = {}, pickImage = { null }, onOpenNote = {})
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
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
            shoot(
                "editor-$lang-format",
                dark = false,
                strings = strings,
                act = {
                    focusLine(if (strings.rightToLeft) "سترة خفيفة" else "Light jacket")
                    settle()
                    onNodeWithContentDescription(strings.format).performClick()
                    // The pointer leaves the panel, so no tooltip covers it in the capture.
                    onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(1f, 1f)) }
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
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
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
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
                    focusLine(if (strings.rightToLeft) "سترة خفيفة" else "Light jacket")
                    settle()
                    onNodeWithContentDescription(strings.format).performClick()
                    // The pointer leaves the panel, so no tooltip covers it in the capture.
                    onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(1f, 1f)) }
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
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
                    focusLine(if (strings.rightToLeft) "الجمعة" else "Friday")
                    settle()
                    onNodeWithContentDescription(strings.format).performClick()
                    onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(1f, 1f)) }
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
            shoot(
                "editor-$lang-wide",
                dark = false,
                strings = strings,
                widthDp = 1280,
                heightDp = 800,
                density = 2f,
                act = {
                    focusLine(if (strings.rightToLeft) "الجمعة" else "Friday")
                },
            ) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = null, wide = true, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {}, folderPicker = { _, _, _ -> })
            }
        }
        // A note just made: no history yet, so no undo or redo in the bar, and the docked toolbar at the foot.
        run {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val fresh = seed(strings)
            val id = runBlocking { fresh.notes.createNote() }
            shoot("editor-$lang-new", dark = false, strings = strings) {
                NoteEditorScreen(fresh.notes, id, onBack = {}, onShare = { _, _ -> }, isNew = true, pickImage = { null }, onOpenNote = {})
            }
            // A small phone with large text: the meta row wraps, the picture stays short, nothing is clipped.
            shoot("editor-$lang-small-font130", dark = false, strings = strings, widthDp = 320, heightDp = 690, fontScale = 1.3f) {
                NoteEditorScreen(fresh.notes, fresh.note, onBack = {}, onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
        }
        // A note in the trash opens only to be read: the banner with Restore, no toolbar, no pin.
        run {
            val lang = if (strings.rightToLeft) "ar" else "en"
            val trashed = seed(strings)
            runBlocking { trashed.notes.trash(trashed.note) }
            shoot("editor-$lang-trashed", dark = false, strings = strings) {
                NoteEditorScreen(trashed.notes, trashed.note, onBack = {}, onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
            shoot("editor-$lang-trashed-wide", dark = false, strings = strings, widthDp = 1280, heightDp = 800, density = 2f) {
                NoteEditorScreen(trashed.notes, trashed.note, onBack = null, wide = true, onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
        }
    }
}

@OptIn(ExperimentalTestApi::class)
class EditorScreenshotsEnglish : EditorScreenshots(EnglishStrings) {
    @Test
    fun captureVariants() {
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
            NoteEditorScreen(wide.notes, wide.note, onBack = null, wide = true, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {}, onNew = {})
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
            NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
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
            NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, settings = AppSettings(paper = PaperStyle.Grid), onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
        }
    }
}

class EditorScreenshotsArabic : EditorScreenshots(ArabicStrings)

/** The states around the note: a drawing and its canvas, and a block being dragged. */
@OptIn(ExperimentalTestApi::class)
class EditorScreenshotsStates : EditorHarness() {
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
                    NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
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
                    NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
                }
            }
            shoot("canvas-$lang-wide", dark = false, strings = strings, widthDp = 1280, heightDp = 800, density = 2f, act = {
                onNode(hasScrollToIndexAction()).performScrollToIndex(at)
                settle()
                onNodeWithContentDescription(strings.drawingDescription(strokes)).performClick()
            }) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = null, wide = true, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
        }
        // A new, empty drawing straight from the toolbar.
        val fresh = seed(EnglishStrings)
        val id = runBlocking { fresh.notes.createNote() }
        shoot("canvas-en-empty", dark = false, strings = EnglishStrings, act = {
            onNodeWithContentDescription(EnglishStrings.insertDrawing).performClick()
        }) {
            NoteEditorScreen(fresh.notes, id, onBack = {}, onShare = { _, _ -> }, isNew = true, pickImage = { null }, onOpenNote = {})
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
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
        }
    }
}

/** What opens over a note: export, the slash menu, links and the list of notes to link to. */
@OptIn(ExperimentalTestApi::class)
class EditorScreenshotsMenus : EditorHarness() {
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
                    NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
                }
            }
            for (dark in listOf(false, true)) {
                shoot("export-sheet-$lang-${if (dark) "dark" else "light"}", dark = dark, strings = strings, act = {
                    onNodeWithContentDescription(strings.share).performClick()
                }) {
                    CompositionLocalProvider(LocalExportDelivery provides FakeDelivery(canShare = true)) {
                        NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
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
                NoteEditorScreen(wide.notes, wide.note, onBack = null, wide = true, pickImage = { null }, onOpenNote = {})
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
                NoteEditorScreen(seeded.notes, seeded.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
            val again = seed(strings)
            shoot("slash-$lang-filtered", dark = true, strings = strings, act = {
                val item = onAllNodesWithText(line).onFirst()
                item.requestFocus()
                settle()
                item.performTextInputSelection(TextRange(line.length))
                item.performTextInput(if (strings.rightToLeft) " /عنو" else " /he")
            }) {
                NoteEditorScreen(again.notes, again.note, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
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
                NoteEditorScreen(linked.notes, id, onBack = {}, onShare = { _, _ -> }, pickImage = { null }, onOpenNote = {})
            }
        }
    }

}

/** Note links, sums and backlinks, split by language so Gradle runs both in parallel. */
@OptIn(ExperimentalTestApi::class)
abstract class EditorScreenshotsLinks(private val strings: SheafStrings) : EditorHarness() {
    /** A few notes that link to one another, with the one to open. */
    private fun seedLinked(): Pair<Seeded, NoteId> = runBlocking {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-editor-links").toString())
        val notes = NoteRepository(
            store,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            io = Dispatchers.IO,
        )
        val arabic = strings.rightToLeft
        val home = notes.createFolder(if (arabic) "المنزل" else "Home")
        val trip = notes.importMarkdown(if (arabic) "# رحلة نهاية الأسبوع\n" else "# Weekend trip\n")
        notes.moveNote(trip, home)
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
        notes.importMarkdown(if (arabic) "# رحلات سابقة\n\nالبحر\n" else "# Past trips\n\nThe coast\n")
        Seeded(notes, target) to from
    }

    @Test
    fun captureNoteLinksAndSums() {
        val arabic = strings.rightToLeft
        val lang = if (arabic) "ar" else "en"
        val last = if (arabic) "اسأل عن" else "Ask about"
        fun menu(name: String, typed: String, dark: Boolean = false, widthDp: Int = 390, heightDp: Int = 844, fontScale: Float = 1f, wide: Boolean = false) {
            val (seeded, from) = seedLinked()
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

        val (seeded, from) = seedLinked()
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

class EditorScreenshotsLinksEnglish : EditorScreenshotsLinks(EnglishStrings)

class EditorScreenshotsLinksArabic : EditorScreenshotsLinks(ArabicStrings)
