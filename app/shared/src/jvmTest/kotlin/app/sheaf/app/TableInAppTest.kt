// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.ThemeMode
import app.sheaf.feature.editor.ExportDelivery
import app.sheaf.feature.editor.ExportedFile
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class TableInAppTest {
    private object Phone : ExportDelivery {
        override val canShare = true
        override suspend fun share(file: ExportedFile) = Unit
        override suspend fun save(file: ExportedFile) = true
    }

    /** Before it is touched, in the app as it comes and with its experiments on. */
    @Test
    fun aTableOffersToBeSaved() {
        for (trying in listOf(emptySet(), Experiment.entries.toSet())) {
            val app = AppHarness(delivery = Phone) { copy(theme = ThemeMode.Dark, experiments = trying) }
            app.note("# Trip\n\nCosts\n\n| Item | Cost |\n| --- | --- |\n| Fuel | 45 |\n| Food | 60 |\n")
            app.run(density = 2f) {
                onNodeWithText("Trip").performClick()
                settleUi()
                onNodeWithContentDescription(EnglishStrings.savePart).assertIsDisplayed().performClick()
                settleUi()
                onNodeWithText(EnglishStrings.saveAsPicture).assertIsDisplayed()
                keepShot("table-in-app-${trying.size}")
            }
        }
    }
}
