// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.GlassLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test

/** Captures of a selection across a note's lines, beside [EditorScreenshots]'s in `build/hillclimb/`. */
@OptIn(ExperimentalTestApi::class)
class RangeScreenshots {
    private val harness = object : EditorHarness() {}

    private fun shoot(name: String, markdown: String, strings: SheafStrings, dark: Boolean, glass: GlassLook? = null, act: ComposeUiTest.() -> Unit) {
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-range-shots").toString())
        val notes = NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
        val note = runBlocking { notes.importMarkdown(markdown) }
        harness.shoot(name, dark, strings, 390, 844, 3f, 1f, glass = glass, act = act) {
            NoteEditorScreen(notes, note, onBack = {}, onShare = { _, _ -> }, pickImage = { null })
        }
    }

    private fun ComposeUiTest.at(text: String, offset: Int) = onNode(hasText(text) and hasSetTextAction()).fetchSemanticsNode().let { node ->
        val layouts = ArrayList<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        node.boundsInRoot.topLeft + layouts.single().getBoundingBox(offset).center
    }

    /** Held at the letter [a] of [from] and drawn to the letter [b] of [to]. */
    private fun ComposeUiTest.hold(from: String, a: Int, to: String, b: Int) {
        val (start, end) = at(from, a) to at(to, b)
        onAllNodes(isRoot()).onFirst().performTouchInput {
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(end)
            advanceEventTime(50)
            moveTo(end)
            up()
        }
    }

    private fun ComposeUiTest.tapBar(label: String) {
        with(harness) { settle() }
        onNode((hasText(label) or hasContentDescription(label)) and hasAnyAncestor(hasTestTag("range:bar"))).performClick()
    }

    @Test
    fun captureRanges() {
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            shoot("range-ar-$theme", RIHLA, ArabicStrings, dark) { hold("قبل السفر بأسبوع نجهّز كل شيء", 5, "شراحن الهاتف", 3) }
            shoot("range-en-$theme", TRIP, EnglishStrings, dark) { hold("A week before we leave, get everything ready.", 8, "Chargers", 3) }
        }
        shoot("range-all-ar", RIHLA, ArabicStrings, dark = false) {
            onAllNodes(isRoot()).onFirst().performTouchInput { longClick(at("جواز السفر", 2)) }
            tapBar(ArabicStrings.selectAll)
        }
        shoot("range-ar-dark-glass", RIHLA, ArabicStrings, dark = true, GlassLook.Clear) { hold("قبل السفر بأسبوع نجهّز كل شيء", 5, "شراحن الهاتف", 3) }
        shoot("range-all-en-glass", TRIP, EnglishStrings, dark = false, GlassLook.Clear) {
            onAllNodes(isRoot()).onFirst().performTouchInput { longClick(at("Passport", 2)) }
            tapBar(EnglishStrings.selectAll)
        }
        shoot("range-more-ar", RIHLA, ArabicStrings, dark = true) {
            hold("جواز السفر", 2, "شراحن الهاتف", 3)
            tapBar(ArabicStrings.moreActions)
        }
        shoot("range-word-ar", RIHLA, ArabicStrings, dark = false) {
            onAllNodes(isRoot()).onFirst().performTouchInput { longClick(at("جواز السفر", 2)) }
        }
    }

    private companion object {
        const val RIHLA = "# رحلة العلا\n\n## التجهيز\n\nقبل السفر بأسبوع نجهّز كل شيء\n\n- [ ] جواز السفر\n- [x] حجز الفندق\n- [ ] شراحن الهاتف\n\n---\n\nالوصول يوم الخميس مساءً، والعشاء في البلدة القديمة ثم نرتاح مبكرًا.\n\n| البند | التكلفة |\n| --- | --- |\n| وقود | 45 |\n\nالعودة السبت."
        const val TRIP = "# Trip to AlUla\n\n## Getting ready\n\nA week before we leave, get everything ready.\n\n- [ ] Passport\n- [x] Hotel booking\n- [ ] Chargers\n\n---\n\nWe arrive on Thursday evening and have dinner in the old town.\n\n| Item | Cost |\n| --- | --- |\n| Fuel | 45 |\n\nHome on Saturday."
    }
}
