// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.ArabicFont
import app.sheaf.core.model.LatinFont
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.ThemeMode
import app.sheaf.feature.notes.SettingsPage
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The fonts that come with the app: every file is there and has the letters it is for, and a pick reaches the notes. */
@OptIn(ExperimentalTestApi::class)
class FontsTest {
    private val folder = "composeResources/app.sheaf.core.designsystem.resources/files/fonts"
    private val page = ShellStart(route = ShellRoute(detail = DetailKey.Settings, settingsPage = SettingsPage.Appearance.name))

    private fun bytes(name: String) = assertNotNull(javaClass.classLoader.getResourceAsStream("$folder/$name"), name).use { it.readBytes() }

    private fun assertWrites(file: String, letters: String) {
        val face = assertNotNull(FontMgr.default.makeFromData(Data.makeFromBytes(bytes("$file.ttf"))), file)
        val missing = letters.filterIndexed { i, _ -> face.getStringGlyphs(letters)[i] == 0.toShort() }
        assertTrue(missing.isEmpty(), "$file has no $missing")
    }

    @Test
    fun everyFontHasTheLettersItIsFor() {
        val latin = "ABCXYZabcxyzéüñçß0123456789.,;:!?()-"
        for (font in LatinFont.entries) for (cut in listOf("regular", "bold", "italic")) assertWrites("${font.file}_$cut", latin)
        // An Arabic font writes the Latin letters too, where a text can have only one.
        val arabic = "ابتثجحخدذرزسشصضطظعغفقكلمنهويءأإآةىؤئ٠١٢٣٤٥٦٧٨٩،؛؟ًٌٍَُِّْ"
        for (font in ArabicFont.entries) for (cut in listOf("regular", "bold")) assertWrites("${font.file}_$cut", arabic + "ABCXYZabcxyz0123456789.,!?")
    }

    @Test
    fun theirLicencesComeWithThem() {
        val text = bytes("LICENSES.txt").decodeToString()
        for (file in ArabicFont.entries.map { it.file } + LatinFont.entries.map { it.file }) assertTrue("\n${file.replace('_', '-')}\n" in text, file)
    }

    @Test
    fun aPickShowsAtOnceAndTheSheetStaysToTryAnother() {
        val app = AppHarness(change = { copy(font = NoteFont.Serif, theme = ThemeMode.Light) })
        app.run(start = page) {
            val s = EnglishStrings
            onAllNodes(hasText(s.arabicFont)).onFirst().performScrollTo().performClick()
            settleUi()
            onAllNodes(hasText("Vazirmatn")).onFirst().performClick()
            settleUi()
            assertEquals(ArabicFont.Vazirmatn, app.settings.settings.value.arabicFont)
            assertEquals(NoteFont.Default, app.settings.settings.value.font, "notes are written in it, not still in Serif")
            keepShot("fonts-arabic-sheet")
            onAllNodes(hasText("Readex Pro")).onFirst().performClick()
            settleUi()
            assertEquals(ArabicFont.ReadexPro, app.settings.settings.value.arabicFont)
        }
    }

    @Test
    fun theWholeAppCanBeWrittenInThem() {
        val app = AppHarness(change = { arabic(dark = true).copy(arabicFont = ArabicFont.IbmPlexSansArabic, fontEverywhere = true) })
        app.note("# خطة الأسبوع\n\nنلتقي يوم الأحد عند التاسعة ونراجع ما بقي من العمل.\n\n- [ ] شراء الخبز\n- [x] الاتصال بالطبيب")
        app.run { keepShot("fonts-app-ar") }
        app.run(start = page) {
            onAllNodes(hasText(ArabicStrings.fontEverywhere)).onFirst().performScrollTo()
            keepShot("fonts-page-ar")
        }
        val id = app.all().first().id
        app.run(start = ShellStart(route = ShellRoute().open(id))) { keepShot("fonts-note-ar") }
    }

    @Test
    fun aLatinSheetInTheDark() {
        AppHarness(change = { copy(theme = ThemeMode.Dark, latinFont = LatinFont.Newsreader) }).run(start = page) {
            onAllNodes(hasText(EnglishStrings.latinFont)).onFirst().performScrollTo().performClick()
            keepShot("fonts-latin-sheet")
        }
    }
}
