// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteView
import app.sheaf.feature.editor.NoteEditorScreen
import app.sheaf.feature.notes.FoldersScreen
import app.sheaf.feature.notes.NoteListScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.nio.file.Files
import kotlin.test.Test

/**
 * The capture harness for design work: renders each main screen with synthetic notes, in English and Arabic, light
 * and dark, at a phone size (390 x 844 dp at 3x), and writes PNGs to `build/hillclimb/`. CI uploads the folder as
 * an artifact. Nothing here asserts a look; it only has to render.
 */
@OptIn(ExperimentalTestApi::class)
class Screenshots {
    private val out = File("build/hillclimb").apply { mkdirs() }
    private val manifest = StringBuilder()

    private class Seeded(val notes: NoteRepository, val groceries: NoteId)

    private fun seed(strings: SheafStrings): Seeded = runBlocking {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-shots").toString())
        val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val arabic = strings.rightToLeft
        val work = notes.createFolder(if (arabic) "العمل" else "Work")
        val home = notes.createFolder(if (arabic) "المنزل" else "Home")
        notes.createFolder(if (arabic) "الرحلات" else "Trips")
        val groceries = notes.importMarkdown(
            if (arabic) {
                "# قائمة التسوق\n\n- [ ] حليب\n- [x] خبز\n- [ ] قهوة **Arabica**\n- [ ] تفاح\n\nللبيت #منزل"
            } else {
                "# Groceries\n\n- [ ] Milk\n- [x] Bread\n- [ ] Coffee **beans**\n- [ ] Apples\n\nFor the week #home"
            },
        )
        notes.setPinned(groceries, true)
        notes.moveNote(groceries, home)
        val plan = notes.importMarkdown(
            if (arabic) {
                "# خطة الإطلاق\n\nنطلق النسخة التجريبية يوم الأحد. نحتاج إلى مراجعة `README` وتحديث لقطات الشاشة.\n\n" +
                    "## المهام\n\n1. مراجعة الواجهة\n2. اختبار الأجهزة\n3. كتابة ملاحظات الإصدار"
            } else {
                "# Launch plan\n\nWe ship the beta on Sunday. The `README` needs a pass and the screenshots need a refresh.\n\n" +
                    "## Tasks\n\n1. Review the UI\n2. Test on devices\n3. Write release notes"
            },
        )
        notes.moveNote(plan, work)
        notes.importMarkdown(
            if (arabic) "# أفكار\n\nتطبيق ملاحظات يعمل دون اتصال ويزامن بين الأجهزة." else "# Ideas\n\nA notes app that works offline and syncs between devices.",
        )
        notes.importMarkdown(
            if (arabic) "# اجتماع الفريق\n\n> القرار: ننتقل إلى Compose بالكامل.\n\nالحضور: أحمد، سارة" else "# Team sync\n\n> Decision: move fully to Compose.\n\nAttendees: Ahmed, Sara",
        )
        notes.importMarkdown(if (arabic) "# كتب\n\n- الخيميائي\n- مئة عام من العزلة" else "# Books\n\n- The Alchemist\n- One Hundred Years of Solitude")
        Seeded(notes, groceries)
    }

    private fun shoot(name: String, dark: Boolean, strings: SheafStrings, content: @Composable () -> Unit) =
        runDesktopComposeUiTest(width = 1170, height = 2532) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(3f)) {
                    SheafTheme(darkTheme = dark, strings = strings, content = content)
                }
            }
            // Repository flows run on IO threads; give them a moment, then let composition settle.
            repeat(6) {
                Thread.sleep(150)
                waitForIdle()
            }
            val bitmap = onRoot().captureToImage().asSkiaBitmap()
            val png = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
            File(out, "$name.png").writeBytes(png)
            manifest.appendLine("$name.png\t390x844dp@3x\t${if (dark) "dark" else "light"}\t${if (strings.rightToLeft) "ar" else "en"}")
        }

    @Test
    fun captureMainScreens() {
        for (strings in listOf(EnglishStrings, ArabicStrings)) {
            val seeded = seed(strings)
            val lang = if (strings.rightToLeft) "ar" else "en"
            for (dark in listOf(false, true)) {
                val theme = if (dark) "dark" else "light"
                shoot("folders-$lang-$theme", dark, strings) {
                    FoldersScreen(seeded.notes, onOpenView = {}, onTrash = {}, onSearch = {}, onNew = {})
                }
                shoot("list-$lang-$theme", dark, strings) {
                    NoteListScreen(seeded.notes, NoteView.All, onOpen = {}, onBack = {}, onSearch = {}, onNew = {})
                }
                shoot("editor-$lang-$theme", dark, strings) {
                    NoteEditorScreen(seeded.notes, seeded.groceries, onBack = {}, onShare = { _, _ -> })
                }
            }
        }
        File(out, "manifest.tsv").writeText(manifest.toString())
    }
}
