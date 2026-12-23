// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.GlassLook
import app.sheaf.core.model.NoteDetails
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** Captures of a note under liquid glass: the note scrolled under its bars, the panel, the sheets and the menus. */
@OptIn(ExperimentalTestApi::class)
abstract class GlassScreenshots(private val strings: SheafStrings) : EditorHarness() {
    private val arabic = strings.rightToLeft
    private val lang = if (arabic) "ar" else "en"
    private val jacket = if (arabic) "سترة خفيفة" else "Light jacket"

    @Composable
    private fun Screen(seeded: Seeded, wide: Boolean = false) =
        NoteEditorScreen(seeded.notes, seeded.note, onBack = if (wide) null else ({}), onShare = { _, _ -> }, folderPicker = { _, _, _ -> }, onNew = {}, pickImage = { null }, onOpenNote = {}, wide = wide)

    private fun ComposeUiTest.openPanel() {
        focusLine(jacket)
        settle()
        onNodeWithContentDescription(strings.format).performClick()
        // The pointer leaves the panel, so no tooltip covers it in the capture.
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset(1f, 1f)) }
    }

    @Test
    fun aNoteUnderGlass() {
        val seeded = seed(strings)
        for (dark in listOf(false, true)) {
            val theme = if (dark) "dark" else "light"
            for (look in GlassLook.entries) {
                shoot("glass-$lang-$theme-${look.name.lowercase()}", dark, strings, glass = look, act = { onNode(hasScrollToIndexAction()).performScrollToIndex(6) }) { Screen(seeded) }
            }
            shoot("glass-$lang-$theme-top", dark, strings, glass = GlassLook.Clear) { Screen(seeded) }
            shoot("glass-$lang-$theme-format", dark, strings, glass = GlassLook.Clear, act = { openPanel() }) { Screen(seeded) }
            shoot("glass-$lang-$theme-options", dark, strings, glass = GlassLook.Clear, act = { onNodeWithContentDescription(strings.moreActions).performClick() }) { Screen(seeded) }
            shoot("glass-$lang-$theme-ink", dark, strings, glass = GlassLook.Clear, act = { onNodeWithContentDescription(strings.drawOnNote).performClick() }) { Screen(seeded) }
            shoot("glass-$lang-$theme-wide", dark, strings, widthDp = 1280, heightDp = 800, density = 2f, glass = GlassLook.Clear, act = { onNode(hasScrollToIndexAction()).performScrollToIndex(5) }) { Screen(seeded, wide = true) }
        }
        shoot("glass-$lang-find", dark = arabic, strings = strings, glass = GlassLook.Clear, act = {
            onNodeWithContentDescription(strings.moreActions).performClick()
            settle()
            onNodeWithText(strings.findInNote).performClick()
            settle()
            onAllNodesWithText(strings.findInNote).onFirst().performTextInput(if (arabic) "ال" else "e")
        }) { Screen(seeded) }
        shoot("glass-$lang-slash", dark = !arabic, strings = strings, glass = GlassLook.Clear, act = {
            focusLine(jacket)
            settle()
            val line = onAllNodesWithText(jacket).onFirst()
            line.performTextInputSelection(TextRange(jacket.length))
            line.performTextInput(" /")
        }) { Screen(seeded) }
        runBlocking { seeded.notes.changeDetails(seeded.note) { NoteDetails(color = "rose", paper = "Lines") } }
        shoot("glass-$lang-look", dark = arabic, strings = strings, glass = GlassLook.Clear, act = { onNodeWithContentDescription(strings.noteLook).performClick() }) { Screen(seeded) }
        shoot("glass-$lang-small-format", dark = false, strings = strings, widthDp = 320, heightDp = 690, fontScale = 1.3f, glass = GlassLook.Clear, act = { openPanel() }) { Screen(seeded) }
    }
}

class GlassScreenshotsEnglish : GlassScreenshots(EnglishStrings)

class GlassScreenshotsArabic : GlassScreenshots(ArabicStrings)
