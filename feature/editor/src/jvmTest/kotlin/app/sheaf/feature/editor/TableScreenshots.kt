// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test

/** Captures of tables in a note, for review, beside [EditorScreenshots]'s in `build/hillclimb/`. */
@OptIn(ExperimentalTestApi::class)
class TableScreenshots {
    private val harness = object : EditorHarness() {}

    private class Seeded(val notes: NoteRepository, val note: NoteId)

    private object Saves : ExportDelivery {
        override val canShare = true

        override suspend fun share(file: ExportedFile) = Unit

        override suspend fun save(file: ExportedFile) = true

        override suspend fun keep(file: ExportedFile): Kept = Kept.Saved("Pictures/Sheaf")
    }

    private fun seed(markdown: String): Seeded = runBlocking {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-table-shots").toString())
        val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        Seeded(notes, notes.importMarkdown(markdown))
    }

    private fun shoot(
        name: String,
        markdown: String,
        strings: SheafStrings,
        dark: Boolean = false,
        widthDp: Int = 390,
        heightDp: Int = 844,
        fontScale: Float = 1f,
        wide: Boolean = false,
        act: ComposeUiTest.() -> Unit = {},
    ) {
        val seeded = seed(markdown)
        harness.shoot(name, dark, strings, widthDp, heightDp, if (wide) 2f else 3f, fontScale, act = act) {
            CompositionLocalProvider(LocalExportDelivery provides Saves) {
                NoteEditorScreen(seeded.notes, seeded.note, onBack = if (wide) null else ({}), wide = wide, onShare = { _, _ -> }, pickImage = { null })
            }
        }
    }

    /** The cell that reads [text], as a screen reader hears it, tapped; the pointer then leaves the table. */
    private fun ComposeUiTest.tap(strings: SheafStrings, header: String, row: Int, text: String) {
        onNodeWithContentDescription(strings.tableCell(header, row, text)).performClick()
        with(harness) { settle() }
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(1f, 1f)) }
    }

    @Test
    fun captureTables() {
        val en = EnglishStrings
        val ar = ArabicStrings
        shoot("table-en-light", TRIP, en)
        shoot("table-en-dark", TRIP, en, dark = true)
        shoot("table-ar-light", RIHLA, ar)
        for (dark in listOf(false, true)) {
            shoot("table-focus-en-${if (dark) "dark" else "light"}", TRIP, en, dark = dark, act = { tap(en, "Cost", 3, "45") })
        }
        shoot("table-focus-ar", RIHLA, ar, act = { tap(ar, "البند", 3, "وقود السيارة") })
        shoot("table-focus-header", TRIP, en, act = { onNodeWithContentDescription(en.tableHeader("Item")).performClick() })
        shoot("table-save-menu-ar", RIHLA, ar, act = {
            tap(ar, "البند", 3, "وقود السيارة")
            onAllNodes(hasContentDescription(ar.savePart))[0].performClick()
        })
        shoot("table-saved-ar", RIHLA, ar, dark = true, act = {
            tap(ar, "البند", 3, "وقود السيارة")
            onAllNodes(hasContentDescription(ar.savePart))[0].performClick()
            with(harness) { settle() }
            onNodeWithText(ar.saveAsPicture).performClick()
            with(harness) { settle() }
        })
        shoot("table-row-menu", TRIP, en, act = {
            tap(en, "Item", 3, "Fuel")
            onNodeWithContentDescription(en.tableRow).performClick()
        })
        shoot("table-column-menu-ar", RIHLA, ar, act = {
            tap(ar, "التكلفة", 2, "120")
            onNodeWithContentDescription(ar.tableColumn).performClick()
        })
        shoot("table-wide-320", WIDE, en, widthDp = 320, heightDp = 690, act = { tap(en, "Day", 2, "Friday") })
        shoot("table-wide-320-font130", WIDE, en, widthDp = 320, heightDp = 690, fontScale = 1.3f)
        shoot("table-wide-320-scrolled", WIDE, en, widthDp = 320, heightDp = 690, act = {
            tap(en, "Day", 2, "Friday")
            repeat(4) { onNode(isFocused()).performKeyInput { pressKey(Key.Tab) } }
        })
        shoot("table-new", "# Shopping\n\nFor the week.\n", en, act = { onNodeWithContentDescription(en.insertTable).performClick() })
        shoot("table-desktop", TRIP, en, widthDp = 1280, heightDp = 800, wide = true, act = { tap(en, "Item", 3, "Fuel") })
    }

    private companion object {
        const val TRIP = "# Weekend trip\n\nWe leave Friday morning and come back Saturday night.\n\n" +
            "| Item | Cost | Paid by |\n| --- | --- | --- |\n| Cabin by the lake | 120 | Sara |\n| Fuel | 45 | Omar |\n" +
            "| Groceries for two breakfasts and a dinner | 60 | Lina |\n\n" +
            "## Packing\n\n- [ ] Phone charger\n- [ ] Light jacket\n- [x] Tickets\n"
        const val RIHLA = "# رحلة نهاية الأسبوع\n\nنغادر صباح الجمعة ونعود مساء السبت.\n\n" +
            "| البند | التكلفة | الدافع |\n| --- | --- | --- |\n| كوخ على البحيرة | 120 | سارة |\n| وقود السيارة | 45 | عمر |\n" +
            "| طعام لفطورين وعشاء | 60 | لينا |\n\n" +
            "## الأغراض\n\n- [ ] شاحن الهاتف\n- [ ] سترة خفيفة\n- [x] التذاكر\n"
        const val WIDE = "# Timetable\n\nThe week at a glance.\n\n" +
            "| Day | Morning | Lunch | Afternoon | Evening |\n| --- | --- | --- | --- | --- |\n" +
            "| Friday | Drive up | Roadside café | Swim | Campfire |\n| Saturday | Hike to the ridge | Picnic | Nap | Drive home |\n\n" +
            "Bring the big map.\n"
    }
}
